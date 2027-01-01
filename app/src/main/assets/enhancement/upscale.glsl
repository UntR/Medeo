// Center the four luma taps on the actual output sample. The second differences
// vanish on ramps, but still carry texture at 1:1 where cubic weights are zero.
vec3 upscale(sampler2D source, vec2 uv, vec2 texel) {
    const vec3 luma = vec3(0.2126, 0.7152, 0.0722);
    vec2 span = texel;
#if !defined(QUALITY) && !defined(SAME_SIZE)
    // Without the four corner samples, keep the taps closer to the center
    // so the next steep edge contributes less to a nearly flat interval.
    span *= 0.72;
#endif
    float left = dot(texture(source, uv - vec2(span.x, 0.0)).rgb, luma);
    float right = dot(texture(source, uv + vec2(span.x, 0.0)).rgb, luma);
    float top = dot(texture(source, uv - vec2(0.0, span.y)).rgb, luma);
    float bottom = dot(texture(source, uv + vec2(0.0, span.y)).rgb, luma);
    // Use the same filtered RGB as the unprocessed half of the display.
    // Reconstructing it from the four corners rounds saturated edges differently.
    vec3 base = texture(source, uv).rgb;
    float y = dot(base, luma);
    float low = min(y, min(min(left, right), min(top, bottom)));
    float high = max(y, max(max(left, right), max(top, bottom)));
    float contrast = high - low;
    // Spend less than half of the available range on either side of a
    // texel center so adjacent values on a soft edge don't swap order.
    vec2 bounds = 0.45 * (vec2(low, high) - y);
    vec2 lap = y - 0.5 * vec2(left + right, top + bottom);
    float visible = mix(0.5, 1.0, smoothstep(0.04, 0.20, y));
#ifdef SAME_SIZE
    // All samples are at texel centers. No phase correction or corner reads.
    float activity = smoothstep(0.025, 0.10, contrast) * visible;
    float edge = smoothstep(0.07, 0.24, contrast);
#ifdef QUALITY
    float gain = mix(0.8, 0.55, edge);
    // A thin line has a local extremum across it. Allow up to four code
    // values there, but no extra range on a ramp or a high-contrast stroke.
    vec2 g = vec2(right - left, bottom - top);
    vec2 peak = max(vec2(0.0), abs(lap) - 0.5 * abs(g));
    float extra = min(0.016 * (1.0 - smoothstep(0.15, 0.35, contrast)), 0.4 * max(peak.x, peak.y));
    bounds += vec2(-extra, extra) * activity;
#else
    float gain = mix(0.4, 0.3, edge);
#endif
    float detail = clamp(gain * (lap.x + lap.y), -0.05, 0.05) * activity;
    float delta = clamp(detail, bounds.x, bounds.y);
#else
    vec2 pos = uv / texel - 0.5;
    vec2 f = fract(pos);
    vec2 phase = f * (1.0 - f);
    float activity = smoothstep(0.025, 0.12, contrast);
    // Fade each axis independently. A straight edge should not change brightness
    // as the sample phase varies along its length.
#ifdef QUALITY
    vec2 origin = (floor(pos) + 0.5) * texel;
    float a = dot(texture(source, origin).rgb, luma);
    float b = dot(texture(source, origin + vec2(texel.x, 0.0)).rgb, luma);
    float c = dot(texture(source, origin + vec2(0.0, texel.y)).rgb, luma);
    float d = dot(texture(source, origin + texel).rgb, luma);
    // Measure each axis against the filtered base, including its rounding.
    vec2 lo = vec2(mix(a, c, f.y), mix(a, b, f.x)) - y;
    vec2 hi = vec2(mix(b, d, f.y), mix(c, d, f.x)) - y;
    vec2 slope = smoothstep(vec2(0.010), vec2(0.095), abs(hi - lo));
    vec2 weight = min(vec2(1.0), 10.0 * phase);
    float edge = smoothstep(0.075, 0.24, contrast);
    vec2 fade = 0.3 + 0.7 * smoothstep(vec2(0.0), vec2(0.13), phase);
    vec2 gain = (1.0 - 2.0 * phase) * (1.0 - edge * fade);
    // Between centers, don't let steep neighbors reverse a weak local slope.
    gain *= 1.0 - weight * (1.0 - slope);
    float detail = clamp(0.7 * dot(gain, lap), -0.05, 0.05) * activity * visible;
    vec2 curve = clamp(mix(1.3, 1.8, edge) * phase * lap, min(lo, hi), max(lo, hi));
    curve *= slope;
    vec2 g = vec2(right - left, bottom - top);
    float direction = -2.0 * g.x * g.y / (dot(g, g) + 0.002);
    float diagonal = 2.6 * direction * phase.x * phase.y * (a + d - b - c);
    float delta = detail + curve.x + curve.y + diagonal * activity;
    // Bound the sum on thin diagonals. Fade each slope bound at its texel boundary.
    vec2 down = min(lo, hi) * weight;
    vec2 up = max(lo, hi) * weight;
    delta = clamp(delta, min(bounds.x, min(down.x, down.y)),
                  max(bounds.y, max(up.x, up.y)));
#else
    float gain = mix(0.33, 0.15, smoothstep(0.24, 0.44, contrast));
    float detail = clamp(gain * dot(1.0 - 3.2 * phase, lap), -0.03, 0.03) * activity * visible;
    float delta = clamp(detail + 2.3 * dot(phase, lap) * activity, bounds.x, bounds.y);
#endif
#endif
    // Keep headroom near black and white. A shared offset preserves chroma.
    delta = clamp(delta, -0.78 * y, 0.78 * (1.0 - y));
    float darkest = min(base.r, min(base.g, base.b));
    float brightest = max(base.r, max(base.g, base.b));
    return base + clamp(delta, -darkest, 1.0 - brightest);
}
