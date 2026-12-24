// Added to Voxy's fragment shader for its distant terrain, so it is lit like the terrain the game draws:
// the same sky tint, shadows from the far shadow map, and reflective water.
layout(location = 3) in vec3 pr_position;      // relative to the camera
layout(location = 4) in flat uint pr_light;    // block light in the high four bits, sky light in the low four
layout(binding = 1) uniform sampler2D pr_lightmapTex;
layout(binding = 32) uniform sampler2D pr_farMap;
layout(binding = 33) uniform sampler2D pr_farInfo;

vec4 pr_lod(vec4 colour) {
    vec4 camera = texelFetch(pr_farInfo, ivec2(0, 0), 0);   // map texel x, z, camera height, shadow strength
    vec4 tint = texelFetch(pr_farInfo, ivec2(1, 0), 0);     // sky light colour, map reach in blocks
    vec4 sky = texelFetch(pr_farInfo, ivec2(2, 0), 0);      // sky colour, water strength
    vec4 sun = texelFetch(pr_farInfo, ivec2(3, 0), 0);      // direction of the main light, 1 when switched on
    bool eventide = ev_read(0, 0).x > 0.5;
    if (sun.w < 0.5 && !eventide) return colour;
    uint face = getFace();
    vec3 normal = face < 2u ? vec3(0.0, face == 0u ? -1.0 : 1.0, 0.0)
            : face < 4u ? vec3(0.0, 0.0, face == 2u ? -1.0 : 1.0)
            : vec3(face == 4u ? -1.0 : 1.0, 0.0, 0.0);
    if (eventide) {
        int body, what = ev_what(pr_position - normal * 0.5, body);
        if (!ev_shines(what)) colour.rgb *= ev_light(pr_position, normal, what, body);
        colour.rgb = ev_surface(pr_position, normal, min(colour.rgb, vec3(1.0)), what, body);
        return colour;
    }
    float skyLevel = float(pr_light & 15u) / 15.0;

    float blocked = 0.0;
    if (camera.w > 0.0) {
        if (dot(normal, sun.xyz) < -0.01) {
            blocked = 1.0;
        } else {
            vec3 q = pr_position + normal * 3.0;
            if (max(abs(q.x), abs(q.z)) < tint.w) {
                float top = textureLod(pr_farMap, (camera.xy + q.xz * 0.25) / 2048.0, 0.0).r;
                blocked = smoothstep(0.5, 3.5, top - (camera.z + pr_position.y));
            }
        }
    }
    vec3 scale = tint.rgb * (1.0 - camera.w * skyLevel * blocked * step(0.05, skyLevel));
    vec3 full = texture(pr_lightmapTex, getLightmapUv(pr_light)).rgb;
    vec3 zero = texture(pr_lightmapTex, getLightmapUv(pr_light & 15u)).rgb;
    colour.rgb *= (zero * scale + max(full - zero, vec3(0.0))) / max(full, vec3(0.004));

#ifdef TRANSLUCENT
    // water is the only see-through thing tinted by biome
    if (sky.w > 0.0 && tintingState() != 0u && face == 1u) {
        vec4 fog = texelFetch(pr_farInfo, ivec2(4, 0), 0);
        vec3 view = normalize(-pr_position);
        float fresnel = 0.03 + 0.97 * pow(1.0 - clamp(dot(normal, view), 0.0, 1.0), 5.0);
        vec3 reflected = reflect(-view, normal);
        vec3 mirrored = reflected.y > 0.0 ? mix(fog.rgb, sky.rgb, clamp(pow(reflected.y, 0.45), 0.0, 1.0)) : fog.rgb;
        mirrored *= mix(0.25, 1.0, skyLevel) * tint.rgb;
        vec3 glint = tint.rgb * pow(max(dot(reflected, sun.xyz), 0.0), 500.0) * 4.0 * skyLevel * sky.w;
        float k = clamp(fresnel * sky.w, 0.0, 1.0);
        colour.rgb = mix(colour.rgb, mirrored, k) + glint * (1.0 - blocked) * step(0.01, camera.w);
        colour.a = max(colour.a, k);
    }
#endif
    return colour;
}
