#version 150
// Stands in for minecraft:rendertype_end_portal (end portals and gateways).
in vec3 Position;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat3 u_ViewToWorld;
out vec3 pr_ray; // from the camera to this point, in world axes

void main() {
    vec4 view = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * view;
    pr_ray = u_ViewToWorld * view.xyz;
}
