#version 330 core
// The sky of the End: drifting nebulae and stars around a collapsed star, which is also where the End's light comes from.
in vec2 uv;
uniform mat4 u_InvProj;
uniform mat3 u_ViewToWorld;
uniform vec3 u_Star;   // direction towards the collapsed star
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
    float sum = 0.0, amplitude = 0.5;
    for (int i = 0; i < 5; i++) {
        sum += amplitude * noise(p);
        p = p * 2.03 + vec3(1.7, 9.2, 3.1);
        amplitude *= 0.5;
    }
    return sum;
}

// At most one star in each cell of a grid laid over the directions.
vec3 stars(vec3 d, float cells, float share, float size) {
    vec3 cell = floor(d * cells);
    float h = hash(cell);
    if (h > share) return vec3(0.0);
    vec3 at = normalize(cell + 0.25 + 0.5 * vec3(hash(cell + 11.0), hash(cell + 23.0), hash(cell + 37.0)));
    float spot = smoothstep(size, 0.0, length(d - at) * cells);
    float twinkle = 0.75 + 0.25 * sin(u_Time * (0.7 + 2.0 * hash(cell + 5.0)) + h * 900.0);
    vec3 colour = mix(vec3(0.70, 0.80, 1.0), vec3(1.0, 0.78, 0.95), hash(cell + 7.0));
    return colour * spot * twinkle * (0.35 + 0.65 * hash(cell + 3.0));
}

void main() {
    vec4 v = u_InvProj * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
    vec3 d = normalize(u_ViewToWorld * (v.xyz / v.w));

    vec3 colour = mix(vec3(0.062, 0.040, 0.095), vec3(0.014, 0.008, 0.034), clamp(abs(d.y) * 1.6, 0.0, 1.0));

    vec3 q = d * 2.2 + vec3(0.0, 0.0, u_Time * 0.003);
    float warp = fbm(q * 1.3);
    float violet = fbm(q + warp * 1.6);
    float teal = fbm(q * 1.7 + 11.0 - warp);
    float tilt = dot(d, normalize(vec3(0.35, 0.80, -0.48)));
    float band = exp(-tilt * tilt * 5.0);
    colour += vec3(0.36, 0.11, 0.48) * pow(smoothstep(0.40, 0.80, violet), 1.5) * (0.30 + 0.70 * band);
    colour += vec3(0.04, 0.30, 0.34) * pow(smoothstep(0.48, 0.80, teal), 2.0) * (0.25 + 0.75 * band);
    colour *= 1.0 - 0.55 * smoothstep(0.50, 0.72, fbm(q * 3.1 + 5.0)) * band; // dust lanes
    colour *= mix(0.45, 1.0, smoothstep(-0.55, 0.10, d.y));                    // the void below stays darker

    colour += stars(d, 90.0, 0.075, 0.30);
    colour += stars(d, 190.0, 0.100, 0.45) * (0.35 + 0.65 * band);
    colour += stars(d, 34.0, 0.018, 0.16) * 1.4;

    float toStar = dot(d, u_Star);
    if (toStar > 0.0) {
        const float R = 0.060;
        float angle = acos(min(toStar, 1.0));
        colour += vec3(0.42, 0.22, 0.62) * exp(-angle * 8.0) * 0.75;
        colour = mix(colour, vec3(0.004, 0.0, 0.010), smoothstep(R + 0.003, R - 0.003, angle));
        float rim = (angle - R * 1.08) / (R * 0.10);
        colour += vec3(1.0, 0.86, 1.0) * exp(-rim * rim);

        // the disc of matter around it, tilted: its far side is hidden behind the star, its near side crosses it
        vec3 right = normalize(cross(u_Star, vec3(0.0, 1.0, 0.0)));
        vec3 up = cross(right, u_Star);
        vec2 p = vec2(dot(d, right), dot(d, up));
        p = mat2(0.955, -0.296, 0.296, 0.955) * p;
        vec2 flat_ = vec2(p.x, p.y * 4.2);
        float radius = length(flat_) / R;
        float ring = smoothstep(1.35, 1.85, radius) * smoothstep(4.2, 2.1, radius);
        if (p.y > 0.0) ring *= smoothstep(R - 0.003, R + 0.003, angle);
        if (ring > 0.0) {
            float turn = atan(flat_.y, flat_.x) - u_Time * 0.12 / max(radius, 1.0);
            float streaks = 0.55 + 0.9 * noise(vec3(radius * 7.0, cos(turn) * 2.5, sin(turn) * 2.5));
            colour += mix(vec3(1.0, 0.80, 0.95), vec3(0.45, 0.30, 0.95), smoothstep(1.6, 3.6, radius)) * ring * streaks * 0.85;
        }
    }

    // a little noise against banding in the dark gradients
    colour += (hash(vec3(gl_FragCoord.xy, 1.0)) - 0.5) / 255.0;
    fragColor = vec4(colour, 1.0);
}
