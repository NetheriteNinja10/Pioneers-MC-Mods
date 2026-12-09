#version 330 core
// FidelityFX Super Resolution 1.0, the edge adaptive spatial upsampling pass (EASU).
// FSR is Copyright (c) 2021 Advanced Micro Devices, Inc. (MIT licence, see NOTICE-FSR.txt in the jar). This is a
// GLSL 3.30 rewrite of the published algorithm that reads its twelve taps with texelFetch instead of gather.
in vec2 uv;
uniform sampler2D u_Source;
// xy: input size / output size, zw: input size in pixels
uniform vec4 u_Scale;
out vec4 fragColor;

vec3 fetchTap(ivec2 p) {
    return texelFetch(u_Source, clamp(p, ivec2(0), ivec2(u_Scale.zw) - 1), 0).rgb;
}

float lumaOf(vec3 c) {
    return c.b * 0.5 + (c.r * 0.5 + c.g);
}

float rcpLo(float x) {
    return 1.0 / max(x, 1.0e-20);
}

// Filtering for one tap: rotate by the edge direction, stretch, and weigh by an approximation of lanczos2.
void tap(inout vec3 accum, inout float weight, vec2 off, vec2 dir, vec2 len, float lob, float clp, vec3 c) {
    vec2 v = vec2(off.x * dir.x + off.y * dir.y, off.x * -dir.y + off.y * dir.x);
    v *= len;
    float d2 = min(v.x * v.x + v.y * v.y, clp);
    float wB = 2.0 / 5.0 * d2 - 1.0;
    float wA = lob * d2 - 1.0;
    wB *= wB;
    wA *= wA;
    wB = 25.0 / 16.0 * wB - (25.0 / 16.0 - 1.0);
    float w = wB * wA;
    accum += c * w;
    weight += w;
}

// Accumulates the edge direction and how much of an edge there is, for one of the four nearest pixels.
//    a
//  b c d
//    e
void edgeOf(inout vec2 dir, inout float len, float w, float lA, float lB, float lC, float lD, float lE) {
    float lenX = max(abs(lD - lC), abs(lC - lB));
    float dirX = lD - lB;
    dir.x += dirX * w;
    lenX = clamp(abs(dirX) * rcpLo(lenX), 0.0, 1.0);
    lenX *= lenX;
    len += lenX * w;
    float lenY = max(abs(lE - lC), abs(lC - lA));
    float dirY = lE - lA;
    dir.y += dirY * w;
    lenY = clamp(abs(dirY) * rcpLo(lenY), 0.0, 1.0);
    lenY *= lenY;
    len += lenY * w;
}

void main() {
    ivec2 ip = ivec2(gl_FragCoord.xy);
    // the position of the nearest pixel 'f' in the input, and how far the output pixel lies past it
    vec2 pp = vec2(ip) * u_Scale.xy + (0.5 * u_Scale.xy - 0.5);
    vec2 fp = floor(pp);
    pp -= fp;
    ivec2 q = ivec2(fp);

    //    b c
    //  e f g h
    //  i j k l
    //    n o
    vec3 b = fetchTap(q + ivec2(0, -1)), c = fetchTap(q + ivec2(1, -1));
    vec3 e = fetchTap(q + ivec2(-1, 0)), f = fetchTap(q), g = fetchTap(q + ivec2(1, 0)), h = fetchTap(q + ivec2(2, 0));
    vec3 i = fetchTap(q + ivec2(-1, 1)), j = fetchTap(q + ivec2(0, 1)), k = fetchTap(q + ivec2(1, 1)), l = fetchTap(q + ivec2(2, 1));
    vec3 n = fetchTap(q + ivec2(0, 2)), o = fetchTap(q + ivec2(1, 2));

    float bL = lumaOf(b), cL = lumaOf(c), eL = lumaOf(e), fL = lumaOf(f), gL = lumaOf(g), hL = lumaOf(h);
    float iL = lumaOf(i), jL = lumaOf(j), kL = lumaOf(k), lL = lumaOf(l), nL = lumaOf(n), oL = lumaOf(o);

    vec2 dir = vec2(0.0);
    float len = 0.0;
    edgeOf(dir, len, (1.0 - pp.x) * (1.0 - pp.y), bL, eL, fL, gL, jL);
    edgeOf(dir, len, pp.x * (1.0 - pp.y), cL, fL, gL, hL, kL);
    edgeOf(dir, len, (1.0 - pp.x) * pp.y, fL, iL, jL, kL, nL);
    edgeOf(dir, len, pp.x * pp.y, gL, jL, kL, lL, oL);

    // normalise the direction, with a fallback for flat areas
    vec2 dir2 = dir * dir;
    float dirR = dir2.x + dir2.y;
    bool zro = dirR < 1.0 / 32768.0;
    dirR = inversesqrt(max(dirR, 1.0e-20));
    dirR = zro ? 1.0 : dirR;
    dir.x = zro ? 1.0 : dir.x;
    dir *= dirR;

    len = len * 0.5;
    len *= len;
    // stretch the kernel: 1 along an axis, sqrt(2) on a diagonal
    float stretch = (dir.x * dir.x + dir.y * dir.y) * rcpLo(max(abs(dir.x), abs(dir.y)));
    vec2 len2 = vec2(1.0 + (stretch - 1.0) * len, 1.0 - 0.5 * len);
    // the window widens with the amount of edge
    float lob = 0.5 + ((1.0 / 4.0 - 0.04) - 0.5) * len;
    float clp = rcpLo(lob);

    // the four nearest pixels bound the result, which removes ringing
    vec3 min4 = min(min(min(j, k), f), g);
    vec3 max4 = max(max(max(j, k), f), g);

    vec3 accum = vec3(0.0);
    float weight = 0.0;
    tap(accum, weight, vec2(0.0, -1.0) - pp, dir, len2, lob, clp, b);
    tap(accum, weight, vec2(1.0, -1.0) - pp, dir, len2, lob, clp, c);
    tap(accum, weight, vec2(-1.0, 1.0) - pp, dir, len2, lob, clp, i);
    tap(accum, weight, vec2(0.0, 1.0) - pp, dir, len2, lob, clp, j);
    tap(accum, weight, vec2(0.0, 0.0) - pp, dir, len2, lob, clp, f);
    tap(accum, weight, vec2(-1.0, 0.0) - pp, dir, len2, lob, clp, e);
    tap(accum, weight, vec2(1.0, 1.0) - pp, dir, len2, lob, clp, k);
    tap(accum, weight, vec2(2.0, 1.0) - pp, dir, len2, lob, clp, l);
    tap(accum, weight, vec2(2.0, 0.0) - pp, dir, len2, lob, clp, h);
    tap(accum, weight, vec2(1.0, 0.0) - pp, dir, len2, lob, clp, g);
    tap(accum, weight, vec2(1.0, 2.0) - pp, dir, len2, lob, clp, o);
    tap(accum, weight, vec2(0.0, 2.0) - pp, dir, len2, lob, clp, n);

    vec3 pix = min(max4, max(min4, accum / max(weight, 1.0e-6)));
    fragColor = vec4(pix, 1.0);
}
