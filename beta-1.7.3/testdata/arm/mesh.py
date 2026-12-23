# a copy of the test avatar with a mesh pyramid on the head, a glowing texture and the player's own skin hidden
import base64, io, json, os, shutil, sys
from PIL import Image
src, out = sys.argv[1], sys.argv[2]
shutil.rmtree(out, ignore_errors=True)
shutil.copytree(src, out)
m = json.load(open(os.path.join(out, 'model.bbmodel')))
tex = m['textures'][0]
base = Image.open(io.BytesIO(base64.b64decode(tex['source'].split(',', 1)[1]))).convert('RGBA')
glow = Image.new('RGBA', base.size, (0, 0, 0, 0))
for x in range(0, base.width, 2):
    for y in range(0, base.height, 2):
        glow.putpixel((x, y), (255, 60, 255, 255))
buf = io.BytesIO()
glow.save(buf, 'PNG')
extra = dict(tex)
extra.update(name=tex['name'].removesuffix('.png') + '_e', source='data:image/png;base64,' + base64.b64encode(buf.getvalue()).decode(),
             uuid='33333333-3333-3333-3333-333333333333')
m['textures'].append(extra)
w, h = m.get('resolution', {}).get('width', 64), m.get('resolution', {}).get('height', 64)
verts = {'a': [-6, 0, -6], 'b': [6, 0, -6], 'c': [6, 0, 6], 'd': [-6, 0, 6], 't': [0, 9, 0]}
def face(keys):
    uv = [[0, 0], [w, 0], [w, h], [0, h]]
    return {'vertices': keys, 'uv': {k: uv[i] for i, k in enumerate(keys)}, 'texture': 0}
mesh = {'type': 'mesh', 'name': 'hat', 'uuid': '44444444-4444-4444-4444-444444444444', 'origin': [0, 36, 0], 'rotation': [0, 0, 0],
        'vertices': verts, 'faces': {'n': face(['a', 'b', 't']), 'e': face(['b', 'c', 't']), 's': face(['c', 'd', 't']),
                                     'w': face(['d', 'a', 't']), 'u': face(['a', 'c', 'b', 'd'])}}
m['elements'].append(mesh)
head = next(o for o in m['outliner'] if isinstance(o, dict) and o.get('name') == 'Head')
head['children'].append(mesh['uuid'])
json.dump(m, open(os.path.join(out, 'model.bbmodel'), 'w'))
open(os.path.join(out, 'script.lua'), 'a').write('\nvanilla_model.PLAYER:setVisible(false)\n')
print(tex['name'], w, h)
