#version 330 core
// The spiral arms of Eventide seen from above, on the curves its star systems were placed on (layout.py, arm_angle).
// r: glowing gas, g: how blue it is, b: rosy clouds where stars are born, a: dust.
#include "include/eventide.glsl"
in vec2 uv;
out vec4 fragColor;

float cloud(vec3 p) {
    float sum = 0.0, amplitude = 0.5;
    for (int i = 0; i < 6; i++) {
        sum += amplitude * ev_noise(p);
        p = p.yzx * 2.03 + 1.7;
        amplitude *= 0.5;
    }
    return sum;
}

void main() {
    vec2 p = (uv - 0.5) * 7200.0;
    vec2 pushed = p + (vec2(cloud(vec3(p / 620.0, 1.0)), cloud(vec3(p / 620.0, 8.0))) - 0.48) * 520.0;
    float r = max(length(pushed), 1.0), angle = atan(pushed.y, pushed.x);
    float along = radians(62.0) + radians(150.0) * log(r / 700.0) / log(2300.0 / 700.0);
    float nearest = 1e6, lane = 1e6;
    for (int k = 0; k < 4; k++) {
        float off = mod(angle - along - float(k) * 1.5707963 + 3.1415927, 6.2831853) - 3.1415927;
        nearest = min(nearest, abs(off) * r);
        lane = min(lane, abs(off + 0.16) * r);
    }
    float inside = smoothstep(430.0, 820.0, r) * (1.0 - smoothstep(2250.0, 3150.0, r));
    float wide = 170.0 + 0.07 * r;
    float arm = exp(-pow(nearest / wide, 2.0));
    float texture2 = cloud(vec3(p / 210.0, 3.0)), fine = cloud(vec3(p / 70.0, 5.0));
    float gas = arm * smoothstep(0.26, 0.72, texture2 * 0.65 + fine * 0.35 + 0.10 * arm);
    float core = exp(-pow(r / 950.0, 2.0));
    float births = arm * smoothstep(0.60, 0.74, cloud(vec3(p / 150.0, 17.0)));
    float dust = exp(-pow(lane / (wide * 0.42), 2.0)) * smoothstep(0.38, 0.62, fine);
    fragColor = vec4((gas + 0.10 * core) * inside + 0.16 * core * smoothstep(380.0, 640.0, r),
            smoothstep(500.0, 2100.0, r + (texture2 - 0.5) * 900.0), births * inside, dust * inside);
}
