#!/usr/bin/env python3
"""Check the hands' movement in a trace of the arms scenario (-Ptrace -PtraceParts -Pscenario=arms), frame by frame.

    python3 -I tools/hand_check.py TRACE.tsv --assets <NTM jar or its unpacked folder> --mesh hbm:gun_uzi=uzi ...
                                   [--part reload --part inspect] [--list 8] [--sizes tools/gun_sizes.tsv]

--mesh gun=body[+second]: the gun's model (assets/hbm/models/weapons/<name>.hbm_mesh) and the second one it is drawn
with, if any; without it a gun gets the measures of movement only. Per gun, part of the scenario and hand:

  step      how far the hand goes in one frame (camera space; a speed)                          limit --step   0.72
  jerk      how much that changes from one frame to the next (a jump, a hard stop)               limit --jerk   0.37
  turn      degrees the arm turns in one frame                                                   limit --turn   33
  hook      degrees the way of the hand bends within 60 ms on screen, going faster than 0.06 a frame, in the first
            300 ms off its grip and the last 300 back to it: a dart aside and back                 limit --hook   60
  jump      how far the hand goes in the one frame in which the gun's animation changes, over what it goes in the frames
            beside it in as much time, on the gun or on screen, whichever is less: a hand that was where the old animation
            had it and is where the new one has it. Not the right hand's into a shot, which has the finger on the trigger
            at once: "into a shot", printed only                                                   limit --jump   0.13
            Nor after a frame that hung for over 100 ms in real time: "after a frozen frame", printed only
  twist     the same for the degrees the arm turns                                               limit --twist  30
  swell     the same for its thickness, as a share of it                                         limit --swell  0.08
  shake     times the hand turns back on itself within ten frames, by more than --shake-size     limit --shake  2
  slip      how far the right hand goes in one frame of a shot on the gun, or on a part of it that moves by itself,
            while it is at its grip: the kick takes the hand along, and a small jump of the hand alone is seen (0.045 is
            1% of the screen's height). A gun whose hand takes its time to go over into an animation has a limit of its
            own (SLIPS). Not measured without the gun's own rows (gun_frame)                       limit --slip   0.01
            In the scenario game: 0.02 at least. A longer frame takes in more of the kick, a jump is as big in any
  touch     from the arm to the point of the part it goes for, while it is on a part only        limit --touch  0.05
  off       frames of those in which that part is farther than --touch from the arm              limit 0
  through   frames with a part of the gun, other than those the hand goes between, deeper than
            --deep 0.05 in the arm; only on a path, as an arm at its grip sits in the gun         limit 0
  stretch   the arm's length to its thickness, 1 as the game's own arm; an arm is never drawn out  limit --stretch 1.01
  screen    the thinnest the hand is on screen, to the same hand at rest (part idle), over the frames its end is on
            screen; a hand off the screen at rest goes by --rest 0.142 of the screen's height, or by its own
            thickness there if that is less                                                       limit --screen  0.86
  grow      the thickest the hand itself is while its end is on screen, to the same hand at rest: its own size, not
            what its distance makes of it. A hand off the screen
            at rest is too big only if it is so to the gun's other hand at rest too, or a usual one (USUAL_SIZES), if that
            is off the screen as well; both are printed ('size')                                  limit --grow  1.15
  shrink    the thinnest the hand itself is while its end is on screen, to the same hand at rest, as in 'grow': a hand
            near the eye may be big on screen and still have shrunk                                limit --shrink  0.86
  cut       frames with the arm's shoulder end on screen (--fov 70), not behind the gun: while the gun is only held,
            aimed or fired, the empty gun's click too (HELD, FIRED), on a screen as wide as --cut-aspect 2.33 (21:9; a
            narrower one shows less)  limit 0
            in the other parts, on a screen of --aspect 1.78                                      printed only
  sight     frames with the gun aimed in which an arm covers the middle of the screen, where the sights are (a round spot
            of --sight-spot 0.06 of the screen's height), not behind the gun                      limit 0
  view      how much of the screen an arm covers with the gun aimed, not behind the gun           limit --view   0.25
  in part   how deep the arm sits in the part it holds, with the hand on screen: a palm lies on a rocket, a fist
            closes on a magazine                                                                  printed only
  cm        the hand's depth from the eye and its thickness in real centimetres, over the frames its end is on screen;
            by the real size of a part of the gun from --sizes (gun_sizes.tsv, beside this script)  printed only
  at grip   'through' frames on the way off the grip or back to it, where the arm is still or already in that part as it
            is at the grip: in it in every frame between, and no deeper than at the grip          printed only

The scenario game runs in real time ("time=real" in its segments), its frames are not alike: 'step', 'jerk', 'turn', 'hook' and 'shake'
are not looked at there, and a hand's size is taken from the part's first frame, before the first key. Every row has a clock
reading of its own there: what was drawn in one frame is known by the order of the rows (gun_frame, gun_part, arm, arm_target).

--screen and --shrink are the least allowed, the others the most. A limit passed is marked with "!", its frames listed as <ms of the
animation>. The guns of ACCEPTED are measured and printed as the others, but fail nothing except 'cut' and the
jumps ('jump', 'twist', 'swell');
OWN_LIMITS go before the options; the frames of LEFT are named and not counted. A gun drawn with no arm in a whole part has not been checked at all: it is named, and
the exit is 2; not so for PAIRS. Without its model (--mesh) a gun is not checked for 'off', 'through', 'view' and 'sight':
said under each hand and at the end, and the exit is 2 unless a limit is passed; --no-models if the caller does without them.
The same without the part idle in the trace, for 'screen', 'grow' and 'shrink': nobody knows the hand's size at rest;
--no-rest if the caller does without them.
The same for a gun with its model, frames of whose hand on a path have no gun_part rows or no arm_target: what cannot be
measured is said to be not measured, never 0. Exit 0: all within, 1: not, 2: bad input
or not all measured.
"""
import argparse
import os
import struct
import sys
import zipfile

import numpy as np

LIMITS = {'step': 0.72, 'jerk': 0.37, 'turn': 33.0, 'hook': 60.0, 'jump': 0.13, 'twist': 30.0, 'swell': 0.08, 'shake': 2, 'slip': 0.01, 'touch': 0.05, 'stretch': 1.01, 'screen': 0.86,
          'grow': 1.15, 'shrink': 0.86, 'view': 0.25, 'sight': 0, 'off': 0, 'through': 0, 'cut': 0}

# the parts of a scenario in which the gun is only held, aimed or fired: nobody may see where the arm ends there
HELD = {'idle', 'turn', 'ads', 'shot', 'burst', 'double', 'spray', 'adsspray', 'walk', 'run', 'sneak', 'jump', 'flick', 'adswalk', 'adsflick', 'runads'}
# and those in which the trigger is pulled, aimed or on an empty gun, in the scenario work: in a fight as the shots above
FIRED = {'aimshot', 'dry', 'aimdry'}

# the measures that go by a frame of 10 ms: not for the scenario game, which runs in real time
BY_FRAME = ('step', 'jerk', 'turn', 'hook', 'shake')
# and the limit of 'slip' there. Not a rate: a jump in a long frame would pass for a quick move
REAL_SLIP = 0.02
# judged by the hand at rest, the trace's part idle: without it nobody knows how big the hand ought to be
BY_REST = ('screen', 'grow', 'shrink')
# and what is measured against the gun's model only
BY_MODEL = ('off', 'through', 'view', 'sight')
JUMPS = ('jump', 'twist', 'swell')
SHOTS = {'CYCLE', 'CYCLE_EMPTY', 'CYCLE_DRY', 'ALT_CYCLE'}

# a hand at rest on most guns, in shares of the screen's height: for one that is off the screen at rest
REST = 0.142

# camera units in a frame of 10 ms: slower than this a turn back does not show as a jerk
HOOK_SPEED = 0.06

# their hands were accepted by eye before these limits were set from them
# (The Heretic has the Sexy's settings by sameAs, so its hands go the same way.)
ACCEPTED = {'hbm:gun_g3', 'hbm:gun_panzerschreck', 'hbm:gun_autoshotgun_sexy', 'hbm:gun_autoshotgun_heretic'}

# The thickness of a hand held in view at rest (camera units): most guns' left one; the middle of the pistols'; for a gun that
# is another's likeness, that one's. For a gun neither of whose hands is seen at rest.
USUAL_SIZE = 0.604
USUAL_SIZES = {'hbm:gun_aberrator': 0.514, 'hbm:gun_lag': 0.514,
               'hbm:gun_heavy_revolver_lilmac': 0.49, 'hbm:gun_heavy_revolver_protege': 0.49, 'hbm:gun_debug': 0.49,
               'hbm:gun_laser_pistol_pew_pew': 0.727, 'hbm:gun_laser_pistol_morning_glory': 0.727,
               'hbm:gun_light_revolver_atlas': 0.378}

# a gun in each hand: the mod draws no arms on them
PAIRS = {'hbm:gun_aberrator_eott', 'hbm:gun_light_revolver_dani', 'hbm:gun_maresleg_akimbo', 'hbm:gun_minigun_dual',
         'hbm:gun_star_f_akimbo', 'hbm:gun_uzi_akimbo'}

# limits of one hand in one part of one gun: the barrel is taken out far ahead, a hand kept at one size is small there
OWN_LIMITS = {('hbm:gun_stg77', 'inspect', 'left'): {'screen': 0.65}}

# {(gun, part, hand, measure): (from, to, why)}: one measure of one hand past its limit in these ms, seen and left so;
# printed as 'left', any other frame of it fails as ever
LEFT = {('hbm:gun_laser_pistol', 'aimshot', 'left', 'cut'):
            (0, 50, 'on its grip as the gun comes up to the eye, only at the edge of a 21:9 screen'),
        ('hbm:gun_amat', 'inspect', 'left', 'touch'): (250, 2260, 'it sits in the scope, short of the point named'),
        ('hbm:gun_amat', 'inspect_cut', 'left', 'touch'): (250, 2260, 'it sits in the scope, short of the point named'),
        ('hbm:gun_amat', 'inspect', 'left', 'off'):
            (890, 1010, 'it lags behind the scope thrown up, itself past the edge of the screen')}

# armSwitchMs = 80: the hand goes over into the shot's animation, behind the kick, for that long
SLIPS = {'hbm:gun_liberator': 0.25, 'hbm:gun_autoshotgun_sexy': 0.21, 'hbm:gun_autoshotgun_heretic': 0.21}


# ---------------------------------------------------------------- the models

def read_mesh(b):
    """An .hbm_mesh as {part: triangles (n, 3, 3)}."""
    at = 8

    def table(width):
        nonlocal at
        n = struct.unpack_from('>I', b, at)[0]
        v = np.frombuffer(b, '>f4', n * width, at + 4).reshape(n, width)
        at += 4 + 4 * n * width
        return v.astype(float)

    def delta():
        nonlocal at
        v = shift = 0
        while True:
            c = b[at]
            at += 1
            v |= (c & 127) << shift
            shift += 7
            if not c & 128:
                return (v >> 1) ^ -(v & 1)

    points = table(3)
    table(2)
    table(3)
    groups, out = struct.unpack_from('>I', b, at)[0], {}
    at += 4
    for _ in range(groups):
        n = struct.unpack_from('>I', b, at)[0]
        name = b[at + 4:at + 4 + n].decode()
        at += 4 + n + 24
        faces = struct.unpack_from('>I', b, at)[0]
        at += 4
        p, tris = 0, []
        for _ in range(faces):
            corners = b[at]
            at += 1
            delta()
            face = []
            for _ in range(corners):
                p += delta()
                delta()
                delta()
                face.append(p)
            tris += [(face[0], face[k], face[k + 1]) for k in range(1, corners - 1)]
        out[name] = points[np.array(tris, int).reshape(-1, 3)]
    if at != len(b):
        raise ValueError('not an .hbm_mesh this script reads')
    return out


def load_mesh(assets, name):
    path = f'assets/hbm/models/weapons/{name}.hbm_mesh'
    if os.path.isdir(assets):
        with open(os.path.join(assets, path), 'rb') as f:
            return read_mesh(f.read())
    with zipfile.ZipFile(assets) as z:
        return read_mesh(z.read(path))


# ---------------------------------------------------------------- the trace

def matrix(text):
    return np.array(text.split(','), float).reshape(4, 4).T


def vector(text):
    return np.array(text.split(','), float)


def read_trace(path):
    """[{gun, part, hands: {right: [frame], left: [frame]}, parts: {frame: [(name, own, pose)]}}]; a hand's frame:
    {time, frame (what the gun's parts drawn with it are filed under), t, anim, aim (0 from the hip, 1 aimed), body (the gun,
    if the trace has it), grip, m, crop, slim, branch, at, on, w}."""
    segments, seg, body, told, aim, shown = [], None, None, set(), 0.0, 0
    with open(path, encoding='utf-8') as f:
        for n, line in enumerate(f, 1):
            if line.startswith('#') or not line.strip():
                continue
            cols = line.rstrip('\n').split('\t')
            if len(cols) < 6:
                raise ValueError(f'{path}:{n}: not a trace line')
            kind = cols[5]
            if kind not in ('segment', 'arm', 'arm_target', 'gun_part', 'gun_frame', 'sway'):
                continue
            v = dict(c.partition('=')[::2] for c in cols[6:])
            if kind == 'segment':
                seg = {'gun': v['gun'], 'part': v['part'], 'hands': {'right': [], 'left': []}, 'parts': {}, 'real': v.get('time') == 'real'}
                body, aim = None, 0.0
                segments.append(seg)
                continue
            if seg is None:
                continue
            # drawn before the gun and its hands, in the same frame
            if kind == 'sway':
                aim = float(v.get('aiming', 0))
                continue
            time = round((float(cols[0]) + float(cols[1])) * 50, 2)
            if kind == 'gun_frame':
                body, told, shown = (time, matrix(v['body'])), set(), shown + 1
                continue
            # in real time each row has a clock reading of its own: a frame's rows go by their order, the gun's first
            frame = shown if seg['real'] else time
            if kind == 'gun_part':
                seg['parts'].setdefault(frame, []).append((v['part'], v['own'] == 'true', matrix(v['pose'])))
                continue
            hand = seg['hands']['right' if v['right'] == 'true' else 'left']
            # a gun's row serves each hand once
            if kind == 'arm':
                of_frame = body and (v['right'] not in told if seg['real'] else body[0] == time)
                told.add(v['right'])
                hand.append({'time': time, 'frame': frame, 't': float(v['t']), 'anim': v.get('anim', 'none'),
                             'body': body[1] if of_frame else None, 'grip': vector(v['grip']), 'm': matrix(v['m']),
                             'crop': int(v['crop']), 'slim': v['slim'] == 'true', 'right': v['right'] == 'true',
                             'branch': v['branch'], 'aim': aim, 'at': None, 'on': '-', 'w': 0.0})
            elif hand and hand[-1]['frame'] == frame:
                hand[-1].update(at=vector(v['at']), on=v['part'], w=float(v['w']))
    if not segments:
        raise ValueError(f'{path}: no parts of a scenario in it')
    return segments


# ---------------------------------------------------------------- the arm against the gun

def arm_box(f):
    """The drawn arm as a box in camera space: its middle, its three directions (rows, unit), half its size."""
    m = f['m']
    half = np.array([1.5 if f['slim'] else 2, f['crop'] / 2, 2]) / 16
    middle = np.array([(-1 if f['right'] else 1) * (5.5 if f['slim'] else 6), 12 - f['crop'] / 2, 0]) / 16
    axes = m[:3, :3].T
    size = np.linalg.norm(axes, axis=1)
    return m[:3, :3] @ middle + m[:3, 3], axes / size[:, None], half * size


def to_box(points, box):
    middle, axes, _ = box
    return (points - middle) @ axes.T


def distance(point, box):
    out = np.abs(to_box(point, box)) - box[2]
    return float(np.linalg.norm(np.maximum(out, 0)))


def touches(tris, half):
    """Is any triangle (n, 3, 3), in the box's own axes, in the box of half size `half` (separating axes)."""
    if np.any(half <= 0):
        return False
    near = np.all((tris.min(axis=1) <= half) & (tris.max(axis=1) >= -half), axis=1)
    tris = tris[near]
    if not len(tris):
        return False
    edges = np.roll(tris, -1, axis=1) - tris
    normal = np.cross(edges[:, 0], edges[:, 1])
    apart = np.abs(np.einsum('ij,ij->i', normal, tris[:, 0])) > np.abs(normal) @ half
    for k in range(3):
        for i in range(3):
            axis = np.cross(np.eye(3)[i], edges[:, k])
            along = np.einsum('ij,ikj->ik', axis, tris)
            reach = np.abs(axis) @ half
            apart |= (along.min(axis=1) > reach) | (along.max(axis=1) < -reach)
    return bool(np.any(~apart))


def drawn_parts(meshes, parts):
    """The parts drawn in a frame: [(name, triangles in camera space)]."""
    for name, own, pose in parts:
        for mesh in meshes[:1] if own else meshes[1:]:
            for group, tris in mesh.items():
                if name in ('*', group):
                    yield group, tris @ pose[:3, :3].T + pose[:3, 3]


def depth(local, half):
    """How deep triangles in the box's axes go into it, from its nearest side (0: not in it)."""
    lo, hi = 0.0, float(half.min())
    for _ in range(12):
        mid = (lo + hi) / 2
        lo, hi = (mid, hi) if touches(local, half - mid) else (lo, mid)
    return lo


def stretch(f):
    """How much longer or shorter a pixel of the arm is than it is wide."""
    size = np.linalg.norm(f['m'][:3, :3], axis=0)
    return float(size[1] / size[0])


def on_screen(f, fov, aspect):
    """(thickness of the hand's end in shares of the screen's height, is the end's middle on screen); None behind the
    eye."""
    middle, axes, half = arm_box(f)
    x, y, z = middle + axes[1] * half[1]
    up = np.tan(np.radians(fov) / 2) * z
    return (float(half[2] / up), bool(abs(y) < up and abs(x) < up * aspect)) if z > 0.05 else None


def at_rest(frames, fov, aspect, usual):
    """The thickness to judge a hand by, from its frames of the part idle."""
    seen = [on_screen(f, fov, aspect) for f in frames]
    if not seen or None in seen:
        return usual
    own = float(np.median([v for v, _ in seen]))
    return own if all(on for _, on in seen) else min(own, usual)


def size_at_rest(frames):
    """The hand's own thickness (camera units) in the part idle, seen there or not: a hand that comes from off the screen
    is as big as its gun has it, not as it happens to be when first seen. None without the part."""
    return float(np.median([2 * arm_box(f)[2][2] for f in frames])) if frames else None


def size_in_view(gun, frames, other, fov, aspect):
    """What the player can judge the hand's own thickness by, if its rest is out of his sight: the gun's other hand at rest,
    or else a usual one. None for a hand he sees at rest."""
    def seen(hand):
        return hand and all(v and v[1] for v in (on_screen(f, fov, aspect) for f in hand))
    if not frames or seen(frames):
        return None
    return size_at_rest(other) if seen(other) else USUAL_SIZES.get(gun, USUAL_SIZE)


def read_sizes(path):
    """{gun: ([names of parts], 'max' or 'min', centimetres, how sure)}."""
    out = {}
    with open(path, encoding='utf-8') as f:
        for line in f:
            if line.startswith('#') or not line.strip():
                continue
            guns, _, parts, side, cm, sure = line.rstrip('\n').split('\t')[:6]
            if side not in ('max', 'min') or not float(cm) > 0:
                raise ValueError(f'{path}: {line.strip()}')
            for gun in guns.split(','):
                out['hbm:' + gun] = (parts.split('+'), side, float(cm), sure)
    return out


def units_per_cm(meshes, parts, size):
    """Camera units in a real centimetre, from the first frame that draws the part whose real size is known."""
    names, side, cm, _ = size
    for rows in parts.values():
        for name, own, pose in rows:
            for mesh in meshes[:1] if own else meshes[1:]:
                # the parts of one model share its space, so two make one length whatever each does in the frame
                if name not in ('*', names[0]) or any(n not in mesh for n in names):
                    continue
                extent = np.ptp(np.concatenate([mesh[n].reshape(-1, 3) for n in names]), axis=0)
                extent = extent.max() if side == 'max' else extent.min()
                return float(extent * np.linalg.norm(pose[:3, :3], axis=0).mean() / cm)
    return None


def in_cm(frames, unit, fov, aspect):
    """[(depth from the eye, thickness)] of the hand in centimetres, over the frames its end is on screen."""
    out = []
    for f in frames:
        if (on_screen(f, fov, aspect) or (0, False))[1]:
            middle, axes, half = arm_box(f)
            out.append((float((middle + axes[1] * half[1])[2] / unit), float(2 * half[2] / unit)))
    return out


def hidden(point, tris):
    """Is the point behind any of the triangles, seen from the eye at 0."""
    a, e1, e2 = tris[:, 0], tris[:, 1] - tris[:, 0], tris[:, 2] - tris[:, 0]
    q = np.cross(point, e2)
    det = np.einsum('ij,ij->i', e1, q)
    with np.errstate(divide='ignore', invalid='ignore'):
        u = -np.einsum('ij,ij->i', a, q) / det
        w = np.cross(-a, e1)
        v = w @ point / det
        t = np.einsum('ij,ij->i', e2, w) / det
        return bool(np.any((np.abs(det) > 1e-12) & (u >= 0) & (v >= 0) & (u + v <= 1) & (t > 0) & (t < 1)))


SPOTS = np.array([(x, z) for x in np.linspace(-1, 1, 7) for z in np.linspace(-1, 1, 7)])


def cut_seen(f, tris, fov, aspect):
    """Is the shoulder end of the arm on screen, any of it not behind the gun's triangles."""
    middle, axes, half = arm_box(f)
    p = middle - axes[1] * half[1] + SPOTS[:, :1] * half[0] * axes[0] + SPOTS[:, 1:] * half[2] * axes[2]
    up = np.tan(np.radians(fov) / 2) * p[:, 2]
    p = p[(p[:, 2] > 0.05) & (np.abs(p[:, 1]) < up) & (np.abs(p[:, 0]) < up * aspect)]
    return any(not hidden(q, tris) for q in p)


def rays(fov, aspect, high=36):
    """Directions through the middles of the screen's cells, `high` of them from top to bottom, and how far each is from
    the middle of the screen in shares of its height."""
    wide = round(high * aspect)
    y, x = np.meshgrid((np.arange(high) + 0.5) / high - 0.5, ((np.arange(wide) + 0.5) / wide - 0.5) * aspect, indexing='ij')
    up = 2 * np.tan(np.radians(fov) / 2)
    return np.stack([x.ravel() * up, y.ravel() * up, np.ones(x.size)], axis=1), np.hypot(x, y).ravel()


def covered(f, tris, through):
    """Through which of the rays the arm is seen: they meet its box before any of the gun's triangles."""
    middle, axes, half = arm_box(f)
    start, way = -middle @ axes.T, through @ axes.T
    with np.errstate(divide='ignore', invalid='ignore'):
        a, b = (-half - start) / way, (half - start) / way
    near, far = np.minimum(a, b).max(axis=1), np.maximum(a, b).min(axis=1)
    seen = (far >= near) & (far > 0.05)
    # the point of the box nearest the eye, or the near plane when the eye is in the box
    at = np.maximum(near, 0.05)
    if len(tris) and seen.any():
        d, ahead = through[seen], tris[..., 2]
        # a triangle all to one side of these rays, or behind the eye, stops none of them
        keep = (ahead > 0).any(axis=1)
        for k in (0, 1):
            low, high = d[:, k].min(), d[:, k].max()
            keep &= ~((tris[..., k] < low * ahead).all(axis=1) | (tris[..., k] > high * ahead).all(axis=1))
        # a ray from the eye goes through a triangle when it is on the same side of the planes through the eye and each edge
        p, q, r = np.swapaxes(tris[keep], 0, 1)
        planes = np.cross(q, r), np.cross(r, p), np.cross(p, q)
        one, two, three = (d @ n.T for n in planes)
        whole = one + two + three
        inside = ((one >= 0) & (two >= 0) & (three >= 0) | (one <= 0) & (two <= 0) & (three <= 0)) & (np.abs(whole) > 1e-12)
        ray, tri = np.nonzero(inside)
        depth_there = np.einsum('ij,ij->i', p, planes[0])[tri] / whole[ray, tri]
        stopped = ray[(depth_there > 0) & (depth_there < at[seen][ray])]
        seen[np.flatnonzero(seen)[stopped]] = False
    return seen


# ---------------------------------------------------------------- the measures

def worst(values):
    return max(values, key=lambda v: v[0], default=(0.0, 0.0))[0]


def at_grip(k, name, frames, parts, meshes, deep, known):
    """Is frame k's arm in the part `name` only as it is at its grip: on the way off it or back, never out of the part
    between the grip and here, and no deeper than there. `known`: the depths already measured."""
    on = frames[k]['on']
    way = -1 if on.startswith('->') else 1 if on.endswith('>-') else 0
    if not way:
        return False

    def inside(i):
        if (name, i) not in known:
            box = arm_box(frames[i])
            drawn = drawn_parts(meshes, parts.get(frames[i]['frame'], []))
            known[name, i] = max((depth(to_box(tris, box), box[2]) for n, tris in drawn if n == name), default=0.0)
        return known[name, i]

    here = inside(k)
    while 0 <= k + way < len(frames):
        k += way
        there = inside(k)
        if there <= deep:
            return False
        if frames[k]['at'] is None:
            return here <= there + 0.01
        if frames[k]['on'] != on:
            return False
    return False


def hooks(frames, fov, aspect):
    """[(degrees, ms)]: how far the hand's way bends within 60 ms, near its grip only: farther along the path a hand
    turns back by right, as when it pulls a bolt and lets it go."""
    path = [k for k, f in enumerate(frames) if f['on'] != '-']
    if not path:
        return []
    first, last = frames[path[0]]['time'], frames[path[-1]]['time']
    seen = [(on_screen(f, fov, aspect) or (0, False))[1] for f in frames]
    way = {}
    for k in range(max(path[0], 1), min(path[-1] + 2, len(frames))):
        a, b = frames[k - 1], frames[k]
        v = b['grip'] - a['grip']
        speed = np.linalg.norm(v)
        if seen[k] and speed > HOOK_SPEED and (b['time'] <= first + 300 or b['time'] >= last - 300):
            way[k] = v / speed
    out = []
    for k, v in way.items():
        for j in range(k - 1, 0, -1):
            if not seen[j] or frames[k]['time'] - frames[j]['time'] > 60:
                break
            if j in way:
                out.append((float(np.degrees(np.arccos(np.clip(v @ way[j], -1, 1)))), frames[k]['t']))
    return out


def jumps(frames):
    """[(way, degrees, share, ms, into a shot, after a frozen frame)] of the frames in which the animation or what the hand goes by changes."""
    seen = {}

    def known(i):
        """The arm's end (not the point it holds by, which is another one on a path) and its turn, each in the eye's axes
        and, if known, the gun's; its thickness."""
        if i not in seen:
            f = frames[i]
            axis, half = arm_box(f)[1:]
            at = (f['m'] @ (*((-1 if f['right'] else 1) * (5.5 if f['slim'] else 6) / 16, 12 / 16, 0), 1))
            both = [(at[:3], axis)]
            if f['body'] is not None:
                gun = f['body'][:3, :3]
                # in the eye's units, not the model's: most guns are drawn at a quarter of theirs
                both.append(((np.linalg.inv(f['body']) @ at)[:3] * float(np.linalg.norm(gun, axis=0).mean()), axis @ (gun / np.linalg.norm(gun, axis=0))))
            seen[i] = both, float(half[2])
        return seen[i]

    def between(i, j):
        (a, thick), (b, now) = known(i), known(j)
        return (frames[j]['time'] - frames[i]['time'], [float(np.linalg.norm(q - p)) for (p, _), (q, _) in zip(a, b)],
                [float(np.degrees(np.arccos(np.clip((np.sum(p * q) - 1) / 2, -1, 1)))) for (_, p), (_, q) in zip(a, b)],
                [abs(now / thick - 1)])

    out = []
    for k in range(1, len(frames)):
        a, b = frames[k - 1], frames[k]
        same = a['anim'] == b['anim'] and b['t'] >= a['t'] and a['branch'] == b['branch']
        # a hand that was hidden comes back anew
        if same or b['time'] - a['time'] > 100:
            continue
        # a frame that hung was drawn from the clock it began with, its row is written at its end: the time since is longer
        p, late = frames[k - 2] if k > 1 else a, 0.0
        if p['anim'] == a['anim'] != 'none' and a['t'] >= p['t']:
            late = max(0.0, a['time'] - p['time'] - (a['t'] - p['t']))
        here = between(k - 1, k)
        # a slow game's frames, over 100 ms each, still tell how fast the hand goes
        beside = [between(i - 1, i) for i in (k - 1, k + 1)
                  if 0 < i < len(frames) and 0 < frames[i]['time'] - frames[i - 1]['time'] <= 200]
        most = [min(max(0.0, v - max((o[m][s] / o[0] * here[0] for o in beside if len(o[m]) > s), default=0.0))
                    for s, v in enumerate(here[m])) for m in (1, 2, 3)]
        out.append((*most, b['time'], b['right'] and b['anim'] in SHOTS, b['time'] - a['time'] + late > 100))
    return out


def slips(frames, parts):
    """[(how far the right hand went on what it holds since the frame before, t)] over the shots, the hand at its grip.
    It holds the gun or a part of it that moves by itself: the one it goes with best."""
    out = []
    for a, b in zip(frames, frames[1:]):
        if not all(f['right'] and f['anim'] in SHOTS and f['branch'] == 'hold' and f['body'] is not None for f in (a, b)):
            continue
        (was, before), (now, after) = (([*(m + axes[1] * half[1]), 1], [f['body'], *(p for _, _, p in parts.get(f['frame'], []))])
                                       for f in (a, b) for m, axes, half in (arm_box(f),))
        if len(before) != len(after):
            before, after = before[:1], after[:1]
        out.append((min(float(np.linalg.norm((q @ np.linalg.solve(p, was) - now)[:3])) for p, q in zip(before, after)
                        if min(abs(np.linalg.det(p)), abs(np.linalg.det(q))) > 1e-12), b['t']))
    return out


def check_hand(frames, parts, meshes, limits, deep=0.05, shake_size=0.004, fov=70, aspect=16 / 9,
               rest=REST, size=None, cut_aspect=None, spot=0.06, beside=None):
    """{measure: (value, [ms of the frames past the limit])} of one hand in one part of the scenario."""
    gaps = [b['time'] - a['time'] for a, b in zip(frames, frames[1:])]
    frame = min(gaps, default=0)
    step, jerk, turn, back = [], [], [], []
    for k in range(1, len(frames)):
        a, b = frames[k - 1], frames[k]
        # not over the frames a hidden hand is away
        if gaps[k - 1] > frame * 1.5:
            continue
        v = b['grip'] - a['grip']
        step.append((float(np.linalg.norm(v)), b['t']))
        ra, rb = arm_box(a)[1], arm_box(b)[1]
        turn.append((float(np.degrees(np.arccos(np.clip((np.sum(ra * rb) - 1) / 2, -1, 1)))), b['t']))
        if k > 1 and gaps[k - 2] <= frame * 1.5:
            u = a['grip'] - frames[k - 2]['grip']
            jerk.append((float(np.linalg.norm(v - u)), b['t']))
            if np.dot(u, v) < 0 and min(np.linalg.norm(u), np.linalg.norm(v)) > shake_size:
                back.append((b['time'], b['t']))
    shake = [(sum(1 for other, _ in back if 0 <= time - other < 10 * frame), t) for time, t in back]
    touch, off, through, sunk = [], [], [], []
    for k, f in enumerate(frames):
        if f['at'] is None:
            continue
        box, between = arm_box(f), set(f['on'].split('>'))
        # Rest is a place in the air beside the gun, nothing to hold; "A>A" is the way past a point of A
        held = f['w'] > 0.999 and '>' not in f['on'] and not between & {'-', 'Rest'}
        if held:
            touch.append((distance(f['at'], box), f['t']))
        # a frame without the gun's parts is said to be not measured (below), not that the hand is off its part
        if not meshes or f['w'] < 0.5 or not parts.get(f['frame']):
            continue
        reached = False
        for name, tris in drawn_parts(meshes, parts.get(f['frame'], [])):
            local = to_box(tris, box)
            if name in between:
                reached |= held and touches(local, box[2] + limits['touch'])
                if held and (on_screen(f, fov, aspect) or (0, False))[1]:
                    sunk.append((depth(local, box[2]), f['t']))
            elif touches(local, box[2] - deep):
                through.append((name, k))
        if held and not reached:
            off.append(f['t'])
    long = [(stretch(f), f['t']) for f in frames]
    thick = [(float(2 * arm_box(f)[2][2]), f['t']) for f in frames if (on_screen(f, fov, aspect) or (0, False))[1]]
    own = size or min(thick, default=(1.0, 0.0))[0]
    # not known at rest: by its thinnest on screen, so all its change is growth
    # not seen at rest: it is too big or too small only if it is so to the hand in view as well, whatever it is at its rest
    larger = [(v / max(own, beside or own), t) for v, t in thick]
    smaller = [(v / min(own, beside or own), t) for v, t in thick]
    screen = [(v[0] / rest, f['t']) for f in frames if (v := on_screen(f, fov, aspect)) and v[1]]
    cut = []
    for f in frames:
        tris = [t for _, t in drawn_parts(meshes, parts.get(f['frame'], []))] if meshes else []
        if cut_seen(f, np.concatenate(tris) if tris else np.zeros((0, 3, 3)), fov, cut_aspect or aspect):
            cut.append(f['t'])
    out, moved = {}, jumps(frames)
    out['into_shot'] = max((j[:4] for j in moved if j[4]), default=None)
    out['frozen'] = max((j[:4] for j in moved if j[5] and not j[4]), default=None)
    for name, values in (('step', step), ('jerk', jerk), ('turn', turn), ('hook', hooks(frames, fov, aspect)),
                         ('shake', shake), ('slip', slips(frames, parts)), ('touch', touch),
                         ('stretch', long),
                         *((n, [(j[i], j[3]) for j in moved if not j[4] and not j[5]]) for i, n in enumerate(JUMPS))):
        out[name] = (worst(values), sorted({t for v, t in values if v > limits[name]}))
    out['screen'] = (min(screen, default=(1.0, 0.0))[0], [t for v, t in screen if v < limits['screen']])
    out['grow'] = (max(larger, default=(1.0, 0.0))[0], [t for v, t in larger if v > limits['grow']])
    out['shrink'] = (min(smaller, default=(1.0, 0.0))[0], [t for v, t in smaller if v < limits['shrink']])
    if beside and thick:
        lo, hi = min(thick)[0], max(thick)[0]
        out['sizes'] = lo / own, hi / own, lo / beside, hi / beside
    out['in_part'] = worst(sunk)
    out['cut'] = (len(cut), cut)
    # without the parts what the gun hides of the hand is not known
    aimed = [f for f in frames if f['aim'] > 0.99 and parts.get(f['frame'])] if meshes else []
    if aimed:
        through_screen, off_middle = rays(fov, aspect)
        view, sight, last = [], [], None
        for f in aimed:
            tris = [t for _, t in drawn_parts(meshes, parts[f['frame']])]
            # a hand that keeps still is looked at once
            if last is None or np.abs(last[0] - f['m']).max() > 0.002 or last[1] != f['crop']:
                seen = covered(f, np.concatenate(tris) if tris else np.zeros((0, 3, 3)), through_screen)
                last = f['m'], f['crop'], float(seen.mean()), bool(np.any(seen & (off_middle < spot)))
            view.append((last[2], f['t']))
            if last[3]:
                sight.append(f['t'])
        out['view'] = (worst(view), [t for v, t in view if v > limits['view']])
        out['sight'] = (len(sight), sight)
    if meshes:
        known = {}
        grip = [(name, k) for name, k in through if at_grip(k, name, frames, parts, meshes, deep, known)]
        through = [(name, frames[k]['t']) for name, k in through if (name, k) not in grip]
        out['at_grip'] = sorted({frames[k]['t'] for _, k in grip})
        out['at_grip_parts'] = sorted({name for name, _ in grip})
        out['off'] = (len(off), off)
        out['through'] = (len({t for _, t in through}), sorted({t for _, t in through}))
        out['through_parts'] = sorted({name for name, _ in through})
        # the arm on its path, and nothing to hold it against
        out['unseen'] = [f['t'] for f in frames if f['branch'] == 'path' and (f['at'] is None or not parts.get(f['frame']))]
    return out


def ranges(times, most):
    """10,20,30,90 -> "10-30 90"."""
    runs = []
    for t in sorted(times):
        if runs and t - runs[-1][1] <= 25:
            runs[-1][1] = t
        else:
            runs.append([t, t])
    text = [f'{a:g}' if a == b else f'{a:g}-{b:g}' for a, b in runs]
    return ' '.join(text[:most]) + (f' +{len(text) - most}' if len(text) > most else '')


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument('trace')
    p.add_argument('--assets')
    p.add_argument('--mesh', action='append', default=[])
    p.add_argument('--no-models', action='store_true')
    p.add_argument('--no-rest', action='store_true')
    p.add_argument('--part', action='append')
    p.add_argument('--list', type=int, default=8)
    p.add_argument('--deep', type=float, default=0.05)
    p.add_argument('--shake-size', type=float, default=0.004)
    p.add_argument('--rest', type=float, default=REST)
    p.add_argument('--sizes', default=os.path.join(os.path.dirname(os.path.abspath(__file__)), 'gun_sizes.tsv'))
    p.add_argument('--fov', type=float, default=70)
    p.add_argument('--sight-spot', type=float, default=0.06)
    p.add_argument('--aspect', type=float, default=16 / 9)
    p.add_argument('--cut-aspect', type=float, default=21 / 9)
    for name in ('step', 'jerk', 'turn', 'hook', 'jump', 'twist', 'swell', 'shake', 'slip', 'touch', 'stretch', 'screen', 'grow', 'shrink', 'view'):
        p.add_argument('--' + name, type=float, default=LIMITS[name])
    a = p.parse_args()
    limits = {**LIMITS, **{k: getattr(a, k) for k in ('step', 'jerk', 'turn', 'hook', 'jump', 'twist', 'swell', 'shake', 'slip', 'touch', 'stretch', 'screen', 'grow', 'shrink', 'view')}}
    try:
        meshes = {}
        for entry in a.mesh:
            gun, _, names = entry.partition('=')
            meshes[gun] = [load_mesh(a.assets, n) for n in names.split('+')]
        segments = read_trace(a.trace)
        sizes = read_sizes(a.sizes)
    except (OSError, ValueError, KeyError, TypeError, struct.error) as e:
        print(f'hand_check: {e!r}', file=sys.stderr)
        return 2
    bad = checked = unsized = 0
    empty, blind, unseen = [], set(), set()
    rest = {(s['gun'], hand): at_rest(frames, a.fov, a.aspect, a.rest)
            for s in segments if s['part'] == 'idle' for hand, frames in s['hands'].items()}
    own = {(s['gun'], hand): size_at_rest(frames)
           for s in segments if s['part'] == 'idle' for hand, frames in s['hands'].items()}
    def beside(gun, hand, hands):
        return size_in_view(gun, hands.get(hand), hands.get('left' if hand == 'right' else 'right'), a.fov, a.aspect)
    view = {(s['gun'], hand): beside(s['gun'], hand, s['hands']) for s in segments if s['part'] == 'idle' for hand in s['hands']}
    units = {}
    for s in segments:
        gun = s['gun']
        if gun in sizes and gun in meshes and gun not in units:
            unit = units_per_cm(meshes[gun], s['parts'], sizes[gun])
            if unit:
                units[gun] = unit
    for s in segments:
        if a.part and s['part'] not in a.part:
            continue
        if not any(s['hands'].values()):
            pair = s['gun'] in PAIRS
            print(f'{s["gun"]} {s["part"]}: ' + ('a pair, drawn without arms' if pair else 'NO ARMS in the trace'))
            if not pair:
                empty.append(f'{s["gun"]} {s["part"]}')
            continue
        for hand, frames in s['hands'].items():
            if not frames:
                continue
            mesh = meshes.get(s['gun'])
            if mesh and not s['parts']:
                print(f'hand_check: {s["gun"]} {s["part"]}: no gun_part rows (-PtraceParts)', file=sys.stderr)
                return 2
            own_limits = {**limits, **OWN_LIMITS.get((s['gun'], s['part'], hand), {})}
            own_limits['slip'] = max(own_limits['slip'], SLIPS.get(s['gun'], 0))
            held = s['part'] in HELD | FIRED and not s['real']
            if s['real']:
                own_limits.update(dict.fromkeys(BY_FRAME, float('inf')))
                own_limits['slip'] = max(own_limits['slip'], REAL_SLIP)
                key = s['gun'], hand
                rest[key], own[key] = at_rest(frames[:1], a.fov, a.aspect, a.rest), size_at_rest(frames[:1])
                view[key] = beside(s['gun'], hand, {k: v[:1] for k, v in s['hands'].items()})
            if not held:
                del own_limits['cut']
            sized = own.get((s['gun'], hand)) is not None
            if not sized:
                own_limits.update(dict.fromkeys(BY_REST, float('inf')))
                own_limits.update(dict.fromkeys(('screen', 'shrink'), 0.0))
                unsized += 1
            r = check_hand(frames, s['parts'], mesh, own_limits, a.deep, a.shake_size, a.fov, a.aspect,
                           rest.get((s['gun'], hand), a.rest), own.get((s['gun'], hand)),
                           max(a.aspect, a.cut_aspect) if held else a.aspect, a.sight_spot, view.get((s['gun'], hand)))
            checked += 1
            over, left = {k: v[1] for k, v in r.items() if k in own_limits and v[1]}, {}
            for k in list(over):
                start, end, why = LEFT.get((s['gun'], s['part'], hand, k), (0, -1, ''))
                spared = [t for t in over[k] if start <= t <= end]
                if spared:
                    left[k] = spared, why
                    over[k] = [t for t in over[k] if not start <= t <= end]
                    if not over[k]:
                        del over[k]
            line = '  '.join(f'{k} {v[0]:.3g}{"!" if k in over else ""}' for k, v in r.items()
                             if k in own_limits and own_limits[k] != float('inf') and (sized or k not in BY_REST))
            print(f'{s["gun"]} {s["part"]} {hand}: {line}')
            if not sized:
                print(f'    size not checked, no part idle in the trace: {", ".join(BY_REST)}')
            if not mesh:
                print(f'    not measured, no model: {", ".join(BY_MODEL)}')
                blind.add(s['gun'])
            elif r['unseen']:
                print(f'    not measured, no gun_part or arm_target: {len(r["unseen"])} of {len(frames)} frames: {ranges(r["unseen"], a.list)}')
                unseen.add(s['gun'])
            for k, times in over.items():
                names = ' ' + ','.join(r['through_parts']) if k == 'through' else ''
                print(f'    {k}{names}: {ranges(times, a.list)}')
            for k, (times, why) in left.items():
                print(f'    left, {k}: {ranges(times, a.list)} ({why})')
            if r['into_shot'] and r['into_shot'][0] > limits['jump']:
                print('    into a shot: {:.3g} at {:g}'.format(r['into_shot'][0], r['into_shot'][3]))
            if r['frozen'] and r['frozen'][0] > limits['jump']:
                print('    after a frozen frame: {:.3g} at {:g}'.format(r['frozen'][0], r['frozen'][3]))
            if r.get('sizes'):
                print('    size: {:.2f}-{:.2f} to its rest, off the screen; {:.2f}-{:.2f} to a hand in view at rest'.format(*r['sizes']))
            if r['in_part'] > 0:
                print(f'    in part: {r["in_part"]:.3g}')
            cm = in_cm(frames, units[s['gun']], a.fov, a.aspect) if s['gun'] in units else []
            if cm:
                (near, thin), (far, thick) = np.min(cm, axis=0), np.max(cm, axis=0)
                sure = sizes[s['gun']][3]
                print(f'    cm: eye {near:.0f}-{far:.0f}  hand {thin:.1f}-{thick:.1f}' + ('' if sure == 'real' else f'  ({sure})'))
            if r['cut'][1] and not held:
                print(f'    cut on screen: {ranges(r["cut"][1], a.list)}')
            if r.get('at_grip'):
                print(f'    at grip {",".join(r["at_grip_parts"])}: {ranges(r["at_grip"], a.list)}')
            if over and s['gun'] in ACCEPTED:
                count = [k for k in ('cut', *JUMPS) if k in over]
                print('    accepted: not counted' + (' but for ' + ', '.join(count) if count else ''))
                bad += bool(count)
            else:
                bad += bool(over)
    print(f'{checked} hands checked, {bad} past a limit' + (f', the size of {unsized} NOT CHECKED: no part idle' if unsized else ''))
    if blind:
        print(f'hand_check: {", ".join(BY_MODEL)} NOT MEASURED, no model: {", ".join(sorted(blind))}', file=sys.stderr)
    if unseen:
        print(f'hand_check: {", ".join(BY_MODEL)} NOT MEASURED in every frame, no gun_part or arm_target: {", ".join(sorted(unseen))}', file=sys.stderr)
    if empty:
        print(f'hand_check: no arms drawn, nothing checked: {", ".join(empty)}', file=sys.stderr)
        return 2
    if bad:
        return 1
    return 2 if not checked or unseen or blind and not a.no_models or unsized and not a.no_rest else 0


if __name__ == '__main__':
    sys.exit(main())
