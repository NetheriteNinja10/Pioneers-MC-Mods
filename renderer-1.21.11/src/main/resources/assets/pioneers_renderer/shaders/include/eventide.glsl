// Eventide's black hole, the Maw, as the galaxy was built: everything that draws or lights it reads its shape from here.
// Positions are in blocks from the Maw's centre.
const vec3 EV_AXIS = vec3(0.2249511, 0.9743701, 0.0);   // the disc's axis and the direction of the jets
const float EV_HOLE = 220.0;                            // radius of the block built horizon
const float EV_IN = 264.0, EV_OUT = 610.0;              // the accretion disc

float ev_hash(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.11, 0.17, 0.13));
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float ev_noise(vec3 x) {
    vec3 i = floor(x), f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(ev_hash(i), ev_hash(i + vec3(1, 0, 0)), f.x), mix(ev_hash(i + vec3(0, 1, 0)), ev_hash(i + vec3(1, 1, 0)), f.x), f.y),
            mix(mix(ev_hash(i + vec3(0, 0, 1)), ev_hash(i + vec3(1, 0, 1)), f.x), mix(ev_hash(i + vec3(0, 1, 1)), ev_hash(i + vec3(1, 1, 1)), f.x), f.y),
            f.z);
}

// x: distance from the axis, y: angle around it, z: height over the disc's plane
vec3 ev_disc(vec3 p) {
    vec2 flat2 = vec2(p.x * EV_AXIS.y - p.y * EV_AXIS.x, p.z);
    return vec3(length(flat2), atan(flat2.y, flat2.x), dot(p, EV_AXIS));
}

// How bright the matter circling the Maw is at a place, 0..1. The inside turns faster than the outside, which would
// wind any pattern up for ever, so two patterns take turns: each is wound a little, fades out and starts afresh.
float ev_flow(float r, float angle, float time) {
    float turn = 0.17 * pow(EV_IN / max(r, 150.0), 1.5);   // radians a second
    float spiral = 2.9 * log(r / EV_IN);
    float sum = 0.0;
    for (int k = 0; k < 2; k++) {
        float at = time / 28.0 + 0.5 * float(k), phase = fract(at), seed = mod(floor(at), 64.0) * 3.7 + float(k) * 11.0;
        float a = angle - turn * (phase - 0.5) * 28.0 + spiral + seed;
        vec2 round2 = vec2(cos(a), sin(a));
        float streaks = ev_noise(vec3(round2 * 2.6 + 9.0, r / 30.0 + seed)) * 0.58
                + ev_noise(vec3(round2 * 7.5 + 19.0, r / 9.0 + seed)) * 0.42;
        sum += streaks * (1.0 - abs(2.0 * phase - 1.0));
    }
    return smoothstep(0.24, 0.76, sum);
}

// The side of the disc that comes towards the eye is brighter, the side that goes away dimmer.
float ev_beaming(vec3 p, float r, vec3 toEye) {
    vec3 along = normalize(cross(p, EV_AXIS) + vec3(0.0, 1e-4, 0.0));
    float k = 1.0 + 0.34 * sqrt(EV_IN / max(r, EV_IN)) * dot(along, toEye);
    return k * k * k;
}

// Colours from white hot (0) to a dying ember (1), as the disc's blocks have them.
vec3 ev_heat(float t) {
    vec3 c = mix(vec3(1.0, 0.95, 0.87), vec3(1.0, 0.75, 0.32), smoothstep(0.0, 0.28, t));
    c = mix(c, vec3(1.0, 0.42, 0.09), smoothstep(0.24, 0.52, t));
    c = mix(c, vec3(0.66, 0.10, 0.05), smoothstep(0.48, 0.80, t));
    return mix(c, vec3(0.20, 0.02, 0.05), smoothstep(0.78, 1.0, t));
}
