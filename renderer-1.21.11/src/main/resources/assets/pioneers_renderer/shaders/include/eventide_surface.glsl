// Light on Eventide's blocks, the same for the game's own terrain and for Voxy's. Needs include/eventide.glsl.
// The numbers come from eventide/Eventide.java: texel (0, 0) x is 1 when there is anything to do.
vec4 ev_read(int x, int y) {
    return texelFetch(pr_evData, ivec2(x, y), 0);
}

const int EV_PLAIN = 0, EV_HORIZON = 1, EV_DISC = 2, EV_JET = 3, EV_STAR = 4, EV_WORLD = 5;

// What a block belongs to. body: the star or planet, if it is one.
int ev_what(vec3 rel, out int body) {
    body = -1;
    vec3 p = rel - ev_read(1, 0).xyz;
    float d = length(p);
    if (d < 760.0) {
        if (d < EV_HOLE + 9.0) return EV_HORIZON;                       // with the ends of what falls into it
        vec3 disc = ev_disc(p);
        if (abs(disc.z) < 30.0 && disc.x < 660.0) return EV_DISC;
        if (abs(p.z) < 7.0 && length(p.xy) < 296.0) return EV_DISC;     // the bent far side, built as an upright ring
        if (abs(disc.z) > 190.0 && disc.x < 80.0) return EV_JET;
        return EV_PLAIN;
    }
    ivec2 cell = ivec2(floor(p.xz / 32.0)) + 80;
    if (cell.x < 0 || cell.y < 0 || cell.x >= 160 || cell.y >= 160) return EV_PLAIN;
    body = int(texelFetch(pr_evCells, cell, 0).r * 255.0 + 0.5) - 1;
    if (body < 0) return EV_PLAIN;
    vec4 at = ev_read(body, 1);
    if (length(rel - at.xyz) > ev_read(body, 6).w) {
        body = -1;
        return EV_PLAIN;
    }
    return ev_read(body, 2).w < 1.5 ? EV_STAR : EV_WORLD;
}

// Things that shine by themselves take no light from anything else.
bool ev_shines(int what) {
    return what >= EV_HORIZON && what <= EV_STAR;
}

// Light on everything else where no shadows are traced: a dim dusk, and the nearest sun on what faces it.
vec3 ev_light(vec3 rel, vec3 n, int what, int body) {
    vec3 key = ev_read(3, 0).rgb, dusk = ev_read(4, 0).rgb, to = ev_read(2, 0).xyz;
    float lit = 1.0;
    if (what == EV_WORLD) {
        to = normalize(ev_read(body, 5).xyz - rel);
        key = ev_read(body, 6).rgb;
        lit = smoothstep(-0.12, 0.30, dot(normalize(rel - ev_read(body, 1).xyz), to));
    }
    return dusk + key * max(dot(n, to), 0.0) * lit;
}

// colour: what the block would look like in even light. Worked out in linear light.
vec3 ev_surface(vec3 rel, vec3 n, vec3 colour, int what, int body) {
    float time = ev_read(0, 0).y, amount = ev_read(0, 0).z;
    vec3 p = rel - ev_read(1, 0).xyz;
    vec3 linear = colour * colour;
    if (what == EV_HORIZON) return vec3(0.0);
    if (what == EV_DISC) {
        vec3 disc = ev_disc(p);
        float r = disc.x, angle = disc.y;
        if (abs(disc.z) >= 30.0) {                // the upright ring runs round the other way
            r = EV_IN + (length(p.xy) - 225.0) * 2.5;
            angle = atan(p.y, p.x);
        }
        float flow = ev_flow(r, angle, time);
        float hot = 1.0 - smoothstep(EV_IN - 30.0, EV_OUT * 0.8, r);
        float k = (0.55 + 1.35 * flow) * mix(1.0, ev_beaming(p, r, normalize(-rel)), 0.75);
        linear *= mix(1.0, k * (1.0 + 0.8 * hot), amount);
        // crests glow through in the colour of their heat
        vec3 heat = ev_heat(clamp((r - EV_IN) / (EV_OUT - EV_IN), 0.0, 1.0) * 0.8 + 0.12);
        linear += heat * heat * pow(flow, 3.0) * (0.10 + 0.45 * hot) * amount * dot(linear, vec3(0.6));
        // the streams inside the disc redden and go out as they fall
        if (abs(disc.z) < 30.0 && r < EV_IN) {
            float left = smoothstep(EV_HOLE + 6.0, EV_IN + 4.0, r);
            linear *= left * left * mix(vec3(1.0, 0.16, 0.05), vec3(1.0), left * left);
        }
        return sqrt(linear);
    }
    if (what == EV_JET) {
        vec3 disc = ev_disc(p);
        float out2 = abs(disc.z), twist = disc.y - sign(disc.z) * out2 / 62.0;
        float pulse = pow(0.5 + 0.5 * sin(out2 * 0.055 - time * 3.2 + 1.5 * sin(twist * 3.0)), 3.0);
        float fibre = ev_noise(vec3(cos(twist) * 3.0, sin(twist) * 3.0, out2 / 22.0 - time * 2.4));
        linear *= mix(1.0, 0.75 + 1.3 * pulse + 0.9 * fibre, amount);
        linear += vec3(0.10, 0.30, 0.75) * pulse * 0.35 * amount;
        return sqrt(linear);
    }
    if (what == EV_STAR) {
        vec4 at = ev_read(body, 1);
        vec3 q = rel - at.xyz;
        float r = length(q);
        vec3 hot = ev_read(body, 2).rgb;
        // cells that well up and sink, over slow wide spots of heat
        vec3 s = q / at.w;
        if (ev_read(body, 2).w > 0.5 && r > at.w * 1.6) {
            // the hoops around a neutron star: every beat of it runs out along them
            float beat = pow(0.5 + 0.5 * sin(r * 0.085 - time * 5.0), 5.0);
            vec3 hue = linear / max(max(linear.r, max(linear.g, linear.b)), 0.004);
            linear = linear * (1.6 + 1.2 * beat) + mix(hue, hot * hot, 0.35) * (0.05 + 0.42 * beat) * amount;
            return sqrt(linear);
        }
        float cells = ev_noise(s * 7.0 + vec3(0.0, time * 0.16, 0.0)) * 0.6 + ev_noise(s * 17.0 - vec3(time * 0.3, 0.0, 0.0)) * 0.4;
        float wide = ev_noise(s * 2.2 + time * 0.05);
        float face = clamp(dot(q / max(r, 1.0), normalize(-rel)), 0.0, 1.0);
        float k = (0.55 + 1.15 * smoothstep(0.25, 0.8, cells) + 0.35 * wide) * mix(0.72, 1.12, face);
        vec3 hue = linear / max(max(linear.r, max(linear.g, linear.b)), 0.004);
        linear *= mix(1.0, k * 1.45, amount);
        // even its darkest blocks are fire
        linear += (hue * (0.07 + 0.12 * wide) + hot * hot * (0.05 + 0.34 * smoothstep(0.55, 0.95, cells))) * amount;
        return sqrt(linear);
    }
    if (what == EV_WORLD) {
        // air catches the sun along the edge of the world
        vec4 at = ev_read(body, 1), air = ev_read(body, 10);
        vec3 up = normalize(rel - at.xyz), to = normalize(ev_read(body, 5).xyz - rel);
        float away = length(at.xyz);
        float rim = pow(1.0 - clamp(dot(up, normalize(-rel)), 0.0, 1.0), 3.0) * smoothstep(-0.25, 0.45, dot(up, to));
        linear += air.rgb * air.rgb * air.a * rim * 0.55 * smoothstep(at.w * 1.3, at.w * 2.5, away) * amount;
        // rings are ice and dust: sunlight goes through them, whichever way a block's face looks
        vec4 ring = ev_read(body, 7);
        vec3 q = rel - at.xyz;
        float out2 = length(q);
        if (ring.w > 0.0 && out2 > ring.w - 3.0 && abs(dot(q, ring.xyz)) < 5.0) {
            float over = dot(q, to);
            float open = over < 0.0 ? smoothstep(at.w * 0.94, at.w * 1.05, length(q - to * over)) : 1.0;
            vec3 sun = ev_read(body, 6).rgb;
            vec3 hue = linear / max(max(linear.r, max(linear.g, linear.b)), 0.004);
            linear += hue * sun * open * 0.20 * amount;
        }
        return sqrt(linear);
    }
    return colour;
}
