#!/usr/bin/env python3
"""Reads a recording of a person going some way (100STYLE's and ACCAD's BVH) as the legs' points in the mob's own frame
and finds the steps in it: which way it goes against where the hips face, how fast, when each foot is down.

Run:  python3 -I tools/motion/steps.py <recording.bvh> ...      (a line for each clean cycle of both legs)

Everything is in the bot's size: a leg from the hip to the sole 0.75 m, 16 px a metre. The frame is BotModel's: x to the
mob's left, y down, z back; the middle of the hips over the floor its origin.
"""
from __future__ import annotations

import math
import os
import sys
from dataclasses import dataclass

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import mocap  # noqa: E402
from feel import gauss  # noqa: E402

FPS = 60.0
PX = 16.0
#: the bot's leg, hip pivot to sole, m
LEG_M = 0.75
#: hip, ankle, toe of the right leg and of the left: 100STYLE's names, ACCAD's
JOINTS = (
	(("RightHip", "RightAnkle", "RightToe"), ("LeftHip", "LeftAnkle", "LeftToe")),
	(("RightUpLeg", "RightFoot", "RightToeBase"), ("LeftUpLeg", "LeftFoot", "LeftToeBase")),
)
#: a foot is down where its lower point is this low over the floor (m) and this slow (m/s)
DOWN_HIGH, DOWN_FAST = 0.045, 0.6
#: the heading and the way smoothed over this, s: a stride's sway stays in the legs
WAY_SIGMA = 0.25


@dataclass
class Steps:
	name: str
	hip: np.ndarray        # (N,2,3) right, left; px in the mob's frame
	ankle: np.ndarray      # (N,2,3) px in the mob's frame; y: down from the hips' middle place, the floor at floor_px
	high: np.ndarray       # (N,2) the ankle over where it is standing, px
	v: np.ndarray          # (N,2) the way over the floor, m/s: to the mob's left, back
	heading: np.ndarray    # (N,) deg, unwrapped
	down: np.ndarray       # (N,2) bool
	scale: float           # the bot's size over the person's


def spline(x: np.ndarray, t0: np.ndarray, t1: np.ndarray) -> np.ndarray:
	"""x (at t0, even steps) at t1 by Catmull-Rom: ACCAD's 30 frames a second put on 60 with no corners at its frames"""
	h = t0[1] - t0[0]
	u = np.clip((t1 - t0[0]) / h, 0, len(t0) - 1 - 1e-9)
	i = u.astype(int)
	f = (u - i).reshape((-1,) + (1,) * (x.ndim - 1))
	at = lambda k: x[np.clip(i + k, 0, len(x) - 1)]
	a, b, c, d = at(-1), at(0), at(1), at(2)
	return 0.5 * (2 * b + (c - a) * f + (2 * a - 5 * b + 4 * c - d) * f ** 2 + (3 * b - a - 3 * c + d) * f ** 3)


def read(path: str, smooth: float = 1.0) -> Steps:
	mo = mocap.read_bvh(path, 0.01, os.path.basename(path))
	names = next((j for j in JOINTS if j[0][0] in mo.skeleton.names), None)
	if names is None:
		raise ValueError(f"{path}: no legs known in {mo.skeleton.names}")
	pos, _ = mocap.forward_kinematics(mo)
	t0 = np.arange(len(pos)) / mo.fps
	t = np.arange(0.0, t0[-1] + 1e-9, 1 / FPS)
	ix = [[mo.skeleton.index(n) for n in leg] for leg in names]
	p = spline(pos[:, ix], t0, t)                                 # (N,2,3 joints,3)
	p = gauss(p.reshape(len(t), -1), smooth).reshape(p.shape)
	hip, ankle, toe = p[:, :, 0], p[:, :, 1], p[:, :, 2]
	low = np.minimum(ankle[..., 1], toe[..., 1])
	floor = np.percentile(low, 1)
	k = LEG_M / (np.percentile(hip[..., 1], 75) - floor)
	mid = hip.mean(axis=1)
	across = hip[:, 1] - hip[:, 0]                                # to the left
	yaw = np.unwrap(np.arctan2(across[:, 2], across[:, 0]))
	yaw = gauss(yaw, WAY_SIGMA * FPS)
	left = np.stack([np.cos(yaw), np.zeros_like(yaw), np.sin(yaw)], -1)
	back = -np.cross(left, [0.0, 1.0, 0.0])
	vel = np.gradient(gauss(mid, WAY_SIGMA * FPS), 1 / FPS, axis=0) * k
	v = np.stack([np.einsum("ni,ni->n", vel, left), np.einsum("ni,ni->n", vel, back)], -1)

	def local(q: np.ndarray) -> np.ndarray:
		d = (q - mid[:, None]) * k * PX
		return np.stack([np.einsum("nki,ni->nk", d, left), -d[..., 1], np.einsum("nki,ni->nk", d, back)], -1)

	at_toe = (toe[..., 1] < ankle[..., 1])[..., None]
	point = np.where(at_toe, toe, ankle)
	fast = np.linalg.norm(np.gradient(point[..., [0, 2]], 1 / FPS, axis=0), axis=-1) * k
	down = ((low - floor) * k < DOWN_HIGH) & (gauss(fast, 1.0) < DOWN_FAST)
	stands = np.array([np.percentile(ankle[down[:, s], s, 1], 20) if down[:, s].any() else floor for s in range(2)])
	return Steps(os.path.basename(path), local(hip), local(ankle), (ankle[..., 1] - stands) * k * PX, v, np.degrees(yaw), down, k)


def runs(b: np.ndarray) -> list[tuple[int, int]]:
	"""[from, to) of each run of True"""
	e = np.flatnonzero(np.diff(np.concatenate([[0], b.astype(int), [0]])))
	return list(zip(e[::2].tolist(), e[1::2].tolist()))


@dataclass
class Cycle:
	a: int
	b: int                 # the next footfall of the same foot: the frame the loop closes on
	foot: int              # which foot comes down at a: 0 right, 1 left
	speed: float           # m/s
	way: float             # deg, 0 ahead, 90 to the mob's left, 180 back
	seam: float            # px: how far the ankles are from where they were a cycle before


def cycles(s: Steps, turn: float = 15.0) -> list[Cycle]:
	"""Every cycle from a footfall to the same foot's next, one step of the other foot between, the hips not turning"""
	out = []
	for foot in range(2):
		falls = [r for r in runs(s.down[:, foot]) if r[1] - r[0] >= 3]
		other = [r for r in runs(s.down[:, 1 - foot]) if r[1] - r[0] >= 3]
		for (a, _), (b, _) in zip(falls, falls[1:]):
			if a == 0 or b - a < 0.25 * FPS or b - a > 1.6 * FPS or sum(a < o[0] < b for o in other) != 1:
				continue
			if np.ptp(s.heading[a:b + 1]) > turn:
				continue
			v = s.v[a:b].mean(axis=0)
			seam = float(np.linalg.norm(s.ankle[a] - s.ankle[b], axis=-1).max())
			out.append(Cycle(a, b, foot, float(np.linalg.norm(v)), math.degrees(math.atan2(v[0], -v[1])), seam))
	return out


def main(argv: list[str]) -> int:
	if len(argv) < 2:
		print(__doc__)
		return 2
	for path in argv[1:]:
		s = read(path)
		for c in cycles(s):
			T = (c.b - c.a) / FPS
			share = s.down[c.a:c.b].mean(axis=0)
			print(f"{s.name}\t{c.a}-{c.b}\t{'RL'[c.foot]}\tway {c.way:6.0f}\t{c.speed:.2f} m/s\t{2 / T:.2f} steps/s\tdown {share[0]:.2f}/{share[1]:.2f}"
					f"\tseam {c.seam:.1f}\thigh {s.high[c.a:c.b].max():.1f}")
	return 0


if __name__ == "__main__":
	sys.exit(main(sys.argv))
