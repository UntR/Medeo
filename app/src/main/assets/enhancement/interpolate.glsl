vec3 interpolate(sampler2D previous, sampler2D current, sampler2D field, vec2 uv,
                 vec2 texel, float fadeAmount, vec2 scenePan, float camera) {
    const vec3 weights = vec3(0.25, 0.5, 0.25);
    vec3 a = texture(previous, uv).rgb;
    vec3 b = texture(current, uv).rgb;
    vec3 center = (a + b) * 0.5;
    vec3 base = center;
    float original = dot(abs(a - b), weights);
    ivec2 grid = textureSize(field, 0);
    vec2 position = uv * vec2(grid) - 0.5;
#ifdef QUALITY
    const int width = 3;
    vec2 first = floor(position + 0.5) - 1.0;
    const float isolationPenalty = 0.8;
    const float motionScale = 1.0;
#else
    const int width = 2;
    vec2 first = floor(position);
    const float isolationPenalty = 0.30;
    const float motionScale = 0.4;
#endif
    // Keep the hypotheses separate at a foreground/background boundary.
    // A bilinear average of the offsets would point into a third surface.
    vec3 aligned = vec3(0.0);
    vec2 velocity = vec2(0.0);
    float secondMoment = 0.0;
    float blockError = 0.0, blockWeight = 0.0;
    float pan = 0.0, dominant = 0.0;
    float total = 0.0, longWeight = 0.0, votes = 0.0, peak = 0.0;
    for (int y = 0; y < width; ++y) for (int x = 0; x < width; ++x) {
        vec2 cell = first + vec2(x, y);
        ivec2 address = clamp(ivec2(cell), ivec2(0), grid - 1);
        vec4 block = texelFetch(field, address, 0);
        if (block.a <= block.b) continue;
        vec2 code = block.rg * 255.0 - 128.0;
        vec2 travel = sign(code) * max(abs(code) * 0.5, abs(code) * 2.0 - 90.0);
        // Penalize longer local matches here, outside the scene cut test.
        float distant = step(31.0, abs(travel.x));
        block.b += (1.0 - distant) * 0.0007 * (abs(travel.x) + abs(travel.y));
#ifdef QUALITY
        vec2 support = (1.65 - abs(cell - position)) / 2.6;
#else
        // Fade long predictions near the edge of the smaller support window.
        float reach = mix(1.30, 1.10, distant);
        vec2 support = (reach - abs(cell - position)) / (2.0 * reach - 1.0);
#endif
        float weight = support.x * support.y * smoothstep(0.001, 0.03, block.a - block.b);
        weight *= 1.0 - smoothstep(0.04, 0.17, block.b);
        weight *= 1.0 - smoothstep(0.23, 0.80, block.b / (block.a + 0.005));
        if (weight <= 0.0) continue;

        // Count each real block once, before boosting a good color match.
        // Repeated stripes can match perfectly while moving in opposite directions.
        if (all(equal(ivec2(cell), address))) {
            blockError += weight * block.b;
            blockWeight += weight;
            velocity += travel * weight;
            secondMoment += dot(travel, travel) * weight;
        }
        vec3 left = textureLod(previous, uv - travel * texel, 0.0).rgb;
        vec3 right = textureLod(current, uv + travel * texel, 0.0).rgb;
        float residual = dot(abs(left - right), weights);
        // A smooth tail avoids cutting out a row of pixels when a moving
        // edge changes the match error by a few code values.
        weight /= 1.0 + residual * residual / (0.22 * 0.22);

        // Slow pans also need a vote when the block and the two warped
        // pixels agree. A single outlier cannot override stationary text.
        float preciseFit = (1.0 - distant) * (1.0 - smoothstep(0.005, 0.10, residual + 0.8 * block.b));
        weight *= 1.0 + 2.0 * preciseFit;
        float speed = smoothstep(4.0, 12.0, max(abs(travel.x), abs(travel.y)));
        float supportPan = weight * max(speed, preciseFit) * (1.0 - distant);
        pan += supportPan;
        dominant = max(dominant, supportPan);
        votes += distant * sign(travel.x) * weight;
        peak = max(peak, distant * weight);
        longWeight += distant * weight;
        aligned += (left + right) * (0.5 * weight);
        total += weight;
    }

    // Require independent support for a long match. Fading by the remaining
    // confidence avoids a hard vote-count step along the motion grid.
    float norm = max(total, 0.00001);
    float trust = min(1.0, total / (0.14 + 0.5 * total));
    float agreement = smoothstep(0.0, 0.15, abs(votes) - peak);
    trust *= 1.0 - isolationPenalty * longWeight / norm * (1.0 - agreement);

    // Protect high-contrast, near-neutral lettering despite compression
    // noise. The smaller grid neighborhood needs stronger evidence to move it.
    vec3 prediction = aligned / norm;
    float edgeA = dot(fwidth(a), weights);
    float edgeB = dot(fwidth(b), weights);
    float edge = max(edgeA, edgeB);
    float extreme = abs(dot(a + b, weights) - 1.0);
    float chroma = max(max(base.r, base.b), base.g) - min(min(base.r, base.b), base.g);
    float quiet = 1.0 - smoothstep(0.03, 0.19, original * motionScale);
    float neutral = 1.0 - smoothstep(0.035, 0.10, chroma);
    float lettering = max(smoothstep(0.065, 0.20, edge), smoothstep(0.42, 0.65, extreme));
    float weak = 1.0 - smoothstep(0.12, 0.45, total);
    float overlay = quiet * neutral * max(lettering, weak);
    // Even a confident pan must not move a stationary white stroke or its outline.
    float ink = smoothstep(0.85, 0.97, extreme);
    overlay *= 1.0 - (1.0 - ink) * smoothstep(0.20, 0.42, pan - dominant);
#ifdef QUALITY
    // Relax text protection only for consistent fast motion away from
    // sharp outlines and near-white or black pixels.
    float consensus = agreement * longWeight / norm;
    consensus *= 1.0 - smoothstep(0.02, 0.18, edge);
    consensus *= 1.0 - smoothstep(0.72, 0.90, extreme);
    overlay *= 1.0 - 0.8 * consensus;
#endif
    float excursion = dot(abs(prediction - base), weights) - 0.5 * original;
    // Where the endpoints look alike, damp large changes in brightness
    // unless nearby blocks support the movement.
    float stable = 1.0 - smoothstep(0.04, 0.12, original);
    float jump = smoothstep(0.20, 0.42, abs(dot(prediction - base, weights)));
    float motion = pan - dominant + longWeight * (1.0 - jump);
    float consistent = smoothstep(0.03, 0.22, motion);
    float outlier = 0.65 * stable * (1.0 - consistent) * smoothstep(0.015, 0.09, excursion);
    trust *= 1.0 - max(outlier, max(overlay, weak * smoothstep(0.015, 0.17, excursion)));

    // An endpoint vacated by a fast subject can leave a half-strength
    // silhouette. Prefer the exposed background when a nearby crossing agrees.
    if (pan - dominant < 0.20 && original > 0.025 && trust < 0.96) {
        // Probe two of the long horizontal offsets from motion.glsl.
        // Count the strongest vote per direction and cancel opposing votes.
        vec2 evidence = vec2(0.0);
        for (int j = 0; j < 2; ++j) {
            float radius = j == 0 ? 54.0 : 74.0;
            vec2 span = vec2(radius * texel.x, 0.0);
            vec4 west = textureLod(field, uv - span, 0.0);
            vec4 east = textureLod(field, uv + span, 0.0);
            vec2 code = vec2(west.r, east.r) * 255.0 - 128.0;
            vec2 change = vec2(west.a, east.a);
            vec2 vote = sign(code) * smoothstep(vec2(60.0), vec2(76.0), abs(code));
            vote *= smoothstep(vec2(0.095), vec2(0.18), change - vec2(west.b, east.b));
            vote *= 1.0 - smoothstep(vec2(0.05), vec2(0.2), original - change);
            vote *= step(vec2(span.x), vec2(uv.x, 1.0 - uv.x));
            evidence = max(max(vote, evidence), vec2(0.0)) + min(min(vote, evidence), vec2(0.0));
        }
        float bias = clamp(evidence.y - evidence.x, -1.0, 1.0);
        float fade = smoothstep(0.025, 0.105, original) * (1.0 - smoothstep(0.70, 0.96, trust));
        fade *= 1.0 - smoothstep(0.04, 0.20, pan - dominant);
        base += 0.475 * fade * bias * (b - a);
    }

    // Limit brightness beyond both endpoints. The squared mean over the
    // second moment discounts sparse or conflicting motion. Keep a crossing
    // even if it reveals the same background at both ends.
    float coverage = dot(velocity, velocity) / max(0.001, secondMoment);
    float confidence = smoothstep(0.45, 0.90, coverage);
    // Include detail present in both inputs so a few noisy code values
    // cannot punch holes in an otherwise consistent moving edge.
    float change = smoothstep(0.001, 0.025, original + min(edgeA, edgeB));

    // A moving highlight can pass between darker endpoints. A large dark
    // patch needs corroboration from the camera motion as well.
    vec3 result = mix(base, prediction, trust);
    float shift = dot(result - center, weights);
    vec2 direction = velocity / max(length(velocity), 0.001);
    float followsPan = smoothstep(0.44, 0.60, dot(direction, scenePan)) * confidence;
    // An edge with the same slope in both frames is poor evidence for a
    // dark object passing through. Opposite slopes cancel in this test.
    float sharedEdge = edgeA + edgeB - dot(fwidth(a - b), weights);
    float reliable = max(step(0.0, shift),
                         smoothstep(0.55, 1.2, total) * (1.0 - smoothstep(0.06, 0.15, sharedEdge)));
    followsPan *= reliable;
    float highlight = step(0.0, shift) * smoothstep(0.10, 0.50, pan - dominant);
    float fit = 1.0 - smoothstep(0.02, 0.075, blockError / max(blockWeight, 0.001));
    float allowance = 0.01 + 0.15 * confidence * max(agreement * longWeight / norm, max(followsPan, change));
    allowance += 0.54 * fit * max(followsPan, change * (1.0 - longWeight / norm) * highlight);
    float spread = 0.5 * abs(dot(a - b, weights));
    float scale = min(1.0, (spread + allowance) / max(abs(shift), 0.001));
    // Let well-matched local motion follow a coherent camera move even
    // where the broader search picked up a foreground/background boundary.
    float movement = smoothstep(0.09, 0.32, dot(direction, scenePan));
    scale = mix(scale, 1.0, reliable * camera *
                (movement * fit * smoothstep(0.0, 0.35, coverage) * (1.0 - longWeight / norm)));
    return mix(center, result, scale * (1.0 - fadeAmount));
}
