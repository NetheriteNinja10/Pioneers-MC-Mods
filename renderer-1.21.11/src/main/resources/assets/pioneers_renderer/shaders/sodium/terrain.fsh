#version 330 core

#import <sodium:include/fog.glsl>
#import <sodium:include/chunk_material.glsl>
#import <pioneers_renderer:include/colour_light.glsl>
#import <pioneers_renderer:include/portal.glsl>
#import <pioneers_renderer:include/eventide.glsl>
uniform sampler2D pr_evData;
uniform sampler2D pr_evCells;
uniform sampler2D pr_evSky;     // Eventide's sky as it was drawn this frame, before any terrain
#import <pioneers_renderer:include/eventide_surface.glsl>

in vec4 v_Color; // The interpolated vertex color
in vec2 v_TexCoord; // The interpolated block texture coordinates
in vec2 v_LightCoord;
in vec3 v_RelPos;
in vec2 v_FragDistance; // The fragment's distance from the camera (cylindrical and spherical)
in float fadeFactor;

flat in uint v_Material;

uniform sampler2D u_BlockTex; // The block texture
uniform sampler2D u_LightTex;
uniform int pr_lightPixels;  // texels per block for block and moving light, 0 = smooth // The light map texture

uniform vec4 u_FogColor; // The color of the shader fog
uniform vec2 u_EnvironmentFog; // The start and end position for environmental fog
uniform vec2 u_RenderFog; // The start and end position for border fog
uniform vec2 u_TexelSize;
uniform bool u_UseRGSS;

out vec4 fragColor; // The output fragment for the color framebuffer

vec4 sampleNearest(sampler2D sampler, vec2 uv, vec2 pixelSize, vec2 du, vec2 dv, vec2 texelScreenSize) {
    // Convert our UV back up to texel coordinates and find out how far over we are from the center of each pixel
    vec2 uvTexelCoords = uv / pixelSize;
    vec2 texelCenter = round(uvTexelCoords) - 0.5f;
    vec2 texelOffset = uvTexelCoords - texelCenter;

    // Move our offset closer to the texel center based on texel size on screen
    texelOffset = (texelOffset - 0.5f) * pixelSize / texelScreenSize + 0.5f;
    texelOffset = clamp(texelOffset, 0.0f, 1.0f);

    uv = (texelCenter + texelOffset) * pixelSize;
    return textureGrad(sampler, uv, du, dv);
}

vec4 sampleNearest(sampler2D source, vec2 uv, vec2 pixelSize) {
    vec2 du = dFdx(uv);
    vec2 dv = dFdy(uv);
    vec2 texelScreenSize = sqrt(du * du + dv * dv);
    return sampleNearest(source, uv, pixelSize, du, dv, texelScreenSize);
}

// Rotated Grid Super-Sampling
vec4 sampleRGSS(sampler2D source, vec2 uv, vec2 pixelSize) {
    vec2 du = dFdx(uv);
    vec2 dv = dFdy(uv);

    vec2 texelScreenSize = sqrt(du * du + dv * dv);
    float maxTexelSize = max(texelScreenSize.x, texelScreenSize.y);

    float minPixelSize = min(pixelSize.x, pixelSize.y);

    float transitionStart = minPixelSize * 1.0;
    float transitionEnd = minPixelSize * 2.0;
    float blendFactor = smoothstep(transitionStart, transitionEnd, maxTexelSize);

    float duLength = length(du);
    float dvLength = length(dv);
    float minDerivative = min(duLength, dvLength);
    float maxDerivative = max(duLength, dvLength);

    float effectiveDerivative = sqrt(minDerivative * maxDerivative);

    float mipLevelExact = max(0.0, log2(effectiveDerivative / minPixelSize));

    const vec2 offsets[4] = vec2[](
    vec2(0.125, 0.375),
    vec2(-0.125, -0.375),
    vec2(0.375, -0.125),
    vec2(-0.375, 0.125)
    );

    vec4 rgssColor = vec4(0.0);
    for (int i = 0; i < 4; ++i) {
        vec2 sampleUV = uv + offsets[i] * pixelSize;
        rgssColor += textureLod(source, sampleUV, mipLevelExact);
    }
    rgssColor *= 0.25;

    vec4 nearestColor = sampleNearest(source, uv, pixelSize, du, dv, texelScreenSize);

    return mix(nearestColor, rgssColor, blendFactor);
}

uniform vec4 pr_water[2];   // atlas bounds (u0, v0, u1, v1) of the still and flowing water sprites
uniform vec4 pr_waterCfg;   // x: on, y: seconds, z: strength
uniform vec3 pr_skyColor;

bool pr_inBox(vec2 t, vec4 b) {
    return t.x >= b.x && t.x <= b.z && t.y >= b.y && t.y <= b.w;
}

uniform vec2 pr_waterOrigin; // camera x and z, wrapped to 1024 blocks

// Every wave and warp below has a whole number of cycles per 1024 blocks, so the pattern is continuous where the
// camera position wraps. None of them line up with the block grid or with each other.
const float PR_K = 6.2831853 / 1024.0;

// Slow, wide variation in 0..1 that no single repeat length shows through.
float pr_broad(vec2 p, float t) {
    return 0.5 + 0.25 * sin(PR_K * (13.0 * p.x + 8.0 * p.y) + t * 0.05)
            + 0.15 * sin(PR_K * (-31.0 * p.x + 19.0 * p.y) - t * 0.04)
            + 0.10 * sin(PR_K * (47.0 * p.x + 61.0 * p.y) + t * 0.03);
}

// Surface normal of a sum of nine waves of different lengths (3 to 40 blocks), travelling in different directions,
// laid over a coordinate that is bent by slow warps and with an amplitude that drifts over the water.
vec3 pr_waveNormal(vec2 xz, float t) {
    vec2 warp = vec2(sin(PR_K * (11.0 * xz.y + 7.0 * xz.x) + t * 0.13) + 0.5 * sin(PR_K * (29.0 * xz.y - 13.0 * xz.x) - t * 0.09),
                     sin(PR_K * (9.0 * xz.x - 5.0 * xz.y) - t * 0.11) + 0.5 * sin(PR_K * (31.0 * xz.x + 17.0 * xz.y) + t * 0.07)) * 2.5;
    vec2 p = xz + warp;
    const vec2 K[9] = vec2[9](vec2(23.0, 7.0), vec2(-41.0, 19.0), vec2(67.0, -31.0), vec2(-13.0, 89.0), vec2(107.0, 43.0),
            vec2(-71.0, -127.0), vec2(151.0, -89.0), vec2(-211.0, 137.0), vec2(257.0, 181.0));
    const float S[9] = float[9](0.020, 0.026, 0.032, 0.036, 0.040, 0.038, 0.034, 0.030, 0.026);
    const float P[9] = float[9](0.0, 2.1, 4.3, 1.2, 5.5, 3.3, 0.7, 2.9, 4.8);
    vec2 slope = vec2(0.0);
    for (int i = 0; i < 9; i++) {
        vec2 k = K[i] * PR_K;
        float w = 0.5 * sqrt(9.8 * length(k));
        slope += S[i] * normalize(k) * cos(dot(k, p) + t * w + P[i]);
    }
    float drift = 0.55 + 0.9 * pr_broad(xz + vec2(173.0, 311.0), t);
    slope *= drift * 2.5 * pr_waterCfg.z;
    return normalize(vec3(-slope.x, 1.0, -slope.y));
}

// The still water sprite laid over the surface four times, each time turned and scaled differently (none of them to
// the block grid or to each other) and averaged, so that no repeat length stands out. The sprite tiles seamlessly.
vec4 pr_waterTexel(vec2 around, vec4 box, vec3 dx, vec3 dy) {
    vec2 size = box.zw - box.xy;
    const mat2 R0 = mat2(0.891, 0.454, -0.454, 0.891) * 0.43;
    const mat2 R1 = mat2(0.788, -0.616, 0.616, 0.788) * 0.29;
    const mat2 R2 = mat2(0.485, 0.875, -0.875, 0.485) * 0.37;
    const mat2 R3 = mat2(0.978, -0.208, 0.208, 0.978) * 0.23;
    vec4 sum = vec4(0.0);
    sum += textureGrad(u_BlockTex, box.xy + fract(R0 * around + vec2(0.31, 0.77)) * size, size * (R0 * dx.xz), size * (R0 * dy.xz));
    sum += textureGrad(u_BlockTex, box.xy + fract(R1 * around + vec2(0.52, 0.13)) * size, size * (R1 * dx.xz), size * (R1 * dy.xz));
    sum += textureGrad(u_BlockTex, box.xy + fract(R2 * around + vec2(0.88, 0.41)) * size, size * (R2 * dx.xz), size * (R2 * dy.xz));
    sum += textureGrad(u_BlockTex, box.xy + fract(R3 * around + vec2(0.07, 0.59)) * size, size * (R3 * dx.xz), size * (R3 * dy.xz));
    return sum * 0.25;
}

void main() {
    vec3 dPosX = dFdx(v_RelPos), dPosY = dFdy(v_RelPos);
    vec4 color = u_UseRGSS ? sampleRGSS(u_BlockTex, v_TexCoord, u_TexelSize) : sampleNearest(u_BlockTex, v_TexCoord, u_TexelSize);
    if (pr_mode.x != 0 && pr_waterCfg.x > 0.5 && pr_waterCfg.z > 0.0 && pr_waterCfg.w > 0.5
            && pr_inBox(v_TexCoord, pr_water[0]) && normalize(cross(dPosX, dPosY)).y > 0.8) {
        vec2 around = v_RelPos.xz + pr_waterOrigin;
        // a slow bend of the coordinate keeps the lattices from showing either
        around += 1.6 * vec2(sin(PR_K * (11.0 * around.y + 7.0 * around.x)), sin(PR_K * (9.0 * around.x - 5.0 * around.y)));
        color = pr_waterTexel(around, pr_water[0], dPosX, dPosY);
    }
    // Pixelated light: everything lit is worked out at the middle of this texel of the block's face. The vertex colour
    // (ambient occlusion) and light map coordinate are carried there along their own slopes across the screen.
    vec3 litPos = v_RelPos;
    vec3 vertexRgb = v_Color.rgb;
    vec2 lightCoord = v_LightCoord;
    if (pr_mode.x != 0 && pr_lightPixels > 0) {
        float res = float(pr_lightPixels);
        vec3 face = normalize(cross(dPosX, dPosY));
        vec3 w = v_RelPos + pr_staticOffset;
        vec3 to = ((floor(w * res) + 0.5) / res - w) * step(abs(face), vec3(0.5));
        float xx = dot(dPosX, dPosX), xy = dot(dPosX, dPosY), yy = dot(dPosY, dPosY);
        float det = xx * yy - xy * xy;
        if (det > 1e-20) {
            vec2 r = vec2(dot(dPosX, to), dot(dPosY, to));
            vec2 screen = vec2(r.x * yy - r.y * xy, r.y * xx - r.x * xy) / det;
            litPos += to;
            vertexRgb = clamp(vertexRgb + dFdx(v_Color.rgb) * screen.x + dFdy(v_Color.rgb) * screen.y, 0.0, 1.0);
            lightCoord = clamp(lightCoord + dFdx(v_LightCoord) * screen.x + dFdy(v_LightCoord) * screen.y,
                    vec2(8.0 / 256.0), vec2(248.0 / 256.0));
        }
    }
    color *= vec4(vertexRgb, v_Color.a);

#ifdef USE_FRAGMENT_DISCARD
    if (color.a < _material_alpha_cutoff(v_Material)) {
        discard;
    }
#endif

    vec4 tint = vec4(1.0, 1.0, 1.0, 0.0);
    vec3 skyScale = vec3(1.0);
    vec3 normal = vec3(0.0, 1.0, 0.0);
    float skyLevel = 1.0;
    int eventide = -1, body = -1;    // in the Eventide dimension: what the block belongs to
    if (pr_mode.x != 0) {
        // The face normal from screen space derivatives, so the sample sits half a block in front of the face
        // (inside the lit air, not in the solid block behind it).
        normal = normalize(cross(dPosX, dPosY));
        // block faces are axis aligned; without this, rounding noise in the derivatives flips faces that run along
        // the light between lit and turned away from pixel to pixel
        vec3 aligned = step(vec3(0.999), abs(normal));
        if (aligned.x + aligned.y + aligned.z > 0.5) normal = aligned * sign(normal);
        float moving;
        tint = pr_sample(litPos + normal * 0.5, moving);
        float brightest = pr_stacking != 0 ? max(moving, pr_fixedLevel) : moving;
        if (brightest > 0.0) {
            lightCoord.x = max(lightCoord.x, (brightest * 240.0 + 8.0) / 256.0);
        }
        // the sky level the light map is sampled at: 0..1 from the packed coordinate
        skyLevel = clamp((lightCoord.y * 256.0 - 8.0) / 240.0, 0.0, 1.0);
        if (ev_read(0, 0).x > 0.5) eventide = ev_what(v_RelPos - normal * 0.5, body);
        if (!ev_shines(eventide)) skyScale = pr_skyScale(v_RelPos, normal, skyLevel, max(pr_shadowRays, 1), true);
    }
    vec3 full = texture(u_LightTex, lightCoord).rgb;
    vec3 zero = texture(u_LightTex, vec2(0.5 / 16.0, lightCoord.y)).rgb;
    vec3 light = pr_combine(full, zero, tint, skyScale);
    color.rgb *= light;
    if (eventide >= 0) color.rgb = ev_surface(v_RelPos, normal, min(color.rgb, vec3(1.0)), eventide, body);

    // water: ripples, a fresnel reflection of the sky and glints of the sun or moon
    if (pr_mode.x != 0 && pr_waterCfg.x > 0.5 && pr_waterCfg.z > 0.0
            && (pr_inBox(v_TexCoord, pr_water[0]) || pr_inBox(v_TexCoord, pr_water[1]))) {
        vec3 n = normal;
        vec2 wxz = v_RelPos.xz + pr_waterOrigin;
        if (normal.y > 0.8) n = pr_waveNormal(wxz, pr_waterCfg.y);
        // the sprite repeats every block: a wide, faint change of brightness keeps the repeat from standing out
        color.rgb *= 1.0 + (pr_broad(wxz * 1.7, pr_waterCfg.y) - 0.5) * 0.35 * pr_waterCfg.z;
        vec3 view = normalize(-v_RelPos);
        float fresnel = 0.03 + 0.97 * pow(1.0 - clamp(dot(n, view), 0.0, 1.0), 5.0);
        vec3 reflected = reflect(-view, n);
        vec3 horizon = u_FogColor.rgb;
        vec3 sky = reflected.y > 0.0 ? mix(horizon, pr_skyColor, clamp(pow(reflected.y, 0.45), 0.0, 1.0)) : horizon;
        sky *= mix(0.25, 1.0, skyLevel) * pr_skyTint.rgb;
        vec3 glint = pr_skyTint.rgb * pow(max(dot(reflected, normalize(pr_sunDir.xyz)), 0.0), 500.0) * 4.0 * skyLevel * pr_waterCfg.z;
        float k = clamp(fresnel * pr_waterCfg.z, 0.0, 1.0);
        color.rgb = mix(color.rgb, sky, k) + glint * step(0.01, pr_skyTint.a);
        color.a = max(color.a, k);
    }

    // nether portals shine by themselves, whatever the light around them
    if (pr_mode.x != 0 && pr_portalCfg.x > 0.5 && abs(normal.y) < 0.5 && pr_inBox(v_TexCoord, pr_portal)) {
        color = pr_netherPortal(v_RelPos, normal);
    }

    if (eventide >= 0) {
        // no fog at the edge of the render distance, and no fade in from it: block by block the terrain gives way to
        // the sky behind it, where the same disc, stars and planets go on. Voxy switches that edge off.
        float gone = max(1.0 - fadeFactor, smoothstep(u_RenderFog.x - 0.16 * u_RenderFog.y, u_RenderFog.y - 2.0, v_FragDistance.x));
        if (gone > 0.0) {
            vec3 block = floor(v_RelPos - normal * 0.01 - ev_read(1, 0).xyz);
            float there = smoothstep(-0.04, 0.04, ev_hash(mod(block, 256.0) + 0.5) * 1.08 - 0.04 - gone);
            color.rgb = mix(texelFetch(pr_evSky, ivec2(gl_FragCoord.xy), 0).rgb, color.rgb, there);
        }
        fragColor = _linearFog(color, v_FragDistance, u_FogColor, u_EnvironmentFog, vec2(1.0e8, 2.0e8), 1.0);
        return;
    }
    fragColor = _linearFog(color, v_FragDistance, u_FogColor, u_EnvironmentFog, u_RenderFog, fadeFactor);
}
