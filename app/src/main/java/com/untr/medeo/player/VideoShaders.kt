package com.untr.medeo.player

import android.content.res.AssetManager
import android.opengl.GLES30.*
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.UnstableApi
import kotlin.math.abs
import kotlin.math.roundToInt

// SurfaceTexture protects cropped YUV buffers with a one-texel inset on each
// side. Sampling that entire span linearly shifts detail by up to one pixel.
// Recover the pixel grid only for a matching padded axis with a zero-origin crop.
internal fun alignCapture(
    width: Int, height: Int, transform: FloatArray, matrix: FloatArray, bounds: FloatArray
) {
    transform.copyInto(matrix)
    bounds[0] = 0f
    bounds[1] = 0f
    bounds[2] = 1f
    bounds[3] = 1f
    if (transform[1] != 0f || transform[4] != 0f) return // rotation or shear
    for (axis in 0..1) {
        val size = if (axis == 0) width else height
        val scale = transform[5 * axis]
        val offset = transform[12 + axis]
        val span = abs(scale)
        if (size < 4 || !(span > 0f && span < 1f) || !offset.isFinite()) continue
        val buffer = ((size - 2) / span).roundToInt()
        val start = minOf(offset, offset + scale)
        if (buffer <= size || abs(span * buffer - (size - 2)) > 0.001f ||
            abs(start * buffer - 1f) > 0.001f) continue

        // Preserve the original safe range for the two outermost samples.
        bounds[axis] = start
        bounds[axis + 2] = maxOf(offset, offset + scale)
        val extent = size.toFloat() / buffer
        matrix[5 * axis] = if (scale < 0f) -extent else extent
        matrix[12 + axis] = if (scale < 0f) extent else 0f
    }
}

// One EGL context per active output. Its textures, FBOs and programs live exactly
// as long as that context. No frame bytes cross back to the CPU.
@UnstableApi
internal class VideoShaders(private val assets: AssetManager, private val plan: EnhancementPlan) {
    init {
        // This legacy software driver produced invalid motion fields and stalled
        // on odd grid widths. Fail before switching the decoder off its surface.
        if (plan.interpolate) check(!glGetString(GL_VERSION).orEmpty().contains("SwiftShader 4.0.0.1"))
    }

    private class Target(val width: Int, val height: Int) {
        val texture = GlUtil.createTexture(width, height, false)
        val fbo = GlUtil.createFboForTexture(texture)

        init {
            check(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE)
        }
    }

    private val width = plan.input.width
    private val height = plan.input.height
    private var current = Target(width, height)
    private var previous = if (plan.interpolate) Target(width, height) else current
    private val captureMatrix = FloatArray(16)
    private val captureBounds = FloatArray(4)
    private val copy = GlProgram(
        """
        attribute vec4 aPosition;
        uniform mat4 uMatrix;
        varying vec2 coords;
        void main() {
            gl_Position = aPosition;
            coords = (uMatrix * vec4(aPosition.xy * 0.5 + 0.5, 0.0, 1.0)).xy;
        }
        """,
        """
        #extension GL_OES_EGL_image_external : require
        precision highp float;
        varying vec2 coords;
        uniform vec4 uBounds;
        uniform samplerExternalOES uVideo;
        uniform int uVideoTransfer;
        // The external sampler converts YUV to RGB, preserving the transfer
        // function. Match the direct video layer on the sRGB EGL surface.
        vec3 videoToSrgb(vec3 v) {
            vec3 linear = mix(v / 4.5, pow((v + 0.099) / 1.099, vec3(1.0 / 0.45)),
                              step(vec3(0.081), v));
            return mix(12.92 * linear, 1.055 * pow(linear, vec3(1.0 / 2.4)) - 0.055,
                       step(vec3(0.0031308), linear));
        }
        void main() {
            vec3 rgb = texture2D(uVideo, clamp(coords, uBounds.xy, uBounds.zw)).rgb;
            gl_FragColor = vec4(uVideoTransfer == 1 ? videoToSrgb(rgb) : rgb, 1.0);
        }
        """
    ).apply { setBufferAttribute("aPosition", GlUtil.getNormalizedCoordinateBounds(), 4) }

    private val output = if (plan.upscale) program("upscale", """
        uniform int uCompare;
        void main() {
            vec3 rgb = upscale(uSource, uv, 1.0 / vec2(textureSize(uSource, 0)));
            if (uCompare == 1) {
                if (uv.x < 0.5) rgb = texture(uSource, uv).rgb;
                if (abs(uv.x - 0.5) < fwidth(uv.x)) rgb = vec3(1.0);
            }
            color = vec4(rgb, 1.0);
        }
    """) else program(null, "void main() { color = texture(uSource, uv); }")

    private val motion = if (plan.interpolate) Motion() else null

    init {
        glDisable(GL_DITHER)
        glDisable(GL_BLEND)
    }

    fun capture(externalTexture: Int, transform: FloatArray, videoTransfer: Boolean) {
        val next = previous
        previous = current
        current = next
        copy.setSamplerTexIdUniform("uVideo", externalTexture, 0)
        copy.setIntUniform("uVideoTransfer", if (videoTransfer) 1 else 0)
        alignCapture(width, height, transform, captureMatrix, captureBounds)
        copy.setFloatsUniform("uMatrix", captureMatrix)
        copy.setFloatsUniform("uBounds", captureBounds)
        draw(copy, current)
    }

    fun render(midpoint: Boolean, compare: Boolean) {
        val texture = if (midpoint) checkNotNull(motion).synthesize() else current.texture
        output.setSamplerTexIdUniform("uSource", texture, 0)
        if (plan.upscale) output.setIntUniform("uCompare", if (compare) 1 else 0)
        draw(output, null)
    }

    private inner class Motion {
        private val field = Target((width + plan.block - 1) / plan.block, (height + plan.block - 1) / plan.block)
        private val cut = Target(1, 1)
        private val middle = Target(width, height)
        private val estimate = program("motion", """
            void main() {
                color = motion(uPrevious, uSource, uv, 1.0 / vec2(textureSize(uSource, 0)));
            }
        """)
        // Broad residuals even after motion compensation indicate a cut or flash.
        // Hold the preceding image across the boundary instead of dissolving scenes.
        private val detectCut = program(null, """
            uniform sampler2D uField;
            void main() {
                float changed = 0.0, matchedArea = 0.0;
                vec2 luma = vec2(0.0);
                vec2 sums = vec2(0.0);
                vec2 pan = vec2(0.0);
                for (int y = 0; y < 8; ++y) for (int x = 0; x < 12; ++x) {
                    vec2 point = (vec2(x, y) + 0.5) / vec2(12, 8);
                    vec4 costs = textureLod(uField, point, 0.0);
                    vec3 a = textureLod(uPrevious, point, 0.0).rgb;
                    vec3 b = textureLod(uSource, point, 0.0).rgb;
                    float delta = dot(a - b, vec3(0.25, 0.5, 0.25));
                    luma += vec2(delta, abs(delta));
                    vec2 offset = costs.rg * 255.0 - 128.0;
                    float span = length(offset);
                    float matched = 1.0 - smoothstep(0.23, 0.80, costs.b / (costs.a + 0.005));
                    float clipped = smoothstep(44.0, 56.0, span);
                    pan += offset * (max(matched, clipped) / max(span, 16.0));
                    sums += costs.ab;
                    matchedArea += smoothstep(0.012, 0.065, costs.a - costs.b);
                    changed += step(0.075, costs.b) * step(0.11, costs.a);
                }
                // A coherent pan can exceed the search radius. Require more
                // evidence of a cut if the motion field agrees on a direction.
                float threshold = 48.0 + clamp(2.0 * (length(pan) - 12.0), 0.0, 24.0);
                // During a fade most samples change brightness in the same
                // direction. Trust it only if motion explains little of the
                // change. The denominator floor ignores small exposure noise.
                float residual = sums.y / max(sums.x, 0.001);
                float shift = abs(luma.x) / max(luma.y, 2.5);
                float fade = smoothstep(0.20, 0.85, shift) * smoothstep(0.30, 0.55, residual);
                fade *= 1.0 - smoothstep(4.0, 16.0, length(pan));
                // A few repeating stripes can match well. Only relax the
                // local clamp if motion explains much of the 12 x 8 grid.
                float camera = smoothstep(40.0, 62.0, matchedArea);
                camera *= 1.0 - smoothstep(0.20, 0.34, residual);
                // Red stays below 0.5 except on cuts. BA store signed mean motion.
                float scene = changed >= threshold ? 1.0 : 0.49 * camera;
                color = vec4(scene, fade, 0.5 + pan / 192.0);
            }
        """).apply { setSamplerTexIdUniform("uField", field.texture, 2) }
        private val compensate = program("interpolate", """
            uniform sampler2D uField;
            uniform sampler2D uCut;
            void main() {
                vec4 scene = texture(uCut, vec2(0.5));
                if (scene.r > 0.5) color = texture(uPrevious, uv);
                else {
                    vec2 stepSize = 1.0 / vec2(textureSize(uSource, 0));
                    vec2 pan = 2.0 * scene.ba - 1.0;
                    color = vec4(interpolate(uPrevious, uSource, uField, uv, stepSize,
                                             scene.g, pan, 2.0 * scene.r), 1.0);
                }
            }
        """).apply {
            setSamplerTexIdUniform("uField", field.texture, 2)
            setSamplerTexIdUniform("uCut", cut.texture, 3)
        }

        fun synthesize(): Int {
            estimate.setSamplerTexIdUniform("uPrevious", previous.texture, 1)
            estimate.setSamplerTexIdUniform("uSource", current.texture, 0)
            draw(estimate, field)
            detectCut.setSamplerTexIdUniform("uPrevious", previous.texture, 1)
            detectCut.setSamplerTexIdUniform("uSource", current.texture, 0)
            draw(detectCut, cut)
            compensate.setSamplerTexIdUniform("uPrevious", previous.texture, 1)
            compensate.setSamplerTexIdUniform("uSource", current.texture, 0)
            draw(compensate, middle)
            return middle.texture
        }
    }

    private fun program(name: String?, body: String): GlProgram {
        val library = name?.let { assets.open("enhancement/$it.glsl").bufferedReader().use { it.readText() } }
        val sameSize = name == "upscale" && plan.width == width && plan.height == height
        return GlProgram(
            """#version 300 es
            in vec4 aPosition;
            out vec2 uv;
            void main() {
                uv = aPosition.xy * 0.5 + 0.5;
                gl_Position = aPosition;
            }
            """,
            """#version 300 es
            ${if (plan.quality) "#define QUALITY" else ""}
            ${if (sameSize) "#define SAME_SIZE" else ""}
            precision highp float;
            precision highp int;
            in vec2 uv;
            out vec4 color;
            uniform sampler2D uSource;
            uniform sampler2D uPrevious;
            ${library.orEmpty()}
            $body
            """
        ).apply {
            setBufferAttribute("aPosition", GlUtil.getNormalizedCoordinateBounds(), 4)
        }
    }

    private fun draw(program: GlProgram, target: Target?) {
        glBindFramebuffer(GL_FRAMEBUFFER, target?.fbo ?: 0)
        glViewport(0, 0, target?.width ?: plan.width, target?.height ?: plan.height)
        program.use()
        program.bindAttributesAndUniforms()
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
        GlUtil.checkGlError()
    }
}
