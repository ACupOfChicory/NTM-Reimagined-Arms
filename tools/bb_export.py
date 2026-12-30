#!/usr/bin/env python3
"""Moves guns drawn in Blockbench (.obj and .png exported from it) into the mod's resources, in the formats NTM reads.

    python3 tools/bb_export.py <folder of the models> <assets/ntmgunfeel directory>

Every object of a gun's files is a part, by its name (RENAMED). The gun's own picture and its attachments' become one
(ATLAS: side by side), so a gun has one texture. Writes models/weapons/<name>.obj and .hbm_mesh, textures/models/weapons/
<name>.png. In NTM's models z is forward, y up, x to the gun's left.
"""
import os
import sys

from PIL import Image

import gl54_export as out

# name: (scale, the point that becomes the origin, turned about y by 180 degrees, [(obj, {picture's word in the .mtl or '': png})])
GUNS = {
    'mandrake': (0.85, (0.0, 1.2, 0.6), False, [('Мандрейк/mandreik_gun.obj', {'': 'Мандрейк/mandreik_gun.png'}),
                                               ('Мандрейк/mandreik_mode.obj', {'': 'Мандрейк/mandreik_mode.png'})]),
    'selfcharger': (1.12, (0.0, -0.6, 0.1), False, [('Самозарядник/samozaryadnik_gun.obj', {'': 'Самозарядник/samozaryadnik_gun.png'}),
                                                   ('Самозарядник/samozaryadnik_mode.obj', {'': 'Самозарядник/samozaryad_mode.png'})]),
    'nauseator': (1.85, (0.0, 0.5, 0.65), True, [('Тошнитель/nauseator_gun.obj', {'': 'Тошнитель/nauseator_gun.png', 'ball': 'Тошнитель/ball.png'})]),
}
RENAMED = {'Scoup': 'Sight', 'Scoup2x': 'Scope', 'Scoup4x': 'Scope', 'Cylinder': 'Gun', 'ElectroShoker': 'Shocker', 'GravityMod': 'Gravity', 'Breechblock': 'Bolt'}


def material_pictures(obj, pictures):
    """the .mtl's materials: {name: png}, by the picture each names"""
    found, name = {}, None
    with open(obj[:-4] + '.mtl', encoding='utf-8') as f:
        for line in f:
            p = line.split()
            if p[:1] == ['newmtl']:
                name = p[1]
            elif p[:1] == ['map_Kd']:
                found[name] = next((v for k, v in pictures.items() if k and p[1].startswith(k)), pictures[''])
    return found


def read(obj, materials):
    """[(part, [(corners' positions, uvs with v up, picture)])]"""
    points, uvs, parts, picture = [], [], [], None
    with open(obj, encoding='utf-8') as f:
        for line in f:
            p = line.split()
            if not p:
                continue
            if p[0] == 'v':
                points.append(tuple(map(float, p[1:4])))
            elif p[0] == 'vt':
                uvs.append(tuple(map(float, p[1:3])))
            elif p[0] == 'o':
                parts.append((RENAMED.get(p[1], p[1]), []))
            elif p[0] == 'usemtl':
                picture = materials.get(p[1])
            elif p[0] == 'f':
                at = [tuple(int(x) for x in c.split('/')[:2]) for c in p[1:]]
                parts[-1][1].append(([points[a - 1] for a, _ in at], [uvs[b - 1] for _, b in at], picture))
    return parts


def normal(c):
    """Newell's: right for a face that is not quite flat"""
    n = [0.0, 0.0, 0.0]
    for a, b in zip(c, c[1:] + c[:1]):
        n[0] += (a[1] - b[1]) * (a[2] + b[2])
        n[1] += (a[2] - b[2]) * (a[0] + b[0])
        n[2] += (a[0] - b[0]) * (a[1] + b[1])
    length = out.norm(n)
    return tuple(x / length for x in n) if length > 1e-12 else None


def export(name, source, assets):
    scale, origin, turned, files = GUNS[name]
    pictures, at, width = {}, {}, 0
    for _, named in files:
        for png in named.values():
            pictures[png] = Image.open(os.path.join(source, png)).convert('RGBA')
            at[png] = width
            width += pictures[png].width
    height = max(p.height for p in pictures.values())
    atlas = Image.new('RGBA', (width, height))
    for png, p in pictures.items():
        atlas.paste(p, (at[png], 0))

    def place(p):
        x, y, z = (-p[0], p[1], -p[2]) if turned else p
        return tuple((c - o) * scale for c, o in zip((x, y, z), origin))

    groups, lost = [], 0
    for obj, named in files:
        obj = os.path.join(source, obj)
        for part, faces in read(obj, material_pictures(obj, named)):
            made = []
            for corners, uv, png in faces:
                corners = [place(c) for c in corners]
                n = normal(corners)
                if n is None or png is None:
                    lost += 1
                    continue
                p = pictures[png]
                uv = [((at[png] + min(1.0, max(0.0, u)) * p.width) / width, (1.0 - min(1.0, max(0.0, v))) * p.height / height) for u, v in uv]
                whole = list(zip(corners, uv, [n] * len(corners)))
                for face in [whole] if len(whole) <= 4 else [[whole[0], whole[i], whole[i + 1]] for i in range(1, len(whole) - 1)]:
                    made.append((face, n))
            groups.append((part, made))
    names = [g for g, _ in groups]
    if len(set(names)) != len(names):
        raise SystemExit('two parts of one name: %s' % names)

    def path(*parts):
        p = os.path.join(assets, *parts)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        return p
    with open(path('models', 'weapons', name + '.obj'), 'w') as f:
        f.write(out.encode_obj(name, groups).replace('gl54_export', 'bb_export', 1))
    with open(path('models', 'weapons', name + '.hbm_mesh'), 'wb') as f:
        f.write(out.encode_mesh(groups))
    rows = atlas.tobytes()
    out.write_png(path('textures', 'models', 'weapons', name + '.png'), width, height, [rows[i * width * 4:(i + 1) * width * 4] for i in range(height)])
    print(name, '%dx%d' % (width, height), 'faces without an area or a picture:', lost)
    for part, faces in groups:
        c = [p for f, _ in faces for p, _, _ in f]
        print('  %-10s' % part, len(faces), ' '.join('%.2f..%.2f' % (min(p[i] for p in c), max(p[i] for p in c)) for i in range(3)))


if __name__ == '__main__':
    for gun in GUNS:
        export(gun, sys.argv[1], sys.argv[2])
