#version 330
// Stands in for minecraft:core/rendertype_end_portal (end portals and gateways).
in vec3 Position;
// the game's own uniform blocks, which are filled in before this file would be able to import them
layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
    mat4 TextureMat;
};
layout(std140) uniform Projection {
    mat4 ProjMat;
};
uniform mat3 u_ViewToWorld;
out vec3 pr_ray; // from the camera to this point, in world axes

void main() {
    vec4 view = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * view;
    pr_ray = u_ViewToWorld * view.xyz;
}
