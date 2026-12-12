#version 330 core
// Ambient occlusion, chromatic aberration, fog haze, bloom, god rays, lens flare, tone mapping, grading and film grain.
in vec2 uv;
uniform sampler2D u_Scene;
uniform sampler2D u_Bloom;
uniform sampler2D u_Rays;
uniform sampler2D u_Depth;
uniform vec4 u_Effects;     // x: bloom, y: god rays, z: lens flare, w: fog
uniform vec4 u_Grade;       // x: exposure, y: contrast, z: saturation, w: vignette
uniform vec4 u_Sun;         // xy: light position in uv, z: visibility 0..1, w: 1 when in front of the camera
uniform vec3 u_SunColor;
uniform vec4 u_Fog;         // rgb: haze colour, a: density per block
uniform mat4 u_InvProj;
uniform vec3 u_SunView;     // direction towards the light in view space
uniform vec2 u_Aspect;      // x: width / height
uniform float u_Tone;
uniform vec4 u_Fx;          // x: ambient occlusion, y: chromatic aberration, z: film grain, w: seconds
uniform sampler2D u_AoTex;  // half resolution: x occlusion, y view depth
uniform sampler2D u_Hand;   // the depth left after the hand pass: only the hand and held items are in it
uniform float u_HandMask;   // 1 when u_Hand is this frame's
uniform float u_FlareVis;   // 0 when the sun is below the horizon or hidden by weather, up to 1       // 0..1 how much highlight compression
out vec4 fragColor;
uniform int u_AuraCount;
uniform vec3 u_Auras[24];   // crying obsidian block centres relative to the camera
uniform mat3 u_ViewToWorld;

vec3 viewPosition(vec2 coord, float depth) {
    vec4 ndc = vec4(coord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 v = u_InvProj * ndc;
    return v.xyz / v.w;
}

float disc(vec2 p, float radius, float softness) {
    return 1.0 - smoothstep(radius - softness, radius + softness, length(p));
}

vec3 flare(vec2 coord) {
    vec2 centre = vec2(0.5);
    vec2 axis = centre - u_Sun.xy;
    vec2 aspect = vec2(u_Aspect.x, 1.0);
    vec3 sum = vec3(0.0);
    // ghosts along the line through the middle of the screen
    float offsets[5] = float[5](0.35, 0.75, 1.25, 1.6, 2.2);
    float sizes[5] = float[5](0.045, 0.07, 0.035, 0.09, 0.05);
    vec3 tints[5] = vec3[5](vec3(1.0, 0.7, 0.4), vec3(0.5, 0.8, 1.0), vec3(0.8, 1.0, 0.6), vec3(1.0, 0.5, 0.7), vec3(0.6, 0.6, 1.0));
    for (int i = 0; i < 5; i++) {
        vec2 ghost = u_Sun.xy + axis * offsets[i];
        float ring = disc((coord - ghost) * aspect, sizes[i], 0.02) - 0.6 * disc((coord - ghost) * aspect, sizes[i] * 0.7, 0.02);
        sum += tints[i] * max(ring, 0.0) * 0.25;
    }
    // a soft halo ring around the middle and a streak through the light
    float halo = exp(-pow(length((coord - u_Sun.xy) * aspect) - 0.28, 2.0) * 300.0) * 0.2;
    float streak = exp(-abs(coord.y - u_Sun.y) * 90.0) * exp(-abs(coord.x - u_Sun.x) * 2.5) * 0.35;
    sum += vec3(1.0, 0.9, 0.75) * (halo + streak);
    float edge = 1.0 - clamp(length(u_Sun.xy - centre) * 1.5, 0.0, 1.0);
    return sum * u_SunColor * edge;
}

// How much of the sun is really visible: open sky around its position on screen, 0 off screen or behind terrain.
float sunOcclusion() {
    vec2 p = u_Sun.xy;
    if (u_Sun.w < 0.5 || any(lessThan(p, vec2(0.0))) || any(greaterThan(p, vec2(1.0)))) return 0.0;
    float open = 0.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 tap = p + vec2(float(x) / u_Aspect.x, float(y)) * 0.012;
            if (all(greaterThanEqual(tap, vec2(0.0))) && all(lessThanEqual(tap, vec2(1.0)))
                    && texture(u_Depth, tap).r >= 0.99999) open += 1.0;
        }
    }
    vec2 edge = min(p, 1.0 - p);
    return open / 9.0 * smoothstep(0.0, 0.06, min(edge.x, edge.y));
}

float hash(vec2 p) {
    return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}

// The half resolution occlusion, taken from the four nearest samples that lie at this pixel's depth.
float ambientOcclusion(float depth) {
    float z0 = -viewPosition(uv, depth).z;
    ivec2 size = textureSize(u_AoTex, 0);
    vec2 at = uv * vec2(size) - 0.5;
    ivec2 base = ivec2(floor(at));
    vec2 f = at - vec2(base);
    float sum = 0.0, weight = 0.0;
    for (int i = 0; i < 4; i++) {
        ivec2 o = ivec2(i & 1, i >> 1);
        vec2 s = texelFetch(u_AoTex, clamp(base + o, ivec2(0), size - 1), 0).xy;
        float w = (o.x == 1 ? f.x : 1.0 - f.x) * (o.y == 1 ? f.y : 1.0 - f.y)
                * max(0.001, 1.0 - abs(s.y - z0) / (0.08 * z0 + 0.15));
        sum += s.x * w;
        weight += w;
    }
    return weight > 0.0 ? sum / weight : 1.0;
}

// The faint violet breath around crying obsidian: how closely the view ray passes each block before it hits anything.
float aura(vec3 dir, float reach) {
    float most = 0.0;
    for (int i = 0; i < u_AuraCount; i++) {
        vec3 c = u_Auras[i];
        float t = clamp(dot(c, dir), 0.0, reach);
        float d = length(max(abs(dir * t - c) - 0.5, 0.0));
        most = max(most, exp(-d * 6.0) * (1.0 - smoothstep(24.0, 32.0, length(c))));
    }
    return most;
}

void main() {
    vec3 colour;
    if (u_Fx.y > 0.0) {
        // the red and blue images drift apart towards the screen edges
        vec2 c = uv - 0.5;
        vec2 shift = c * dot(c, c) * u_Fx.y * 0.06;
        colour = vec3(texture(u_Scene, uv + shift).r, texture(u_Scene, uv).g, texture(u_Scene, uv - shift).b);
    } else {
        colour = texture(u_Scene, uv).rgb;
    }
    float depth = texture(u_Depth, uv).r;
    // u_Depth is the world's: where the hand covers it, nothing worked out from the world behind may be applied
    bool hand = u_HandMask > 0.5 && texture(u_Hand, uv).r < 0.999999;
    if (u_Fx.x > 0.0 && !hand && depth < 0.99999) colour *= mix(1.0, ambientOcclusion(depth), u_Fx.x);

    // atmospheric haze with a warm glow towards the light
    if (u_Effects.w > 0.5 && u_Fog.a > 0.0 && !hand && depth < 0.99999) {
        vec3 view = viewPosition(uv, depth);
        float distance = length(view);
        float amount = 1.0 - exp(-distance * u_Fog.a);
        float glow = pow(max(dot(normalize(view), u_SunView), 0.0), 6.0);
        vec3 haze = mix(u_Fog.rgb, u_SunColor, glow * 0.5);
        colour = mix(colour, haze, amount * 0.6);
    }

    if (u_AuraCount > 0 && !hand) {
        vec3 view = viewPosition(uv, min(depth, 0.99999));
        float reach = depth < 0.99999 ? length(view) : 1000.0;
        float breath = 0.85 + 0.15 * sin(u_Fx.w * 1.8849556);
        colour += vec3(0.50, 0.14, 1.0) * 0.26 * breath * aura(normalize(u_ViewToWorld * view), reach);
    }
    if (u_Effects.x > 0.0) colour += texture(u_Bloom, uv).rgb * u_Effects.x;
    if (u_Effects.y > 0.0 && !hand) colour += texture(u_Rays, uv).rgb * u_SunColor * u_Effects.y;
    if (u_Effects.z > 0.0 && u_FlareVis > 0.0) {
        float visible = u_FlareVis * sunOcclusion();
        if (visible > 0.0) colour += flare(uv) * visible * u_Effects.z;
    }

    colour *= u_Grade.x;
    // soft shoulder: values past 0.8 roll off instead of clipping
    vec3 over = max(colour - 0.8, 0.0);
    colour = mix(colour, min(colour, vec3(0.8)) + 0.2 * (1.0 - exp(-over / 0.2)) , u_Tone);
    // grading: contrast around mid grey, then saturation
    colour = (colour - 0.5) * u_Grade.y + 0.5;
    float grey = dot(colour, vec3(0.2126, 0.7152, 0.0722));
    colour = mix(vec3(grey), colour, u_Grade.z);
    vec2 centred = uv - 0.5;
    colour *= 1.0 - u_Grade.w * dot(centred, centred) * 1.6;
    if (u_Fx.z > 0.0) {
        float n = hash(gl_FragCoord.xy + fract(u_Fx.w) * 311.0) - 0.5;
        float lum = dot(colour, vec3(0.2126, 0.7152, 0.0722));
        colour += n * u_Fx.z * 0.12 * (1.0 - lum * 0.6);
    }
    fragColor = vec4(clamp(colour, 0.0, 1.0), 1.0);
}
