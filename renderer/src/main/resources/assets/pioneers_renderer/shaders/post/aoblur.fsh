#version 330 core
// Averages a 4x4 block of ao.fsh's result, leaving out samples at a different depth.
in vec2 uv;
uniform sampler2D u_Source;
out vec2 result;

void main() {
    ivec2 size = textureSize(u_Source, 0);
    ivec2 here = ivec2(gl_FragCoord.xy);
    float z0 = texelFetch(u_Source, here, 0).y;
    float sum = 0.0, weight = 0.0;
    for (int y = -2; y < 2; y++) {
        for (int x = -2; x < 2; x++) {
            vec2 s = texelFetch(u_Source, clamp(here + ivec2(x, y), ivec2(0), size - 1), 0).xy;
            float w = max(0.02, 1.0 - abs(s.y - z0) / (0.08 * z0 + 0.15));
            sum += s.x * w;
            weight += w;
        }
    }
    result = vec2(sum / weight, z0);
}
