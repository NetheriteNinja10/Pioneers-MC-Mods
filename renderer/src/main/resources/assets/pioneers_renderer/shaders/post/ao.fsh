#version 330 core
// Ambient occlusion from the depth buffer, at half resolution: eight taps on a ring that is turned differently in
// each pixel of a 4x4 block, so that aoblur.fsh, which averages exactly such a block, leaves no pattern behind.
in vec2 uv;
uniform sampler2D u_Depth;
uniform mat4 u_InvProj;
uniform vec2 u_Ao;          // x: radius in blocks, y: projection scale (m11)
uniform vec2 u_Aspect;      // x: width / height
out vec2 result;            // x: how open this point is, y: its view depth

vec3 viewPosition(vec2 coord, float depth) {
    vec4 v = u_InvProj * vec4(coord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    return v.xyz / v.w;
}

vec3 at(vec2 coord) {
    return viewPosition(coord, textureLod(u_Depth, coord, 0.0).r);
}

void main() {
    float depth = textureLod(u_Depth, uv, 0.0).r;
    if (depth >= 0.99999) {
        result = vec2(1.0, 10000.0);
        return;
    }
    vec3 p = viewPosition(uv, depth);
    float z0 = -p.z;
    float fade = 1.0 - smoothstep(24.0, 56.0, z0);
    if (fade <= 0.0) {
        result = vec2(1.0, z0);
        return;
    }
    // the surface normal from the neighbouring depths, taking the nearer side at an edge
    vec2 px = 1.0 / vec2(textureSize(u_Depth, 0));
    vec3 right = at(uv + vec2(px.x, 0.0)) - p, left = p - at(uv - vec2(px.x, 0.0));
    vec3 up = at(uv + vec2(0.0, px.y)) - p, down = p - at(uv - vec2(0.0, px.y));
    vec3 dx = abs(right.z) < abs(left.z) ? right : left;
    vec3 dy = abs(up.z) < abs(down.z) ? up : down;
    vec3 n = normalize(cross(dx, dy));
    if (dot(n, p) > 0.0) n = -n; // facing the camera
    float radiusUv = clamp(u_Ao.x * u_Ao.y * 0.5 / z0, 1.5 * px.y, 0.06);
    ivec2 tile = ivec2(gl_FragCoord.xy) & 3;
    const float ORDER[16] = float[16](0.0, 8.0, 2.0, 10.0, 12.0, 4.0, 14.0, 6.0, 3.0, 11.0, 1.0, 9.0, 15.0, 7.0, 13.0, 5.0);
    float angle = ORDER[tile.y * 4 + tile.x] / 16.0 * 0.7853982;
    float occ = 0.0;
    for (int i = 0; i < 8; i++) {
        float a = angle + float(i) * 0.7853982;
        float r = radiusUv * (0.35 + 0.65 * fract(float(i) * 0.618 + 0.3));
        vec2 tap = uv + vec2(cos(a) / u_Aspect.x, sin(a)) * r;
        float d = textureLod(u_Depth, tap, 0.0).r;
        if (d >= 0.99999) continue;
        vec3 v = viewPosition(tap, d) - p;
        // above the surface's own plane and close by: it blocks the sky
        occ += step(0.05 + 0.004 * z0, dot(n, v)) * (1.0 - smoothstep(u_Ao.x * 0.7, u_Ao.x * 1.6, length(v)));
    }
    result = vec2(1.0 - clamp(occ / 8.0 * 1.6, 0.0, 1.0) * fade, z0);
}
