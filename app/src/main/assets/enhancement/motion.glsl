// Distances are measured from the destination at half time, in source pixels.
const vec3 motionWeights = vec3(0.25, 0.5, 0.25);

#ifdef QUALITY
const int anchors = 4;
const int centerTaps = 3;
#else
const int anchors = 2;
const int centerTaps = 1;
#endif

bool widePatch() {
    ivec2 cell = ivec2(gl_FragCoord.xy);
    return ((cell.x + cell.y) & 1) != 0;
}

// Alternate the patch extent across neighboring blocks. A smaller patch can
// track a foreground detail while the wider one can follow the camera pan.
vec2 corner(int i) {
    const vec2 signs[4] = vec2[](
        vec2(-1, -1), vec2(1, 1), vec2(-1, 1), vec2(1, -1)
    );
#ifdef QUALITY
    return signs[i] * (widePatch() ? vec2(20, 12) : vec2(13, 9));
#else
    vec2 d = signs[i] * (widePatch() ? vec2(20, 12) : vec2(10, 9));
    return vec2((int(gl_FragCoord.x) & 1) == 0 ? -d.x : d.x, d.y);
#endif
}

float patchError(sampler2D previous, sampler2D current, vec2 uv, vec2 texel,
                 vec2 travel, mat4x3 before, mat4x3 after) {
    vec3 difference = vec3(0.0);
    for (int i = 0; i < centerTaps; ++i) {
        vec2 point = uv;
#ifdef QUALITY
        float extent = widePatch() ? 8.0 : 5.75;
        point.x += (i == 0 ? 0.0 : (i == 1 ? -extent : extent)) * texel.x;
#endif
        vec3 a = textureLod(previous, point - travel * texel, 0.0).rgb;
        vec3 b = textureLod(current, point + travel * texel, 0.0).rgb;
        difference += abs(a - b);
    }
    // Track fixed corners in both directions. The displaced samples alone
    // can agree on blank background while a thin foreground feature vanishes.
    vec3 anchored = vec3(0.0);
    for (int i = 0; i < anchors; ++i) {
        vec2 p = uv + (corner(i) + 2.0 * travel) * texel;
        vec2 q = uv + (corner(i) - 2.0 * travel) * texel;
        anchored += abs(before[i] - textureLod(current, p, 0.0).rgb);
        anchored += abs(after[i] - textureLod(previous, q, 0.0).rgb);
    }
    const float samples = float(centerTaps) + 1.25 * float(anchors);
    return dot(difference + 0.625 * anchored, motionWeights) / samples;
}

float distanceRGB(vec3 a, vec3 b) {
    return dot(abs(a - b), motionWeights);
}

#ifdef QUALITY
// Confirm a one-sided match against both endpoints on a nearby scanline.
// Allow the displacement to change along a rotating limb or a tilted edge.
float confirmCrossing(sampler2D previous, sampler2D current, vec2 uv, vec2 texel,
                      float travel, vec3 subject) {
    for (int side = -2; side <= 2; ++side) {
        if (side == 0) continue;
        vec2 p = uv + vec2(0.0, float(side) * 0.75 * abs(travel) * texel.y);
        if (p.y < 0.0 || p.y > 1.0) continue;
        vec3 a = textureLod(previous, p, 0.0).rgb;
        vec3 b = textureLod(current, p, 0.0).rgb;
        float delta = distanceRGB(a, b);
        if (delta < 0.12) continue;
        float scale = abs(side) == 1 ? 2.0 : 2.5;
        for (int dir = -1; dir <= 1; dir += 2) {
            vec2 q = p + vec2(float(dir) * scale * travel * texel.x, 0.0);
            if (q.x < 0.0 || q.x > 1.0) continue;
            vec3 c = textureLod(previous, q, 0.0).rgb;
            vec3 e = textureLod(current, q, 0.0).rgb;
            vec3 pair = (dir > 0 ? a + e : b + c) * 0.5;
            vec3 opposite = (dir > 0 ? b + c : a + e) * 0.5;
            float gap = distanceRGB(subject, pair);
            float cost = distanceRGB(a, e) + distanceRGB(b, c);
            float gain = min(delta, distanceRGB(c, e)) - 0.6 * cost;
            if (gain > 0.065 && gap < 0.10 && gap + 0.04 < distanceRGB(subject, opposite)) {
                return min(gain + 0.05, 0.15);
            }
        }
    }
    return 0.0;
}
#endif

// A moving subject can uncover the same background at both endpoints.
// Find its separation first, then use the whole scanline neighborhood to
// distinguish foreground from background even near a partially occluded edge.
vec4 crossing(sampler2D previous, sampler2D current, vec2 uv, vec2 texel, vec4 local) {
    // A crossing reveals similar background at both endpoints. Do not
    // mistake a large change in the local patch (e.g. a flash) for one.
    if (local.a > 0.12) return local;
    float improvement = local.a - local.b;
    const int count = 9;
    vec3 mean = textureLod(previous, uv, 0.0).rgb + textureLod(current, uv, 0.0).rgb;
#ifdef QUALITY
    vec3 center = 0.5 * mean;
    vec3 subject = vec3(0.0);
    vec2 partial = vec2(0.0);
    float margin = 0.025 + 0.4 * improvement;
#endif
    float threshold = 0.065 + 0.45 * improvement;
    float best = 0.0, change = 0.0;
    for (int i = 0; i < count; ++i) {
        float dx = 34.0 + 10.0 * float(i);
        vec2 d = vec2(dx * texel.x, 0.0);
        vec3 a = textureLod(previous, uv - d, 0.0).rgb;
        vec3 b = textureLod(previous, uv + d, 0.0).rgb;
        vec3 c = textureLod(current, uv - d, 0.0).rgb;
        vec3 e = textureLod(current, uv + d, 0.0).rgb;
        mean += (a + b + c + e) * 0.25;
        float left = distanceRGB(a, c), right = distanceRGB(b, e);
        float changed = min(left, right);
        float forward = distanceRGB(a, e), reverse = distanceRGB(b, c);
        float error = forward + reverse;
#ifdef QUALITY
        // At an occlusion the foreground pair can still agree when the
        // reverse correspondence lands on two different backgrounds.
        float residual = min(forward, reverse);
        if (max(left, right) > 0.07 && residual < 0.05) {
            vec3 pair = 0.5 * (forward < reverse ? a + e : b + c);
            float score = min(changed + 0.02, distanceRGB(pair, center)) - 0.65 * residual;
            if (score > margin) {
                partial = vec2(forward < reverse ? dx : -dx, residual);
                subject = pair;
                margin = score;
            }
        }
#endif
        float fit = min(changed, 0.30) - 0.8 * error - 0.02 * smoothstep(0.025, 0.12, local.a);
        float gain = fit * smoothstep(0.0, 0.15, distanceRGB(0.5 * (a + e), 0.5 * (b + c)));
        if (gain > threshold) {
            best = dx;
            change = changed;
            threshold = gain;
        }
    }
    if (best == 0.0) {
#ifdef QUALITY
        if (partial.x == 0.0 || local.b < 0.014 || local.b > 0.09 || improvement > 0.08 ||
            min(uv.x, 1.0 - uv.x) < abs(partial.x) * texel.x) return local;
        float support = confirmCrossing(previous, current, uv, texel, partial.x, subject);
        if (support > 0.0) return vec4(partial.x, 0.0, partial.y + 0.015, support);
#endif
        return local;
    }

    mean /= float(count + 2);
    vec2 d = vec2(best * texel.x, 0.0);
    vec3 p = textureLod(previous, uv - d, 0.0).rgb;
    vec3 q = textureLod(current, uv + d, 0.0).rgb;
    vec3 r = textureLod(previous, uv + d, 0.0).rgb;
    vec3 s = textureLod(current, uv - d, 0.0).rgb;
    float forward = distanceRGB(mean, 0.5 * (p + q)) - 0.35 * distanceRGB(p, q);
    float reverse = distanceRGB(mean, 0.5 * (r + s)) - 0.35 * distanceRGB(r, s);
    if (max(forward, reverse) < 0.02) return local;
    if (reverse > forward) {
        best = -best;
        d = -d;
        p = r;
        q = s;
    }

    // Reject ambiguous jumps between repeated features or crossing objects.
    float error = distanceRGB(p, q);
    for (int i = 0; i < 5; ++i) {
        vec2 alt = d * (1.4 + 0.25 * float(i));
        if (distanceRGB(p, textureLod(current, uv - alt, 0.0).rgb) < error + 0.04 ||
            distanceRGB(q, textureLod(previous, uv + alt, 0.0).rgb) < error + 0.04) return local;
    }
    return vec4(best, 0.0, error + 0.015, change);
}

// A sparse block can give the same cost for several shifts of a sharp edge.
// Refine along the dominant axis, aligning each linear fetch to a pixel pair.
vec2 refineEdge(sampler2D previous, sampler2D current, vec2 uv, vec2 texel, vec2 best) {
    vec2 axis = abs(best.x) >= abs(best.y) ? vec2(1, 0) : vec2(0, 1);
    float phase = dot(uv / texel - best, axis);
    vec2 center = uv + axis * (floor(phase + 0.5) - phase) * texel;
    vec2 first = vec2(0.0), last = vec2(0.0);
    float delta = 0.0, variation = 0.0;
    vec2 gradient = vec2(0.0);
    const int count = 8;
    for (int i = 0; i < count; ++i) {
        vec2 p = center + axis * float(2 * i + 1 - count) * texel;
        vec2 pair = vec2(
            dot(textureLod(previous, p - best * texel, 0.0).rgb, motionWeights),
            dot(textureLod(current, p + best * texel, 0.0).rgb, motionWeights)
        );
        if (i == 0) first = pair;
        else {
            float slope = dot(pair - last, vec2(0.5));
            float error = dot(pair + last, vec2(0.5, -0.5));
            gradient += slope * vec2(error, slope);
            variation += dot(abs(pair - last), vec2(0.5));
        }
        delta += pair.x - pair.y;
        last = pair;
    }
    // Fit local gradients on textured surfaces. For a monotone edge the
    // signed area between profiles gives a better estimate of its shift.
    float edge = dot(last - first, vec2(0.5));
    float linearity = smoothstep(0.6, 0.95, abs(edge) / (variation + 0.001));
    vec2 fit = mix(gradient, edge * vec2(delta, edge), linearity);
    float correction = clamp(fit.x / (fit.y + 0.002), -2.5, 2.5);
    return clamp(best + axis * correction, vec2(-30.0), vec2(30.0));
}

vec4 motion(sampler2D previous, sampler2D current, vec2 uv, vec2 texel) {
    const vec2 directions[12] = vec2[](
        vec2(-1, 0), vec2(1, 0), vec2(0, -1), vec2(0, 1),
        vec2(-1, -1), vec2(1, -1), vec2(-1, 1), vec2(1, 1),
        vec2(-1, -0.5), vec2(1, -0.5), vec2(-1, 0.5), vec2(1, 0.5)
    );
    mat4x3 before = mat4x3(0.0), after = mat4x3(0.0);
    for (int i = 0; i < anchors; ++i) {
        vec2 point = uv + corner(i) * texel;
        before[i] = textureLod(previous, point, 0.0).rgb;
        after[i] = textureLod(current, point, 0.0).rgb;
    }
    const float penalty = 0.0007;
#ifdef QUALITY
    const int probes = 15;
    const float radii[probes + 2] = float[](
        1., 2., 4., 6., 8., 10., 12., 14., 16., 18., 20., 22., 24., 26., 28., 1., 0.5
    );
    const int counts[probes + 2] = int[](8, 4, 4, 2, 12, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 8, 4);
#else
    const int probes = 9;
    const float radii[probes + 2] = float[](1., 2., 4., 7., 10., 14., 18., 22., 26., 1., 0.5);
    const int counts[probes + 2] = int[](8, 4, 4, 2, 6, 2, 2, 2, 2, 4, 4);
#endif
    float still = patchError(previous, current, uv, texel, vec2(0.0), before, after);
    float bestCost = still;
    vec2 best = vec2(0.0);
    if (still > 0.012) {
        // First probe around zero, then refine the best vector at 1 and 0.5 px.
        for (int level = 0; level < probes + 2; ++level) {
            vec2 center = level < probes ? vec2(0.0) : best;
            for (int i = 0; i < counts[level]; ++i) {
                // The six-probe level reuses the horizontal pair and four
                // shallow diagonals without paying for a full search ring.
                int index = counts[level] == 6 && i >= 2 ? i + 6 : i;
                vec2 candidate = center + directions[index] * radii[level];
                float cost = patchError(previous, current, uv, texel, candidate, before, after);
                cost += penalty * (abs(candidate.x) + abs(candidate.y));
                if (cost < bestCost) {
                    bestCost = cost;
                    best = candidate;
                }
            }
        }
    }

    // Only accept a representable correction that still matches the RGB patch.
    if (bestCost < still) {
        vec2 refined = refineEdge(previous, current, uv, texel, best);
        refined = round(refined * 2.0) * 0.5;
        if (any(notEqual(refined, best))) {
            float cost = patchError(previous, current, uv, texel, refined, before, after);
            float residual = bestCost - penalty * (abs(best.x) + abs(best.y));
            if (cost <= residual + 0.002) {
                bestCost = cost + penalty * (abs(refined.x) + abs(refined.y));
                best = refined;
            }
        }
    }
    // The cut detector needs the measured residual without the search penalty.
    bestCost -= penalty * (abs(best.x) + abs(best.y));
    vec4 result = crossing(previous, current, uv, texel, vec4(best, bestCost, still));
    // Signed half pixels through 30 px, then two pixels per code for long probes.
    vec2 encoded = sign(result.xy) * min(2.0 * abs(result.xy), 0.5 * abs(result.xy) + 45.0);
    return vec4((128.0 + encoded) / 255.0, result.ba);
}
