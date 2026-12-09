#version 330 core
// Added on top of vanilla's night sky: more and finer stars, a faint band of them, the odd falling star and the far-off
// planets of the End. Drawn additively, so it only ever adds light and stays quiet.
in vec2 uv;
uniform mat4 u_InvProj;
uniform mat3 u_ViewToWorld;
uniform mat3 u_WorldToSky; // the frame that turns with the sun, moon and stars: sun towards +y
uniform float u_Time;      // seconds
uniform float u_Strength;  // 0 by day or in rain
out vec4 fragColor;

#include "sky_common.glsl"

// A streak of light crossing a patch of sky for under a second, now and then.
float fallingStar(vec3 d) {
    float slot = floor(u_Time / 11.0), t = fract(u_Time / 11.0) * 11.0;
    if (t > 0.9 || hash(vec3(slot, 7.0, 1.0)) > 0.7) return 0.0;
    float azimuth = 6.2832 * hash(vec3(slot, 1.0, 3.0)), height = 0.45 + 0.65 * hash(vec3(slot, 5.0, 2.0));
    vec3 start = vec3(cos(azimuth) * cos(height), sin(height), sin(azimuth) * cos(height));
    vec3 side = normalize(cross(start, vec3(0.0, 1.0, 0.0))), down = cross(side, start);
    vec3 travel = normalize(side * (hash(vec3(slot, 9.0, 4.0)) - 0.5) * 2.0 + down * 0.8);
    vec3 head = normalize(start + travel * t * 0.45);
    vec3 off = d - head;
    float along = dot(off, travel);
    if (along > 0.006 || along < -0.16 || dot(d, head) < 0.9) return 0.0;
    float across = length(off - travel * along);
    float tail = 1.0 + along / 0.16;
    return smoothstep(0.0022, 0.0, across) * tail * tail * sin(3.1416 * t / 0.9);
}

void main() {
    vec4 v = u_InvProj * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
    vec3 d = normalize(u_ViewToWorld * (v.xyz / v.w));
    float horizon = smoothstep(0.02, 0.30, d.y);
    float fade = horizon * u_Strength;
    if (fade <= 0.001) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }
    float pixel = length(fwidth(d));
    vec3 s = u_WorldToSky * d;
    // keep the moon clean
    float clear = smoothstep(0.988, 0.962, -s.y);

    // the band: a tilted great circle, ragged, with darker lanes along it
    float tilt = dot(s, normalize(vec3(0.82, 0.12, 0.56)));
    float band = exp(-tilt * tilt * 16.0);
    float cloud = fbm(s * 4.0 + fbm(s * 7.0) * 1.2);
    float lanes = smoothstep(0.46, 0.70, fbm(s * 8.0 + 21.0)) * exp(-tilt * tilt * 60.0);
    float glow = band * smoothstep(0.28, 0.78, cloud) * (1.0 - 0.7 * lanes);
    vec3 colour = mix(vec3(0.052, 0.062, 0.100), vec3(0.105, 0.085, 0.110), smoothstep(0.5, 0.8, fbm(s * 3.0 + 4.0))) * glow;
    // a breath of colour away from the band
    colour += vec3(0.020, 0.010, 0.040) * smoothstep(0.55, 0.85, fbm(s * 2.4 + 8.0));
    colour += vec3(0.000, 0.022, 0.030) * smoothstep(0.58, 0.86, fbm(s * 2.9 + 31.0));

    colour += stars(s, 130.0, 0.055, 0.34, u_Time) * 0.55;
    colour += stars(s, 240.0, 0.070, 0.48, u_Time) * (0.18 + 0.55 * band);
    colour += stars(s, 420.0, 0.110, 0.60, u_Time) * band * (1.0 - 0.8 * lanes) * 0.40;
    colour += stars(s, 38.0, 0.010, 0.15, u_Time) * 0.95;
    colour *= clear;

    for (int i = 0; i < PLANETS; i++) {
        // far enough to be little more than coloured beads, creeping against the stars
        vec4 world = planet(i, vec3(s.x, -s.y, s.z), 0.095, u_Time * 0.02, vec3(0.0, -1.0, 0.0), pixel);
        colour = colour * (1.0 - world.a * clear) + world.rgb * 0.85 * clear;
    }

    colour += vec3(0.80, 0.88, 1.0) * fallingStar(d) * 0.75;
    fragColor = vec4(colour * fade, 1.0);
}
