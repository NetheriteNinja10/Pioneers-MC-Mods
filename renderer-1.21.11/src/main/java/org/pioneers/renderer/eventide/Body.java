package org.pioneers.renderer.eventide;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** A star, planet or moon of the Eventide galaxy, as scripts/eventide_bodies.py took it from the galaxy's layout. */
final class Body {
    static final int STAR = 0, NEUTRON = 1, PLANET = 2, MOON = 3;
    private static final String[] TYPES = {"star", "neutron", "planet", "moon"};

    final String name;
    final int type, style, light;
    final double x, y, z;
    /** reach: how far from the centre its blocks go. */
    final float radius, reach, spots, bands;
    final float[] colours = new float[9], air = new float[4], axis = {0, 1, 0}, ring = new float[6];

    private Body(JsonObject from) {
        name = from.get("name").getAsString();
        type = java.util.Arrays.asList(TYPES).indexOf(from.get("type").getAsString());
        JsonArray at = from.getAsJsonArray("pos");
        x = at.get(0).getAsDouble() + 0.5;
        y = at.get(1).getAsDouble() + 0.5;
        z = at.get(2).getAsDouble() + 0.5;
        radius = from.get("radius").getAsFloat();
        reach = from.get("reach").getAsFloat();
        style = from.has("style") ? from.get("style").getAsInt() : 0;
        light = from.has("light") ? from.get("light").getAsInt() : -1;
        spots = from.has("spots") ? from.get("spots").getAsFloat() : 0;
        bands = from.has("bands") ? from.get("bands").getAsFloat() : 0;
        int i = 0;
        for (JsonElement colour : from.getAsJsonArray("colours")) {
            for (JsonElement part : colour.getAsJsonArray()) colours[i++] = part.getAsFloat();
        }
        read(from, "air", air);
        read(from, "axis", axis);
        read(from, "ring", ring);
        float length = (float) Math.sqrt(axis[0] * axis[0] + axis[1] * axis[1] + axis[2] * axis[2]);
        for (int k = 0; k < 3; k++) axis[k] /= length;
    }

    private static void read(JsonObject from, String name, float[] to) {
        if (!from.has(name)) return;
        JsonArray values = from.getAsJsonArray(name);
        for (int i = 0; i < to.length; i++) to[i] = values.get(i).getAsFloat();
    }

    boolean shines() {
        return type <= NEUTRON;
    }

    static Body[] all() {
        String path = "assets/pioneers_renderer/eventide/bodies.json";
        try (InputStream in = Body.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) throw new IOException("missing " + path);
            JsonArray list = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray();
            Body[] bodies = new Body[list.size()];
            for (int i = 0; i < bodies.length; i++) bodies[i] = new Body(list.get(i).getAsJsonObject());
            return bodies;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
