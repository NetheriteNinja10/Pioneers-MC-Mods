#version 130
in vec2 uv;
uniform sampler2D u_Source;
out vec4 fragColor;
void main() {
    fragColor = texture(u_Source, uv);
}
