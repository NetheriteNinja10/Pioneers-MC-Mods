"""Writes the renderer's table of Eventide's stars and planets from the galaxy's own layout.

    python scripts/eventide_bodies.py <eventide build>/source renderer-1.21.11/src/main/resources/assets/pioneers_renderer/eventide/bodies.json
"""
import json, sys
sys.dont_write_bytecode = True
sys.path.insert(0, sys.argv[1])
import layout

# hot, middle and cool colour of each kind of star, as its blocks have them
STARS = {'gold': ((255, 240, 190), (255, 196, 64), (232, 120, 24)), 'red': ((255, 186, 90), (240, 92, 28), (150, 22, 14)),
         'blue': ((226, 244, 255), (96, 170, 255), (34, 78, 214)), 'orange': ((255, 226, 150), (255, 150, 40), (206, 74, 16)),
         'white': ((255, 255, 255), (236, 240, 255), (170, 190, 236)), 'teal': ((222, 255, 240), (72, 220, 178), (14, 120, 112)),
         'ember': ((255, 160, 80), (224, 60, 24), (120, 16, 14)), 'brown': ((226, 140, 82), (150, 72, 40), (74, 32, 24)),
         'pale': ((255, 255, 255), (238, 226, 255), (190, 160, 240)), 'lemon': ((255, 255, 214), (255, 238, 96), (226, 176, 26)),
         'purple': ((248, 224, 255), (190, 92, 255), (92, 28, 190))}
# style (see eventide_body.fsh), three colours, atmosphere colour and strength
ROCK, LAVA, LIVING, GAS, ICE, CITY, GLOW, EYE = range(8)
PLANETS = {'crater': (ROCK, (92, 92, 98), (140, 138, 136), (190, 188, 184), (120, 120, 130), 0),
           'lava': (LAVA, (30, 22, 24), (60, 46, 44), (255, 120, 24), (255, 96, 30), .55),
           'earth': (LIVING, (24, 66, 170), (74, 122, 50), (236, 240, 246), (96, 164, 255), 1.0),
           'mars': (ROCK, (104, 48, 32), (164, 82, 50), (206, 132, 92), (230, 140, 100), .45),
           'gas': (GAS, (150, 92, 58), (206, 160, 112), (242, 234, 218), (236, 200, 150), .7),
           'ice': (ICE, (168, 204, 246), (214, 230, 250), (246, 252, 255), (170, 214, 255), .6),
           'crystal': (ICE, (84, 40, 150), (150, 92, 214), (226, 196, 255), (180, 110, 255), .7),
           'ocean': (LIVING, (16, 50, 170), (96, 130, 60), (240, 246, 250), (80, 150, 255), 1.0),
           'desert': (ROCK, (150, 88, 44), (214, 186, 130), (236, 216, 170), (240, 200, 140), .5),
           'jungle': (LIVING, (28, 74, 24), (72, 150, 36), (214, 236, 214), (120, 230, 130), .9),
           'toxic': (ROCK, (52, 66, 22), (130, 132, 34), (214, 206, 80), (190, 220, 60), .9),
           'patina': (ROCK, (150, 84, 60), (84, 140, 116), (110, 190, 160), (120, 210, 180), .4),
           'city': (CITY, (84, 86, 92), (120, 122, 128), (255, 184, 80), (170, 190, 230), .5),
           'shattered': (LAVA, (70, 66, 66), (120, 114, 112), (255, 110, 30), (255, 110, 40), .25),
           'ember': (LAVA, (24, 18, 18), (56, 32, 28), (230, 70, 16), (220, 60, 20), .4),
           'eye': (EYE, (36, 88, 190), (70, 124, 46), (240, 150, 50), (140, 190, 255), .8),
           'sculk': (GLOW, (8, 22, 30), (14, 40, 50), (50, 220, 230), (40, 190, 210), .6),
           'blossom': (LIVING, (56, 146, 190), (236, 150, 190), (250, 232, 240), (255, 180, 214), .9),
           'fungal': (ROCK, (60, 90, 96), (120, 52, 82), (200, 60, 70), (190, 110, 200), .7)}


def unit(rgb): return [round(c / 255, 4) for c in rgb]


def main():
    flat = layout.place()
    extras = {}
    for s in layout.SYSTEMS:
        extras[s['name']] = s['star']
        for n, k, r, p, ex, seed in s['bodies']: extras[n] = ex
    names = [b['name'] for b in flat]
    out = []
    for b in flat[1:]:                                                    # the first is the Maw, which has a shader to itself
        ex = extras[b['name']]
        e = dict(name=b['name'], pos=[int(c) for c in b['pos']], radius=b['rad'])
        if 'kind' not in b:
            neutron = b['type'] == 'neutron'
            e.update(type='neutron' if neutron else 'star', colours=[unit(c) for c in STARS[ex['kind']]])
            if neutron: e['axis'] = list(ex['mag'])
            e['reach'] = 245 if neutron else round(b['rad'] * 1.75)
            e['spots'] = ex.get('spots', 0.)
            e['bands'] = ex.get('bands', 0.)
        else:
            style, *colours, air, thick = PLANETS[b['kind']]
            P = [tuple(c) for c in ex.get('P', []) if min(c) >= 0]
            if P: colours = [P[0], P[len(P) // 2 if len(P) < 5 else 1], P[2]]
            if P and b['kind'] == 'gas': air = P[2]
            rings = ex.get('rings')
            e.update(type=b['type'], style=style, colours=[unit(c) for c in colours], air=unit(air) + [thick],
                     light=names.index(b['system']) - 1, axis=list(ex.get('axis', (.2, 1, .1))))
            if rings: e['ring'] = [rings[0], rings[1]] + unit(rings[2][len(rings[2]) // 2]) + [rings[3]]
            e['reach'] = max(round(b['rad'] * 1.3) + 4, rings[1] + 4 if rings else 0)
        out.append(e)
    with open(sys.argv[2], 'w', newline='\n') as f:
        f.write('[\n' + ',\n'.join(json.dumps(e, default=float) for e in out) + '\n]\n')
    print(len(out), 'bodies')


main()
