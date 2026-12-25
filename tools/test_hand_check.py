#!/usr/bin/env python3
"""Tests of hand_check.py: python3 tools/test_hand_check.py"""
import os
import struct
import subprocess
import sys
import tempfile
import unittest

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import hand_check as h  # noqa: E402

# a bar 0.4 thick along z, a small box to the side of it that the hand carries
BAR, MAG = ((-0.2, -0.2, -4), (0.2, 0.2, 4)), ((1.9, -0.1, -0.1), (2.1, 0.1, 0.1))


def mesh_bytes(groups):
    def var(v):
        v = v << 1 if v >= 0 else ((-v) << 1) - 1
        out = b''
        while v > 127:
            out += bytes([v & 127 | 128])
            v >>= 7
        return out + bytes([v])

    corners = [[(hi if k >> i & 1 else lo)[i] for i in range(3)] for lo, hi in groups.values() for k in range(8)]
    b = b'HBMMESH1' + struct.pack('>I', len(corners)) + b''.join(struct.pack('>3f', *c) for c in corners)
    b += struct.pack('>I2f', 1, 0, 0) + struct.pack('>I3f', 1, 0, 1, 0) + struct.pack('>I', len(groups))
    quads = [(0, 1, 3, 2), (4, 5, 7, 6), (0, 1, 5, 4), (2, 3, 7, 6), (0, 2, 6, 4), (1, 3, 7, 5)]
    for g, (name, (lo, hi)) in enumerate(groups.items()):
        b += struct.pack('>I', len(name)) + name.encode() + struct.pack('>6f', *lo, *hi) + struct.pack('>I', 6)
        last = 0
        for q in quads:
            b += bytes([4]) + var(0)
            for c in q:
                b += var(g * 8 + c - last) + var(0) + var(0)
                last = g * 8 + c
    return b


def trace(hand, target=None, part='Mag', mag=lambda t: (0, 0, 0)):
    """100 frames of 10 ms; hand(t) = the middle of the hand's end, the arm (1 px = 1/16) coming from below."""
    rows = ['# trace 1  scenario=arms', '0\t0\t0\tC\t-1\tsegment\tgun=hbm:gun_t\tpart=reload']
    for k in range(100):
        t = k * 10
        head = f'{t // 50}\t{t % 50 / 50}\t0\tC\t-1\t'
        for name, move in (('Bar', (0, 0, 0)), ('Mag', mag(t))):
            m = np.eye(4)
            m[:3, 3] = move
            rows.append(head + f'gun_part\tpart={name}\town=true\tpose=' + ','.join(map(str, m.T.ravel())))
        g = np.array(hand(t), float)
        m = np.eye(4)
        m[:3, 3] = g - (-6 / 16, 12 / 16, 0)
        rows.append(head + f'arm\tright=true\tanim=RELOAD\tt={t}\tcrop=12\tslim=false\tbranch=path\tgrip={",".join(map(str, g))}'
                    + '\tm=' + ','.join(map(str, m.T.ravel())))
        at = target(t) if target else g
        rows.append(head + f'arm_target\tright=true\tpart={part}\tw=1.0\tat=' + ','.join(map(str, at)))
    return '\n'.join(rows) + '\n'


def carried(t):
    """The box goes down by 1 and comes back, starting and stopping softly."""
    u = min(t, 990) / 990
    return 0, -np.sin(np.pi * u) ** 2, 0


def with_box(t):
    return np.add((2, -0.1, 0), carried(t))


def aimed(text, aim=1.0):
    """The same trace with the gun aimed, and its bar out of the way: the eye would be in it."""
    out, last = [], None
    for row in text.splitlines():
        cols = row.split('\t')
        if len(cols) > 5 and cols[5] == 'gun_part' and cols[:2] != last:
            last = cols[:2]
            out.append('\t'.join(cols[:5] + ['sway', f'aiming={aim}']))
        if 'part=Bar\t' in row:
            row = row.replace('0.0,0.0,0.0,1.0', '0.0,9.0,0.0,1.0')
        out.append(row)
    return '\n'.join(out) + '\n'


class HandCheckTest(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory()
        self.addCleanup(self.dir.cleanup)
        folder = os.path.join(self.dir.name, 'assets/hbm/models/weapons')
        os.makedirs(folder)
        with open(os.path.join(folder, 't.hbm_mesh'), 'wb') as f:
            f.write(mesh_bytes({'Bar': BAR, 'Mag': MAG}))

    def write(self, text):
        path = os.path.join(self.dir.name, 'trace.tsv')
        with open(path, 'w', encoding='utf-8') as f:
            f.write(text)
        return path

    def check(self, text):
        path = self.write(text)
        s, = h.read_trace(path)
        hand = s['hands']['right']
        r = h.check_hand(hand, s['parts'], [h.load_mesh(self.dir.name, 't')], h.LIMITS,
                         rest=h.at_rest(hand[:1], 70, 16 / 9, h.REST))
        return {k for k in h.LIMITS if k in r and r[k][1]}, r, path

    def test_a_hand_with_the_part_it_holds_is_clean(self):
        bad, r, path = self.check(trace(with_box, with_box, mag=carried))
        self.assertEqual(set(), bad, r)
        run = subprocess.run([sys.executable, '-I', h.__file__, path, '--assets', self.dir.name, '--mesh', 'hbm:gun_t=t',
                              '--no-rest'])
        self.assertEqual(0, run.returncode)

    def test_a_hand_that_slips_on_the_gun_in_a_shot(self):
        # the gun kicks; in one frame the hand is 0.045 off its grip
        kick = lambda t: (0, 0.3 * np.sin(np.pi * t / 990), 0)

        def shot(off, anim='CYCLE', branch='hold'):
            rows = []
            text = trace(lambda t: np.add(kick(t), (2, -0.1 + (off if t == 400 else 0), 0)))
            for row in text.replace('anim=RELOAD', 'anim=' + anim).replace('branch=path', 'branch=' + branch).splitlines():
                cols = row.split('\t')
                if len(cols) > 6 and cols[6] == 'part=Bar':
                    m = np.eye(4) * [2, 2, 2, 1]
                    m[:3, 3] = kick(int(cols[0]) * 50 + float(cols[1]) * 50)
                    rows.append('\t'.join(cols[:5] + ['gun_frame', 'body=' + ','.join(map(str, m.T.ravel()))]))
                rows.append(row)
            return self.check('\n'.join(rows) + '\n')

        def code(off, real):
            path = shot(off)[2]
            with open(path) as f:
                text = f.read()
            path = self.write(text.replace('part=reload', 'part=reload\ttime=real') if real else text)
            run = subprocess.run([sys.executable, '-I', h.__file__, path, '--no-models', '--no-rest'], stdout=subprocess.PIPE, text=True)
            self.assertEqual(run.returncode == 1, 'slip: 400-410' in run.stdout, run.stdout)
            return run.returncode

        # in real time a frame is longer and the kick goes further in it: a jump is still told from that
        self.assertEqual([0, 1, 1], [code(off, False) for off in (0, 0.017, 0.045)])
        self.assertEqual([0, 0, 1], [code(off, True) for off in (0, 0.017, 0.045)])
        bad, r, _ = shot(0)
        self.assertNotIn('slip', bad)
        self.assertLess(r['slip'][0], 1e-6)
        bad, r, _ = shot(0.045)
        self.assertIn('slip', bad)
        self.assertAlmostEqual(0.045, r['slip'][0], 6)
        self.assertEqual([400, 410], r['slip'][1])
        self.assertFalse({'step', 'jerk', 'shake'} & bad, 'the other measures let it by')
        # a hand that works the gun, or one in a reload, goes where it has to
        self.assertNotIn('slip', shot(0.045, branch='path')[0])
        self.assertNotIn('slip', shot(0.045, anim='RELOAD')[0])

    def test_a_hand_over_the_sights(self):
        ahead = trace(lambda t: (0, 0.3, 2))
        self.assertLessEqual({'sight'}, self.check(aimed(ahead))[0])
        # from the hip, or while the gun comes up, nothing looks through the sights
        for aim in (0, 0.5):
            _, r, _ = self.check(aimed(ahead, aim))
            self.assertNotIn('sight', r)
        # beside the middle
        bad, r, _ = self.check(aimed(trace(lambda t: (0.8, 0.3, 2))))
        self.assertFalse({'sight', 'view'} & bad, r)
        self.assertGreater(r['view'][0], 0)

    def test_a_hand_behind_the_gun_covers_no_sights(self):
        # the box, 0.2 wide, stands between the eye and the middle of the hand; then behind the hand
        for z, hides in ((1, True), (3, False)):
            bad, r, _ = self.check(aimed(trace(lambda t: (0, 0.3, 2), mag=lambda t: (-2, 0, z))))
            self.assertEqual(not hides, 'sight' in bad, r)

    def test_a_hand_that_takes_the_screen(self):
        # close to the eye and off the sights, low on the right
        bad, r, _ = self.check(aimed(trace(lambda t: (-0.17, 0.04, 0.2))))
        self.assertIn('view', bad, r)

    def test_a_hand_left_behind_by_its_part(self):
        # the hand stands while the box goes up from it: the point is far, and so is the box
        up = lambda t: np.negative(carried(t))  # noqa: E731
        bad, r, path = self.check(trace(lambda t: (2, -0.1, 0), lambda t: np.add((2, -0.1, 0), up(t)), mag=up))
        self.assertEqual({'touch', 'off'}, bad, r)
        run = subprocess.run([sys.executable, '-I', h.__file__, path, '--assets', self.dir.name, '--mesh', 'hbm:gun_t=t'],
                             stdout=subprocess.DEVNULL)
        self.assertEqual(1, run.returncode)

    def test_a_point_beside_its_part(self):
        # the hand is where the path wants it, but nothing of the box is there
        beside = lambda t: np.add((3, 0, 0), carried(t))  # noqa: E731
        self.assertEqual({'off'}, self.check(trace(beside, beside, mag=carried))[0])

    def test_a_hand_with_nothing_to_hold(self):
        # on its way past a point of the box, and waiting in the air beside a gun thrown up: no touch asked for
        far = lambda t: (4, -0.1, 0)  # noqa: E731
        for part in 'Mag>Mag', 'Rest':
            self.assertEqual(set(), self.check(trace(far, lambda t: (3, 0, 0), part=part))[0], part)

    def test_an_arm_through_the_gun(self):
        # over to the other side straight through the bar
        across = lambda t: (2 - 4 * t / 990, 0.5, 0)  # noqa: E731
        bad, r, _ = self.check(trace(across, part='Mag>-'))
        self.assertEqual({'through'}, bad, r)
        self.assertEqual(['Bar'], r['through_parts'])
        # under it: clear
        under = lambda t: (2 - 4 * t / 990, -0.3, 0)  # noqa: E731
        self.assertEqual(set(), self.check(trace(under, part='Mag>-'))[0])

    def test_an_arm_through_the_gun_in_real_time(self):
        """Every row of the scenario game has a clock reading of its own: a frame is known by the order of its rows."""
        def live(text, without=None):
            out, n = [], 0
            for row in text.splitlines():
                c = row.split('\t')
                if len(c) > 5 and c[5] == 'segment':
                    c.append('time=real')
                elif len(c) > 5:
                    if c[5] == 'gun_part' and c[6] == 'part=Bar':
                        out.append('\t'.join(c[:1] + [str(float(c[1]) + 1e-4)] + c[2:5]
                                             + ['gun_frame', 'body=' + ','.join(map(str, np.eye(4).ravel()))]))
                    n += 1
                    c[1] = str(float(c[1]) + 2e-4 + n % 4 * 1e-3)
                    if c[5] == without:
                        continue
                out.append('\t'.join(c))
            return '\n'.join(out) + '\n'

        def run(text):
            r = subprocess.run([sys.executable, '-I', h.__file__, self.write(text), '--assets', self.dir.name, '--mesh', 'hbm:gun_t=t',
                                '--no-rest'], stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
            return r.returncode, r.stdout + r.stderr
        clean = trace(with_box, mag=carried)
        sunk = trace(lambda t: (0, 0.1, 0), mag=lambda t: (-2, 0.2, 0))
        code, out = run(live(clean))
        self.assertEqual((0, True, True), (code, 'off 0 ' in out, 'through 0\n' in out), out)
        code, out = run(live(sunk))
        self.assertEqual((1, True), (code, 'through 100!' in out and 'through Bar: 0-990' in out), out)
        # nothing to hold the arm against is no arm clear of the gun
        for kind in 'gun_part', 'arm_target':
            for text in clean, sunk:
                code, out = run(live(text, kind))
                self.assertEqual((2, True), (code, 'gun_part' in out), out)
        # nor is it with the parts missing here and there
        rows = live(clean).splitlines()
        few = [r for k, r in enumerate(rows) if '\tgun_part\t' not in r or k > 60]
        code, out = run('\n'.join(few) + '\n')
        self.assertEqual((2, True), (code, 'not measured, no gun_part or arm_target: ' in out and 'NOT MEASURED in every frame' in out), out)

    def test_off_a_grip_that_sits_in_the_gun(self):
        # the grip is 0.1 deep in the bar's end; the arm leaves it straight out
        def text(hand, part='->Mag', gone=300):
            rows = trace(hand, part=part).split('\n')
            return '\n'.join(r for r in rows if '\tarm_target\t' not in r or
                             int(r.split('\t')[0]) * 50 + float(r.split('\t')[1]) * 50 >= gone)
        edge = BAR[1][0] + 2 / 16 - 0.1
        out = lambda t: (edge + max(t - 300, 0) / 1000, 0.5, 0)  # noqa: E731
        bad, r, _ = self.check(text(out))
        self.assertEqual(set(), bad, r)
        self.assertEqual((['Bar'], True), (r['at_grip_parts'], len(r['at_grip']) > 0))
        # deeper than the grip on the way: not the grip any more
        deeper = lambda t: (edge - max(t - 300, 0) / 1000, 0.5, 0)  # noqa: E731
        self.assertEqual({'through'}, self.check(text(deeper))[0])
        # out of the bar and into it again: only the first frames are the grip's
        again = lambda t: (edge + 0.2 * np.sin(np.pi * max(t - 300, 0) / 300) ** 2, 0.5, 0)  # noqa: E731
        bad, r, _ = self.check(text(again))
        self.assertEqual({'through'}, bad, r)
        self.assertLess(max(r['at_grip']), min(r['through'][1]))
        # as deep, but on the way between two parts
        self.assertEqual({'through'}, self.check(text(out, part='Mag>Rest'))[0])

    def test_the_arm_keeps_its_own_shape(self):
        def scaled(x, y):
            def row(r):
                if '\tarm\t' not in r:
                    return r
                head, m = r.split('\tm=')
                m = np.array(m.split(','), float).reshape(4, 4).T
                end = m[:3, 3] + (-6 / 16, 12 / 16, 0)
                m = np.diag([x, y, x, 1.0])
                m[:3, 3] = end - (-6 / 16 * x, 12 / 16 * y, 0)
                return head + '\tm=' + ','.join(map(str, m.T.ravel()))
            return '\n'.join(map(row, trace(lambda t: (2, -0.3, 3), part='Mag>-').split('\n')))
        for x, y, over in (1, 1, set()), (1.6, 1.6, set()), (1, 1.33, {'stretch'}):
            bad, r, _ = self.check(scaled(x, y))
            self.assertEqual(over, bad, (x, y, r))

    def test_the_hand_keeps_its_size_on_screen(self):
        def seen(t):
            frame = h.read_trace(self.write(trace(t)))[0]['hands']['right']
            return frame, h.at_rest(frame, 70, 16 / 9, h.REST)
        near, rest = seen(lambda t: (1, 0, 3))
        self.assertAlmostEqual(0.125 / 3 / np.tan(np.radians(35)), rest, 4)
        # as far as at rest, 1/0.9 and 1/0.8 as far
        for z, over in (3, False), (3 / 0.9, False), (3 / 0.8, True):
            r = h.check_hand(seen(lambda t: (1, 0, z))[0], {}, None, h.LIMITS, rest=rest)
            self.assertAlmostEqual(3 / z, r['screen'][0], 3)
            self.assertEqual(over, bool(r['screen'][1]), r)
        # off the screen a hand has no size
        r = h.check_hand(seen(lambda t: (1, -9, 9))[0], {}, None, h.LIMITS, rest=rest)
        self.assertEqual((1.0, []), r['screen'])
        # at rest below the screen: the usual size, or its own if that is less; behind the eye: the usual one
        self.assertLess(seen(lambda t: (1, -9, 3))[1], h.REST)
        self.assertEqual(h.REST, seen(lambda t: (1, -9, 0.5))[1])
        self.assertEqual(h.REST, seen(lambda t: (1, 0, -1))[1])
        self.assertEqual(h.REST, h.at_rest([], 70, 16 / 9, h.REST))

    def test_the_hand_keeps_its_own_size(self):
        def grown(hand, by, since=500):
            frames = h.read_trace(self.write(trace(hand)))[0]['hands']['right']
            for f in frames:
                if f['time'] >= since:
                    f['m'][:3, :3] *= by
            return frames

        def grow(frames, size):
            return h.check_hand(frames, {}, None, h.LIMITS, size=size)['grow']
        in_view, below = (lambda t: (1, 0, 3)), (lambda t: (1, -9, 3))
        rest = h.size_at_rest(grown(in_view, 1))
        self.assertAlmostEqual(0.25, rest)
        # known though nobody sees it there: a hand big all the time it is in view has grown
        self.assertAlmostEqual(0.25, h.size_at_rest(grown(below, 1)))
        self.assertAlmostEqual(1.4, grow(grown(in_view, 1.4, 0), h.size_at_rest(grown(below, 1)))[0], 3)
        self.assertIsNone(h.size_at_rest([]))
        for by, over in (1, False), (1.14, False), (1.5, True):
            value, times = grow(grown(in_view, by), rest)
            self.assertAlmostEqual(by, value, 3)
            self.assertEqual(over, bool(times))
        # smaller than at rest: by the rule for its size on screen, though it comes nearer and is as big there
        for by, over in (1, False), (0.87, False), (0.68, True):
            r = h.check_hand(grown(in_view, by), {}, None, h.LIMITS, size=rest)
            self.assertAlmostEqual(by, r['shrink'][0], 3)
            self.assertEqual(over, bool(r['shrink'][1]))
        on_screen = h.at_rest(grown(in_view, 1)[:1], 70, 16 / 9, h.REST)
        near = h.check_hand(grown(lambda t: (0.5, 0, 3 if t < 500 else 1.8), 0.68), {}, None, h.LIMITS, rest=on_screen, size=rest)
        self.assertEqual([], near['screen'][1])
        self.assertTrue(near['shrink'][1])
        # not known at rest or out of view: nothing to shrink from
        self.assertEqual((1.0, []), h.check_hand(grown(in_view, 0.5), {}, None, h.LIMITS)['shrink'])
        self.assertEqual((1.0, []), h.check_hand(grown(below, 0.5), {}, None, h.LIMITS, size=rest)['shrink'])
        # nearer the eye is not bigger
        self.assertAlmostEqual(1, grow(grown(lambda t: (0.3, 0, 1), 1), rest)[0], 3)
        # not known at rest: big all the time in view is no growth, growing in view is; out of view nobody sees it
        self.assertAlmostEqual(1, grow(grown(in_view, 2, 0), None)[0], 3)
        self.assertAlmostEqual(2, grow(grown(in_view, 2), None)[0], 3)
        self.assertEqual((1.0, []), grow(grown(below, 2), rest))

    def test_the_size_of_a_hand_unseen_at_rest(self):
        # its rest is 0.25 thick as ever; in view it is 'by' of that, and the player has a hand of 'beside' to judge by
        def run(by, beside):
            frames = h.read_trace(self.write(trace(lambda t: (1, 0, 3))))[0]['hands']['right']
            for f in frames:
                f['m'][:3, :3] *= by
            r = h.check_hand(frames, {}, None, h.LIMITS, size=0.25, beside=beside)
            return bool(r['grow'][1]), bool(r['shrink'][1]), r.get('sizes')
        self.assertEqual((True, False, None), run(1.5, None))
        # as big as the hand in view, or no other than at its rest: right
        for by, beside in (1.5, 0.375), (1, 0.15), (1, 0.5), (0.7, 0.175):
            self.assertEqual((False, False), run(by, beside)[:2], (by, beside))
        self.assertEqual((True, False), run(2, 0.375)[:2])
        self.assertEqual((False, True), run(0.6, 0.2)[:2])
        for want, got in zip((2, 2, 4 / 3, 4 / 3), run(2, 0.375)[2]):
            self.assertAlmostEqual(want, got, 3)

        def hand(at):
            return h.read_trace(self.write(trace(lambda t: at)))[0]['hands']['right']
        seen, below = hand((1, 0, 3)), hand((1, -9, 3))
        self.assertIsNone(h.size_in_view('hbm:gun_t', seen, below, 70, 16 / 9))
        self.assertIsNone(h.size_in_view('hbm:gun_t', [], seen, 70, 16 / 9))
        self.assertAlmostEqual(0.25, h.size_in_view('hbm:gun_t', below, seen, 70, 16 / 9))
        for gun, size in ('hbm:gun_t', h.USUAL_SIZE), ('hbm:gun_lag', h.USUAL_SIZES['hbm:gun_lag']):
            for other in below, []:
                self.assertEqual(size, h.size_in_view(gun, below, other, 70, 16 / 9))

    def test_the_hand_in_centimetres(self):
        # the carried box is 0.2 wide: at 2 cm a unit is 10 cm, the arm 1/4 of a unit thick, 3 units from the eye
        sizes = os.path.join(self.dir.name, 'sizes.tsv')
        with open(sizes, 'w', encoding='utf-8') as f:
            f.write('# guns\ngun_other,gun_t\tt\tMag\tmax\t2\testimate\tnothing\n')
        path = self.write(trace(lambda t: (1, 0, 3), part='Mag>-'))

        def out(*more):
            return subprocess.run([sys.executable, '-I', h.__file__, path, '--assets', self.dir.name, '--mesh', 'hbm:gun_t=t',
                                   *more], stdout=subprocess.PIPE, text=True).stdout
        self.assertIn('cm: eye 30-30  hand 2.5-2.5  (estimate)', out('--sizes', sizes))
        # a gun whose size is not known has none
        self.assertNotIn('cm:', out())
        # two parts are one length, by the size of the first as it is drawn
        parts = h.read_trace(path)[0]['parts']
        self.assertAlmostEqual(4.1, h.units_per_cm([h.load_mesh(self.dir.name, 't')], parts, (['Mag', 'Bar'], 'min', 0.1, '')) * 1.025, 3)

    def test_the_sizes_beside_the_script(self):
        sizes = h.read_sizes(os.path.join(os.path.dirname(h.__file__), 'gun_sizes.tsv'))
        self.assertEqual((['Rocket'], 'min', 7.0, 'real'), sizes['hbm:gun_stinger'])
        self.assertLessEqual({s[3] for s in sizes.values()}, {'real', 'estimate', 'guess'})

    def test_the_shoulder_end_is_seen(self):
        def seen(y, front):
            frame = h.read_trace(self.write(trace(lambda t: (1, y, 3))))[0]['hands']['right'][0]
            return h.cut_seen(frame, np.array(front, float).reshape(-1, 3, 3), 70, 16 / 9)
        # an arm all in view, one from below the screen, one with something big before it
        self.assertTrue(seen(0, []))
        self.assertFalse(seen(-1.6, []))
        self.assertFalse(seen(0, [[(-9, -9, 1), (9, -9, 1), (0, 9, 1)]]))

    def test_a_held_gun_shows_no_shoulder_end(self):
        def run(at, part='idle', gun='gun_t', aim=None):
            text = trace(lambda t: at, part='Mag>-').replace('part=reload', f'part={part}').replace('hbm:gun_t', 'hbm:' + gun)
            args = [sys.executable, '-I', h.__file__, self.write(text), '--no-models', '--no-rest', *(aim or [])]
            r = subprocess.run(args, stdout=subprocess.PIPE, text=True)
            return r.returncode, r.stdout
        # the arm hangs down from the hand by 0.75; the screen's edge is 0.7 of the depth below its middle
        inside, below = (0.1, 0.3, 1.25), (0.1, -0.4, 1.25)
        for part in sorted(h.HELD | h.FIRED):
            code, out = run(inside, part)
            self.assertEqual((1, True), (code, 'cut 100!' in out), out)
            code, out = run(below, part)
            self.assertEqual(0, code, out)
        # an animation of NTM's may show it: printed, no failure
        for part in 'reload', 'inspect', 'equip', 'reload_end', 'jammed':
            code, out = run(inside, part)
            self.assertEqual((0, True), (code, 'cut on screen: 0-990' in out), out)
        # out at the side of a 16:9 screen, on a 21:9 one still
        aside = (1.95, 0.3, 1.25)
        self.assertEqual(1, run(aside)[0])
        self.assertEqual(0, run(aside, aim=['--cut-aspect', '1.78'])[0])
        self.assertEqual(0, run((2.5, 0.3, 1.25))[0])
        # hands accepted by eye are not excused from it
        self.assertEqual(1, run(inside, gun='gun_g3')[0])
        self.assertEqual(0, run(inside, 'reload', gun='gun_g3')[0])

    def test_the_gun_before_the_shoulder_end_hides_it(self):
        frames = h.read_trace(self.write(trace(lambda t: (0, 0, 3))))[0]['hands']['right']
        plate = {'Plate': np.array([[(-9, -9, 1), (9, -9, 1), (0, 9, 1)]], float)}
        parts = {f['time']: [('Plate', True, np.eye(4))] for f in frames[:60]}
        self.assertEqual(100, h.check_hand(frames, {}, None, h.LIMITS)['cut'][0])
        self.assertEqual(40, h.check_hand(frames, parts, [plate], h.LIMITS)['cut'][0])

    def test_an_accepted_gun_is_printed_and_fails_nothing(self):
        jump = trace(lambda t: (2 if t < 500 else 3, -0.3, 0), part='Mag>-')
        for gun, code in ('gun_t', 1), ('gun_g3', 0):
            path = os.path.join(self.dir.name, 'trace.tsv')
            with open(path, 'w', encoding='utf-8') as f:
                f.write(jump.replace('hbm:gun_t', 'hbm:' + gun))
            run = subprocess.run([sys.executable, '-I', h.__file__, path, '--no-models', '--no-rest'], stdout=subprocess.PIPE, text=True)
            self.assertEqual(code, run.returncode, run.stdout)
            self.assertIn('jerk: 500', run.stdout)

    def test_what_is_not_measured_is_told(self):
        # straight through the bar: with no model there is nothing to see it by, and that is no pass
        path = self.write(trace(lambda t: (2 - 4 * t / 990, 0.5, 0), part='Mag>-'))
        model = '--assets', self.dir.name, '--mesh', 'hbm:gun_t=t'
        for args, code in ((), 2), (('--no-models',), 0), (model, 1), (('--jerk', '-1'), 1):
            run = subprocess.run([sys.executable, '-I', h.__file__, path, '--no-rest', *args], stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
            self.assertEqual(code, run.returncode, (args, run.stdout, run.stderr))
            self.assertEqual(args != model, 'not measured, no model: off, through' in run.stdout, args)
            self.assertEqual(args != model, 'NOT MEASURED, no model: hbm:gun_t' in run.stderr, args)

    def test_a_size_with_no_rest_to_judge_by_is_told(self):
        # far smaller than a usual hand: too small only if it is not so at rest, and only the part idle says that
        far = trace(lambda t: (1, -5.2, 8), part='Mag>-')
        idle = far.replace('part=reload', 'part=idle')
        told = 'the size of 1 NOT CHECKED: no part idle'
        real = far.replace('part=reload', 'part=reload\ttime=real')
        for text, args, code, out in ((far, (), 2, True), (far, ('--no-rest',), 0, True), (far, ('--jerk', '-1'), 1, True),
                                      (idle + far, (), 0, False), (real, (), 0, False)):
            path = self.write(text)
            run = subprocess.run([sys.executable, '-I', h.__file__, path, '--no-models', *args], stdout=subprocess.PIPE, text=True)
            self.assertEqual((code, out), (run.returncode, told in run.stdout), (args, run.stdout))
            self.assertEqual(out, 'size not checked' in run.stdout)
            self.assertEqual(not out, 'screen ' in run.stdout)

    def test_a_gun_with_no_arms_is_not_clean(self):
        # beside a clean gun: one whose arms the game did not draw
        clean = trace(with_box, with_box, mag=carried)
        none = '\n'.join(x for x in clean.split('\n') if '\tarm' not in x)
        for gun, code in ('gun_henry_counter', 2), ('gun_uzi_akimbo', 0):
            path = self.write(clean + none.replace('hbm:gun_t', 'hbm:' + gun))
            run = subprocess.run([sys.executable, '-I', h.__file__, path, '--no-models', '--no-rest'], stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
            self.assertEqual(code, run.returncode, run.stdout)
            self.assertIn(f'hbm:{gun} reload: ', run.stdout)
            self.assertEqual(code == 2, gun in run.stderr)

    def test_a_limit_of_one_hand_in_one_part(self):
        def code(gun, part, size):
            # at rest 3 units from the eye, the shoulder end below the screen, then so much smaller on screen
            near = trace(lambda t: (1, -1.7, 3), part='Mag>-').replace('part=reload', 'part=idle')
            far = trace(lambda t: (1, -1.7, 3 / size), part='Mag>-').replace('part=reload', f'part={part}')
            path = self.write((near + far).replace('hbm:gun_t', gun).replace('right=true', 'right=false'))
            run = subprocess.run([sys.executable, '-I', h.__file__, path, '--no-models', '--no-rest'], stdout=subprocess.PIPE, text=True)
            self.assertIn(f'{gun} {part} left', run.stdout)
            return run.returncode
        stg = 'hbm:gun_stg77'
        self.assertEqual(0, code(stg, 'inspect', 0.7))
        self.assertEqual(1, code(stg, 'inspect', 0.6))
        self.assertEqual(1, code(stg, 'reload', 0.7))
        self.assertEqual(1, code('hbm:gun_t', 'inspect', 0.7))

    def test_frames_left_as_they_are(self):
        # the shoulder end on screen up to the given ms, below its edge from then on
        def run(until, gun='gun_laser_pistol', part='aimshot', right='false'):
            text = trace(lambda t: (0.1, 0.3 if t <= until else -0.4, 1.25), part='Mag>-').replace('part=reload', f'part={part}')
            path = self.write(text.replace('hbm:gun_t', 'hbm:' + gun).replace('right=true', 'right=' + right))
            args = [sys.executable, '-I', h.__file__, path, '--no-models', '--no-rest', '--step', '9', '--jerk', '9', '--jump', '9']
            r = subprocess.run(args, stdout=subprocess.PIPE, text=True)
            return r.returncode, r.stdout
        code, out = run(50)
        self.assertEqual((0, True, False), (code, 'left, cut: 0-50 (' in out, '    cut: ' in out), out)
        # a frame past the stretch counts, and only that one is listed
        code, out = run(60)
        self.assertEqual((1, True, True), (code, 'left, cut: 0-50 (' in out, '    cut: 60\n' in out), out)
        for other in {'gun': 'gun_t'}, {'part': 'aimdry'}, {'right': 'true'}:
            code, out = run(50, **other)
            self.assertEqual((1, False), (code, 'left, cut' in out), out)

    def test_a_jump_and_a_hard_stop(self):
        bad, r, _ = self.check(trace(lambda t: (2 if t < 500 else 3, -0.3, 0), part='Mag>-'))
        self.assertEqual({'step', 'jerk'}, bad, r)
        # fast, then dead still: no frame too long, but the stop is a blow
        bad, r, _ = self.check(trace(lambda t: (1 + 0.5 * min(t / 10, 20), -0.3, 0), part='Mag>-'))
        self.assertEqual({'jerk'}, bad, r)
        self.assertEqual([210.0], r['jerk'][1])

    def test_a_jump_where_the_animation_changes(self):
        def cut(way, last='none', gun=None, part='reload', name='hbm:gun_t', real=False, size=1):
            # the reload till 500 ms, then `last`; gun(t): where the gun is, if the trace tells, drawn at `size`
            rows = []
            for r in trace(way, part='Mag>-').splitlines():
                if '\tarm\t' in r:
                    c = r.split('\t')
                    t = round((float(c[0]) + float(c[1])) * 50)
                    if gun:
                        m = np.diag((size, size, size, 1.0))
                        m[:3, 3] = gun(t)
                        rows.append('\t'.join(c[:5]) + '\tgun_frame\tbody=' + ','.join(map(str, m.T.ravel())))
                    if t >= 500:
                        r = r.replace('anim=RELOAD', 'anim=' + last)
                rows.append(r)
            text = '\n'.join(rows).replace('part=reload', f'part={part}').replace('hbm:gun_t', name) + '\n'
            return text.replace(f'\tpart={part}\n', f'\tpart={part}\ttime=real\n', 1) if real else text

        def jump(t):
            return (2 if t < 500 else 2.3, -0.3, 0)
        bad, r, _ = self.check(cut(jump))
        self.assertEqual({'jump'}, bad, r)
        self.assertEqual([500.0], r['jump'][1])
        # the same with no change of the animation is the step's and the jerk's matter; a steady way over it is no jump
        self.assertNotIn('jump', self.check(trace(jump, part='Mag>-'))[0])
        self.assertEqual(set(), self.check(cut(lambda t: (1 + 0.003 * t, -0.3, 0)))[0])
        # a gun that goes at once and takes the hand along
        self.assertNotIn('jump', self.check(cut(jump, gun=lambda t: jump(t)))[0])
        # it slips on such a gun by 0.05 to the eye, however small the model is drawn; by 0.2 it is a jump
        for slip, bad in (0.05, False), (0.2, True):
            def goes(t):
                return (2 if t < 500 else 2.5 + slip, -0.3, 0)
            text = cut(goes, gun=lambda t: (0 if t < 500 else 0.5, 0, 0), size=0.25)
            self.assertEqual(bad, 'jump' in self.check(text)[0])
            self.assertAlmostEqual(slip, self.check(text)[1]['jump'][0], 3)
        # in real time the rows of one frame are a little apart
        def apart(text):
            rows = [x.split('\t') for x in text.splitlines()]
            for c in rows:
                if len(c) > 5 and c[5] == 'arm':
                    c[1] = repr(float(c[1]) + 0.004)
            return '\n'.join('\t'.join(c) for c in rows) + '\n'
        for gun, code in (lambda t: jump(t), 0), (lambda t: (0, 0, 0), 1), (None, 1):
            run = subprocess.run([sys.executable, '-I', h.__file__, self.write(apart(cut(jump, gun=gun, real=True))), '--no-models', '--no-rest'], stdout=subprocess.PIPE, text=True)
            self.assertEqual((code, code == 1), (run.returncode, 'jump: 500' in run.stdout), run.stdout)
        # the finger on the trigger at once: told of, no failure; a gun accepted by eye is not let off a jump
        for last, name, code in ('CYCLE', 'hbm:gun_t', 0), ('INSPECT', 'hbm:gun_t', 1), ('INSPECT', 'hbm:gun_g3', 1):
            run = subprocess.run([sys.executable, '-I', h.__file__, self.write(cut(jump, last, name=name)), '--no-models', '--no-rest'], stdout=subprocess.PIPE, text=True)
            self.assertEqual((code, code == 0), (run.returncode, 'into a shot: 0.3 at 500' in run.stdout), run.stdout)
        # the frame before hung, its clock (t) did not: told of, no failure; a clock that went on with it lets nothing off
        for clock, code in (490, 0), (780, 1):
            rows = []
            for row in cut(jump, real=True).splitlines():
                c = row.split('\t')
                if len(c) > 5 and c[5] in ('arm', 'arm_target'):
                    t = round((float(c[0]) + float(c[1])) * 50)
                    if t >= 490:
                        c[0], c[1] = str((t + 300) // 50), repr((t + 300) % 50 / 50)
                    if t == 490:
                        c = [f't={clock}' if x.startswith('t=') else x for x in c]
                rows.append('\t'.join(c))
            run = subprocess.run([sys.executable, '-I', h.__file__, self.write('\n'.join(rows) + '\n'), '--no-models', '--no-rest'], stdout=subprocess.PIPE, text=True)
            self.assertEqual((code, code == 0), (run.returncode, 'after a frozen frame: 0.3 at 800' in run.stdout), run.stdout)
        # in real time a frame may be long: only the jump is looked at
        for way, code in (jump, 1), (lambda t: (2 if t < 300 else 2.3, -0.3, 0), 0):
            run = subprocess.run([sys.executable, '-I', h.__file__, self.write(cut(way, real=True)), '--no-models', '--no-rest'], stdout=subprocess.PIPE, text=True)
            self.assertEqual((code, False), (run.returncode, 'jerk' in run.stdout), run.stdout)

    def test_a_steady_way_in_a_slow_game_is_no_jump(self):
        # frames of 90 and of 130 ms by turns, the animation changes in a short one; the hand goes on, or is put 0.4 off
        def run(off):
            steps, at = [], 0
            while at < 990:
                steps.append(at)
                at += 90 if len(steps) % 2 else 130
            change = steps[5]
            text = trace(lambda t: (1 + 0.002 * t + (off if t >= change else 0), -0.3, 0), part='Mag>-')
            keep = {round(s / 10) * 10 for s in steps}
            rows = []
            for row in text.splitlines():
                c = row.split('\t')
                t = round((float(c[0]) + float(c[1])) * 50) if len(c) > 5 and c[5] != 'segment' else None
                if t is None or t in keep:
                    rows.append(row.replace('anim=RELOAD', 'anim=none') if t is not None and t >= change else row)
            return 'jump' in self.check('\n'.join(rows) + '\n')[0]
        self.assertFalse(run(0))
        self.assertTrue(run(0.4))

    def test_a_dart_aside_off_the_grip(self):
        def off_at(way, start):
            # on the grip till start, then on its path
            rows = trace(way).splitlines()
            time = [round((float(r.split('\t')[0]) + float(r.split('\t')[1])) * 50) if r[0] != '#' else 0 for r in rows]
            return '\n'.join(r for r, t in zip(rows, time) if '\tarm_target\t' not in r or t >= start) + '\n'

        def aside(t):
            # 0.8 to the side and back in 160 ms, on its way up a little
            u = min(max(t - 100, 0), 160) / 160
            return 1 + 0.8 * np.sin(np.pi * u), 0.5 + 0.3 * u, 4

        def straight(t):
            u = min(max(t - 100, 0), 200) / 200
            return 1 + 0.8 * u * u * (3 - 2 * u), 0.5 + 0.3 * u, 4

        over, r, _ = self.check(off_at(aside, 100))
        self.assertIn('hook', over)
        self.assertGreater(r['hook'][0], 120)
        self.assertNotIn('hook', self.check(off_at(straight, 100))[0])
        # the same there and back in the middle of its path: a bolt pulled and let go
        self.assertNotIn('hook', self.check(off_at(lambda t: aside(t - 300), 0))[0])

    def test_a_shaking_hand(self):
        bad, r, _ = self.check(trace(lambda t: (2, -0.1 + 0.01 * (t // 10 % 2), 0)))
        self.assertEqual({'shake'}, bad, r)
        # turning back once is no shaking
        self.assertEqual(set(), self.check(trace(lambda t: (2, -0.3 + 0.0005 * abs(t - 500), 0), part='Mag>-'))[0])


if __name__ == '__main__':
    unittest.main()
