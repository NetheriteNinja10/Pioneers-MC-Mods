#version 130
// the parts of the picture bright enough to glow, at half size
in vec2 uv;
uniform sampler2D u_Source;
uniform sampler2D u_Depth;
uniform vec2 u_Texel;
uniform float u_Threshold;
out vec4 fragColor;

void main() {
    vec3 c = vec3(0.0);
    for (int i = 0; i < 4; i++) {
        vec2 o = vec2((i & 1) == 0 ? -0.5 : 0.5, i < 2 ? -0.5 : 0.5) * u_Texel;
        c += texture(u_Source, uv + o).rgb;
    }
    c *= 0.25;
    float peak = max(c.r, max(c.g, c.b));
    // coloured light glows more than white surfaces do
    float colourful = peak - min(c.r, min(c.g, c.b));
    float keep = smoothstep(u_Threshold, 1.05, peak + colourful * 0.25) * (0.35 + colourful);
    // the open sky is bright all over: letting it all glow would wash the picture out
    if (texture(u_Depth, uv).r >= 0.99999) keep *= 0.12;
    fragColor = vec4(c * keep, 1.0);
}
