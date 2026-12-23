#version 130
// everything done to the finished world picture, before the hand and the screen are drawn over it
in vec2 uv;
uniform sampler2D u_Source;
uniform sampler2D u_Depth;
uniform sampler2D u_Bloom;
uniform vec2 u_Texel;
uniform vec4 u_Depths;      // projection m10, m14, time, underwater
uniform vec4 u_Sun;         // place on the screen, strength of shafts, strength of flare
uniform vec3 u_SunColour;
uniform vec4 u_Haze;        // colour, amount
uniform vec4 u_Effects;     // bloom, ambient occlusion, vignette, chromatic
uniform vec4 u_Grade;       // exposure, contrast, saturation, grain
out vec4 fragColor;

// adds light without ever running past white
vec3 screenAdd(vec3 base, vec3 add) {
    return 1.0 - (1.0 - clamp(base, 0.0, 1.0)) * (1.0 - clamp(add, 0.0, 1.0));
}

float distanceAt(vec2 at) {
    float z = texture(u_Depth, at).r * 2.0 - 1.0;
    return u_Depths.y / (z + u_Depths.x);
}

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

// how much nearer geometry crowds a pixel: creases and the foot of walls
float occlusion(float here) {
    if (here > 64.0) return 0.0;
    float radius = clamp(0.45 / here, 0.004, 0.08);
    float turn = hash(gl_FragCoord.xy) * 6.2831853;
    float shut = 0.0;
    for (int i = 0; i < 4; i++) {
        float a = turn + float(i) * 1.5707963;
        float r = radius * (0.35 + 0.22 * float(i));
        vec2 o = vec2(cos(a) * u_Texel.x / u_Texel.y, sin(a)) * r;
        // two sides of a point: a flat slope cancels out, a corner does not
        float one = distanceAt(uv + o), other = distanceAt(uv - o);
        float dent = here - 0.5 * (one + other);
        float wall = 1.0 - smoothstep(0.6, 1.2, max(here - one, here - other));
        shut += smoothstep(0.012, 0.12, dent / max(here * 0.12, 0.2)) * wall;
    }
    return shut / 4.0 * (1.0 - smoothstep(40.0, 64.0, here));
}

void main() {
    vec2 from = uv - 0.5;
    vec3 c;
    if (u_Effects.w > 0.0) {
        vec2 shift = from * dot(from, from) * u_Effects.w * 0.02;
        c = vec3(texture(u_Source, uv - shift).r, texture(u_Source, uv).g, texture(u_Source, uv + shift).b);
    } else {
        c = texture(u_Source, uv).rgb;
    }
    float depth = texture(u_Depth, uv).r;
    float away = distanceAt(uv);
    bool sky = depth >= 0.99999;

    if (u_Effects.y > 0.0 && !sky) c *= 1.0 - occlusion(away) * u_Effects.y;

    if (u_Haze.a > 0.0 && !sky) {
        float haze = (1.0 - exp(-max(away - 24.0, 0.0) * 0.006)) * u_Haze.a * 0.5;
        float towards = pow(max(1.0 - length((uv - u_Sun.xy) * vec2(u_Texel.y / u_Texel.x, 1.0)), 0.0), 2.0) * step(0.001, u_Sun.z + u_Sun.w);
        c = mix(c, mix(u_Haze.rgb, u_SunColour, towards * 0.45), clamp(haze, 0.0, 0.6));
    }

    if (u_Effects.x > 0.0) c = screenAdd(c, texture(u_Bloom, uv).rgb * u_Effects.x * 1.4);

    if (u_Sun.z > 0.0) {
        // walk towards the sun, gathering the open sky on the way
        vec2 stride = (u_Sun.xy - uv) / 28.0;
        vec2 at = uv + stride * hash(gl_FragCoord.xy + 3.7);
        float shaft = 0.0, weight = 1.0;
        for (int i = 0; i < 28; i++) {
            if (at.x >= 0.0 && at.x <= 1.0 && at.y >= 0.0 && at.y <= 1.0 && texture(u_Depth, at).r >= 0.99999) {
                float near = 1.0 - clamp(length((at - u_Sun.xy) * vec2(u_Texel.y / u_Texel.x, 1.0)) * 2.6, 0.0, 1.0);
                shaft += weight * near;
            }
            weight *= 0.94;
            at += stride;
        }
        c = screenAdd(c, u_SunColour * shaft / 14.0 * u_Sun.z * 0.55);
    }

    if (u_Sun.w > 0.0 && u_Sun.x > 0.0 && u_Sun.x < 1.0 && u_Sun.y > 0.0 && u_Sun.y < 1.0
            && texture(u_Depth, u_Sun.xy).r >= 0.99999) {
        // a few faint discs on the line from the sun through the middle
        vec2 aspect = vec2(u_Texel.y / u_Texel.x, 1.0);
        float edge = 1.0 - clamp(length(u_Sun.xy - 0.5) * 1.6, 0.0, 1.0);
        for (int i = 1; i <= 4; i++) {
            float along = float(i) * 0.45;
            vec2 centre = u_Sun.xy + (vec2(0.5) - u_Sun.xy) * along;
            float size = 0.02 + 0.014 * float(i);
            float disc = smoothstep(size, size * 0.55, length((uv - centre) * aspect));
            vec3 tint = i == 2 ? vec3(0.5, 0.8, 1.0) : i == 4 ? vec3(0.8, 0.6, 1.0) : vec3(1.0, 0.75, 0.45);
            c += tint * disc * u_Sun.w * edge * 0.09;
        }
    }

    c *= u_Grade.x;
    c = (c - 0.5) * u_Grade.y + 0.5;
    float grey = dot(c, vec3(0.299, 0.587, 0.114));
    c = mix(vec3(grey), c, u_Grade.z);
    c *= 1.0 - u_Effects.z * smoothstep(0.25, 0.75, length(from));
    if (u_Grade.w > 0.0) c += (hash(gl_FragCoord.xy + fract(u_Depths.z) * 61.0) - 0.5) * u_Grade.w * 0.08;
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
