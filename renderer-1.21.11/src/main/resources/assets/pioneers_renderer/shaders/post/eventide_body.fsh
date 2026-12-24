#version 330 core
// One of Eventide's stars or planets where the galaxy has it, seen from any distance. Once its blocks (or Voxy's) are
// there they cover it, and only its glow, air and thin rings are still seen around them.
#include "include/eventide.glsl"
in vec3 v_Point;
uniform vec4 u_Body;
uniform int u_Type;           // 0 star, 1 neutron star, 2 planet, 3 moon
uniform int u_Style;
uniform vec3 u_Colours[3];
uniform vec4 u_Air;
uniform vec3 u_Axis;
uniform vec3 u_ToLight;       // from the body to its star
uniform vec3 u_LightColour;
uniform vec4 u_Ring;          // inner and outer radius, alpha
uniform vec3 u_RingColour;
uniform vec3 u_Maw;
uniform float u_Time, u_Seed, u_Glow, u_Pixel;
uniform vec2 u_Look;          // spots, bands
out vec4 fragColor;           // premultiplied: glows add light and cover nothing

float cloud(vec3 p) {
    return ev_noise(p) * 0.5 + ev_noise(p.yzx * 2.03 + 1.7) * 0.27 + ev_noise(p.zxy * 4.1 + 5.1) * 0.15 + ev_noise(p * 8.3) * 0.08;
}

vec3 turned(vec3 v, vec3 axis, float angle) {
    float c = cos(angle), s = sin(angle);
    return v * c + cross(axis, v) * s + axis * dot(axis, v) * (1.0 - c);
}

// How much of a body behind the Maw or its disc is left to see.
float past(vec3 dir, float distance) {
    vec3 eye = -u_Maw;
    float middle = -dot(eye, dir), seen = 1.0;
    if (middle > 0.0 && middle < distance) seen *= smoothstep(EV_HOLE * 1.0, EV_HOLE * 1.06, length(eye + dir * middle));
    float down = dot(dir, EV_AXIS);
    float hit = -dot(eye, EV_AXIS) / (abs(down) < 1e-5 ? 1e-5 : down);
    if (hit > 0.0 && hit < distance) {
        float r = length(eye + dir * hit);
        seen *= 1.0 - 0.94 * smoothstep(EV_IN - 34.0, EV_IN, r) * (1.0 - smoothstep(EV_OUT * 0.72, EV_OUT + 20.0, r));
    }
    return seen;
}

vec3 world(vec3 s, float up, out float shine) {
    vec3 a = u_Colours[0], b = u_Colours[1], c = u_Colours[2];
    shine = 0.0;
    vec3 q = s + u_Seed;
    if (u_Style == 1) {                 // lava, and worlds with a broken crust
        float crack = pow(1.0 - abs(2.0 * cloud(q * 3.4) - 0.95), 9.0);
        shine = crack;
        return mix(a, b, cloud(q * 6.0));
    }
    if (u_Style == 2) {                 // seas, land and clouds
        float land = smoothstep(0.50, 0.55, cloud(q * 1.9));
        vec3 ground = mix(a, mix(b, b * 0.65, cloud(q * 7.0)), land);
        ground = mix(ground, vec3(0.93, 0.96, 1.0), smoothstep(0.80, 0.90, abs(up) + 0.12 * cloud(q * 5.0)));
        return mix(ground, c, smoothstep(0.55, 0.72, cloud(turned(q, u_Axis, u_Time * 0.01) * vec3(3.0, 5.0, 3.0))) * 0.85);
    }
    if (u_Style == 3) {                 // a banded giant
        float wave = up * 7.0 + (cloud(q * 2.6) - 0.5) * 1.6;
        float band = 0.5 + 0.5 * sin(wave * 2.4), thin = ev_noise(vec3(wave * 3.1, 0.5, u_Seed));
        return mix(mix(a, b, band), c, thin * 0.6);
    }
    if (u_Style == 4) return mix(mix(b, c, cloud(q * 3.0)), a, pow(1.0 - abs(2.0 * cloud(q * 4.0) - 0.95), 7.0));
    if (u_Style == 5) {                 // a city from pole to pole, whose lights show on the night side
        vec3 g = abs(fract(q * 9.0) - 0.5);
        shine = step(0.60, ev_noise(q * 31.0)) * 0.8 + 0.2 * step(0.44, max(g.x, max(g.y, g.z)));
        return mix(a, b, step(0.5, ev_hash(floor(q * 9.0))));
    }
    if (u_Style == 6) {                 // sculk: dark, with cold lights in it
        shine = pow(1.0 - abs(2.0 * cloud(q * 5.0) - 0.95), 12.0);
        return mix(a, b, cloud(q * 5.0));
    }
    float rough = cloud(q * 3.2);
    return mix(mix(a, b, smoothstep(0.30, 0.55, rough)), c, smoothstep(0.52, 0.72, rough));
}

void main() {
    vec3 dir = normalize(v_Point), centre = u_Body.xyz;
    float radius = u_Body.w, along = dot(centre, dir);
    if (along < 0.0 && u_Ring.y <= 0.0) discard;
    vec3 off = dir * along - centre;
    float miss = along < 0.0 ? 1.0e6 : length(off), away = length(centre);   // of one behind the eye only its rings show
    float seen = past(dir, along);
    if (seen < 0.004) discard;
    float soft = max(u_Pixel * away, 0.01);
    float cover = 1.0 - smoothstep(radius - soft, radius + soft, miss);
    vec3 s = vec3(0.0);
    if (miss < radius) s = (dir * (along - sqrt(radius * radius - miss * miss)) - centre) / radius;
    else s = off / miss;
    vec3 colour = vec3(0.0);
    float solid = 0.0;
    vec3 c0 = u_Colours[0] * u_Colours[0], c1 = u_Colours[1] * u_Colours[1], c2 = u_Colours[2] * u_Colours[2];

    if (u_Type == 0) {
        float face = clamp(dot(s, -dir), 0.0, 1.0);
        // boiling: threads of fire, drawn out and folded over by slower currents below them
        vec3 q = s * 2.6 + u_Seed;
        vec3 drift = vec3(ev_noise(q + u_Time * 0.05), ev_noise(q.yzx + 5.3 - u_Time * 0.04), ev_noise(q.zxy + 9.1)) - 0.5;
        float near = clamp(radius / (max(along, 1.0) * u_Pixel * 90.0), 0.0, 1.0);   // no finer than the pixels
        float great = 1.0 - abs(2.0 * ev_noise(s * 5.0 + drift * 3.2 + u_Seed + u_Time * 0.07) - 1.0);
        float middle = 1.0 - abs(2.0 * ev_noise(s * 12.0 + drift * 6.0 - u_Time * 0.12) - 1.0);
        float fine = 1.0 - abs(2.0 * ev_noise(s * 31.0 + drift * 9.0 + u_Time * 0.2) - 1.0);
        float heat = great * great * 0.52 + mix(0.45, middle, near) * 0.34 + mix(0.45, fine * fine, near * near) * 0.26;
        heat = smoothstep(0.22, 0.88, heat + 0.30 * (ev_noise(s * 1.9 + u_Seed * 1.7 + u_Time * 0.03) - 0.5));
        heat = mix(heat, 0.5 + 0.5 * sin(s.y * 14.0 + 3.0 * ev_noise(s * 3.0)), u_Look.y);
        heat *= 1.0 - smoothstep(0.70, 0.74, ev_noise(s * 3.1 + u_Seed + 9.0) + u_Look.x) * step(0.001, u_Look.x) * 0.85;
        vec3 surface = mix(mix(c2, c1, smoothstep(0.0, 0.5, heat)), c0, smoothstep(0.45, 1.0, heat));
        surface *= (0.62 + 0.95 * heat) * mix(0.45, 1.15, sqrt(face));
        // the corona, combed outwards into streamers
        float out2 = max(miss / radius - 1.0, 0.0);
        vec3 rim = off / max(miss, 1e-3);
        float comb = ev_noise(rim * 5.0 + vec3(0.0, u_Time * 0.05, u_Seed)) * 0.6 + ev_noise(rim * 14.0 - u_Time * 0.08) * 0.4;
        float corona = exp(-out2 * 9.0) * 0.85 + exp(-out2 * (2.2 + 3.6 * (1.0 - comb))) * 0.42;
        corona *= smoothstep(2.4, 1.2, out2);
        colour = surface * cover + mix(c1, c2, clamp(out2 * 0.8, 0.0, 1.0)) * corona * (1.0 - cover) * 1.25 * u_Glow;
        solid = cover;
    } else if (u_Type == 1) {
        // a neutron star: a small fierce core, and beams along its magnetic axis
        float throb = 0.70 + 0.30 * sin(u_Time * 5.0 + u_Seed);
        float lean = dot(dir, u_Axis), apart = max(1.0 - lean * lean, 1e-4);
        float at = (dot(dir, centre) - lean * dot(u_Axis, centre)) / apart;
        float beamAt = dot(dir * at - centre, u_Axis);
        float beamOff = length(dir * at - centre - u_Axis * beamAt);
        float l = abs(beamAt) / 215.0, wide = 5.0 + 19.0 * l, f = beamOff / wide;
        float run = 0.74 + 0.26 * sin(abs(beamAt) * 0.10 - u_Time * 7.0);
        float beam = exp(-f * f * 2.0) * exp(-l * 1.05) * run * step(0.0, at) / max(sqrt(apart), 0.35);
        float out2 = max(miss / radius - 1.0, 0.0);
        float halo = exp(-out2 * 2.6) * 0.9 + exp(-out2 * 0.85) * 0.20;
        float bolts = pow(1.0 - abs(2.0 * cloud(s * 4.0 + u_Time * 0.3) - 0.95), 8.0);
        colour = (mix(c1, c0, 0.5 + 0.5 * bolts) * (1.4 + bolts)) * cover * throb;
        colour += (c1 * halo * throb + mix(c0, c1, clamp(f, 0.0, 1.0)) * beam * 1.1) * (1.0 - 0.6 * cover) * u_Glow
                * smoothstep(12.0, 7.0, miss / radius);
        solid = cover;
    } else {
        vec3 to = normalize(u_ToLight);
        float day = dot(s, to), shine;
        vec3 spun = turned(s, u_Axis, u_Time * 0.02);
        vec3 ground = u_Style == 7
                ? mix(mix(u_Colours[0], u_Colours[1], smoothstep(-0.15, 0.25, day)), u_Colours[2], smoothstep(0.35, 0.75, day))
                : world(spun, dot(s, u_Axis), shine);
        if (u_Style == 7) shine = 0.0;
        ground *= ground;
        float lit = smoothstep(-0.10, 0.35, day) * (0.25 + 0.75 * max(day, 0.0));
        vec3 glowing = u_Colours[2] * u_Colours[2] * shine;
        colour = ground * (u_LightColour * u_LightColour * lit * 1.7 + vec3(0.010, 0.009, 0.024));
        colour += glowing * (u_Style == 5 ? 1.0 - smoothstep(-0.15, 0.15, day) : 1.1);
        // air: a bright line along the day side's edge that fades into space
        float face = clamp(dot(s, -dir), 0.0, 1.0);
        vec3 air = u_Air.rgb * u_Air.rgb * u_Air.a * smoothstep(-0.30, 0.55, day);
        float out2 = max(miss / radius - 1.0, 0.0);
        colour = mix(colour, colour + air * 1.3, pow(1.0 - face, 3.0)) * cover;
        colour += air * exp(-out2 * 26.0) * (1.0 - cover) * 0.85 * u_Glow;
        solid = cover;
        if (u_Ring.y > 0.0) {
            float down = dot(dir, u_Axis), t = dot(centre, u_Axis) / (abs(down) < 1e-4 ? 1e-4 : down);
            vec3 hit = dir * t - centre;
            float r = length(hit);
            if (t > 0.0 && r > u_Ring.x && r < u_Ring.y && !(cover > 0.5 && t > along)) {
                float x = (r - u_Ring.x) / (u_Ring.y - u_Ring.x);
                float grooves = 0.35 + 0.65 * ev_noise(vec3(x * 23.0, u_Seed, 0.5)) * (0.5 + 0.5 * ev_noise(vec3(x * 7.0, u_Seed, 9.5)));
                float alpha = clamp(grooves * 1.5, 0.0, 1.0) * smoothstep(0.0, 0.06, x) * smoothstep(1.0, 0.92, x) * 0.85;
                // the planet's shadow falls across them
                float over = dot(hit, to);
                float shade = over < 0.0 ? smoothstep(radius * 0.94, radius * 1.05, length(hit - to * over)) : 1.0;
                vec3 ice = u_RingColour * u_RingColour * u_LightColour * u_LightColour * (0.03 + 0.62 * shade);
                colour = mix(colour, ice, alpha);
                solid = max(solid, alpha);
            }
        }
    }
    // the same way to the screen as the sky has; blending happens after it, close enough for things this far apart
    vec3 shown = pow(1.0 - exp(-colour * 1.35), vec3(1.0 / 2.2));
    // a glow also hides a little of what is behind it, or bright places would wash out
    fragColor = vec4(shown, max(solid, 0.8 * max(shown.r, max(shown.g, shown.b)))) * seen;
}
