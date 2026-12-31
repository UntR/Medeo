// Reconstruct at the output pixel center. Each outer tap uses hardware
// interpolation along the other axis, so both kernels fit in one pass.
vec3 upscale(sampler2D source, vec2 uv, vec2 texel) {
    vec2 pos = uv / texel - 0.5;
    vec2 f = fract(pos);
    vec2 origin = (floor(pos) + 0.5) * texel;
    vec2 tail = 0.5 * f * (1.0 - f);
    vec3 left = texture(source, vec2(origin.x - texel.x, uv.y)).rgb;
    vec3 right = texture(source, vec2(origin.x + 2.0 * texel.x, uv.y)).rgb;
    vec3 top = texture(source, vec2(uv.x, origin.y - texel.y)).rgb;
    vec3 bottom = texture(source, vec2(uv.x, origin.y + 2.0 * texel.y)).rgb;
    const vec3 luma = vec3(0.2126, 0.7152, 0.0722);
#ifdef QUALITY
    // Use the four nearest texels for cubic slopes and a tight anti-ringing bound.
    vec3 a = texture(source, origin).rgb;
    vec3 b = texture(source, origin + vec2(texel.x, 0.0)).rgb;
    vec3 c = texture(source, origin + vec2(0.0, texel.y)).rgb;
    vec3 d = texture(source, origin + texel).rgb;
    vec3 base = mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
    vec3 low = min(min(a, b), min(c, d));
    vec3 high = max(max(a, b), max(c, d));
    vec3 dx = (2.0 * f.x - 1.0) * mix(b - a, d - c, f.y);
    vec3 dy = (2.0 * f.y - 1.0) * mix(c - a, d - b, f.x);
    vec3 detail = 1.5 * (tail.x * (base + dx - mix(left, right, f.x))
                       + tail.y * (base + dy - mix(top, bottom, f.y)));

    // Prefer the diagonal that follows a coherent edge. The correction is
    // zero at texel centers, on axis-aligned edges and on linear gradients.
    vec2 g = vec2(dot(right - left, luma), dot(bottom - top, luma));
    float direction = -2.0 * g.x * g.y / (dot(g, g) + 0.002);
    detail += 0.65 * direction * (16.0 * tail.x * tail.y) * (a + d - b - c);
    // Slightly smooth weak compression noise before boosting visible edges.
    float strength = mix(-0.15, 1.0, smoothstep(0.035, 0.14, dot(high - low, luma)));
#else
    // Five taps. Interpolate the outer pair across its three-texel span
    // to preserve linear ramps without fetching the four individual slopes.
    vec3 base = texture(source, uv).rgb;
    vec3 low = min(base, min(min(left, right), min(top, bottom)));
    vec3 high = max(base, max(max(left, right), max(top, bottom)));
    vec2 t = (1.0 + f) / 3.0;
    vec3 detail = 1.25 * (tail.x * (base - mix(left, right, t.x))
                        + tail.y * (base - mix(top, bottom, t.y)));
    float strength = smoothstep(0.07, 0.28, dot(high - low, luma));
#endif
    return clamp(base + strength * detail, low, high);
}
