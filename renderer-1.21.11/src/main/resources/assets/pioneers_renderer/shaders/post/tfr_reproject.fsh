#version 330 core
// Temporal frame reprojection: the last real picture seen from a view turned by u_Rot, resampled with a sharp
// (Catmull-Rom) filter so the in-between frames are not softer than the real ones.
in vec2 uv;
uniform sampler2D u_Source;
// the rotation that takes a direction in the new camera's space to the old camera's space
uniform mat3 u_Rot;
// the projection's scale: tan(fov / 2) is its inverse
uniform vec2 u_Proj;
out vec4 fragColor;

vec3 catmull(vec2 p) {
    vec2 size = vec2(textureSize(u_Source, 0));
    vec2 pos = p * size;
    vec2 center = floor(pos - 0.5) + 0.5;
    vec2 f = pos - center;
    vec2 w0 = f * (-0.5 + f * (1.0 - 0.5 * f));
    vec2 w1 = 1.0 + f * f * (-2.5 + 1.5 * f);
    vec2 w2 = f * (0.5 + f * (2.0 - 1.5 * f));
    vec2 w3 = f * f * (-0.5 + 0.5 * f);
    vec2 w12 = w1 + w2;
    vec2 tc0 = (center - 1.0) / size;
    vec2 tc12 = (center + w2 / w12) / size;
    vec2 tc3 = (center + 2.0) / size;
    vec3 c = texture(u_Source, vec2(tc0.x, tc0.y)).rgb * (w0.x * w0.y)
           + texture(u_Source, vec2(tc12.x, tc0.y)).rgb * (w12.x * w0.y)
           + texture(u_Source, vec2(tc3.x, tc0.y)).rgb * (w3.x * w0.y)
           + texture(u_Source, vec2(tc0.x, tc12.y)).rgb * (w0.x * w12.y)
           + texture(u_Source, vec2(tc12.x, tc12.y)).rgb * (w12.x * w12.y)
           + texture(u_Source, vec2(tc3.x, tc12.y)).rgb * (w3.x * w12.y)
           + texture(u_Source, vec2(tc0.x, tc3.y)).rgb * (w0.x * w3.y)
           + texture(u_Source, vec2(tc12.x, tc3.y)).rgb * (w12.x * w3.y)
           + texture(u_Source, vec2(tc3.x, tc3.y)).rgb * (w3.x * w3.y);
    return max(c, vec3(0.0));
}

void main() {
    vec2 n = uv * 2.0 - 1.0;
    vec3 dirNew = vec3(n.x / u_Proj.x, n.y / u_Proj.y, -1.0);
    vec3 dirOld = u_Rot * dirNew;
    // a view turned so far that the picture does not reach it: keep the middle
    float depth = max(-dirOld.z, 0.05);
    vec2 nOld = vec2(dirOld.x * u_Proj.x, dirOld.y * u_Proj.y) / depth;
    fragColor = vec4(catmull(nOld * 0.5 + 0.5), 1.0);
}
