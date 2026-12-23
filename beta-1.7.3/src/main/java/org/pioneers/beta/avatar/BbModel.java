package org.pioneers.beta.avatar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

/** Reads a Blockbench project: cubes and meshes, the outliner's tree, the textures and the animations. */
final class BbModel {
    static final class Texture {
        final BufferedImage picture;
        final float width, height;
        final String name;
        /** the picture that glows over this one: the one of the same name ending in "_e" */
        Texture glow;
        /** its number in the game, once uploaded */
        int id;

        Texture(String name, BufferedImage picture, float width, float height) {
            this.name = name.endsWith(".png") ? name.substring(0, name.length() - 4) : name;
            this.picture = picture;
            this.width = width;
            this.height = height;
        }
    }

    final Part root;
    final List<Texture> textures = new ArrayList<>();
    final List<Anim> animations = new ArrayList<>();
    private final Map<String, Part> groups = new HashMap<>();
    private final boolean mirroredKeys;
    private float uvWidth = 64, uvHeight = 64;
    private int next;
    private static final long MOST_BYTES = 8_000_000;

    private BbModel(String name, JsonObject json, int firstId) {
        next = firstId;
        JsonObject meta = object(json, "meta");
        // from version 5 the file holds key frames already mirrored the way they are drawn
        mirroredKeys = meta != null && meta.has("format_version") && version(meta.get("format_version").getAsString()) >= 5;
        JsonObject resolution = object(json, "resolution");
        if (resolution != null) {
            uvWidth = number(resolution.get("width"), 64);
            uvHeight = number(resolution.get("height"), 64);
        }
        textures(array(json, "textures"));
        root = new Part(next++, name);
        root.type = Part.Type.NONE;
        Map<String, JsonObject> elements = new HashMap<>();
        for (JsonElement e : array(json, "elements")) {
            JsonObject o = e.getAsJsonObject();
            elements.put(string(o, "uuid"), o);
        }
        Map<String, JsonObject> groupData = new HashMap<>();
        for (JsonElement e : array(json, "groups")) {
            JsonObject o = e.getAsJsonObject();
            groupData.put(string(o, "uuid"), o);
        }
        for (JsonElement child : array(json, "outliner")) outline(root, child, elements, groupData, 0);
        animations(array(json, "animations"));
    }

    static BbModel read(Path file, String name, int firstId) throws IOException {
        if (Files.size(file) > MOST_BYTES) throw new IOException(file.getFileName() + " is too large");
        try {
            return new BbModel(name, JsonParser.parseString(Files.readString(file)).getAsJsonObject(), firstId);
        } catch (RuntimeException e) {
            throw new IOException(file.getFileName() + " cannot be read: " + e.getMessage(), e);
        }
    }

    /** the first id not used */
    int end() {
        return next;
    }

    private static float version(String v) {
        try {
            return Float.parseFloat(v.split("\\.")[0]);
        } catch (NumberFormatException e) {
            return 4;
        }
    }

    private void outline(Part parent, JsonElement node, Map<String, JsonObject> elements, Map<String, JsonObject> groupData, int depth) {
        if (depth > 64) return;
        if (node.isJsonPrimitive()) {
            JsonObject element = elements.get(node.getAsString());
            if (element != null) element(parent, element);
            return;
        }
        JsonObject o = node.getAsJsonObject();
        JsonObject data = groupData.getOrDefault(string(o, "uuid"), o);
        Part group = new Part(next++, string(data, "name"));
        group.uuid = string(o, "uuid");
        vector(data, "origin", group.origin);
        vector(data, "rotation", group.rotation);
        group.visibleInFile = !data.has("visibility") || data.get("visibility").getAsBoolean();
        groups.put(group.uuid, group);
        parent.children.add(group);
        for (JsonElement child : array(o, "children")) outline(group, child, elements, groupData, depth + 1);
    }

    private void element(Part parent, JsonObject o) {
        String type = o.has("type") ? o.get("type").getAsString() : "cube";
        if (!type.equals("cube") && !type.equals("mesh")) return;
        Part part = new Part(next++, string(o, "name"));
        part.uuid = string(o, "uuid");
        vector(o, "origin", part.origin);
        vector(o, "rotation", part.rotation);
        part.visibleInFile = !o.has("visibility") || o.get("visibility").getAsBoolean();
        if (type.equals("cube")) cube(part, o);
        else mesh(part, o);
        parent.children.add(part);
    }

    private void cube(Part part, JsonObject o) {
        float[] a = new float[3], b = new float[3];
        vector(o, "from", a);
        vector(o, "to", b);
        float grow = number(o.get("inflate"), 0);
        for (int i = 0; i < 3; i++) {
            a[i] -= grow;
            b[i] += grow;
        }
        JsonObject faces = object(o, "faces");
        if (faces == null) return;
        // each face's corners as seen from outside: top left, top right, bottom right, bottom left
        face(part, faces, "north", 0, 0, -1, new float[][]{{b[0], b[1], a[2]}, {a[0], b[1], a[2]}, {a[0], a[1], a[2]}, {b[0], a[1], a[2]}});
        face(part, faces, "south", 0, 0, 1, new float[][]{{a[0], b[1], b[2]}, {b[0], b[1], b[2]}, {b[0], a[1], b[2]}, {a[0], a[1], b[2]}});
        face(part, faces, "east", 1, 0, 0, new float[][]{{b[0], b[1], b[2]}, {b[0], b[1], a[2]}, {b[0], a[1], a[2]}, {b[0], a[1], b[2]}});
        face(part, faces, "west", -1, 0, 0, new float[][]{{a[0], b[1], a[2]}, {a[0], b[1], b[2]}, {a[0], a[1], b[2]}, {a[0], a[1], a[2]}});
        face(part, faces, "up", 0, 1, 0, new float[][]{{a[0], b[1], a[2]}, {b[0], b[1], a[2]}, {b[0], b[1], b[2]}, {a[0], b[1], b[2]}});
        face(part, faces, "down", 0, -1, 0, new float[][]{{a[0], a[1], b[2]}, {b[0], a[1], b[2]}, {b[0], a[1], a[2]}, {a[0], a[1], a[2]}});
    }

    private void face(Part part, JsonObject faces, String side, float nx, float ny, float nz, float[][] at) {
        JsonObject face = object(faces, side);
        if (face == null || !face.has("texture") || face.get("texture").isJsonNull()) return;
        int texture = face.get("texture").getAsInt();
        if (texture < 0 || texture >= textures.size()) return;
        JsonArray uv = array(face, "uv");
        if (uv.size() < 4) return;
        float u1 = uv.get(0).getAsFloat() / textures.get(texture).width, v1 = uv.get(1).getAsFloat() / textures.get(texture).height;
        float u2 = uv.get(2).getAsFloat() / textures.get(texture).width, v2 = uv.get(3).getAsFloat() / textures.get(texture).height;
        float[][] uvs = {{u1, v1}, {u2, v1}, {u2, v2}, {u1, v2}};
        int turn = face.has("rotation") ? (face.get("rotation").getAsInt() / 90 & 3) : 0;
        Part.Corner[] corners = new Part.Corner[4];
        for (int i = 0; i < 4; i++) {
            float[] t = uvs[(i - turn + 4) % 4];
            corners[i] = new Part.Corner(at[i][0], at[i][1], at[i][2], t[0], t[1]);
        }
        part.faces.add(new Part.Face(texture, nx, ny, nz, corners));
    }

    private void mesh(Part part, JsonObject o) {
        JsonObject vertices = object(o, "vertices"), faces = object(o, "faces");
        if (vertices == null || faces == null) return;
        for (Map.Entry<String, JsonElement> e : faces.entrySet()) {
            JsonObject face = e.getValue().getAsJsonObject();
            if (!face.has("texture") || face.get("texture").isJsonNull()) continue;
            int texture = face.get("texture").getAsInt();
            if (texture < 0 || texture >= textures.size()) continue;
            JsonObject uv = object(face, "uv");
            List<Part.Corner> corners = new ArrayList<>();
            for (JsonElement key : array(face, "vertices")) {
                JsonArray p = vertices.has(key.getAsString()) ? vertices.getAsJsonArray(key.getAsString()) : null;
                if (p == null) continue;
                float u = 0, v = 0;
                if (uv != null && uv.has(key.getAsString())) {
                    JsonArray t = uv.getAsJsonArray(key.getAsString());
                    u = t.get(0).getAsFloat() / textures.get(texture).width;
                    v = t.get(1).getAsFloat() / textures.get(texture).height;
                }
                corners.add(new Part.Corner(p.get(0).getAsFloat() + part.origin[0], p.get(1).getAsFloat() + part.origin[1],
                        p.get(2).getAsFloat() + part.origin[2], u, v));
            }
            if (corners.size() < 3) continue;
            float[] normal = normal(corners);
            if (corners.size() > 3) round(corners, normal);
            part.faces.add(new Part.Face(texture, normal[0], normal[1], normal[2], corners.toArray(new Part.Corner[0])));
        }
    }

    private static float[] normal(List<Part.Corner> c) {
        Part.Corner a = c.get(0), b = c.get(1), d = c.get(2);
        float ux = b.x() - a.x(), uy = b.y() - a.y(), uz = b.z() - a.z(), vx = d.x() - a.x(), vy = d.y() - a.y(), vz = d.z() - a.z();
        float x = uy * vz - uz * vy, y = uz * vx - ux * vz, z = ux * vy - uy * vx;
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        return length < 1e-6f ? new float[]{0, 1, 0} : new float[]{x / length, y / length, z / length};
    }

    /** a mesh's four corners are stored in any order: put them round the middle */
    private static void round(List<Part.Corner> c, float[] n) {
        float x = 0, y = 0, z = 0;
        for (Part.Corner k : c) {
            x += k.x() / c.size();
            y += k.y() / c.size();
            z += k.z() / c.size();
        }
        float cx = x, cy = y, cz = z;
        float ax = c.get(0).x() - cx, ay = c.get(0).y() - cy, az = c.get(0).z() - cz;
        float bx = n[1] * az - n[2] * ay, by = n[2] * ax - n[0] * az, bz = n[0] * ay - n[1] * ax;
        c.sort(Comparator.comparingDouble(k -> {
            float dx = k.x() - cx, dy = k.y() - cy, dz = k.z() - cz;
            return Math.atan2(dx * bx + dy * by + dz * bz, dx * ax + dy * ay + dz * az);
        }));
    }

    private void textures(JsonArray list) {
        for (JsonElement e : list) {
            JsonObject o = e.getAsJsonObject();
            BufferedImage picture = null;
            try {
                String source = string(o, "source");
                int comma = source.indexOf(',');
                if (source.startsWith("data:") && comma > 0) {
                    picture = ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(source.substring(comma + 1))));
                }
            } catch (IOException | IllegalArgumentException bad) {
                picture = null;
            }
            if (picture == null || picture.getWidth() > 4096 || picture.getHeight() > 4096) {
                picture = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
                picture.setRGB(0, 0, 0xFFFF00FF);
            }
            textures.add(new Texture(string(o, "name"), picture, number(o.get("uv_width"), uvWidth),
                    number(o.get("uv_height"), uvHeight)));
        }
        for (Texture base : textures) {
            for (Texture other : textures) if (other.name.equals(base.name + "_e")) base.glow = other;
        }
    }

    private void animations(JsonArray list) {
        for (JsonElement e : list) {
            JsonObject o = e.getAsJsonObject();
            String loop = o.has("loop") ? o.get("loop").getAsString() : "once";
            Anim anim = new Anim(string(o, "name"), number(o.get("length"), 0),
                    loop.equals("loop") ? Anim.Loop.LOOP : loop.equals("hold") ? Anim.Loop.HOLD : Anim.Loop.ONCE);
            JsonObject animators = object(o, "animators");
            if (animators != null) {
                for (Map.Entry<String, JsonElement> entry : animators.entrySet()) {
                    Part part = groups.get(entry.getKey());
                    if (part == null) continue;
                    anim.tracks.add(track(part, array(entry.getValue().getAsJsonObject(), "keyframes")));
                }
            }
            animations.add(anim);
        }
    }

    private Anim.Track track(Part part, JsonArray keyframes) {
        List<Anim.Key> rotation = new ArrayList<>(), position = new ArrayList<>(), scale = new ArrayList<>();
        for (JsonElement e : keyframes) {
            JsonObject k = e.getAsJsonObject();
            String channel = string(k, "channel");
            JsonArray points = array(k, "data_points");
            if (points.isEmpty()) continue;
            float fallback = channel.equals("scale") ? 1 : 0;
            float[] first = point(points.get(0).getAsJsonObject(), channel, fallback);
            float[] last = points.size() > 1 ? point(points.get(1).getAsJsonObject(), channel, fallback) : first;
            Anim.Key key = new Anim.Key(number(k.get("time"), 0), first, last,
                    k.has("interpolation") ? k.get("interpolation").getAsString() : "linear");
            switch (channel) {
                case "rotation" -> rotation.add(key);
                case "position" -> position.add(key);
                case "scale" -> scale.add(key);
                default -> {
                }
            }
        }
        Comparator<Anim.Key> order = Comparator.comparingDouble(Anim.Key::time);
        rotation.sort(order);
        position.sort(order);
        scale.sort(order);
        return new Anim.Track(part, rotation, position, scale);
    }

    private float[] point(JsonObject o, String channel, float fallback) {
        float x = number(o.get("x"), fallback), y = number(o.get("y"), fallback), z = number(o.get("z"), fallback);
        // Blockbench mirrors these when it shows them
        if (!mirroredKeys) {
            if (channel.equals("rotation")) {
                x = -x;
                y = -y;
            } else if (channel.equals("position")) {
                x = -x;
            }
        }
        return new float[]{x, y, z};
    }

    private static float number(JsonElement e, float fallback) {
        if (e == null || e.isJsonNull()) return fallback;
        try {
            return Float.parseFloat(e.getAsString().trim());
        } catch (RuntimeException formula) {
            return fallback; // formulae are not worked out
        }
    }

    private static String string(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
    }

    private static JsonObject object(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonObject() ? o.getAsJsonObject(key) : null;
    }

    private static JsonArray array(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonArray() ? o.getAsJsonArray(key) : new JsonArray();
    }

    private static void vector(JsonObject o, String key, float[] into) {
        JsonArray a = array(o, key);
        for (int i = 0; i < 3 && i < a.size(); i++) into[i] = a.get(i).getAsFloat();
    }
}
