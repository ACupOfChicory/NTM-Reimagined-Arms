#!/usr/bin/env python3
"""retarget_steps.py: a leg put where it is asked, a loop made from a made-up walk whose feet stand still on the floor."""
import os
import sys
import unittest

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import retarget_steps as r  # noqa: E402
import steps  # noqa: E402


def walk(way: tuple[float, float], speed: float = 1.2, n: int = 40) -> steps.Steps:
	"""three steps of both legs going `way`: each foot down for six tenths of a cycle, the left half a cycle on"""
	N = 3 * n + 1
	w = np.array(way)
	ankle, high, down = np.zeros((N, 2, 3)), np.zeros((N, 2)), np.zeros((N, 2), bool)
	stand, pace = 0.6, speed * steps.PX / steps.FPS
	half = pace * n * stand / 2
	for i, side in enumerate(r.SIDES):
		for f in range(N):
			u = (f / n + 0.5 * i) % 1.0
			if u < stand:
				s = half - pace * n * u
				down[f, i] = True
			else:
				k = (u - stand) / (1 - stand)
				s = -half + 2 * half * (3 * k * k - 2 * k ** 3)
				high[f, i] = 2.0 * np.sin(np.pi * k)
			ankle[f, i, [0, 2]] = np.array([r.OUT[side] * 2.6, 0.0]) + w * s
	return steps.Steps("made up", np.zeros((N, 2, 3)), ankle, high, np.tile(w * speed, (N, 1)), np.zeros(N), down, 1.0)


class RetargetSteps(unittest.TestCase):
	def made(self, spec: r.Spec):
		read = steps.read
		steps.read = lambda path: walk(r.WAYS["left" if spec.mirror else spec.way])
		try:
			return r.make("made up", spec)
		finally:
			steps.read = read

	def test_the_angles_put_the_ankle_there_the_knee_ahead(self):
		for d in ([0.0, 11.0, 0.0], [2.0, 10.0, -3.0], [-1.5, 9.0, 4.0]):
			p = r.pose(r.angles(np.array(d)))
			np.testing.assert_allclose(p["ankle"], d, atol=1e-6)
			# ahead is -z: the knee before the line from the hip to the ankle
			self.assertLess(p["knee"][2], d[2] * p["knee"][1] / d[1])

	def test_a_foot_goes_to_the_floor_or_not_at_all(self):
		self.assertAlmostEqual(r.pose(r.over(1.0, -2.0, 11.55))["low"], 11.55, places=3)
		self.assertIsNone(r.over(11.0, 0.0, 11.55))

	def test_a_foot_down_stands_still_on_the_floor_each_way(self):
		for way, drop in (("ahead", r.DROP), ("back", r.DROP), ("left", r.DROP), ("left", r.DROP_CROUCH)):
			clip, note = self.made(r.Spec("a", "a", 40, 80, way, r.STYLE, drop))
			own = note["own_pace"]
			at = f"{way} at {drop}: {own}"
			self.assertAlmostEqual(note["speed_m_s"], 1.2, places=2, msg=at)
			self.assertLess(own["slide_mm"], 25, at)
			self.assertLess(own["into_floor_px"], 0.2, at)
			for bone in clip["bones"].values():
				keys = list(bone["rotation"].values())
				self.assertEqual(keys[0], keys[-1])

	def test_a_longer_stride_goes_faster_at_the_same_steps(self):
		_, a = self.made(r.Spec("a", "a", 40, 80, "back", r.STYLE))
		_, b = self.made(r.Spec("a", "a", 40, 80, "back", r.STYLE, stride=1.5))
		self.assertAlmostEqual(b["speed_m_s"], 1.5 * a["speed_m_s"], places=2)
		self.assertEqual(a["cycle_s"], b["cycle_s"])

	def test_the_other_side_is_named_and_goes_its_way(self):
		left, right = r.both(r.Spec("run_left_x", "a", 40, 80, "left", r.STYLE))
		self.assertEqual((right.name, right.way, right.mirror), ("run_right_x", "right", True))
		_, a = self.made(left)
		_, b = self.made(right)
		self.assertAlmostEqual(a["speed_m_s"], b["speed_m_s"], places=3)


if __name__ == "__main__":
	unittest.main()
