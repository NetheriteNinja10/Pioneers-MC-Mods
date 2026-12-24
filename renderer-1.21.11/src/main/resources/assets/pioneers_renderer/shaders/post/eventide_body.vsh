#version 330 core
// A square facing the camera around one of Eventide's stars or planets, big enough for its glow and rings.
uniform mat4 u_Projection;
uniform mat3 u_WorldToView;
uniform vec4 u_Body;     // centre from the camera, radius
uniform float u_Extent;  // half the square's side, in radii
out vec3 v_Point;        // on the square, in world directions from the camera

void main() {
    vec2 corner = vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1)) * 2.0 - 1.0;
    vec3 to = normalize(u_Body.xyz);
    vec3 side = normalize(cross(to, abs(to.y) < 0.99 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0)));
    vec3 up = cross(side, to);
    float need = u_Body.w * u_Extent, away = length(u_Body.xyz);
    if (need > 0.9 * away) {
        // so close that its glow or rings are all around: the whole screen
        vec4 seen = inverse(u_Projection) * vec4(corner, 0.5, 1.0);
        v_Point = (seen.xyz / seen.w) * u_WorldToView;
        gl_Position = vec4(corner, 0.0, 1.0);
        return;
    }
    // seen from nearby, the outline of a ball lies further out than its radius
    v_Point = u_Body.xyz + (side * corner.x + up * corner.y) * need / sqrt(1.0 - need * need / (away * away));
    // behind everything the world has; clipping by depth would cut off the distant ones
    vec4 at = u_Projection * vec4(u_WorldToView * v_Point, 1.0);
    gl_Position = vec4(at.xy, 0.0, at.w);
}
