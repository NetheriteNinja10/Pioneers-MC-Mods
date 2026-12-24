#version 330 core
// Eventide's sky: nebulae and stars, the arms of the galaxy, and in the middle the Maw, a black hole whose light is
// followed along the curved paths it really takes. It is drawn where the galaxy has it, 220 blocks wide each way, so
// the blocks and Voxy's terrain cover it as they load and nothing jumps.
#include "include/eventide.glsl"
in vec2 uv;
uniform mat4 u_InvProj;
uniform mat3 u_ViewToWorld;
uniform vec3 u_Maw;          // its centre, from the camera
uniform float u_Lens;        // the horizon's true radius, for which the shadow is as wide as the built one
uniform float u_Time;
uniform vec4 u_Detail;       // step length, most steps, samples through the arms, a pixel's width in radians
uniform vec4 u_Local;        // colour of the star system around, how much of it
uniform float u_Ready;       // fades the nebulae in once they are worked out
uniform float u_Glow;
uniform sampler2DArray u_Nebula;
uniform sampler2D u_Arms;
out vec4 fragColor;

const float REACH = 1500.0;  // light is bent within this distance of the Maw

vec4 nebula(vec3 d) {
    vec3 a = abs(d);
    vec2 p;
    float face;
    if (a.x >= a.y && a.x >= a.z) {
        p = d.yz / a.x;
        face = d.x > 0.0 ? 0.0 : 1.0;
    } else if (a.y >= a.z) {
        p = d.xz / a.y;
        face = d.y > 0.0 ? 2.0 : 3.0;
    } else {
        p = d.xy / a.z;
        face = d.z > 0.0 ? 4.0 : 5.0;
    }
    float n = float(textureSize(u_Nebula, 0).x);
    p = atan(p) * 1.2732395;
    vec4 kept = textureLod(u_Nebula, vec3((0.5 + (p * 0.5 + 0.5) * (n - 1.0)) / n, face), 0.0);
    return kept * kept;
}

// At most one star in each cell of a grid laid over the directions; none is smaller than a pixel.
vec3 stars(vec3 d, float cells, float share, float size) {
    vec3 cell = floor(d * cells);
    float h = ev_hash(cell + 0.5);
    if (h > share) return vec3(0.0);
    vec3 at = normalize(cell + 0.3 + 0.4 * vec3(ev_hash(cell + 11.5), ev_hash(cell + 23.5), ev_hash(cell + 37.5)));
    float off = length(d - at) / (u_Detail.w * size);
    float spot = exp(-off * off * 1.6);
    if (spot < 0.002) return vec3(0.0);
    float bright = ev_hash(cell + 3.5);
    float twinkle = 0.80 + 0.20 * sin(u_Time * (0.6 + 2.2 * ev_hash(cell + 5.5)) + h * 900.0);
    vec3 colour = mix(vec3(1.0, 0.62, 0.40), vec3(0.62, 0.76, 1.0), smoothstep(0.15, 0.6, ev_hash(cell + 7.5)));
    return colour * spot * twinkle * (0.12 + 0.88 * bright * bright * bright);
}

// A few great stars with a cross of light.
vec3 greatStars(vec3 d) {
    const float CELLS = 9.0;
    vec3 cell = floor(d * CELLS);
    float h = ev_hash(cell + 71.5);
    if (h > 0.16) return vec3(0.0);
    vec3 at = normalize(cell + 0.38 + 0.24 * vec3(ev_hash(cell + 13.5), ev_hash(cell + 29.5), ev_hash(cell + 41.5)));
    vec3 side = normalize(cross(at, vec3(0.31, 0.94, 0.12)));
    vec2 q = vec2(dot(d - at, side), dot(d - at, cross(side, at)));
    float off = length(q);
    if (off > 0.030) return vec3(0.0);
    float power = 0.35 + 0.65 * ev_hash(cell + 53.5);
    float fade = smoothstep(0.030, 0.0, off);
    float thin = u_Detail.w * 0.9;
    float cross2 = exp(-abs(q.x) / thin) * exp(-abs(q.y) / 0.006) + exp(-abs(q.y) / thin) * exp(-abs(q.x) / 0.006);
    float core = exp(-pow(off / (u_Detail.w * 1.7), 2.0)) * 2.4 + 0.10 * exp(-off / 0.0035);
    vec3 colour = mix(vec3(1.0, 0.72, 0.52), vec3(0.66, 0.80, 1.0), step(0.4, ev_hash(cell + 61.5)));
    return colour * (core + cross2 * 0.55) * fade * power * (0.88 + 0.12 * sin(u_Time * 1.7 + h * 400.0));
}

// Gas and dust along the galaxy's plane, up to a distance. a: what still comes through from behind.
vec4 arms(vec3 d, float from, float to) {
    vec3 o = -u_Maw;
    const float THICK = 270.0, WIDE = 3300.0;
    float flat2 = max(dot(d.xz, d.xz), 1e-6);
    float mid = -dot(o.xz, d.xz) / flat2, half2 = WIDE * WIDE - max(dot(o.xz + d.xz * mid, o.xz + d.xz * mid), 0.0);
    if (half2 <= 0.0) return vec4(0.0, 0.0, 0.0, 1.0);
    half2 = sqrt(half2 / flat2);
    from = max(from, mid - half2);
    to = min(to, mid + half2);
    float dy = abs(d.y) < 1e-4 ? 1e-4 : d.y;
    float a = (-THICK - o.y) / dy, b = (THICK - o.y) / dy;
    from = max(from, min(a, b));
    to = min(to, max(a, b));
    if (to <= from) return vec4(0.0, 0.0, 0.0, 1.0);
    int count = int(u_Detail.z);
    float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    vec3 light = vec3(0.0);
    float through = 1.0, before = from;
    for (int i = 0; i < count; i++) {
        float next = from + (to - from) * pow(float(i + 1) / float(count), 1.5);
        float t = mix(before, next, 0.15 + 0.7 * jitter), length2 = next - before;
        before = next;
        vec3 p = o + d * t;
        vec4 gas = textureLod(u_Arms, p.xz / 7200.0 + 0.5, clamp(log2(length2 / 16.0), 0.0, 5.0));
        float thick = exp(-pow(p.y / 105.0, 2.0)) * smoothstep(20.0, 420.0, t);     // nothing in the player's face
        vec3 colour = mix(vec3(0.95, 0.42, 0.20), vec3(0.20, 0.26, 0.95), gas.g) * gas.r + vec3(1.0, 0.16, 0.42) * gas.b * 1.5;
        light += through * colour * thick * length2 * 0.00042;
        through *= exp(-(gas.a * 0.0022 + gas.r * 0.00045) * thick * length2);
    }
    return vec4(light, through);
}

// The glow of a layer of thin matter around the plane, summed exactly between two heights so that no steps show.
float layer(float from, float to, float thick, float distance) {
    float a = sign(from) * (1.0 - exp(-abs(from) / thick)), b = sign(to) * (1.0 - exp(-abs(to) / thick));
    float climb = abs(to - from);
    return climb < 1e-3 * thick ? exp(-abs(from) / thick) * distance : thick * abs(b - a) / climb * distance;
}

void main() {
    vec4 view = u_InvProj * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
    vec3 dir = normalize(u_ViewToWorld * (view.xyz / view.w));
    vec3 eye = -u_Maw;
    float away = length(eye);
    float middle = -dot(eye, dir), miss = length(eye + dir * middle);

    vec3 bent = dir, light = vec3(0.0);
    float through = 1.0, closest = 1e6;
    bool taken = false;
    if (miss < REACH && (away < REACH || middle > 0.0)) {
        vec3 pos = eye, ray = dir;
        if (away > REACH) pos += dir * (middle - sqrt(REACH * REACH - miss * miss));
        vec3 turning = cross(pos, ray);
        float h2 = dot(turning, turning);
        int most = int(u_Detail.y);
        for (int i = 0; i < most; i++) {
            float r2 = dot(pos, pos), r = sqrt(r2);
            closest = min(closest, r);
            if (r < u_Lens * 1.02) {
                taken = true;
                break;
            }
            if (r > REACH * 1.0005 && dot(pos, ray) > 0.0) break;
            float step2 = u_Detail.x * r * clamp((r - u_Lens * 0.9) / (u_Lens * 2.2), 0.30, 1.0);
            ray -= 1.5 * u_Lens * h2 * pos / (r2 * r2 * r) * step2;
            vec3 next = pos + ray * step2;
            float from = dot(pos, EV_AXIS), to = dot(next, EV_AXIS);
            // a veil of glowing gas over the disc
            vec3 half2 = (pos + next) * 0.5;
            float hr = length(half2 - EV_AXIS * dot(half2, EV_AXIS));
            float veil = smoothstep(EV_IN - 60.0, EV_IN + 20.0, hr) * (1.0 - smoothstep(EV_OUT * 0.7, EV_OUT + 260.0, hr));
            if (veil > 0.0) {
                vec3 heat = ev_heat(clamp((hr - EV_IN) / 420.0, 0.0, 1.0) * 0.75 + 0.18);
                float amount = layer(from, to, 9.0 + 0.045 * hr, step2 * length(ray)) * veil;
                light += through * heat * heat * amount * 0.0011 * ev_beaming(half2, hr, -ray);
            }
            if (from * to < 0.0) {
                vec3 hit = mix(pos, next, from / (from - to));
                vec3 disc = ev_disc(hit);
                if (disc.x > EV_IN - 40.0 && disc.x < EV_OUT + 70.0) {
                    float flow = ev_flow(disc.x, disc.y, u_Time);
                    float q = clamp((disc.x - EV_IN) / (EV_OUT - EV_IN), 0.0, 1.1);
                    float solid = smoothstep(EV_IN - 34.0, EV_IN + 6.0, disc.x)
                            * (1.0 - smoothstep(0.50, 1.08, q + (0.5 - flow) * 0.55));
                    vec3 heat = ev_heat(clamp(1.02 * pow(q, 0.78) - 0.26 * (flow - 0.5), 0.0, 1.0));
                    float power = (0.30 + 1.9 * flow) * ev_beaming(hit, disc.x, normalize(-ray)) * mix(1.30, 0.62, smoothstep(0.0, 0.6, q));
                    light += through * heat * heat * power * solid;
                    through *= 1.0 - 0.94 * solid;
                }
            }
            pos = next;
        }
        bent = normalize(ray);
        if (!taken) {
            // light that has circled the hole before it left: a hair thin ring
            float ring = exp(-pow((closest - u_Lens * 1.52) / (u_Lens * 0.055), 2.0));
            light += through * vec3(1.0, 0.80, 0.52) * ring * 1.2;
        }
    }

    // what lies behind it all
    vec3 toMaw = u_Maw / max(away, 1.0);
    vec3 behind = vec3(0.0);
    if (!taken && through > 0.003) {
        float near = 1.0 / (1.0 + pow(away / 1900.0, 2.0));
        float dusk = pow(clamp(dot(dir, toMaw) * 0.5 + 0.5, 0.0, 1.0), 2.4);
        vec4 gas = nebula(bent);
        vec3 warm = mix(vec3(0.62, 0.05, 0.26), vec3(1.0, 0.27, 0.05), dusk * (0.55 + 0.45 * near));
        vec3 cool = mix(vec3(0.045, 0.07, 0.52), vec3(0.30, 0.05, 0.62), dusk);
        vec3 thread = mix(vec3(0.05, 0.62, 0.66), vec3(1.0, 0.62, 0.34), dusk * 0.85);
        warm = mix(warm, u_Local.rgb * dot(warm, vec3(1.0)) * 0.8, u_Local.a * 0.45);
        cool = mix(cool, u_Local.rgb * dot(cool, vec3(1.0)) * 0.6, u_Local.a * 0.25);
        behind = (warm * gas.r * 0.42 + cool * gas.g * 0.55 + thread * gas.b * 0.30) * u_Ready;
        float open = mix(1.0, gas.a, u_Ready);
        vec3 lights = stars(bent, 46.0, 0.28, 1.10) * 1.7 + stars(bent, 118.0, 0.20, 0.80) * 0.80
                + stars(bent.zxy, 230.0, 0.14, 0.70) * 0.34;
        behind += lights * (0.25 + 0.75 * open) + greatStars(bent) * (0.5 + 0.5 * open);
        // the dusk itself: a last light around the Maw that never quite goes out
        behind += vec3(0.0035, 0.0030, 0.0100) + vec3(0.95, 0.22, 0.045) * pow(dusk, 7.0) * 0.16 * near
                + vec3(0.20, 0.03, 0.14) * dusk * dusk * 0.055;
    }
    float reach = taken ? max(middle, 0.0) : 1e5;
    if (u_Detail.z > 0.5) {
        vec4 gas = arms(dir, 0.0, reach);
        // the arms lie in front of and behind the Maw; its own light is so much brighter that one order will do
        behind = behind * gas.a + gas.rgb * u_Ready;
    }
    vec3 colour = light * u_Glow + behind * through;

    // the jets: two beams along the axis, far taller than the galaxy is thick
    float lean = dot(dir, EV_AXIS), apart = max(1.0 - lean * lean, 1e-4);
    float rayAt = (lean * dot(eye, EV_AXIS) - dot(eye, dir)) / apart;           // nearest point of the view ray to the axis
    float axisAt = dot(eye + dir * max(rayAt, 0.0), EV_AXIS);
    float out2 = abs(axisAt);
    if (rayAt > 0.0 && out2 > EV_HOLE * 0.8 && !(taken && rayAt > middle)) {
        float off = length(eye + dir * rayAt - EV_AXIS * axisAt);
        float l = (out2 - EV_HOLE) / 415.0, wide = 13.0 + 26.0 * pow(max(l, 0.0), 0.75);
        float f = off / wide;
        if (f < 4.0) {
            float fade = smoothstep(EV_HOLE * 0.8, EV_HOLE * 1.05, out2) * exp(-max(l, 0.0) * 0.30);
            float pulse = 0.62 + 0.55 * pow(0.5 + 0.5 * sin(out2 * 0.055 - u_Time * 3.2), 3.0);
            float rope = ev_noise(vec3(f * 2.0, out2 / 26.0 - u_Time * 2.4, axisAt > 0.0 ? 3.0 : 9.0));
            float body = exp(-f * f * 2.2) * (0.55 + 0.9 * rope) + 0.16 * exp(-f * 1.3);
            vec3 shade = mix(vec3(0.75, 0.90, 1.0), vec3(0.09, 0.22, 1.0), clamp(f * 0.8 + l * 0.18, 0.0, 1.0));
            colour += shade * body * fade * pulse * 1.15 * u_Glow / max(sqrt(apart), 0.3);
        }
    }

    // to the screen: bright light rolls off, and a grain finer than a step of colour hides banding
    colour = 1.0 - exp(-colour * 1.35);
    colour = pow(colour, vec3(1.0 / 2.2));
    float grain = fract(52.9829189 * fract(dot(gl_FragCoord.xy + 31.0, vec2(0.06711056, 0.00583715)))) - 0.5;
    fragColor = vec4(colour + grain / 255.0, 1.0);
}
