#version 330 core
// Eventide's nebulae, worked out once and kept: one side of a cube around the player at a time, a tile a frame.
// r: warm gas, g: cool gas, b: thin bright threads, a: how much starlight the dust lets through. Stored as square roots.
#include "include/eventide.glsl"
uniform int u_Face;
uniform float u_Size;
out vec4 fragColor;

const mat3 TURN = mat3(0.00, 0.80, 0.60, -0.80, 0.36, -0.48, -0.60, -0.48, 0.64);

float cloud(vec3 p, int octaves) {
    float sum = 0.0, amplitude = 0.5;
    for (int i = 0; i < octaves; i++) {
        sum += amplitude * ev_noise(p);
        p = TURN * p * 2.03 + 1.7;
        amplitude *= 0.5;
    }
    return sum;
}

void main() {
    // texel centres run from edge to edge, so neighbouring sides meet in the same directions and no seam shows
    vec2 p = tan(((gl_FragCoord.xy - 0.5) / (u_Size - 1.0) * 2.0 - 1.0) * 0.7853982);
    float side = (u_Face & 1) == 0 ? 1.0 : -1.0;
    vec3 dir = normalize(u_Face < 2 ? vec3(side, p) : u_Face < 4 ? vec3(p.x, side, p.y) : vec3(p, side));

    float height = dot(dir, EV_AXIS);
    vec3 seed = vec3(4.1, 7.7, 2.3);
    // the band of the galaxy, bent and frayed, and a few great clouds that rise out of it
    float bend = (cloud(dir * 1.7 + seed, 4) - 0.47) * 0.75;
    float band = exp(-pow((height + bend) / 0.30, 2.0));
    float towers = smoothstep(0.50, 0.70, cloud(dir * vec3(2.1, 0.9, 2.1) + seed.zxy, 4)) * smoothstep(1.0, 0.25, abs(height));
    float cover = clamp(band + 0.85 * towers, 0.0, 1.0);

    vec3 gas = vec3(0.0);
    float through = 1.0;
    const int STEPS = 34;
    for (int i = 0; i < STEPS; i++) {
        float far = 1.0 + float(i) * 0.045;
        vec3 at = dir * far * 2.1 + seed;
        vec3 warp = vec3(cloud(at + 3.1, 3), cloud(at + 7.9, 3), cloud(at + 13.3, 3)) - 0.45;
        vec3 q = at * 1.35 + warp * 2.6;
        float body = cloud(q, 6);
        float dense = smoothstep(0.60 - 0.22 * cover, 0.86 - 0.16 * cover, body) * (0.10 + 0.90 * cover);
        float dust = smoothstep(0.47, 0.66, cloud(q * 1.7 + 21.0, 5)) * smoothstep(0.15, 0.7, cover);
        // light comes from behind and through: thin places near a dense one glow the most
        float edge = smoothstep(0.0, 0.35, dense) * (1.0 - 0.65 * smoothstep(0.35, 1.0, dense));
        float warm = smoothstep(0.36, 0.60, cloud(at * 0.9 + 31.0, 3) + 0.10 * band);
        float ridge = 1.0 - abs(2.0 * cloud(q * 1.15 + 5.0, 5) - 0.94);
        float thread = pow(clamp(ridge, 0.0, 1.0), 14.0) * smoothstep(0.06, 0.4, dense);
        gas += through * vec3(warm * edge, (1.0 - 0.75 * warm) * edge, thread * 0.9) * 0.105;
        through *= exp(-(dust * 0.17 + dense * 0.030));
    }
    float grain = (ev_hash(vec3(gl_FragCoord.xy * 0.37, float(u_Face) * 3.0 + 1.0)) - 0.5) / 255.0;
    fragColor = sqrt(clamp(vec4(gas, through), 0.0, 1.0)) + grain;
}
