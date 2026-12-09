// Shared by the End sky and the overworld's night sky.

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

// v turned by an angle around a unit axis
vec3 turned(vec3 v, vec3 axis, float angle) {
    float c = cos(angle), s = sin(angle);
    return v * c + cross(axis, v) * s + axis * dot(axis, v) * (1.0 - c);
}

// At most one star in each cell of a grid laid over the directions.
vec3 stars(vec3 d, float cells, float share, float size, float time) {
    vec3 cell = floor(d * cells);
    float h = hash(cell);
    if (h > share) return vec3(0.0);
    vec3 at = normalize(cell + 0.25 + 0.5 * vec3(hash(cell + 11.0), hash(cell + 23.0), hash(cell + 37.0)));
    float spot = smoothstep(size, 0.0, length(d - at) * cells);
    float twinkle = 0.75 + 0.25 * sin(time * (0.7 + 2.0 * hash(cell + 5.0)) + h * 900.0);
    vec3 colour = mix(vec3(0.70, 0.80, 1.0), vec3(1.0, 0.78, 0.95), hash(cell + 7.0));
    return colour * spot * twinkle * (0.35 + 0.65 * hash(cell + 3.0));
}

// The distant worlds. Each circles the sky and turns on its own axis at its own pace.
const int PLANETS = 4;
// x: where it starts around the horizon, y: height above it, z: angular radius, w: how fast it circles (radians a second)
const vec4 PLANET_PATH[PLANETS] = vec4[](vec4(1.90, 0.92, 0.050, 0.0019), vec4(4.20, 0.20, 0.090, 0.0011),
        vec4(0.40, -0.28, 0.034, 0.0027), vec4(5.60, 0.42, 0.020, 0.0045));
const float PLANET_SPIN[PLANETS] = float[](0.11, 0.05, 0.03, 0.22);

vec3 planetDirection(int i, float time) {
    float azimuth = PLANET_PATH[i].x + time * PLANET_PATH[i].w, height = PLANET_PATH[i].y;
    return vec3(cos(azimuth) * cos(height), sin(height), sin(azimuth) * cos(height));
}

vec3 planetSurface(int i, vec3 s, float latitude) {
    if (i == 0) { // a banded giant
        float band = fbm(vec3(latitude * 5.0 + fbm(s * 2.5) * 1.4, 0.0, 0.0) + s * 0.6);
        return mix(vec3(0.10, 0.30, 0.42), vec3(0.56, 0.72, 0.80), smoothstep(0.35, 0.68, band));
    }
    if (i == 2) { // bare rock, cratered
        float rock = fbm(s * 4.0), pits = smoothstep(0.66, 0.74, noise(s * 9.0));
        return mix(vec3(0.20, 0.17, 0.24), vec3(0.55, 0.50, 0.58), smoothstep(0.30, 0.70, rock)) * (1.0 - 0.35 * pits);
    }
    float cracks = 1.0 - smoothstep(0.0, 0.07, abs(fbm(s * 3.5) - 0.5)); // ice
    return mix(vec3(0.72, 0.86, 0.95), vec3(0.30, 0.46, 0.76), cracks);
}

// How much of the light Saturn's rings stop, r planet radii out: the faint C ring, the broad bright B ring, the gap of
// the Cassini division, the A ring with the thin Encke gap in it, and the thread of the F ring.
float ringBand(float r, float from, float to, float soft) {
    return smoothstep(from - soft, from + soft, r) * smoothstep(to + soft, to - soft, r);
}

float saturnRings(float r, float soft) {
    float d = 0.07 * ringBand(r, 1.11, 1.23, soft)
            + 0.30 * ringBand(r, 1.24, 1.52, soft)
            + 0.96 * ringBand(r, 1.52, 1.95, soft)
            + 0.08 * ringBand(r, 1.95, 2.03, soft)
            + 0.76 * ringBand(r, 2.03, 2.27, soft) * (1.0 - 0.85 * ringBand(r, 2.195, 2.225, soft * 0.5))
            + 0.30 * ringBand(r, 2.320, 2.345, soft);
    float ringlets = 0.62 + 0.55 * noise(vec3(r * 34.0, 2.0, 5.0)) + 0.22 * noise(vec3(r * 93.0, 7.0, 1.0));
    return clamp(d * ringlets, 0.0, 1.0);
}

// The ringed world, drawn as it stands in space: a flattened globe and a flat disc, each throwing its shadow on the
// other. p: where the pixel is, in planet radii right and up of the middle. light: towards what lights it.
vec4 saturn(vec2 p, vec3 centre, vec3 right, vec3 up, float edge, float time, vec3 light) {
    const float TILT = 0.42, ROLL = 0.40, FLAT = 0.90; // how far the rings open, how they lean, pole to equator width
    vec3 lean = up * cos(ROLL) + right * sin(ROLL);
    vec3 axis = normalize(lean * cos(TILT) - centre * sin(TILT));
    // stretching along the axis makes the flattened globe a ball again
    float stretch = 1.0 / FLAT - 1.0;
    vec3 from = right * p.x + up * p.y - centre * 8.0;
    vec3 o = from + axis * dot(from, axis) * stretch;
    vec3 v = centre + axis * dot(centre, axis) * stretch;
    float a = dot(v, v), b = dot(o, v), c = dot(o, o) - 1.0;
    float miss = sqrt(max(dot(o, o) - b * b / a, 0.0)); // how close the ray passes to the middle
    float cover = smoothstep(1.0 + edge, 1.0 - edge, miss);
    float globeAt = 1e9;
    vec3 colour = vec3(0.0);

    if (cover > 0.0) {
        float t = (-b - sqrt(max(b * b - a * c, 0.0))) / a;
        globeAt = t;
        vec3 at = from + centre * t;
        vec3 n = normalize(at + axis * dot(at, axis) * (1.0 / (FLAT * FLAT) - 1.0));
        vec3 s = turned(n, axis, time * 0.05);
        float latitude = dot(n, axis);
        float wobble = (fbm(s * 3.0) - 0.5) * 0.045;
        float broad = noise(vec3((latitude + wobble) * 9.0, 1.7, 0.3));
        float fine = noise(vec3((latitude + wobble) * 26.0, 5.1, 2.2));
        vec3 surface = mix(vec3(0.72, 0.55, 0.33), vec3(0.95, 0.83, 0.56), smoothstep(0.22, 0.78, broad));
        surface = mix(surface, vec3(1.0, 0.94, 0.74), smoothstep(0.55, 0.85, fine) * 0.55);
        surface = mix(surface, vec3(0.98, 0.89, 0.64), exp(-latitude * latitude * 45.0) * 0.65); // bright equator
        surface *= 1.0 - 0.18 * smoothstep(0.55, 0.75, noise(vec3(latitude * 15.0, 9.0, 4.0)));
        surface = mix(surface, vec3(0.50, 0.50, 0.44), smoothstep(0.68, 0.93, abs(latitude))); // greyer at the poles

        float shade = 1.0; // what the rings leave of the light
        float down = dot(light, axis);
        if (abs(down) > 1e-3) {
            float s_ = -dot(at, axis) / down;
            if (s_ > 0.0) shade = 1.0 - 0.80 * saturnRings(length(at + light * s_), 0.02);
        }
        float day = smoothstep(-0.18, 0.72, dot(n, light)) * shade;
        float facing = max(dot(n, -centre), 0.0);
        colour = surface * (0.12 + 0.95 * day) * (0.55 + 0.45 * facing);
        colour += vec3(0.95, 0.80, 0.55) * pow(1.0 - facing, 3.0) * (0.05 + 0.30 * day); // haze at the limb
        colour *= cover;
    }

    float through = dot(centre, axis);
    if (abs(through) > 1e-3) {
        float t = -dot(from, axis) / through;
        vec3 at = from + centre * t;
        float r = length(at);
        float alpha = saturnRings(r, max(edge * 1.6, 0.008));
        if (t > globeAt) alpha *= 1.0 - cover; // behind the globe
        if (alpha > 0.0) {
            vec3 tone = mix(vec3(0.50, 0.43, 0.36), vec3(0.97, 0.89, 0.72), smoothstep(1.45, 1.62, r));
            tone = mix(tone, vec3(0.80, 0.74, 0.64), smoothstep(1.90, 2.05, r));
            tone *= 0.86 + 0.28 * noise(vec3(r * 17.0, 3.0, 8.0));
            // in the globe's shadow
            vec3 so = at + axis * dot(at, axis) * stretch;
            vec3 sv = light + axis * dot(light, axis) * stretch;
            float sa = dot(sv, sv), sb = dot(so, sv);
            float near = sqrt(max(dot(so, so) - sb * sb / sa, 0.0));
            float dark = sb < 0.0 ? smoothstep(1.04, 0.96, near) : 0.0;
            float lit = (0.62 + 0.38 * abs(dot(light, axis))) * (1.0 - 0.82 * dark);
            colour = colour * (1.0 - alpha) + tone * lit * alpha;
            cover = cover + alpha * (1.0 - cover);
        }
    }
    return vec4(colour, cover);
}

// Planet i seen along d, scaled by size: rgb already multiplied by how much of the pixel it covers, a: that cover.
// light is the direction towards whatever lights it.
vec4 planet(int i, vec3 d, float size, float time, vec3 light, float pixel) {
    vec3 centre = planetDirection(i, time);
    float r = PLANET_PATH[i].z * size;
    if (dot(d, centre) < cos(r * 2.8 + pixel * 4.0)) return vec4(0.0);
    vec3 right = normalize(cross(centre, vec3(0.0, 1.0, 0.0)));
    vec3 up = cross(right, centre);
    vec2 p = vec2(dot(d, right), dot(d, up)) / sin(r);
    float edge = max(pixel / r, 0.01);
    float distance_ = length(p);
    vec3 towards = normalize(light - centre); // as if the light and the planet were equally far
    if (i == 1) return saturn(p, centre, right, up, edge, time, towards);
    vec3 colour = vec3(0.0);
    float cover = 0.0;

    if (distance_ < 1.0 + edge) {
        float z = sqrt(max(0.0, 1.0 - min(distance_ * distance_, 1.0)));
        vec3 n = normalize(right * p.x + up * p.y - centre * z);
        vec3 axis = normalize(up + right * (0.25 - 0.15 * float(i)) + centre * 0.2);
        vec3 s = turned(n, axis, time * PLANET_SPIN[i]);
        float day = smoothstep(-0.20, 0.75, dot(n, towards));
        colour = planetSurface(i, s, dot(n, axis)) * (0.045 + day) * (0.55 + 0.45 * z);
        colour += vec3(0.45, 0.35, 0.80) * pow(1.0 - z, 3.0) * (0.12 + 0.55 * day); // thin air at the limb
        cover = smoothstep(1.0 + edge, 1.0 - edge, distance_);
        colour *= cover;
    } else {
        float air = exp(-(distance_ - 1.0) * 7.0) * 0.16 * smoothstep(-0.3, 0.6, dot(normalize(right * p.x + up * p.y), towards));
        colour = vec3(0.45, 0.35, 0.80) * air;
    }

    return vec4(colour, cover);
}
