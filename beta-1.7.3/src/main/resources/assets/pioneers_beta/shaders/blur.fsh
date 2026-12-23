#version 130
// a nine tap tent, for going down and back up the bloom sizes
in vec2 uv;
uniform sampler2D u_Source;
uniform vec2 u_Texel;
out vec4 fragColor;

void main() {
    vec3 c = texture(u_Source, uv).rgb * 4.0;
    c += (texture(u_Source, uv + vec2(u_Texel.x, 0.0)).rgb + texture(u_Source, uv - vec2(u_Texel.x, 0.0)).rgb
        + texture(u_Source, uv + vec2(0.0, u_Texel.y)).rgb + texture(u_Source, uv - vec2(0.0, u_Texel.y)).rgb) * 2.0;
    c += texture(u_Source, uv + u_Texel).rgb + texture(u_Source, uv - u_Texel).rgb
        + texture(u_Source, uv + vec2(u_Texel.x, -u_Texel.y)).rgb + texture(u_Source, uv - vec2(u_Texel.x, -u_Texel.y)).rgb;
    fragColor = vec4(c / 16.0, 1.0);
}
