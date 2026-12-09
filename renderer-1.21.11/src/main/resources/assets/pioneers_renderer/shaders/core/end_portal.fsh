#version 330
// A window into a deep, moving void: layers of light at different depths behind the surface, so they slide past each
// other as the viewer moves, with sparks rising out of it and veins of energy over the top.
in vec3 pr_ray;
uniform vec3 u_Camera; // world position of the camera, wrapped to keep it small
uniform float u_Time;  // seconds
out vec4 fragColor;

float hash(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.11, 0.17, 0.13));
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float noise(vec3 x) {
    vec3 i = floor(x), f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x), mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
            mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x), mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y),
            f.z);
}

float fbm(vec3 p) {
    return 0.55 * noise(p) + 0.30 * noise(p * 2.1 + 3.7) + 0.15 * noise(p * 4.3 + 9.1);
}

// bright where the noise crosses its middle: thin winding lines
float veins(vec3 p, float sharp) {
    return pow(max(0.0, 1.0 - abs(fbm(p) * 2.0 - 1.0)), sharp);
}

void main() {
    vec3 dir = normalize(pr_ray);
    vec3 surface = u_Camera + pr_ray;
    float t = u_Time;
    float pulse = 0.82 + 0.18 * sin(t * 1.9 + noise(surface * 0.6) * 6.0);

    vec3 colour = vec3(0.004, 0.010, 0.022);
    for (int i = 0; i < 6; i++) {
        float k = float(i);
        float depth = 0.35 + k * k * 0.45;
        // go on along the line of sight until this deep behind the surface
        vec3 p = surface + dir * (depth / max(abs(dir.y), 0.45));
        p.xz += vec2(sin(t * 0.11 + k * 1.7), cos(t * 0.09 + k * 2.9)) * (0.6 + 0.15 * k);
        float fade = 1.0 / (1.0 + 0.28 * k);
        vec3 tint = mix(vec3(0.10, 0.95, 0.78), vec3(0.55, 0.20, 1.0), 0.5 + 0.5 * sin(k * 1.9 + t * 0.21));

        // streams curling through each layer
        vec3 q = p * 0.55 + vec3(0.0, t * 0.05, k * 5.0);
        float warp = noise(q * 1.4 + t * 0.12);
        colour += tint * veins(q + vec3(warp * 1.5, 0.0, -warp * 1.5), 9.0) * 0.55 * fade * pulse;
        colour += tint * pow(smoothstep(0.45, 0.85, fbm(q * 0.8 - warp)), 2.0) * 0.20 * fade;

        // sparks, rising
        vec3 at = (p - vec3(0.0, t * (0.35 + 0.08 * k), 0.0)) * (3.2 + 0.5 * k);
        vec3 cell = floor(at);
        float h = hash(cell + k * 31.0);
        if (h < 0.12) {
            vec3 centre = cell + 0.3 + 0.4 * vec3(hash(cell + 11.0), hash(cell + 23.0), hash(cell + 37.0));
            // how near the line of sight passes to the spark
            vec3 off = at - centre;
            float miss = length(off - dir * dot(off, dir));
            float twinkle = 0.6 + 0.4 * sin(t * (2.0 + 5.0 * h) + h * 400.0);
            colour += mix(tint, vec3(1.0), 0.55) * smoothstep(0.24, 0.0, miss) * twinkle * fade * 1.5;
        }
    }

    // energy skating over the surface itself
    vec3 s = surface * 1.4 + vec3(t * 0.21, t * 0.13, -t * 0.17);
    float over = veins(s + noise(s * 1.3 - t * 0.35) * 1.8, 16.0);
    colour += vec3(0.55, 1.0, 0.95) * over * 0.75 * pulse;

    fragColor = vec4(colour / (1.0 + colour * 0.22), 1.0);
}
