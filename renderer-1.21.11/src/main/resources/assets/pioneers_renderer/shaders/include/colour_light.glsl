// Coloured block light. The volumes are written by the Java side (color/StaticVolume, DynamicVolume):
// rgb is colour * brightness and a is brightness, so rgb / a is the colour even after filtering.

uniform ivec4 pr_mode;        // x: on, z: first person hand
uniform sampler3D pr_static;
uniform sampler3D pr_dynamic;
uniform vec3 pr_staticOffset;
uniform vec3 pr_dynamicOffset;
uniform vec4 pr_range;        // horizontal fade start/end, vertical fade start/end (blocks from the camera)
uniform float pr_strength;
uniform int pr_stacking;       // light blocks strengthen each other: the fixed light can then be brighter than the game has it
float pr_fixedLevel = 0.0;     // brightness (0..1) of placed light blocks at the last point sampled

// p is relative to the camera. Returns rgb: colour of the light here, a: how much of it applies.
// moving: brightness (0..1) of moving lights at this point.
vec4 pr_sample(vec3 p, out float moving) {
    vec3 q = abs(p);
    float fade = (1.0 - smoothstep(pr_range.x, pr_range.y, max(q.x, q.z)))
            * (1.0 - smoothstep(pr_range.z, pr_range.w, q.y));
    vec4 fixedLight = vec4(0.0);
    if (fade > 0.0) {
        fixedLight = textureLod(pr_static, (p + pr_staticOffset) / vec3(textureSize(pr_static, 0)), 0.0);
    }
    vec4 carried = textureLod(pr_dynamic, (p + pr_dynamicOffset) / vec3(textureSize(pr_dynamic, 0)), 0.0);
    moving = carried.a;
    pr_fixedLevel = fixedLight.a * fade;
    vec4 both = max(fixedLight, carried);
    if (both.a < 0.001) return vec4(1.0, 1.0, 1.0, 0.0);
    float weight = max(clamp(fixedLight.a * 64.0, 0.0, 1.0) * fade, clamp(carried.a * 64.0, 0.0, 1.0));
    return vec4(clamp(both.rgb / both.a, 0.0, 1.0), weight * pr_strength);
}

// Sky: pr_skyTint.rgb multiplies the sky part of the light map, .a is how strongly shadows darken it (0 = off).
// pr_sunDir.xyz points at the main light (sun or moon), .w is how far a shadow ray travels in blocks.
uniform sampler3D pr_filter;  // per block: glass tint (rgb), only read where pr_shade marks glass
uniform sampler3D pr_shade;   // per block: how much of the light it stops, 0..1
uniform vec4 pr_skyTint;
uniform vec4 pr_sunDir;
uniform int pr_shadowRays;

uniform sampler2D pr_castTex; // entity shadow casters, see color/Casters: row 0 boxes, rows 1.. a grid of entity bits
uniform int pr_casterCount;
uniform vec4 pr_casterU;      // a point's grid cell: dot(p, xyz) + w
uniform vec4 pr_casterV;
bool pr_nearCaster = false;   // the last ray started somewhere an entity could be in its way

// Slab test of a ray against a box: x is the distance to enter, y the distance to leave.
vec2 pr_boxSpan(vec3 lo, vec3 hi, vec3 origin, vec3 inv) {
    vec3 t0 = (lo - origin) * inv;
    vec3 t1 = (hi - origin) * inv;
    vec3 a = min(t0, t1), b = max(t0, t1);
    return vec2(max(max(a.x, a.y), a.z), min(min(b.x, b.y), b.z));
}

// How much of a ray survives the entities it passes through: each entity whose model it crosses lets 30% through.
vec3 pr_casterTransmit(vec3 origin, vec3 dir, float maxDist) {
    vec3 transmit = vec3(1.0);
    if (pr_casterCount == 0) return transmit;
    vec2 cell = vec2(dot(origin, pr_casterU.xyz) + pr_casterU.w, dot(origin, pr_casterV.xyz) + pr_casterV.w);
    if (cell.x < 0.0 || cell.y < 0.0 || cell.x >= 64.0 || cell.y >= 64.0) return transmit;
    vec2 halves = texelFetch(pr_castTex, ivec2(cell) + ivec2(0, 1), 0).rg;
    uint bits = uint(halves.x) | (uint(halves.y) << 16);
    if (bits == 0u) return transmit;
    pr_nearCaster = true;
    vec3 inv = 1.0 / (dir + vec3(1e-6));
    for (int i = 0; bits != 0u; i++, bits >>= 1) {
        if ((bits & 1u) == 0u) continue;
        vec4 lo = texelFetch(pr_castTex, ivec2(1 + i * 2, 0), 0);
        vec4 hi = texelFetch(pr_castTex, ivec2(2 + i * 2, 0), 0);
        vec2 span = pr_boxSpan(lo.xyz, hi.xyz, origin, inv);
        if (span.y < 0.03 || span.x > span.y || span.x > maxDist) continue;
        int first = int(lo.w + 0.5), parts = int(hi.w + 0.5);
        bool covered = false;
        for (int j = 0; j < parts && !covered; j++) {
            vec3 a = texelFetch(pr_castTex, ivec2(first + j * 2, 0), 0).xyz;
            vec3 b = texelFetch(pr_castTex, ivec2(first + j * 2 + 1, 0), 0).xyz;
            vec2 hit = pr_boxSpan(a, b, origin, inv);
            // starting inside a part (the entity's own surface) does not shade it
            covered = hit.x > 0.03 && hit.x < hit.y && hit.x < maxDist;
        }
        if (covered) transmit *= 0.3;
    }
    return transmit;
}

uniform sampler3D pr_dist;    // (reach - distance to the nearest shade casting block, in blocks) * 42 / 255, filtered
uniform sampler3D pr_slab;    // 255 per 16 block section where pr_shade holds anything
uniform vec4 pr_shadowSoft;   // x: penumbra spread (tangent of the cone half angle)

// Distance along dir from q to the wall of the aligned cube of the given size that holds q.
float pr_leave(vec3 q, vec3 dir, vec3 inv, float size) {
    vec3 wall = (floor(q / size) + step(0.0, dir)) * size;
    vec3 t = (wall - q) * inv;
    return min(t.x, min(t.y, t.z));
}

// A plant is two crossed planes with blades of uneven height: how much of a ray through its block gets past them.
float pr_plantPass(vec3 q, vec3 dir, float code) {
    vec3 cell = floor(q);
    vec3 o = q - cell;
    float tall = code < 0.262 ? 0.8 : code < 0.286 ? 1.0 : 0.75;
    float through = 1.0;
    for (int plane = 0; plane < 2; plane++) {
        float denom = plane == 0 ? dir.x - dir.z : dir.x + dir.z;
        if (abs(denom) < 1e-4) continue;
        float t = (plane == 0 ? o.z - o.x : 1.0 - o.x - o.z) / denom;
        if (t < 0.01) continue;
        vec3 hit = o + dir * t;
        if (hit.x < 0.08 || hit.x > 0.92 || hit.z < 0.08 || hit.z > 0.92 || hit.y < 0.0 || hit.y > tall) continue;
        float blade = fract(sin(dot(vec3(floor(hit.x * 16.0), cell.x + float(plane) * 17.0, cell.z), vec3(12.99, 78.23, 37.72))) * 43758.55);
        if (hit.y < tall * (0.3 + 0.7 * blade)) through *= 0.4;
    }
    return through;
}

bool pr_isPlant(float code) {
    return code > 0.24 && code < 0.31;
}

// How much of the light along a ray from origin survives. origin sits "lift" blocks off the receiving surface and the
// ray climbs "rise" blocks per block travelled away from it. clear comes back as the narrowest miss, in cone radii.
//
// Hits are exact: near blocks the ray walks cell by cell, so no corner is stepped over, and it strides by the
// distance field only where that cannot pass a blocker. The soft edge comes from how closely the ray misses blocks,
// measured where it crosses cell walls (points that move smoothly with the surface point, so no seams). The cone is
// never wider than the ray's height over its own surface: a flat floor cannot shade itself. In an inside corner the
// blended distance field reads the two surfaces' distances multiplied together, far too near, and a ray running along
// the corner printed a dark wedge wherever it crossed a cell wall (every block of a stair). room is the gap to the wall
// beside the point, whose share is divided out again.
vec3 pr_trace(vec3 origin, vec3 dir, float maxDist, float lift, float rise, float room, out float clear) {
    vec3 transmit = pr_casterTransmit(origin, dir, maxDist);
    vec3 size = vec3(textureSize(pr_shade, 0));
    vec3 slabSize = size * 0.0625;
    vec3 inv = 1.0 / mix(min(dir, vec3(-1e-6)), max(dir, vec3(1e-6)), step(0.0, dir));
    float spread = pr_shadowSoft.x;
    clear = 4.0;
    // distance field distances are the largest of the three axis distances: a slanted ray covers more than that
    float stretch = 1.0 / max(abs(dir.x), max(abs(dir.y), abs(dir.z)));
    bool soft = spread > 0.0;
    bool passed = false; // just left a partial blocker: its own wall is not a near miss
    // a plant standing on the lit surface shades it from inside the very first block
    vec3 first = origin + pr_staticOffset;
    float standing = texelFetch(pr_shade, ivec3(mod(floor(first), size)), 0).r;
    if (pr_isPlant(standing) && fract(first.y) < 0.12) transmit *= pr_plantPass(first, dir, standing);
    // the block the ray starts in is the surface's own air: begin at the next one
    float t = pr_leave(origin + pr_staticOffset, dir, inv, 1.0) + 0.002;
    for (int i = 0; i < 112; i++) {
        if (t > maxDist) break;
        vec3 rel = origin + dir * t;
        // past what the volume holds, everything counts as open sky
        if (abs(rel.y) > pr_range.w || max(abs(rel.x), abs(rel.z)) > pr_range.y) break;
        vec3 q = rel + pr_staticOffset;
        ivec3 at = ivec3(mod(floor(q), size));
        float blocked = texelFetch(pr_shade, at, 0).r;
        if (blocked > 0.0) {
            if (pr_isPlant(blocked)) transmit *= pr_plantPass(q, dir, blocked);
            else if (blocked > 0.02) transmit *= 1.0 - blocked;
            else transmit *= texelFetch(pr_filter, at, 0).rgb;
            if (max(transmit.r, max(transmit.g, transmit.b)) < 0.04) return vec3(0.0);
            passed = true;
            t += pr_leave(q, dir, inv, 1.0) + 0.002;
            continue;
        }
        float n = 6.0 - textureLod(pr_dist, q / size, 0.0).r * (255.0 / 42.0);
        // 6 means nothing within reach: cross an empty section in one stride
        if (n > 5.9 && texelFetch(pr_slab, ivec3(mod(floor(q * 0.0625), slabSize)), 0).r == 0.0) {
            passed = false;
            t += pr_leave(q, dir, inv, 16.0) + 0.002;
            continue;
        }
        // nearer than the receiving surface itself, so something else
        float height = lift + rise * t;
        float miss = n / min(room + 0.5, 1.0) - 0.5;
        if (soft && !passed && n < 5.9 && miss < height - 0.02) {
            float radius = min(min(spread * t, height), 5.0);
            clear = min(clear, miss / max(radius, 1e-3));
        }
        passed = false;
        t += max(pr_leave(q, dir, inv, 1.0) + 0.002, (n - 1.9) * stretch);
    }
    return transmit * smoothstep(0.0, 1.0, clamp(clear, 0.0, 1.0));
}


uniform vec4 pr_shadowStyle;  // x: shadow texels per block (0 = smooth), y: edge softness exponent, z/w: fade start/end distance
// How much of the main light reaches p (relative to the camera) on a surface facing normal: 0 shadowed, 1 lit.
// With shadow texels on, the sample point snaps to a grid on the surface (the grid lines up with block edges), so
// shadows get blocky pixel edges and stay put as the camera moves. Extra rays fan out around the light in fixed
// directions (no per pixel noise) and are only traced when the first one passed near something.
vec3 pr_sunVisibility(vec3 p, vec3 normal, int rays, bool solid) {
    vec3 light = normalize(pr_sunDir.xyz);
    float ndl = dot(normal, light);
    // a block face turned away from the light is in its own block's shadow; faces along the light are not turned away
    if (solid && ndl < -0.01) return vec3(0.0);
    // faces turned from the light are only partly shadowed: vanilla already shades them by direction
    float facing = mix(0.55, 1.0, smoothstep(-0.25, 0.2, ndl));
    float res = pr_shadowStyle.x;
    if (res > 0.5) {
        vec3 w = p + pr_staticOffset;
        vec3 along = step(abs(normal), vec3(0.5));
        vec3 snapped = (floor(w * res) + 0.5) / res;
        p += (snapped - w) * along;
    }
    // push the start off the surface, more at grazing angles where self shadowing (acne) is worst
    float lift = 0.03 + 0.07 * (1.0 - clamp(ndl, 0.0, 1.0));
    vec3 origin = p + normal * lift;
    // the gap to whatever stands beside the point, measured half a block out so its own surface does not count
    vec3 beside = (origin + normal * 0.5 + pr_staticOffset) / vec3(textureSize(pr_shade, 0));
    float room = max(5.5 - textureLod(pr_dist, beside, 0.0).r * (255.0 / 42.0), 0.0);
    float clear;
    if (rays <= 1) return facing * pr_trace(origin, light, pr_sunDir.w, lift, max(ndl, 0.0), room, clear);
    vec3 a = normalize(cross(light, abs(light.y) < 0.99 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0)));
    vec3 b = cross(light, a);
    float spread = max(pr_shadowSoft.x, 0.02);
    vec3 lit = vec3(0.0);
    for (int r = 0; r < rays; r++) {
        float angle = 0.7853982 + 6.2831853 * float(r) / float(rays);
        vec3 dir = normalize(light + (a * cos(angle) + b * sin(angle)) * spread * 0.5);
        vec3 seen = pr_trace(origin, dir, pr_sunDir.w, lift, max(dot(normal, dir), 0.0), room, clear);
        // well clear of everything by more than the rays are apart: the others would see the same open sky
        if (r == 0 && pr_shadowSoft.x > 0.0 && !pr_nearCaster && clear > 2.0 && seen.r + seen.g + seen.b > 2.99) return vec3(facing);
        lit += seen;
    }
    return facing * lit / float(rays);
}

// Block part of the light map in the light's own colour.
vec3 pr_blockColour(vec3 block, vec4 tint) {
    return mix(block, max(block.r, max(block.g, block.b)) * tint.rgb, tint.a);
}

// full: light map colour with block light, zero: the same with none, skyScale: sky tint with shadows applied.
vec3 pr_combine(vec3 full, vec3 zero, vec4 tint, vec3 skyScale) {
    return zero * skyScale + pr_blockColour(max(full - zero, vec3(0.0)), tint);
}

uniform vec4 pr_end;          // rgb: extra light on faces turned to the End's star, a: 1 in the End

uniform sampler2D pr_farMap;    // for each 4 block column, the height below which the main light is blocked
uniform sampler2D pr_farInfo;

// The same question far away, answered by one texel of the far shadow map (Voxy's terrain asks it the same way).
float pr_farBlocked(vec3 p, vec3 normal, bool solid) {
    vec4 camera = texelFetch(pr_farInfo, ivec2(0, 0), 0);   // map texel x, z, camera height, shadow strength
    if (camera.w <= 0.0) return 0.0;
    if (solid && dot(normal, pr_sunDir.xyz) < -0.01) return 1.0;
    vec3 q = p + normal * 3.0;
    if (max(abs(q.x), abs(q.z)) >= texelFetch(pr_farInfo, ivec2(1, 0), 0).w) return 0.0;
    float top = textureLod(pr_farMap, (camera.xy + q.xz * 0.25) / 2048.0, 0.0).r;
    return smoothstep(0.5, 3.5, top - (camera.z + p.y));
}

// How much the main light is blocked at a surface, per colour: 0 is open, 1 is fully shadowed.
vec3 pr_shadowDark(vec3 p, vec3 normal, int rays, bool solid) {
    // traced shadows fade out with distance and cost nothing past it, where the far shadow map takes over
    float fade = 1.0 - smoothstep(pr_shadowStyle.z, pr_shadowStyle.w, length(p));
    vec3 dark = vec3(0.0);
    if (fade > 0.0) {
        vec3 visible = pr_sunVisibility(p, normal, rays, solid);
        // darkness grows faster than the covered fraction, so a block only just in shadow stays near its lit brightness
        dark = pow(clamp(1.0 - visible, 0.0, 1.0), vec3(pr_shadowStyle.y)) * fade;
    }
    if (fade < 1.0) dark = max(dark, vec3(pr_farBlocked(p, normal, solid) * (1.0 - fade)));
    return dark;
}

// Sky light scale for a surface: tint, darkened where the main light is blocked. skyLevel is 0..1.
vec3 pr_skyScale(vec3 p, vec3 normal, float skyLevel, int rays, bool solid) {
    vec3 scale = pr_skyTint.rgb;
    if (pr_end.a > 0.5) {
        // the End has no sky light: its star lights what faces it, unless something is in the way
        float facing = max(dot(normal, pr_sunDir.xyz), 0.0);
        if (facing <= 0.0) return scale;
        vec3 dark = pr_skyTint.a > 0.0 ? pr_shadowDark(p, normal, rays, solid) : vec3(0.0);
        return scale + pr_end.rgb * facing * (1.0 - min(1.0, pr_skyTint.a * 1.8) * dark);
    }
    if (pr_skyTint.a > 0.0 && skyLevel > 0.05) {
        scale *= 1.0 - pr_skyTint.a * skyLevel * pr_shadowDark(p, normal, rays, solid);
    }
    return scale;
}

uniform mat3 pr_viewToWorld;  // first person hand: its geometry is in view space

// Replaces vanilla's light map fetch in entity, particle and item shaders. Vertex positions are relative to the camera.
vec4 pr_lightmap(sampler2D map, ivec2 uv2, vec3 position, vec3 normal) {
    vec4 full = texelFetch(map, uv2 / 16, 0);
    if (pr_mode.x == 0) return full;
    bool hand = pr_mode.z != 0;
    vec3 p = hand ? pr_viewToWorld * position : position;
    float moving;
    vec4 tint = pr_sample(p, moving);
    float brightest = pr_stacking != 0 ? max(moving, pr_fixedLevel) : moving;
    if (brightest > 0.0) {
        uv2.x = max(uv2.x, int(brightest * 15.0 + 0.5) * 16);
        full = texelFetch(map, uv2 / 16, 0);
    }
    vec3 zero = texelFetch(map, ivec2(0, uv2.y / 16), 0).rgb;
    vec3 n = hand ? pr_viewToWorld * normal : normal;
    vec3 skyScale = hand ? pr_skyTint.rgb + pr_end.rgb * 0.5 : pr_skyScale(p, n, float(uv2.y) / 240.0, 1, false); // per vertex: one ray
    full.rgb = pr_combine(full.rgb, zero, tint, skyScale);
    return full;
}
