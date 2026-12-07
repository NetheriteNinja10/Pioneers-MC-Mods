// Coloured block light. The volumes are written by the Java side (color/StaticVolume, DynamicVolume):
// rgb is colour * brightness and a is brightness, so rgb / a is the colour even after filtering.

uniform ivec4 pr_mode;        // x: on, z: first person hand
uniform sampler3D pr_static;
uniform sampler3D pr_dynamic;
uniform vec3 pr_staticOffset;
uniform vec3 pr_dynamicOffset;
uniform vec4 pr_range;        // horizontal fade start/end, vertical fade start/end (blocks from the camera)
uniform float pr_strength;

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

uniform sampler2D pr_castTex; // entity shadow casters, see color/Casters: a count, then per entity two bounds texels and per part two box texels
uniform int pr_casterCount;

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
    vec3 inv = 1.0 / (dir + vec3(1e-6));
    for (int i = 0; i < pr_casterCount; i++) {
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

// How much of the light along a ray from origin survives, and how close it came to blockers.
// The ray strides through open air by the distance field and crosses empty 16 block sections in one step; blocks it
// enters are looked up exactly. Passing a block closer than the cone (spread times the distance travelled) dims the
// light smoothly, so shadow edges fade out and grow softer the further the blocker is, while contact stays sharp.
vec3 pr_trace(vec3 origin, vec3 dir, float maxDist) {
    vec3 transmit = pr_casterTransmit(origin, dir, maxDist);
    vec3 size = vec3(textureSize(pr_shade, 0));
    vec3 slabSize = size * 0.0625;
    vec3 inv = 1.0 / mix(min(dir, vec3(-1e-6)), max(dir, vec3(1e-6)), step(0.0, dir));
    float spread = pr_shadowSoft.x;
    float soft = 1.0;
    // the block the ray starts in is the surface's own air: begin at the next one
    float t = pr_leave(origin + pr_staticOffset, dir, inv, 1.0) + 0.002;
    for (int i = 0; i < 80; i++) {
        if (t > maxDist) break;
        vec3 rel = origin + dir * t;
        // past what the volume holds, everything counts as open sky
        if (abs(rel.y) > pr_range.w || max(abs(rel.x), abs(rel.z)) > pr_range.y) break;
        vec3 q = rel + pr_staticOffset;
        if (texelFetch(pr_slab, ivec3(mod(floor(q * 0.0625), slabSize)), 0).r == 0.0) {
            t += pr_leave(q, dir, inv, 16.0) + 0.002;
            continue;
        }
        ivec3 at = ivec3(mod(floor(q), size));
        float blocked = texelFetch(pr_shade, at, 0).r;
        if (blocked > 0.0) {
            if (blocked > 0.02) transmit *= 1.0 - blocked;
            else transmit *= texelFetch(pr_filter, at, 0).rgb;
            if (max(transmit.r, max(transmit.g, transmit.b)) < 0.04) return vec3(0.0);
            t += pr_leave(q, dir, inv, 1.0) + 0.002;
            continue;
        }
        float n = 6.0 - texture(pr_dist, q / size).r * (255.0 / 42.0);
        if (spread > 0.0) soft = min(soft, (n - 0.5) / (spread * t));
        t += max((n - 1.0) * 0.9, 0.3);
    }
    return transmit * smoothstep(0.0, 1.0, clamp(soft, 0.0, 1.0));
}

float pr_noise(vec2 seed) {
    return fract(52.9829189 * fract(dot(seed, vec2(0.06711056, 0.00583715))));
}

uniform vec4 pr_shadowStyle;  // x: shadow texels per block (0 = smooth), y: edge softness exponent, z/w: fade start/end distance
// How much of the main light reaches p (relative to the camera) on a surface facing normal: 0 shadowed, 1 lit.
// With shadow texels on, the sample point snaps to a grid on the surface (the grid lines up with block edges), so
// shadows get blocky pixel edges and stay put as the camera moves. The penumbra comes from one ray whose direction
// is turned by a little per texel; every texel is different, so edges dither into the lit side.
vec3 pr_sunVisibility(vec3 p, vec3 normal, vec2 seed, bool solid) {
    vec3 light = normalize(pr_sunDir.xyz);
    float ndl = dot(normal, light);
    // a block face turned away from the light is in its own block's shadow
    if (solid && ndl <= 0.0) return vec3(0.0);
    // faces turned from the light are only partly shadowed: vanilla already shades them by direction
    float facing = mix(0.55, 1.0, smoothstep(-0.25, 0.2, ndl));
    float res = pr_shadowStyle.x;
    if (res > 0.5) {
        vec3 w = p + pr_staticOffset;
        vec3 along = step(abs(normal), vec3(0.5));
        vec3 snapped = (floor(w * res) + 0.5) / res;
        p += (snapped - w) * along;
        seed = snapped.xz * 131.0 + snapped.y * 17.0;
    }
    // push the start off the surface, more at grazing angles where self shadowing (acne) is worst
    vec3 origin = p + normal * (0.03 + 0.07 * (1.0 - clamp(ndl, 0.0, 1.0)));
    int rays = max(pr_shadowRays, 1);
    if (rays == 1) return facing * pr_trace(origin, light, pr_sunDir.w);
    vec3 a = normalize(cross(light, abs(light.y) < 0.99 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0)));
    vec3 b = cross(light, a);
    float turn = pr_noise(seed);
    float spread = pr_shadowSoft.x;
    vec3 lit = vec3(0.0);
    for (int r = 0; r < rays; r++) {
        float angle = 6.2831853 * fract(turn + float(r) * 0.61803399);
        float radius = max(spread, 0.02) * sqrt((float(r) + 0.5) / float(rays));
        vec3 dir = normalize(light + (a * cos(angle) + b * sin(angle)) * radius);
        lit += pr_trace(origin, dir, pr_sunDir.w);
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

// Sky light scale for a surface: tint, darkened where the main light is blocked. skyLevel is 0..1.
vec3 pr_skyScale(vec3 p, vec3 normal, float skyLevel, vec2 seed, bool solid) {
    vec3 scale = pr_skyTint.rgb;
    if (pr_skyTint.a > 0.0 && skyLevel > 0.05) {
        // shadows fade out with distance, and cost nothing past it
        float fade = 1.0 - smoothstep(pr_shadowStyle.z, pr_shadowStyle.w, length(p));
        if (fade > 0.0) {
            vec3 visible = pr_sunVisibility(p, normal, seed, solid);
            // darkness grows faster than the covered fraction, so a block only just in shadow stays near its lit brightness
            vec3 dark = pow(clamp(1.0 - visible, 0.0, 1.0), vec3(pr_shadowStyle.y));
            scale *= 1.0 - pr_skyTint.a * skyLevel * dark * fade;
        }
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
    if (moving > 0.0) {
        uv2.x = max(uv2.x, int(moving * 15.0 + 0.5) * 16);
        full = texelFetch(map, uv2 / 16, 0);
    }
    vec3 zero = texelFetch(map, ivec2(0, uv2.y / 16), 0).rgb;
    vec3 n = hand ? pr_viewToWorld * normal : normal;
    vec3 skyScale = hand ? pr_skyTint.rgb : pr_skyScale(p, n, float(uv2.y) / 240.0, position.xy * 91.0 + position.z * 37.0, false);
    full.rgb = pr_combine(full.rgb, zero, tint, skyScale);
    return full;
}
