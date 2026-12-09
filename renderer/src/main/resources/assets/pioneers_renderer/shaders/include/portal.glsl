// The nether portal: instead of a flat animated tile, a window into a churning violet depth, with whirlpools on the
// surface, two layers further back that shift as you move, motes, and a glow where it meets its frame.
// Needs colour_light.glsl before it (for pr_shade and pr_staticOffset).

uniform vec4 pr_portal;       // atlas bounds (u0, v0, u1, v1) of the portal sprite
uniform vec2 pr_portalCfg;    // x: on, y: seconds
uniform vec3 pr_portalOrigin; // the camera, wrapped to 1024 blocks

float pr_hash2(vec2 c) {
    vec3 p = fract(vec3(c.xyx) * 0.1031);
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

// Value noise with so many lattice points per block, repeating every 1024 blocks so it has no seam where the camera wraps.
float pr_noise2(vec2 at, float cells) {
    vec2 p = at * cells;
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float period = 1024.0 * cells;
    return mix(mix(pr_hash2(mod(i, period)), pr_hash2(mod(i + vec2(1.0, 0.0), period)), f.x),
            mix(pr_hash2(mod(i + vec2(0.0, 1.0), period)), pr_hash2(mod(i + vec2(1.0, 1.0), period)), f.x), f.y);
}

// p turned around whirlpools set loosely two blocks apart; turn is how hard, in radians at their middle.
vec2 pr_whirl(vec2 p, float turn) {
    vec2 cell = floor(p * 0.5);
    vec2 result = p;
    for (int i = 0; i < 9; i++) {
        vec2 c = cell + vec2(float(i % 3 - 1), float(i / 3 - 1));
        vec2 id = mod(c, 512.0);
        vec2 d = p - (c + 0.2 + 0.6 * vec2(pr_hash2(id), pr_hash2(id + 17.0))) * 2.0;
        float angle = (pr_hash2(id + 5.0) > 0.5 ? turn : -turn) * exp(-dot(d, d) * 1.5);
        float s = sin(angle), k = cos(angle);
        result += vec2(k * d.x - s * d.y, s * d.x + k * d.y) - d;
    }
    return result;
}

// Bright thin threads where the noise crosses its middle.
float pr_threads(vec2 at, float cells, float sharp) {
    return pow(clamp(1.0 - abs(2.0 * pr_noise2(at, cells) - 1.0), 0.0, 1.0), sharp);
}

// rel: the fragment relative to the camera. n: the face normal, flat along x or z.
vec4 pr_netherPortal(vec3 rel, vec3 n) {
    float t = pr_portalCfg.y;
    bool alongZ = abs(n.x) > 0.5; // the portal runs along z, so it is seen along x
    vec3 world = rel + pr_portalOrigin;
    vec2 p = vec2(alongZ ? world.z : world.x, world.y);
    vec3 view = normalize(rel);
    vec2 slide = vec2(alongZ ? view.z : view.x, view.y) / max(abs(alongZ ? view.x : view.z), 0.3);

    // far layer: slow dark clouds well behind the surface
    vec2 far = p + slide * 1.9;
    far += vec2(pr_noise2(far + vec2(t * 0.11, 0.0), 1.0), pr_noise2(far - vec2(0.0, t * 0.09), 1.0)) * 0.9;
    float cloud = 0.65 * pr_noise2(far + vec2(0.0, t * 0.06), 1.0) + 0.35 * pr_noise2(far - vec2(t * 0.1, 0.0), 3.0);
    vec3 colour = mix(vec3(0.035, 0.0, 0.085), vec3(0.24, 0.025, 0.46), smoothstep(0.3, 0.75, cloud));

    // middle layer: rolling magenta veils
    vec2 mid = p + slide * 0.75;
    mid += vec2(pr_noise2(mid + vec2(0.0, t * 0.17), 2.0), pr_noise2(mid + vec2(t * 0.15, 3.7), 2.0)) * 0.7;
    float veil = pr_threads(mid + vec2(t * 0.07, -t * 0.12), 2.0, 3.0) * smoothstep(0.35, 0.8, pr_noise2(mid - t * 0.05, 1.0));
    colour += vec3(0.62, 0.09, 0.86) * veil * 0.85;

    // surface: the whirlpools. Two copies take turns winding up and starting over, so they spin for ever.
    float threads = 0.0, cores = 0.0;
    for (int i = 0; i < 2; i++) {
        float phase = fract(t / 7.0 + 0.5 * float(i));
        float weight = 1.0 - abs(2.0 * phase - 1.0);
        vec2 q = pr_whirl(p, 2.2 + (phase - 0.5) * 5.5) + vec2(7.3, 3.1) * float(i);
        q += vec2(pr_noise2(q + t * 0.2, 2.0), pr_noise2(q - t * 0.2, 2.0)) * 0.35;
        float wide = pr_threads(q + vec2(0.0, t * 0.05), 2.0, 4.0);
        float fine = pr_threads(q * 1.0 + vec2(11.0, 5.0), 5.0, 6.0);
        threads += weight * (wide * 0.8 + fine * 0.45);
        cores += weight * pow(wide, 4.0) * (0.4 + fine);
    }
    colour += vec3(0.58, 0.24, 1.0) * threads * 0.80;
    colour += vec3(1.0, 0.80, 1.0) * cores * 0.90;

    // motes drifting inwards
    vec2 grid = (p + slide * 0.35 + vec2(sin(t * 0.7 + p.y * 3.0) * 0.08, -t * 0.22)) * 7.0;
    vec2 id = mod(floor(grid), 7168.0);
    float h = pr_hash2(id);
    if (h > 0.93) {
        vec2 at = 0.25 + 0.5 * vec2(pr_hash2(id + 3.0), pr_hash2(id + 9.0));
        float spot = smoothstep(0.22, 0.0, length(fract(grid) - at));
        colour += vec3(1.0, 0.72, 1.0) * spot * (0.6 + 0.6 * sin(t * 3.0 + h * 400.0));
    }

    // a hot glow where it meets whatever solid holds it
    vec3 inside = rel + pr_staticOffset - n * 0.01;
    vec3 size = vec3(textureSize(pr_shade, 0));
    vec3 cell = floor(inside);
    vec3 side = alongZ ? vec3(0.0, 0.0, 1.0) : vec3(1.0, 0.0, 0.0);
    vec2 f = vec2(alongZ ? fract(inside.z) : fract(inside.x), fract(inside.y));
    float glow = 0.0;
    float wobble = 0.8 + 0.45 * pr_noise2(p * 1.0 + vec2(t * 0.6, -t * 0.9), 4.0);
    for (int i = 0; i < 4; i++) {
        vec3 step_ = i < 2 ? side * (i == 0 ? -1.0 : 1.0) : vec3(0.0, i == 2 ? -1.0 : 1.0, 0.0);
        if (texelFetch(pr_shade, ivec3(mod(cell + step_, size)), 0).r < 0.5) continue;
        float distance_ = i == 0 ? f.x : i == 1 ? 1.0 - f.x : i == 2 ? f.y : 1.0 - f.y;
        glow = max(glow, exp(-distance_ * 7.0 / wobble));
    }
    colour += vec3(0.95, 0.50, 1.0) * glow * 1.1;

    colour *= 0.93 + 0.07 * sin(t * 2.3 + p.y * 1.7);
    float bright = max(max(threads * 0.6, glow), cores);
    return vec4(colour, clamp(0.80 + 0.2 * bright, 0.0, 1.0));
}
