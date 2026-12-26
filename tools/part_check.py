#!/usr/bin/env python3
"""Find the parts of a gun that move with no hand at them, in a trace with the gun's parts (-Ptrace -PtraceParts, any scenario).

    python3 -I tools/part_check.py TRACE.tsv[.gz] --assets <NTM jar or its unpacked folder> [--mesh hbm:gun_uzi=uzi ...]
                                   [--known tools/parts_alone.tsv] [--gun uzi,g3] [--all]

A part that in life a person moves is moved by a hand. For every animation played, the parts that go as one are measured
against the part the right hand holds at rest: the way they go, and the share of it a hand is with them - no farther than
--near 0.12 of a block, and at their speed. A part led for less than --led 0.7 of its way must be in parts_alone.tsv with the
reason it goes alone (a spring, the kick, a motor, both hands at something else). One that is not is printed with "!", and
the exit code is 1: a new gun or a new animation of NTM's is seen at once. A row marked "open" there is known and still to be
given a hand: printed, no failure.

The models of the guns come from gun_sizes.tsv beside this script and from --mesh, as in hand_check.py. A gun with no model
fails too: nothing of it was measured.
"""
import argparse
import fnmatch
import gzip
import os
import sys
import tempfile

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import hand_check as h  # noqa: E402

TRAVEL, STILL, PAUSE_MS, FAR = 0.04, 0.0015, 35, 9.0
# a recording with no frame for so long says little of what went on meanwhile
HOLE_MS = 80
# drawn anew in another place, not moved there
JUMP = 1.5
OURS = os.path.join(HERE, '../src/main/resources/assets/ntmgunfeel/models/weapons/{}.hbm_mesh')
# those gun_sizes.tsv has no row for
MODELS = {
    'aberrator_eott': 'aberrator', 'am180': 'am180', 'autoshotgun': 'shredder', 'autoshotgun_heretic': 'sexy',
    'autoshotgun_sexy': 'sexy', 'autoshotgun_shredder': 'shredder', 'chemthrower': 'chemthrower', 'congolake': 'congolake',
    'debug': 'lilmac', 'double_barrel': 'sacred_dragon', 'double_barrel_sacred_dragon': 'sacred_dragon', 'fatman': 'fatman', 'fireext': 'fireext',
    'flamer': 'flamethrower', 'flamer_topaz': 'flamethrower', 'flaregun': 'flaregun', 'fliegerfaust': 'fliegerfaust',
    'gl54': 'gl54', 'g3': 'g3', 'g3_zebra': 'g3', 'greasegun': 'greasegun', 'henry': 'henry', 'henry_counter': 'henry', 'henry_lincoln': 'henry',
    'lasrifle': 'lasrifle', 'liberator': 'liberator', 'light_revolver_dani': 'bio_revolver', 'm2': 'm2_browning',
    'maresleg': 'maresleg', 'maresleg_akimbo': 'maresleg', 'maresleg_broken': 'maresleg', 'minigun_dual': 'minigun',
    'minigun_hell': 'minigun', 'missile_launcher': 'missile_launcher', 'missile_launcher_laser': 'missile_launcher',
    'pepperbox': 'pepperbox', 'quadro': 'quadro', 'spas12': 'spas-12', 'star_f': 'star_f', 'star_f_akimbo': 'star_f',
    'uzi_akimbo': 'uzi'}


def gun_name(gun):
    return gun.split(':')[-1].removeprefix('gun_')


def read_known(path):
    """[(guns, animations, parts, reason)]: comma lists, * stands for any letters; an animation may have the only time the
    parts go alone in, RELOAD@1480-1600 ms: at another time they are led. With /0.4 at the end a hand leads that much of the way at least."""
    out = []
    with open(path, encoding='utf-8') as f:
        for n, line in enumerate(f, 1):
            if line.startswith('#') or not line.strip():
                continue
            cols = line.rstrip('\n').split('\t')
            if len(cols) != 4 or not all(c.strip() for c in cols):
                raise ValueError(f'{path}:{n}: guns, animations, parts, reason, with tabs between')
            out.append((*(c.split(',') for c in cols[:3]), cols[3]))
    return out


def reason(known, gun, anim, parts, start=0, end=0, led=1.0):
    """The row's reason if every part of the group has one for this gun and animation, else None."""
    def fits(name, wanted):
        for w in wanted:
            w, _, least = w.partition('/')
            w, _, ms = w.partition('@')
            a, b = map(float, ms.split('-')) if ms else (start, end)
            if fnmatch.fnmatchcase(name, w) and a <= start and end <= b and led >= float(least or 0):
                return True
        return False
    got = []
    for p in parts:
        r = next((r for g, a, q, r in known if fits(gun, g) and fits(anim, a) and fits(p, q)), None)
        if r is None:
            return None
        got.append(r)
    return got[0]


def sample(tris, rng):
    """Points on a part, by area, and some of its corners."""
    size = np.linalg.norm(np.cross(tris[:, 1] - tris[:, 0], tris[:, 2] - tris[:, 0]), axis=1)
    if not len(tris) or size.sum() == 0:
        return None
    t = tris[rng.choice(len(tris), 300, p=size / size.sum())]
    u, v = rng.random((2, 300))
    over = u + v > 1
    u[over], v[over] = 1 - u[over], 1 - v[over]
    inside = t[:, 0] + (t[:, 1] - t[:, 0]) * u[:, None] + (t[:, 2] - t[:, 0]) * v[:, None]
    return np.vstack([inside, tris.reshape(-1, 3)[::max(1, len(tris) * 3 // 200)]])


def points(meshes):
    rng = np.random.default_rng(1)
    return [{k: sample(t, rng) for k, t in m.items()} for m in meshes]


def moved(pts, m):
    return pts @ m[:3, :3].T + m[:3, 3]


def gap(pts, frame):
    """From the nearest of the points to the arm."""
    box = h.arm_box(frame)
    out = np.abs(h.to_box(pts, box)) - box[2]
    return float(np.linalg.norm(np.maximum(out, 0), axis=1).min())


def plays(seg):
    """The animations of a segment, each a list of the hand's frames; NTM's own from the first frame of the gun's parts."""
    out, last = [], None
    for f in seg['hands']['right'] or seg['hands']['left']:
        if f['anim'] in ('none', '-') or f['frame'] not in seg['parts']:
            continue
        if last is None or f['anim'] != last['anim'] or f['t'] < last['t']:
            out.append([])
        out[-1].append(f)
        last = f
    return [p for p in out if len(p) > 3]


def held_part(keys, pts, idle):
    """What the right hand holds at rest: the part nearest to it, the biggest of several as near."""
    def size(k):
        return float(np.prod(np.ptp(pts[k], axis=0) + 0.05))
    at = next((f for f in idle['hands']['right'] if f['frame'] in idle['parts']), None) if idle else None
    if at is not None:
        near = {}
        for name, own, m in idle['parts'][at['frame']]:
            k = (name, own, 1)
            if k in keys:
                near.setdefault(k, gap(moved(pts[k], m), at))
        if near:
            least = min(near.values())
            return max((k for k in near if near[k] <= least + 0.02), key=size)
    return max(keys, key=size)


def corners(p):
    lo, hi = p.min(axis=0), p.max(axis=0)
    return np.array([[(hi if k >> i & 1 else lo)[i] for i in range(3)] + [1] for k in range(8)]).T


def measure(seg, idle, meshes, near):
    """[{anim, parts, held, from, to, way, led, gap}] of a segment, a row for every run of a group of parts."""
    out = []
    for play in plays(seg):
        t = np.array([f['t'] for f in play])
        pose, pts = {}, {}
        for i, f in enumerate(play):
            count = {}
            for name, own, m in seg['parts'][f['frame']]:
                n = count[name, own] = count.get((name, own), 0) + 1
                pose.setdefault((name, own, n), {})[i] = m
        for key in pose:
            for mesh in meshes[:1] if key[1] else meshes[1:]:
                for g, p in mesh.items():
                    if key[0] in ('*', g) and p is not None:
                        pts[key] = p if key not in pts else np.vstack([pts[key], p])
        keys = [k for k in pose if k in pts]
        if not keys:
            continue
        held = held_part([k for k in keys if len(pose[k]) == len(play)] or keys, pts, idle)
        back = {i: np.linalg.inv(m) for i, m in pose[held].items()}
        scale = np.linalg.norm(next(iter(pose[held].values()))[:3, 0])
        rel = {k: {i: back[i] @ m for i, m in pose[k].items() if i in back} for k in keys}
        for g in groups([k for k in keys if k != held], rel, pts, scale, len(play)):
            for a, b in runs(g['way'], t):
                way = g['way'][a:b + 1].sum()
                if way >= TRAVEL:
                    led, least = lead(seg, play, g, pose, pts, rel, scale, a, b, near)
                    out.append({'anim': play[0]['anim'], 'parts': sorted({k[0] for k in g['keys']}), 'held': held[0],
                                'from': t[a], 'to': t[b], 'way': way, 'led': led / way, 'gap': least,
                                'cut': b == len(play) - 1, 'hole': np.diff(t[max(a - 1, 0):b + 2]).max(initial=0)})
    # a round inside the magazine a hand carries is carried too
    led = [r for r in out if r['led'] > 0.7]
    return [r for r in out if r in led or not any(q['anim'] == r['anim'] and q['from'] - 12 <= r['from'] and r['to'] <= q['to'] + 12
                                                  and abs(q['way'] - r['way']) < 0.15 * q['way'] for q in led)]


def groups(keys, rel, pts, scale, frames):
    """The moving parts, those that go as one together, with their way in each frame."""
    out = []
    for k in keys:
        box = corners(pts[k])
        at = {i: (m @ box)[:3] * scale for i, m in rel[k].items()}
        way = np.zeros(frames)
        for i in range(1, frames):
            if i in at and i - 1 in at:
                s = float(np.linalg.norm(at[i] - at[i - 1], axis=0).max())
                way[i] = s if s < JUMP else 0
        if way.sum() < TRAVEL:
            continue
        for g in out:
            r = rel[g['keys'][0]]
            both = [np.linalg.inv(r[i]) @ rel[k][i] for i in rel[k] if i in r]
            if len(both) > 3 and max(np.abs(x - both[0]).max() for x in both) < 0.02 and np.abs(way - g['way']).max() < 0.05:
                g['keys'].append(k)
                break
        else:
            out.append({'keys': [k], 'way': way})
    return out


def runs(way, t):
    idx = np.where(way > STILL)[0]
    if not len(idx):
        return []
    out, a = [], idx[0]
    for x, y in zip(idx, idx[1:]):
        # a slow frame of the game is no pause: the part has to be seen standing
        if t[y - 1] - t[x] > PAUSE_MS:
            out.append((a, x))
            a = y
    return out + [(a, idx[-1])]


def lead(seg, play, g, pose, pts, rel, scale, a, b, near):
    """How much of the way from frame a to b a hand went with the group, and the least gap between them."""
    led, least = 0.0, FAR
    by_frame = {s: {f['frame']: f for f in v} for s, v in seg['hands'].items()}
    for i in range(a, b + 1):
        with_it = False
        for k in g['keys']:
            if i not in pose[k]:
                continue
            here = moved(pts[k], pose[k][i])
            for hand in by_frame.values():
                f, was = hand.get(play[i]['frame']), hand.get(play[i - 1]['frame']) if i else None
                if f is None:
                    continue
                d = gap(here, f)
                least = min(least, d)
                if d < near and was is not None and i - 1 in pose[k] and i in rel[k] and i - 1 in rel[k]:
                    # the hand as the part sees it stays where it is, against the part's own step at that place
                    p, q = (np.linalg.inv(pose[k][j]) @ np.append(x['grip'], 1) for j, x in ((i, f), (i - 1, was)))
                    own = np.linalg.norm(((rel[k][i] - rel[k][i - 1]) @ p)[:3]) * scale
                    with_it |= bool(np.linalg.norm((p - q)[:3]) * scale < 0.5 * own + 0.004)
        led += g['way'][i] if with_it else 0
    return led, least


def read(path):
    if not path.endswith('.gz'):
        return h.read_trace(path)
    t = tempfile.NamedTemporaryFile(suffix='.tsv', delete=False)
    try:
        with t, gzip.open(path) as z:
            t.write(z.read())
        return h.read_trace(t.name)
    finally:
        os.unlink(t.name)


def load(assets, name):
    if not os.path.exists(OURS.format(name)):
        return h.load_mesh(assets, name)
    with open(OURS.format(name), 'rb') as f:
        return h.read_mesh(f.read())


def models(given):
    out = dict(MODELS)
    with open(os.path.join(HERE, 'gun_sizes.tsv'), encoding='utf-8') as f:
        for line in f:
            if not line.startswith('#') and line.strip():
                guns, mesh = line.split('\t')[:2]
                out.update((gun_name(g), mesh) for g in guns.split(','))
    out.update((gun_name(g), m) for g, _, m in (x.partition('=') for x in given))
    return out


def main(argv):
    p = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    p.add_argument('trace')
    p.add_argument('--assets', required=True)
    p.add_argument('--mesh', action='append', default=[])
    p.add_argument('--known', default=os.path.join(HERE, 'parts_alone.tsv'))
    p.add_argument('--gun')
    p.add_argument('--near', type=float, default=0.12)
    p.add_argument('--led', type=float, default=0.7)
    p.add_argument('--all', action='store_true', help='print the known ones and those a hand leads as well')
    a = p.parse_args(argv)
    known, mesh, loaded, idle = read_known(a.known), models(a.mesh), {}, {}
    segments = [s for s in read(a.trace) if not a.gun or gun_name(s['gun']) in a.gun.split(',')]
    for s in segments:
        if s['part'] == 'idle' or s['gun'] not in idle and s['hands']['right']:
            idle[s['gun']] = s
    bad, open_, seen, shown, rows = 0, 0, 0, set(), []
    print('\t'.join(('gun', 'part', 'animation', 'ms', 'way', 'led', 'gap', 'what', 'reason')))
    for s in segments:
        gun = gun_name(s['gun'])
        if reason(known, gun, '*', ['*']):
            continue
        if gun not in mesh:
            if gun not in shown:
                print(f'! {gun}: no model given, nothing measured (--mesh {s["gun"]}=...)')
                bad += 1
            shown.add(gun)
            continue
        if mesh[gun] not in loaded:
            loaded[mesh[gun]] = points([load(a.assets, m) for m in mesh[gun].split('+')])
        rows += [(gun, s['part'], r) for r in measure(s, idle.get(s['gun']), loaded[mesh[gun]], a.near)]
    for gun, part, r in rows:
        # broken off in the middle: judged by the whole of the same move, if the trace has that
        if r['cut'] and any(g == gun and q['anim'] == r['anim'] and not q['cut'] and set(r['parts']) <= set(q['parts'])
                            and q['from'] <= r['from'] + 60 and q['to'] >= r['to'] for g, _, q in rows):
            continue
        seen += 1
        why = 'a hand' if r['led'] > a.led else reason(known, gun, r['anim'], r['parts'], r['from'], r['to'], r['led'])
        bad += why is None
        is_open = why is not None and why.startswith('open')
        open_ += is_open
        row = (gun, part, r['anim'], ','.join(r['parts']), why)
        if a.all or why is None or is_open and row not in shown:
            print('\t'.join((('! ' if why is None else '') + gun, part, r['anim'], f"{r['from']:.0f}-{r['to']:.0f}", f"{r['way']:.2f}",
                             f"{r['led']:.2f}", f"{r['gap']:.2f}", ','.join(r['parts']) + ' on ' + r['held'], why or 'NO HAND AND NO REASON'
                             + (f" (the game stood for {r['hole']:.0f} ms here: record it again)" if r['hole'] > HOLE_MS else ''))))
        shown.add(row)
    print(f'{seen} moves of parts, {bad} with no hand and no reason, {open_} still open')
    if not seen:
        print('part_check: no part moved, nothing checked')
    return 1 if bad or not seen else 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
