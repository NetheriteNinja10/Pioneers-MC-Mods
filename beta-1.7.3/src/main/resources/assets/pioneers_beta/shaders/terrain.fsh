#version 130
// The game has already lit each vertex with white light. This works out the light it used and the light we want at the
// same spot, and multiplies by the difference: tints, smooth lighting and face shading stay as they were.
uniform sampler2D u_atlas;
uniform sampler3D pr_occupancy;
uniform sampler3D pr_levels;
uniform sampler3D pr_colour;

uniform vec3 pr_origin;      // the render origin in the world, x and z wrapped to the volume
uniform vec3 pr_eye;         // the camera, from the render origin
uniform vec4 pr_fog;         // start, end, density, 1 for exponential
uniform vec3 pr_fogColour;
uniform vec3 pr_skyColour;
uniform float pr_table[16];  // the dimension's light level to brightness
uniform float pr_darkness;   // sky light lost to the night, as the game lit the vertices
uniform float pr_night;      // the same as it is to be seen
uniform vec3 pr_skyTint;
uniform vec3 pr_sunDir;
uniform float pr_sunStrength;
uniform vec4 pr_shadow;      // strength, rays, softness, distance
uniform vec4 pr_pixels;      // light and shadow texels per block
uniform vec4 pr_flags;       // coloured light, water strength, portal, seconds
uniform int pr_dynCount;
uniform vec4 pr_dynPos[16];  // from the render origin, and the level
uniform vec4 pr_dynColour[16];
uniform int pr_boxCount;
uniform vec4 pr_boxMin[24];
uniform vec4 pr_boxMax[24];

in vec4 v_colour;
in vec2 v_uv;
in vec3 v_rel;
in float v_dist;
out vec4 fragColour;

const vec3 VOLUME = vec3(256.0, 128.0, 256.0);

float bright(float level) {
    level = clamp(level, 0.0, 15.0);
    int low = int(floor(level));
    int high = int(min(float(low) + 1.0, 15.0));
    return mix(pr_table[low], pr_table[high], level - float(low));
}

// the middle of the texel a point lies in, leaving the coordinate along the face's normal alone
vec3 pixelate(vec3 p, vec3 n, float pixels) {
    if (pixels < 1.0) return p;
    vec3 q = (floor(p * pixels) + 0.5) / pixels;
    return mix(q, p, abs(n));
}

// how much light gets from a point towards a direction: a walk through the blocks on the way
float march(vec3 start, vec3 dir, float reach) {
    vec3 cell = floor(start);
    vec3 way = sign(dir);
    vec3 inv = 1.0 / max(abs(dir), vec3(1e-4));
    vec3 next = (way * (cell - start) + way * 0.5 + 0.5) * inv;
    float t = 0.0;
    float through = 1.0;
    for (int i = 0; i < 160; i++) {
        float leave = min(next.x, min(next.y, next.z));
        float code = texture(pr_occupancy, (cell + 0.5) / VOLUME).r * 255.0;
        if (code > 230.0) return 0.0;
        if (code > 180.0) {
            // a half block fills only the lower half of its cell
            if (min(start.y + dir.y * t, start.y + dir.y * leave) - cell.y < 0.5) return 0.0;
        } else if (code > 120.0) {
            through *= 0.65;
        } else if (code > 20.0) {
            through *= 0.93;
        }
        if (next.x <= leave) { next.x += inv.x; cell.x += way.x; }
        else if (next.y <= leave) { next.y += inv.y; cell.y += way.y; }
        else { next.z += inv.z; cell.z += way.z; }
        t = leave;
        if (t > reach || cell.y >= 128.0 || cell.y < 0.0 || through < 0.05) break;
    }
    return through < 0.05 ? 0.0 : through;
}

// entities between the point and the light
float boxes(vec3 start, vec3 dir) {
    vec3 inv = 1.0 / (dir + vec3(1e-5));
    float through = 1.0;
    for (int i = 0; i < pr_boxCount; i++) {
        vec3 a = (pr_boxMin[i].xyz - start) * inv;
        vec3 b = (pr_boxMax[i].xyz - start) * inv;
        vec3 lo = min(a, b), hi = max(a, b);
        float near = max(lo.x, max(lo.y, lo.z));
        float far = min(hi.x, min(hi.y, hi.z));
        if (far > near && near > 0.0 && near < 24.0) through *= 0.25;
    }
    return through;
}

float sunlight(vec3 p, vec3 rel) {
    int rays = int(pr_shadow.y);
    // the sun goes over in the Y-Z plane, so X is always square to it
    vec3 side = vec3(1.0, 0.0, 0.0);
    vec3 up = cross(side, pr_sunDir);
    float sum = 0.0;
    for (int i = 0; i < rays; i++) {
        float angle = 0.7853982 + 6.2831853 * float(i) / float(rays);
        float spread = rays > 1 ? pr_shadow.z : 0.0;
        vec3 dir = normalize(pr_sunDir + (side * cos(angle) + up * sin(angle)) * spread);
        float seen = march(p, dir, pr_shadow.w);
        if (seen > 0.0 && pr_boxCount > 0) seen *= boxes(rel, dir);
        sum += seen;
        // well clear or well covered: one ray has said enough
        if (i == 0 && rays > 2 && seen >= 1.0 && march(p, normalize(pr_sunDir - side * spread), pr_shadow.w) >= 1.0) return 1.0;
    }
    return sum / float(rays);
}

vec3 waveNormal(vec2 p, float time) {
    vec2 slope = vec2(0.0);
    for (int i = 0; i < 6; i++) {
        float a = 2.4 * float(i) + 0.5;
        vec2 dir = vec2(cos(a), sin(a));
        float k = 0.9 + 0.55 * float(i);
        float phase = dot(dir, p) * k + time * (1.1 + 0.25 * float(i));
        slope += dir * cos(phase) * (0.09 / k);
    }
    return normalize(vec3(-slope.x, 1.0, -slope.y));
}

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

void main() {
    vec4 base = texture(u_atlas, v_uv);
    vec4 colour = base * v_colour;
    vec2 tile = floor(v_uv * 16.0);
    int index = int(tile.x) + int(tile.y) * 16;
    bool water = index == 205 || index == 206 || index == 221 || index == 222 || index == 223;
    bool lava = index == 237 || index == 238 || index == 253 || index == 254 || index == 255;

    vec3 n = normalize(cross(dFdx(v_rel), dFdy(v_rel)));
    if (dot(n, v_rel - pr_eye) > 0.0) n = -n;
    vec3 an = abs(n);
    if (max(an.x, max(an.y, an.z)) > 0.9) n = step(vec3(0.9), an) * sign(n);

    vec3 p = v_rel + pr_origin;
    // past the volume's edge the game's own light stays
    float inside = 1.0 - smoothstep(96.0, 108.0, max(abs(v_rel.x - pr_eye.x), abs(v_rel.z - pr_eye.z)));

    if (lava) {
        colour.rgb = mix(colour.rgb, base.rgb * 1.12, inside);
    } else if (inside > 0.0) {
        vec3 lit = pixelate(p, n, pr_pixels.x);
        vec3 at = (lit + n * 0.5) / VOLUME;
        vec2 game = texture(pr_levels, at).rg * 15.0;
        float sky = max(game.x - pr_darkness, 0.0);
        float vanilla = max(bright(max(sky, game.y)), 0.04);

        vec3 blockLight = vec3(bright(game.y));
        if (pr_flags.x > 0.5) {
            vec4 c = texture(pr_colour, at);
            if (c.a > 0.01) {
                float level = c.a * 15.0;
                vec3 hue = c.rgb / c.a;
                float share = clamp(level / max(game.y, 0.001), 0.0, 1.0);
                blockLight = max(blockLight * mix(vec3(1.0), hue, share), bright(level) * hue);
            }
        }
        vec3 near = lit - pr_origin;
        for (int i = 0; i < pr_dynCount; i++) {
            vec3 to = pr_dynPos[i].xyz - near;
            float level = pr_dynPos[i].w - length(to);
            if (level <= 0.0) continue;
            float facing = clamp(dot(n, normalize(to)) * 0.7 + 0.55, 0.0, 1.0);
            blockLight = max(blockLight, bright(level) * facing * pr_dynColour[i].rgb);
        }

        vec3 skyLight = vec3(bright(max(game.x - pr_night, 0.0))) * pr_skyTint;
        if (pr_sunStrength > 0.0 && game.x > 0.5 && pr_shadow.x > 0.0) {
            vec3 sp = pixelate(p, n, pr_pixels.y);
            float facing = dot(n, pr_sunDir);
            // a face turned from the light is in shade already, the game darkens sides as it is
            float seen = facing <= 0.02 ? 0.4 : sunlight(sp + n * 0.02, sp + n * 0.02 - pr_origin);
            float fade = 1.0 - smoothstep(pr_shadow.w * 1.5, pr_shadow.w * 2.0, v_dist);
            skyLight *= 1.0 - pr_shadow.x * pr_sunStrength * (1.0 - seen) * smoothstep(0.0, 13.0, game.x) * fade;
        }

        vec3 factor = max(skyLight, blockLight) / vanilla;
        colour.rgb *= mix(vec3(1.0), factor, inside);

        if (water && pr_flags.y > 0.0 && n.y > 0.8) {
            vec3 wave = waveNormal(p.xz, pr_flags.w);
            vec3 view = normalize(v_rel - pr_eye);
            vec3 reflected = reflect(view, wave);
            reflected.y = abs(reflected.y);
            float open = game.x / 15.0;
            vec3 above = mix(pr_fogColour, pr_skyColour, clamp(reflected.y * 1.6, 0.0, 1.0)) * open;
            float fresnel = 0.03 + 0.97 * pow(1.0 - max(dot(-view, wave), 0.0), 5.0);
            float glint = pow(max(dot(reflected, pr_sunDir), 0.0), 350.0) * pr_sunStrength * open;
            colour.rgb *= 1.0 + (wave.x + wave.z) * pr_flags.y * 0.6;
            colour.rgb = mix(colour.rgb, above, clamp(fresnel * pr_flags.y * 2.0, 0.0, 1.0));
            colour.rgb += glint * pr_flags.y * 2.5 * vec3(1.0, 0.95, 0.8);
            colour.a = mix(colour.a, 1.0, clamp(fresnel * pr_flags.y * 2.0, 0.0, 1.0));
        }
    }

    // the nether portal: two slow swirls through each other, with a bright rim
    if (index == 14 && pr_flags.z > 0.5) {
        vec2 q = vec2(p.x + p.z, p.y) * 1.6;
        float t = pr_flags.w;
        float a = noise(q + vec2(sin(t * 0.4 + q.y), cos(t * 0.3 + q.x)) * 1.5 + t * 0.15);
        float b = noise(q * 2.3 - vec2(t * 0.35, t * 0.22) + a * 2.0);
        vec3 deep = vec3(0.12, 0.02, 0.22), mid = vec3(0.45, 0.10, 0.75), light = vec3(0.85, 0.55, 1.0);
        vec3 c = mix(deep, mid, smoothstep(0.25, 0.7, a));
        c = mix(c, light, smoothstep(0.55, 0.95, b));
        colour = vec4(c, 0.82);
    }

    float fog = pr_fog.w > 0.5 ? exp(-pr_fog.z * v_dist) : (pr_fog.y - v_dist) / max(pr_fog.y - pr_fog.x, 0.001);
    colour.rgb = mix(pr_fogColour, colour.rgb, clamp(fog, 0.0, 1.0));
    fragColour = colour;
}
