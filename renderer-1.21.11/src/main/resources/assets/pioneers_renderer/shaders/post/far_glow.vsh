#version 330 core
// A soft disc of light for each far patch of crying obsidian, always facing the camera. No vertex data.
uniform mat4 u_Projection;
uniform mat3 u_View;           // world to view, rotation only
uniform vec4 u_Glows[192];     // xyz: centre relative to the camera, w: radius in blocks
uniform vec4 u_Fade[48];       // strength of each, four to a vector
uniform vec2 u_Size;           // the picture, in pixels
out vec2 v_corner;
out float v_distance;
out float v_radius;
out float v_alpha;

const vec2 CORNERS[6] = vec2[](vec2(-1, -1), vec2(1, -1), vec2(1, 1), vec2(-1, -1), vec2(1, 1), vec2(-1, 1));

void main() {
    int quad = gl_VertexID / 6;
    vec2 at = CORNERS[gl_VertexID % 6];
    vec4 glow = u_Glows[quad];
    vec4 clip = u_Projection * vec4(u_View * glow.xyz, 1.0);
    v_corner = at;
    v_distance = length(glow.xyz);
    v_radius = glow.w;
    v_alpha = u_Fade[quad / 4][quad % 4];
    if (clip.w <= 0.1) {
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        return;
    }
    // never smaller than a few pixels, so it can still be seen from very far away
    float height = max(glow.w * u_Projection[1][1] / clip.w, 14.0 / u_Size.y);
    vec2 reach = vec2(height * u_Size.y / u_Size.x, height);
    gl_Position = vec4(clip.xy + at * reach * clip.w, 0.0, clip.w);
}
