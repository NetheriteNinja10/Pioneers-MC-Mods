#version 130
// beta's chunk display lists, with each vertex's place in the world passed on
uniform mat4 pr_viewInverse;
out vec4 v_colour;
out vec2 v_uv;
out vec3 v_rel;
out float v_dist;

void main() {
    vec4 eye = gl_ModelViewMatrix * gl_Vertex;
    v_rel = (pr_viewInverse * eye).xyz;
    v_colour = gl_Color;
    v_uv = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    v_dist = length(eye.xyz);
    gl_Position = gl_ProjectionMatrix * eye;
}
