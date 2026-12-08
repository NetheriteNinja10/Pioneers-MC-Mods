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
    if (i == 1) { // the ringed one
        float band = fbm(vec3(latitude * 7.0 + fbm(s * 3.0) * 0.7, 3.0, 0.0));
        return mix(vec3(0.46, 0.24, 0.20), vec3(0.95, 0.72, 0.48), smoothstep(0.32, 0.66, band));
    }
    if (i == 2) { // bare rock, cratered
        float rock = fbm(s * 4.0), pits = smoothstep(0.66, 0.74, noise(s * 9.0));
        return mix(vec3(0.20, 0.17, 0.24), vec3(0.55, 0.50, 0.58), smoothstep(0.30, 0.70, rock)) * (1.0 - 0.35 * pits);
    }
    float cracks = 1.0 - smoothstep(0.0, 0.07, abs(fbm(s * 3.5) - 0.5)); // ice
    return mix(vec3(0.72, 0.86, 0.95), vec3(0.30, 0.46, 0.76), cracks);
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

    if (i == 1) {
        vec2 q = mat2(0.94, 0.34, -0.34, 0.94) * p;
        float ringRadius = length(vec2(q.x, q.y * 3.3));
        float soft = max(edge * 3.0, 0.03);
        float ring = smoothstep(1.35 - soft, 1.35 + soft, ringRadius) * smoothstep(2.45 + soft, 2.45 - soft, ringRadius);
        if (q.y > 0.0) ring *= 1.0 - cover; // the far half passes behind
        if (ring > 0.0) {
            float grain = 0.45 + 0.75 * noise(vec3(ringRadius * 14.0, 1.0, 2.0));
            float alpha = ring * clamp(grain * 0.8, 0.0, 1.0);
            colour = colour * (1.0 - alpha) + vec3(0.82, 0.68, 0.58) * (0.35 + 0.35 * grain) * alpha;
            cover = cover + alpha * (1.0 - cover);
        }
    }
    return vec4(colour, cover);
}
