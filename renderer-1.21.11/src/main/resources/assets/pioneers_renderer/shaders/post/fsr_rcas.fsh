#version 330 core
// FidelityFX Super Resolution 1.0, the robust contrast adaptive sharpening pass (RCAS).
// FSR is Copyright (c) 2021 Advanced Micro Devices, Inc. (MIT licence, see NOTICE-FSR.txt in the jar). This is a
// GLSL 3.30 rewrite of the published algorithm.
in vec2 uv;
uniform sampler2D u_Source;
// the sharpening amount: 1 is the strongest, each halving is one stop weaker
uniform float u_Sharp;
out vec4 fragColor;

const float LIMIT = 0.25 - 1.0 / 16.0;

vec3 fetchPixel(ivec2 p) {
    return texelFetch(u_Source, clamp(p, ivec2(0), textureSize(u_Source, 0) - 1), 0).rgb;
}

void main() {
    ivec2 sp = ivec2(gl_FragCoord.xy);
    //   b
    // d e f
    //   h
    vec3 b = fetchPixel(sp + ivec2(0, -1));
    vec3 d = fetchPixel(sp + ivec2(-1, 0));
    vec3 e = fetchPixel(sp);
    vec3 f = fetchPixel(sp + ivec2(1, 0));
    vec3 h = fetchPixel(sp + ivec2(0, 1));

    vec3 mn4 = min(min(min(b, d), f), h);
    vec3 mx4 = max(max(max(b, d), f), h);

    // how far the pixel can be pushed before it clips
    vec3 hitMin = min(mn4, e) / (4.0 * max(mx4, vec3(1.0e-6)));
    vec3 hitMax = (1.0 - max(mx4, e)) / min(4.0 * mn4 - 4.0, vec3(-1.0e-6));
    vec3 lobeRgb = max(-hitMin, hitMax);
    float lobe = max(-LIMIT, min(max(lobeRgb.r, max(lobeRgb.g, lobeRgb.b)), 0.0)) * u_Sharp;

    float rcpL = 1.0 / (4.0 * lobe + 1.0);
    vec3 pix = (lobe * b + lobe * d + lobe * h + lobe * f + e) * rcpL;
    fragColor = vec4(pix, 1.0);
}
