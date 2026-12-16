#version 330 core
in vec2 v_corner;
in float v_distance;
in float v_radius;
in float v_alpha;
uniform sampler2D u_Depth;
uniform mat4 u_InvProjection;
uniform vec2 u_Size;
uniform float u_Day;
out vec4 fragColor;

void main() {
    float r2 = dot(v_corner, v_corner);
    if (r2 >= 1.0) discard;
    // hidden behind nearer things; the game's depth ends a little past its own terrain, the rest is checked beforehand
    float depth = texelFetch(u_Depth, ivec2(gl_FragCoord.xy), 0).r;
    if (depth < 0.99999) {
        vec4 view = u_InvProjection * vec4(gl_FragCoord.xy / u_Size * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
        if (length(view.xyz / view.w) < v_distance - v_radius - 2.0) discard;
    }
    float soft = exp(-r2 * 3.5) - exp(-3.5);
    float core = exp(-r2 * 18.0);
    vec3 light = (vec3(0.52, 0.16, 1.0) * soft + vec3(0.45, 0.30, 0.55) * core * (1.0 - 0.6 * u_Day)) * v_alpha;
    fragColor = vec4(light, clamp((soft + core) * v_alpha * u_Day, 0.0, 1.0));
}
