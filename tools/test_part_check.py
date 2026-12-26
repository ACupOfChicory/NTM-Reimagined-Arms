#!/usr/bin/env python3
"""Tests of part_check.py: python3 tools/test_part_check.py"""
import contextlib
import io
import os
import sys
import tempfile
import unittest

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import part_check as c  # noqa: E402
from test_hand_check import mesh_bytes  # noqa: E402

BODY, SLIDE = ((-0.2, -0.2, -4), (0.2, 0.2, 4)), ((-0.2, 0.3, -1), (0.2, 0.6, 1))


def text(m):
    return ','.join(f'{x:.6f}' for x in m.T.flatten())


def shift(x=0.0, y=0.0, z=0.0):
    m = np.eye(4)
    m[:3, 3] = x, y, z
    return m


def trace(path, hand_goes, back=1.0, gun='hbm:gun_new', without=(), broken_off=None):
    """A slide drawn back over ten frames; the left hand at it, going with it or not. The right one holds the body."""
    def arm(right, anim, t, m):
        return (f'arm\tright={str(right).lower()}\tanim={anim}\tt={t}\tcrop=12\tslim=false\tbranch=hold\t'
                f'grip={",".join(f"{v:.6f}" for v in m[:3, 3])}\tm={text(m)}')
    rows = ['# trace 1']
    for tick, part, anim in ((0, 'idle', 'none'), (100, 'reload', 'RELOAD'), (200, 'cut', 'RELOAD'))[:2 if broken_off is None else 3]:
        rows.append(f'{tick}\t0\t0\tC\t-\tsegment\tgun={gun}\tpart={part}')
        for i in range(broken_off if part == 'cut' else 30):
            if i in without:
                continue
            z = 0.0 if part == 'idle' else back * min(max(i - 10, 0), 10) / 10
            head = f'{tick + i}\t0\t0\tC\t-\t'
            rows.append(head + f'gun_part\tpart=Body\town=true\tpose={text(shift())}')
            rows.append(head + f'gun_part\tpart=Slide\town=true\tpose={text(shift(z=z))}')
            rows.append(head + arm(True, anim, i * 10, shift(y=-0.3, z=3)))
            rows.append(head + arm(False, anim, i * 10, shift(y=0.6, z=z if hand_goes else 0.0)))
    with open(path, 'w', encoding='utf-8') as f:
        f.write('\n'.join(rows) + '\n')


class PartCheckTest(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory()
        self.addCleanup(self.dir.cleanup)
        models = os.path.join(self.dir.name, 'assets/hbm/models/weapons')
        os.makedirs(models)
        with open(os.path.join(models, 'new.hbm_mesh'), 'wb') as f:
            f.write(mesh_bytes({'Body': BODY, 'Slide': SLIDE}))

    def check(self, known='', mesh=True, **how):
        path, table = (os.path.join(self.dir.name, n) for n in ('t.tsv', 'known.tsv'))
        trace(path, **how)
        with open(table, 'w', encoding='utf-8') as f:
            f.write(known)
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            code = c.main([path, '--assets', self.dir.name, '--known', table] + (['--mesh', 'hbm:gun_new=new'] if mesh else []))
        return code, out.getvalue()

    def test_a_part_alone_fails(self):
        code, out = self.check(hand_goes=False)
        self.assertEqual(1, code, out)
        self.assertIn('Slide on Body\tNO HAND AND NO REASON', out)

    def test_a_part_with_a_hand_passes(self):
        code, out = self.check(hand_goes=True)
        self.assertEqual(0, code, out)
        self.assertIn('1 moves of parts, 0 with no hand', out)

    def test_a_reason_in_the_table_passes(self):
        self.assertEqual(0, self.check('new\tRELOAD\tSlide\ta spring\n', hand_goes=False)[0])
        self.assertEqual(0, self.check('n*\tRELOAD@90-210\tSl*\ta spring\n', hand_goes=False)[0])

    def test_a_reason_for_another_time_gun_or_share_does_not(self):
        for row in ('new\tRELOAD@300-400\tSlide\tx\n', 'old\tRELOAD\tSlide\tx\n', 'new\tINSPECT\tSlide\tx\n', 'new\tRELOAD/0.4\tSlide\tx\n'):
            self.assertEqual(1, self.check(row, hand_goes=False)[0], row)

    def test_a_slow_frame_does_not_tear_a_move_in_two(self):
        out = self.check(hand_goes=True, without=range(13, 18))[1]
        self.assertIn('1 moves of parts, 0 with no hand', out)

    def test_a_hole_in_the_recording_is_told_and_no_pass(self):
        code, out = self.check(hand_goes=False, without=range(12, 22))
        self.assertEqual(1, code)
        self.assertIn('record it again', out)

    def test_a_move_broken_off_is_judged_by_the_whole_of_it(self):
        code, out = self.check('new\tRELOAD@90-210/0.5\tSlide\tx\n', hand_goes=True, broken_off=15)
        self.assertEqual(0, code, out)
        self.assertIn('1 moves of parts', out)
        self.assertIn('1 moves of parts, 1 with no hand', self.check(hand_goes=False, broken_off=15)[1])

    def test_an_open_row_is_told_and_passes(self):
        code, out = self.check('new\tRELOAD\tSlide\topen: a hand\n', hand_goes=False)
        self.assertEqual(0, code)
        self.assertIn('1 still open', out)

    def test_nothing_measured_is_no_pass(self):
        self.assertEqual(1, self.check(mesh=False, hand_goes=True)[0])
        self.assertEqual(1, self.check(hand_goes=True, back=0.0)[0])

    def test_the_table_reads(self):
        known = c.read_known(os.path.join(c.HERE, 'parts_alone.tsv'))
        self.assertGreater(len(known), 40)
        self.assertIsNone(c.reason(known, 'star_f', 'RELOAD', ['Slide'], 1410, 1490, 0.0))
        self.assertIsNotNone(c.reason(known, 'star_f', 'RELOAD', ['Slide'], 1500, 1575, 0.0))
        self.assertIsNone(c.reason(known, 'a_new_gun', 'RELOAD', ['Slide'], 0, 100, 0.0))


if __name__ == '__main__':
    unittest.main()
