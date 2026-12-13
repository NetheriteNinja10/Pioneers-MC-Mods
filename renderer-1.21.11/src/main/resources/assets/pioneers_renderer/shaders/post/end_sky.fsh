#version 330 core
// The sky of the End: slowly wheeling nebulae and stars, distant planets, and a black hole with its disc, which is also
// where the End's light comes from.
in vec2 uv;
uniform mat4 u_InvProj;
uniform mat3 u_ViewToWorld;
uniform vec3 u_Star;      // direction towards the black hole, which circles faster than the stars
uniform float u_Time;     // seconds
uniform float u_Dramatic; // 1: a larger hole that bends the sky around it, with jets
uniform float u_Fog;      // 0 to 1: how far the dragon's fog has taken the sky
uniform vec3 u_FogColour;
out vec4 fragColor;

#include "sky_common.glsl"

const float STAR_SPEED = 0.0035; // radians a second
const vec3 STAR_AXIS = vec3(0.1961, 0.9806, 0.0);

// Streaks of matter at a place on the disc. Inner rings go round faster; two copies take turns starting over, so the
// shear between them never winds the pattern up into noise.
float swirl(float radius, float angle, float speed) {
    const float PERIOD = 9.0;
    float result = 0.0;
    for (int i = 0; i < 2; i++) {
        float phase = fract(u_Time / PERIOD + 0.5 * float(i));
        float at = angle - speed * (phase - 0.5) * PERIOD / pow(max(radius, 1.0), 1.5) - speed * 0.35 * u_Time;
        vec3 q = vec3(radius * 8.0 + 13.0 * float(i), cos(at) * 2.2, sin(at) * 2.2);
        result += (0.7 * noise(q) + 0.3 * noise(q * 2.7)) * (1.0 - abs(2.0 * phase - 1.0));
    }
    return result;
}

vec3 sky(vec3 d) {
    vec3 s = turned(d, STAR_AXIS, u_Time * STAR_SPEED);
    vec3 colour = mix(vec3(0.062, 0.040, 0.095), vec3(0.014, 0.008, 0.034), clamp(abs(d.y) * 1.6, 0.0, 1.0));

    vec3 q = s * 2.2 + vec3(0.0, 0.0, u_Time * 0.003);
    float warp = fbm(q * 1.3);
    float violet = fbm(q + warp * 1.6);
    float teal = fbm(q * 1.7 + 11.0 - warp);
    float tilt = dot(s, normalize(vec3(0.35, 0.80, -0.48)));
    float band = exp(-tilt * tilt * 5.0);
    colour += vec3(0.36, 0.11, 0.48) * pow(smoothstep(0.40, 0.80, violet), 1.5) * (0.30 + 0.70 * band);
    colour += vec3(0.04, 0.30, 0.34) * pow(smoothstep(0.48, 0.80, teal), 2.0) * (0.25 + 0.75 * band);
    colour *= 1.0 - 0.55 * smoothstep(0.50, 0.72, fbm(q * 3.1 + 5.0)) * band; // dust lanes
    colour *= mix(0.45, 1.0, smoothstep(-0.55, 0.10, d.y));                    // the void below stays darker

    colour += stars(s, 90.0, 0.075, 0.30, u_Time);
    colour += stars(s, 190.0, 0.100, 0.45, u_Time) * (0.35 + 0.65 * band);
    colour += stars(s, 34.0, 0.018, 0.16, u_Time) * 1.4;
    return colour;
}

// The dragon's fog churns the sky into something like a nether portal's picture: blocky pixels, and whirls that wind into
// each other and flicker. Only the style: the colours stay dull.
const float PIXELS = 36.0; // to each half of a cube face round the viewer
const vec3 WHIRLS[12] = vec3[](
    vec3(0.0, 0.526, 0.851), vec3(0.0, -0.526, 0.851), vec3(0.0, 0.526, -0.851), vec3(0.0, -0.526, -0.851),
    vec3(0.526, 0.851, 0.0), vec3(-0.526, 0.851, 0.0), vec3(0.526, -0.851, 0.0), vec3(-0.526, -0.851, 0.0),
    vec3(0.851, 0.0, 0.526), vec3(0.851, 0.0, -0.526), vec3(-0.851, 0.0, 0.526), vec3(-0.851, 0.0, -0.526));

vec3 pixelated(vec3 d) {
    vec3 a = abs(d);
    vec3 p = d * 0.999 / max(a.x, max(a.y, a.z));
    return normalize((floor(p * PIXELS) + 0.5) / PIXELS);
}

// 0 to 1 at the pixel in direction p.
float portal(vec3 p) {
    float t = floor(u_Time * 16.0) / 16.0; // moves in frames, as an animated texture does
    float sum = 0.0, total = 0.0;
    for (int i = 0; i < 12; i++) {
        vec3 c = WHIRLS[i];
        float near = dot(p, c);
        if (near < 0.3) continue;
        vec3 right = normalize(cross(c, vec3(0.36, 0.48, 0.80)));
        vec3 up = cross(right, c);
        float around = atan(dot(p, up), dot(p, right));
        float out_ = acos(min(near, 1.0));
        float spin = i % 2 == 0 ? 1.0 : -1.0;
        float weight = pow((near - 0.3) / 0.7, 3.0);
        sum += weight * sin(spin * (3.0 * around + out_ * 29.0) - t * 2.4 + float(i) * 2.0);
        total += weight;
    }
    float wave = 0.5 + 0.5 * sum / max(total, 1e-4);
    float flicker = hash(p * 97.0 + floor(t * 8.0) * 3.1) - 0.5;
    return clamp(smoothstep(0.18, 0.82, wave) + flicker * 0.34, 0.0, 1.0);
}

// The sky behind only shows as a faint smear in it, and at the horizon it all sinks into the fog's own colour, where the
// islands fade into it.
vec3 churned(vec3 behind, vec3 p, float height) {
    float v = portal(p);
    vec3 pattern = mix(vec3(0.028, 0.023, 0.036), vec3(0.215, 0.185, 0.255), v * v);
    float grey = dot(behind, vec3(0.299, 0.587, 0.114));
    pattern += min(grey, 0.25) * 0.18;
    return mix(u_FogColour, pattern, smoothstep(-0.15, 0.28, height));
}

// Smears what is behind the whirls until it is hard to make out.
vec3 rippled(vec3 d) {
    float t = u_Time * 0.22;
    vec3 p = d * 3.2;
    vec3 drift = vec3(noise(p + vec3(0.0, t, 0.0)), noise(p + vec3(19.1, 0.0, t)), noise(p + vec3(t, 7.7, 0.0))) - 0.5;
    return normalize(d + u_Fog * 1.1 * drift);
}

void main() {
    vec4 v = u_InvProj * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
    vec3 d = normalize(u_ViewToWorld * (v.xyz / v.w));
    vec3 straight = d;
    if (u_Fog > 0.0) d = rippled(d);
    float pixel = length(fwidth(d));
    bool dramatic = u_Dramatic > 0.5;
    float R = dramatic ? 0.170 : 0.130; // angular radius of the hole

    float toStar = dot(d, u_Star);
    float angle = acos(clamp(toStar, -1.0, 1.0));

    // what is behind the hole reaches us bent around it and dragged along with its spin
    vec3 behind = d;
    if (dramatic && angle < 1.4) {
        vec3 away = normalize(d - u_Star * toStar + vec3(1e-5));
        float bent = angle - R * R * 2.6 / max(angle, R * 0.9) * smoothstep(1.4, 0.5, angle);
        behind = u_Star * cos(bent) + away * sin(bent);
        behind = turned(behind, u_Star, 0.9 * exp(-max(angle - R, 0.0) / (R * 1.6)));
    }
    vec3 colour = sky(behind);

    for (int i = 0; i < PLANETS; i++) {
        vec4 world = planet(i, d, 1.0, u_Time, u_Star, pixel);
        colour = colour * (1.0 - world.a) + world.rgb;
    }

    if (toStar > -0.2) {
        float pulse = dramatic ? 1.0 + 0.16 * sin(u_Time * 1.7) + 0.08 * sin(u_Time * 4.3) : 1.0;
        colour += vec3(0.42, 0.22, 0.62) * exp(-angle * (dramatic ? 2.6 : 4.6)) * (dramatic ? 0.80 : 0.62) * pulse;
        colour = mix(colour, vec3(0.002, 0.0, 0.006), smoothstep(R + 0.004, R - 0.004, angle));
        float rim = (angle - R * 1.07) / (R * 0.07);
        colour += vec3(1.0, 0.86, 1.0) * exp(-rim * rim) * pulse;

        // the disc of matter around it, tilted: its far side is hidden behind the hole, its near side crosses it
        vec3 right = normalize(cross(u_Star, vec3(0.0, 1.0, 0.0)));
        vec3 up = cross(right, u_Star);
        vec2 p = vec2(dot(d, right), dot(d, up));
        p = mat2(0.955, -0.296, 0.296, 0.955) * p;
        float speed = dramatic ? 2.6 : 1.5;

        if (toStar > 0.0) {
            vec2 flat_ = vec2(p.x, p.y * 4.2);
            float radius = length(flat_) / R;
            float reach = dramatic ? 5.4 : 4.2;
            float ring = smoothstep(1.30, 1.80, radius) * smoothstep(reach, 2.1, radius);
            if (p.y > 0.0) ring *= smoothstep(R - 0.003, R + 0.003, angle);
            if (ring > 0.0) {
                float streaks = 0.15 + 2.0 * pow(swirl(radius, atan(flat_.y, flat_.x), speed), 2.0);
                // the side coming towards us shines harder
                float beaming = 1.0 - (dramatic ? 0.65 : 0.35) * clamp(p.x / (R * max(radius, 1.0)), -1.0, 1.0);
                vec3 hot = mix(vec3(1.0, 0.84, 0.95), vec3(0.45, 0.30, 0.95), smoothstep(1.6, 3.6, radius));
                if (dramatic) hot = mix(hot, vec3(1.0, 0.72, 0.42), smoothstep(2.6, 1.4, radius));
                colour += hot * ring * streaks * beaming * (dramatic ? 1.25 : 0.80);
            }
        }

        if (dramatic && toStar > 0.0) {
            // light from the far side of the disc, lifted over and under the hole by its gravity
            float around = angle / R;
            float halo = smoothstep(1.10, 1.24, around) * smoothstep(2.05, 1.30, around);
            if (halo > 0.0) {
                float high = abs(p.y) / max(angle, 1e-4);
                float streaks = 0.25 + 1.5 * pow(swirl(around, atan(p.y, p.x), speed * 0.8), 2.0);
                colour += mix(vec3(0.62, 0.38, 1.0), vec3(1.0, 0.80, 0.62), smoothstep(1.8, 1.2, around))
                        * halo * streaks * (0.35 + 0.85 * high) * pulse;
            }
            // two jets thrown out along the axis
            float along = abs(p.y) / R, across = p.x / R;
            float width = 0.10 + 0.055 * along;
            float core = exp(-across * across / (width * width));
            float jet = core * smoothstep(0.9, 1.6, along) * exp(-along * 0.26);
            if (jet > 0.002) {
                float knots = 0.45 + 1.1 * noise(vec3(along * 2.2 - u_Time * 4.5, across * 5.0, sign(p.y) * 7.0));
                colour += vec3(0.50, 0.62, 1.0) * jet * knots * 1.15 * pulse;
            }
        }
    }

    if (u_Fog > 0.0) colour = mix(colour, churned(colour, pixelated(straight), straight.y), u_Fog);

    // a little noise against banding in the dark gradients
    colour += (hash(vec3(gl_FragCoord.xy, 1.0)) - 0.5) / 255.0;
    fragColor = vec4(colour, 1.0);
}
