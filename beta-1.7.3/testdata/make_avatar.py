"""Writes the test avatar: a crown on the head, a tail that wags, and a script that uses both."""
import base64, json, struct, uuid, zlib
from pathlib import Path

def png(w, h, pixel):
    raw = b"".join(b"\0" + b"".join(bytes(pixel(x, y)) for x in range(w)) for y in range(h))
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data))
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b"")

def pixel(x, y):
    if y < 8:  # gold, with a darker rim
        return (255, 200, 40, 255) if x % 4 else (190, 130, 20, 255)
    return (40, 200, 255, 255) if (x + y) % 2 else (20, 140, 200, 255)

texture = png(16, 16, pixel)

def uid(name):
    return str(uuid.uuid5(uuid.NAMESPACE_URL, "pioneers-test/" + name))

def cube(name, a, b, v):
    faces = {f: {"uv": [0, v, 8, v + 8], "texture": 0} for f in ("north", "east", "south", "west", "up", "down")}
    return {"name": name, "box_uv": False, "from": a, "to": b, "origin": [0, 0, 0], "faces": faces, "type": "cube", "uuid": uid(name)}

elements = [
    cube("band", [-4.5, 32, -4.5], [4.5, 34, 4.5], 0),
    cube("jewel", [-1, 34, -4.5], [1, 37, -2.5], 8),
    cube("tail", [-1, 11, 2], [1, 13, 12], 8),
]

def group(name, origin, children):
    return {"name": name, "origin": origin, "uuid": uid("group " + name), "children": children}

outliner = [
    group("Head", [0, 24, 0], [uid("band"), uid("jewel")]),
    group("Body", [0, 24, 0], [group("Tail", [0, 12, 2], [uid("tail")])]),
]

def key(channel, time, x, y, z):
    return {"channel": channel, "data_points": [{"x": str(x), "y": str(y), "z": str(z)}], "uuid": uid(f"{channel}{time}{x}{y}"), "time": time, "interpolation": "linear"}

animations = [{
    "name": "wag", "uuid": uid("wag"), "loop": "loop", "length": 1.0,
    "animators": {uid("group Tail"): {"name": "Tail", "type": "bone", "keyframes": [
        key("rotation", 0.0, 0, -35, 0), key("rotation", 0.5, 0, 35, 0), key("rotation", 1.0, 0, -35, 0)]}},
}]

model = {
    "meta": {"format_version": "4.5", "model_format": "free", "box_uv": False},
    "name": "model", "resolution": {"width": 16, "height": 16},
    "elements": elements, "outliner": outliner, "animations": animations,
    "textures": [{"name": "texture.png", "id": "0", "uuid": uid("texture"), "width": 16, "height": 16, "uv_width": 16, "uv_height": 16,
                  "source": "data:image/png;base64," + base64.b64encode(texture).decode()}],
}

script = '''-- the Pioneers test avatar
vanilla_model.HELMET:setVisible(false)
animations.model.wag:play()
local ticks = 0
function events.tick()
    ticks = ticks + 1
    if ticks == 20 then
        print("pioneers test avatar ticking")
    end
end
function events.render(delta)
    models.model.Head.jewel:setRot(0, (ticks + delta) * 9, 0)
end
'''

out = Path(__file__).parent / "avatar"
(out / "avatar.json").write_text(json.dumps({"name": "Pioneers test", "authors": ["Pioneers"], "version": "0.1.6"}, indent=2))
(out / "model.bbmodel").write_text(json.dumps(model))
(out / "script.lua").write_text(script)
