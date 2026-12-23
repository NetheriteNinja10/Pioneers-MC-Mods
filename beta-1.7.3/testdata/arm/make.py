# adds a glowing bracelet on the right arm and a body plate to a copy of the test avatar, to check the first person view
import json, sys, shutil, os
src, out = sys.argv[1], sys.argv[2]
shutil.rmtree(out, ignore_errors=True)
shutil.copytree(src, out)
m = json.load(open(os.path.join(out, 'model.bbmodel')))
cube = dict(m['elements'][0])
cube.update(uuid='11111111-1111-1111-1111-111111111111', name='bracelet')
cube['from'], cube['to'], cube['origin'], cube['inflate'] = [3.5, 13, -2.5], [8.5, 16, 2.5], [5, 22, 0], 0
m['elements'].append(cube)
m['outliner'].append({'uuid': '22222222-2222-2222-2222-222222222222', 'name': 'RightArm', 'origin': [5, 22, 0],
                      'children': [cube['uuid']]})
json.dump(m, open(os.path.join(out, 'model.bbmodel'), 'w'))
