#!/usr/bin/env python3
"""Makes gait loops of the AI mobs' legs from recordings of people going sideways, backwards and crouched.

Run:  python3 -I tools/motion/retarget_steps.py <out dir> <recordings dir> [<recordings dir> ...] [--only name,name]
      python3 -I tools/motion/test_retarget_steps.py

Out: mocap_steps.animation.json (each clip as <clip>_lower: the thighs' and the shins' turns, Bedrock 1.8.0, linear
keys) and mocap_steps.clips.json (each clip's source, licence, credit, pace and measures): what gaits_to_mod.py takes.
A clip is one step of both legs, from the right foot's footfall to its next.

The mod holds a mob's hips at one height, so a recording's legs are solved anew, a frame each, in the mob's frame:
- A foot down goes under the hip at the clip's own pace straight against its way, its ankle right on its place and the
  box's lowest corner on the floor. Its stance is cut at the ends where the leg does not reach (SPARE inside).
- A foot in the air is the recorded one, moved by a cubic to meet the stances at both ends, CLEAR over the floor.
- The knee points ahead: the thigh swings (x) and leans (z), the shin is a hinge at the knee.
- The feet keep apart: going sideways a foot does not come further in than its own hip; ahead and back the track is
  made wider till the legs' boxes clear each other.
- `stride` over 1 makes the way of a step longer at the same steps a second. No recording goes sideways faster than
  1.6 m/s in the bot's size, the mobs go at 3.8.
"""
from __future__ import annotations

import json
import math
import os
import sys
from dataclasses import dataclass

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "..", "quaternius"))
import steps  # noqa: E402
from retarget import reduce_keys  # noqa: E402

FPS, PX = steps.FPS, steps.PX
GROUND = 24.0
SIDES = ("right", "left")
OUT = {"right": -1.0, "left": 1.0}
HIP_X, HIP_Y = 1.9, 12.0
BONE = 6.0
#: how far down the hips are held: running and walking (the jog's), crouched (BotPoser's crouch)
DROP, DROP_CROUCH = 0.45, 2.8
SPARE = 0.25
CLEAR = 0.8
#: a foot is that high this many frames after it goes up and before it comes down
LIFT_FRAMES = 1.0
#: the feet's middles this far from the middle at least, px
TRACK_HALF_MIN = 2.05
#: the shins' boxes this far apart, px; the thighs' cross a little standing already
APART = 0.05
#: the feet played from the keys this near the solved ones, px
KEYS_NEAR = 0.03
#: the mob's way on the model's floor: x to its left, z back
WAYS = {"ahead": (0.0, -1.0), "back": (0.0, 1.0), "left": (1.0, 0.0), "right": (-1.0, 0.0)}

STYLE = ("CC BY 4.0", "The 100STYLE Dataset - Ian Mason, https://zenodo.org/records/8127870")
ACCAD = ("CC BY 3.0", "Open Motion Project, Advanced Computing Center for the Arts and Design (ACCAD), The Ohio State University")


@dataclass
class Spec:
	name: str
	file: str
	a: int
	b: int
	way: str
	terms: tuple[str, str]
	drop: float = DROP
	stride: float = 1.0
	smooth: float = 1.5
	#: the recording turned left for right first
	mirror: bool = False

	def right(self) -> "Spec":
		"""the same steps to the other side"""
		return Spec(self.name.replace("left", "right"), self.file, self.a, self.b, "right", self.terms, self.drop, self.stride, self.smooth, not self.mirror)


def both(s: Spec) -> list[Spec]:
	return [s, s.right()]


CANDIDATES = [
	Spec("run_back_c10", "Female1_C10_RunBackwardsStopRunForward.bvh", 50, 89, "back", ACCAD, stride=1.5),
	Spec("run_back_c08", "Female1_C08_RunBackwardsToStand.bvh", 39, 76, "back", ACCAD, stride=1.5),
	Spec("run_back_c06", "Female1_C06_StandToRunBackwards.bvh", 386, 426, "back", ACCAD, stride=1.5),
	*both(Spec("run_left_rushed", "Rushed_SR.bvh", 1397, 1433, "left", STYLE, stride=1.8)),
	*both(Spec("run_left_rushed_b", "Rushed_SR.bvh", 1546, 1582, "left", STYLE, stride=1.8, mirror=True)),
	Spec("crouch_ahead_fr", "Crouched_FR.bvh", 525, 568, "ahead", STYLE, DROP_CROUCH, 1.8),
	Spec("crouch_back_br", "Crouched_BR.bvh", 537, 579, "back", STYLE, DROP_CROUCH, 1.8),
	*both(Spec("crouch_left_sr", "Crouched_SR.bvh", 2078, 2119, "left", STYLE, DROP_CROUCH, 1.8, mirror=True)),
	# the mod's strafe_left_swat_sr and back_swat_br made again: how near this script comes to the one they are from
	Spec("check_left_swat", "Swat_SR.bvh", 2253, 2294, "left", STYLE),
	Spec("check_back_swat", "Swat_BR.bvh", 3396, 3437, "back", STYLE),
]


# ---------------------------------------------------------------- one leg

def angles(d: np.ndarray) -> np.ndarray:
	"""(thigh x, thigh z, shin x) deg that put the ankle d px from the hip, the knee ahead; out of reach: straight at it"""
	r = float(np.linalg.norm(d))
	if r > 2 * BONE - 1e-6:
		d, r = d * ((2 * BONE - 1e-6) / r), 2 * BONE - 1e-6
	bend = 2 * math.acos(min(1.0, r / (2 * BONE)))
	down = math.hypot(d[0], d[1])
	return np.degrees([math.atan2(d[2], down) - bend / 2, math.atan2(-d[0], d[1]), bend])


def mats(e: np.ndarray) -> tuple[np.ndarray, np.ndarray]:
	x, z, b = np.radians(e)
	rx = lambda a: np.array([[1, 0, 0], [0, math.cos(a), -math.sin(a)], [0, math.sin(a), math.cos(a)]])
	rz = np.array([[math.cos(z), -math.sin(z), 0], [math.sin(z), math.cos(z), 0], [0, 0, 1]])
	thigh = rz @ rx(x)
	return thigh, thigh @ rx(b)


CORNERS = np.array([[x, y, z] for x in (-2, 2) for y in (0, BONE) for z in (-2, 2)], float)


def pose(e: np.ndarray) -> dict:
	"""a leg from its hip: the ankle, the knee, the lowest corner (px, y down) and its two boxes"""
	thigh, shin = mats(e)
	knee = thigh[:, 1] * BONE
	ankle = knee + shin[:, 1] * BONE
	low = max((CORNERS @ thigh.T)[:, 1].max(), (knee + CORNERS @ shin.T)[:, 1].max())
	return {"knee": knee, "ankle": ankle, "low": float(low), "boxes": ((thigh[:, 1] * BONE / 2, thigh), (knee + shin[:, 1] * BONE / 2, shin))}


def over(x: float, z: float, floor: float, high: float = 0.0) -> np.ndarray | None:
	"""the angles that hold the ankle over (x, z) from the hip with the lowest corner `high` over the floor (`floor` px
	under the hip); None where the leg does not reach it"""
	left = (2 * BONE - 0.02) ** 2 - x * x - z * z
	if left <= 1.0:
		return None
	lo, hi = 1.0, math.sqrt(left)
	want = floor - high
	if pose(angles(np.array([x, hi, z])))["low"] < want - 1e-4:
		return None
	for _ in range(40):
		mid = (lo + hi) / 2
		if pose(angles(np.array([x, mid, z])))["low"] < want:
			lo = mid
		else:
			hi = mid
	return angles(np.array([x, (lo + hi) / 2, z]))


def room(at: np.ndarray, e: np.ndarray, floor: float) -> tuple[float, float]:
	"""how far along e (both ways) from `at` the leg still stands"""
	out = []
	for sg in (-1.0, 1.0):
		s = 0.0
		while over(*(at + e * sg * (s + 0.1)), floor) is not None:
			s += 0.1
		out.append(sg * s)
	return out[0], out[1]


# ---------------------------------------------------------------- a loop

def hermite(p0, m0, p1, m1, u):
	return (2 * u ** 3 - 3 * u ** 2 + 1) * p0 + (u ** 3 - 2 * u ** 2 + u) * m0 + (3 * u ** 2 - 2 * u ** 3) * p1 + (u ** 3 - u ** 2) * m1


def loop_gauss(x: np.ndarray, sigma: float) -> np.ndarray:
	if sigma <= 0:
		return x
	n = len(x)
	r = np.arange(-int(math.ceil(3 * sigma)), int(math.ceil(3 * sigma)) + 1)
	w = np.exp(-0.5 * (r / sigma) ** 2)
	w /= w.sum()
	return sum(wi * x[(np.arange(n) + k) % n] for k, wi in zip(r, w))


def cut(s: steps.Steps, spec: Spec) -> tuple[dict, dict, dict, float]:
	"""The cycle: each foot's place over the floor (N,2) from the middle of the hips, its height over where it stands
	(N,), whether it is down, all closed into a loop from the right foot's footfall; and the pace, px a frame"""
	a, b = spec.a, spec.b
	n = b - a
	x = np.array(WAYS[spec.way])
	v = s.v[a:b].mean(axis=0) * PX / FPS
	if spec.mirror:
		v = v * [-1.0, 1.0]
	foot, high, down = {}, {}, {}
	share = np.arange(n) / n
	for i, side in enumerate(SIDES):
		k = 1 - i if spec.mirror else i
		p = s.ankle[a:b + 1, k][:, [0, 2]] * ([-1.0, 1.0] if spec.mirror else [1.0, 1.0])
		h = s.high[a:b + 1, k]
		foot[side] = p[:n] - share[:, None] * (p[n] - p[0])
		high[side] = np.maximum(0.0, h[:n] - share * (h[n] - h[0]))
		down[side] = s.down[a:b, k].copy()
	fall = [f for f in range(n) if down["right"][f] and not down["right"][f - 1]]
	at = fall[0] if fall else 0
	for d in (foot, high, down):
		for side in SIDES:
			d[side] = np.roll(d[side], -at, axis=0)
	return foot, high, down, float(v @ x)


def boxes_apart(a: tuple, b: tuple) -> float:
	"""the gap between two limb boxes (4 by 6 by 4), under nought: how far into each other"""
	half = np.array([2.0, BONE / 2, 2.0])
	(ca, ra), (cb, rb) = a, b
	axes = [*ra.T, *rb.T] + [np.cross(u, w) for u in ra.T for w in rb.T]
	best = -1e9
	for ax in axes:
		m = np.linalg.norm(ax)
		if m < 1e-6:
			continue
		ax = ax / m
		best = max(best, abs(ax @ (ca - cb)) - half @ np.abs(ra.T @ ax) - half @ np.abs(rb.T @ ax))
	return best


def shins_apart(e: dict, f: int) -> float:
	hip = {s: np.array([OUT[s] * HIP_X, 0.0, 0.0]) for s in SIDES}
	box = {s: [(hip[s] + c, r) for c, r in pose(e[s][f])["boxes"]] for s in SIDES}
	return min(boxes_apart(box["right"][1], box["left"][1]), boxes_apart(box["right"][0], box["left"][1]), boxes_apart(box["right"][1], box["left"][0]))


def solve(spec: Spec, foot: dict, high: dict, down: dict, pace: float, wide: float) -> tuple[dict, dict]:
	"""each leg's (thigh x, thigh z, shin x) a frame, and where each foot stands"""
	n = len(foot["right"])
	floor = GROUND - HIP_Y - spec.drop
	way = np.array(WAYS[spec.way])
	aside = way[0] != 0
	pace = pace * spec.stride
	out, stands = {}, {}
	for side in SIDES:
		sg = OUT[side]
		p = foot[side].copy()
		if spec.stride != 1.0:
			mid = (p @ way).mean()
			p += np.outer(((p @ way) - mid) * (spec.stride - 1.0), way)
		if not aside:
			# the recorded sway across stays, its middle where the foot stands goes out
			half = sg * p[down[side], 0].mean()
			p[:, 0] += sg * (max(half, TRACK_HALF_MIN) - half + wide)
		p[:, 0] -= sg * HIP_X
		if aside:
			p[:, 0] = sg * np.maximum(sg * p[:, 0], 0.0)
		# the longest time down round the loop
		runs = steps.runs(np.tile(down[side], 2))
		s0, s1 = max((r for r in runs if r[0] < n), key=lambda r: min(r[1] - r[0], n))
		idx = np.arange(s0, min(s1, s0 + n - 2))
		across = p[idx % n] - np.outer(p[idx % n] @ way, way)
		line = across.mean(axis=0)
		lo, hi = room(line, way, floor)
		lo, hi = lo + SPARE, hi - SPARE
		if aside:
			inner = -(line[0] * way[0])
			lo, hi = (max(lo, inner), hi) if sg * way[0] > 0 else (lo, min(hi, inner))
		m = len(idx)
		while pace * (m - 1) > hi - lo:
			m -= 1
		off = (len(idx) - m) // 2
		idx = idx[off:off + m]
		if aside:
			mid = float((p[idx % n] @ way).mean())
			mid = min(max(mid, lo + pace * (m - 1) / 2), hi - pace * (m - 1) / 2)
		else:
			mid = (lo + hi) / 2
		e = np.zeros((n, 3))
		q = np.zeros((n, 3))
		still = np.zeros(n, bool)
		for j, f in enumerate(idx % n):
			at = line + way * (mid + pace * ((m - 1) / 2 - j))
			e[f] = over(at[0], at[1], floor)
			q[f] = pose(e[f])["ankle"]
			still[f] = True
		# in the air
		g0, g1 = idx[-1], idx[0] + n
		stand_y = np.mean([q[f][1] for f in idx % n])
		rec = lambda f: np.array([p[f % n][0], stand_y - high[side][f % n], p[f % n][1]])
		d0, d1 = q[g0 % n] - rec(g0), q[g1 % n] - rec(g1)
		span = g1 - g0
		slip = np.array([-way[0] * pace, 0.0, -way[1] * pace])
		m0, m1 = (slip - (rec(g0) - rec(g0 - 1))) * span, (slip - (rec(g1 + 1) - rec(g1))) * span
		air = np.array([rec(f) + hermite(d0, m0, d1, m1, (f - g0) / span) for f in range(g0, g1 + 1)])
		for _ in range(3):
			air[1:-1] = 0.25 * air[:-2] + 0.5 * air[1:-1] + 0.25 * air[2:]
		for j in range(1, span):
			x, y, z = air[j]
			if aside:
				x = sg * max(sg * x, 0.0)
			lift = CLEAR * min(1.0, min(j, span - j) / LIFT_FRAMES)
			e_ = angles(np.array([x, y, z]))
			if pose(e_)["low"] > floor - lift:
				got = over(x, z, floor, lift)
				e_ = got if got is not None else e_
			e[(g0 + j) % n] = e_
		out[side] = loop_gauss(e, spec.smooth)
		stands[side] = {"frames": m, "along": [round(float(mid - pace * (m - 1) / 2), 2), round(float(mid + pace * (m - 1) / 2), 2)], "still": still}
	return out, stands


def keyed(e: dict, n: int) -> dict:
	"""the keys of each bone: the fewest that keep each foot KEYS_NEAR of the solved one"""
	t = np.arange(n + 1) / FPS
	bones = {}
	for side in SIDES:
		v = np.concatenate([e[side], e[side][:1]])
		thigh, shin = np.stack([v[:, 0], 0 * v[:, 0], v[:, 1]], -1), np.stack([v[:, 2], 0 * v[:, 0], 0 * v[:, 0]], -1)
		tol = 0.5
		while True:
			ks = [reduce_keys(t, x, tol) for x in (thigh, shin)]
			back = [np.stack([np.interp(t, t[k], x[k, c]) for c in range(3)], -1) for k, x in zip(ks, (thigh, shin))]
			off = max(np.linalg.norm(pose(np.array([a[0], a[2], b[0]]))["ankle"] - pose(w)["ankle"]) for a, b, w in zip(*back, v))
			if off <= KEYS_NEAR or tol < 0.01:
				break
			tol /= 2
		for bone, k, x in ((side + "_leg", ks[0], thigh), (side + "_shin", ks[1], shin)):
			bones[bone] = {"rotation": {"%.4f" % t[i]: {"post": [round(float(c), 3) + 0.0 for c in x[i]]} for i in k}}
	return bones


def player(clip: dict, side: str):
	"""a clip's leg by the time, s: (thigh x, thigh z, shin x)"""
	T = clip["animation_length"]
	ch = []
	for bone, cols in ((side + "_leg", (0, 2)), (side + "_shin", (0,))):
		r = clip["bones"][bone]["rotation"]
		ts, vs = np.array([float(k) for k in r]), np.array([k["post"] if isinstance(k, dict) else k for k in r.values()])
		ch += [(ts, vs[:, c]) for c in cols]
	return lambda t: np.array([np.interp(t % T, ts, vs) for ts, vs in ch])


def measure(clip: dict, spec_way: str, speed: float, drop: float, mob: float | None = None) -> dict:
	"""a clip played for a mob going `mob` m/s (its own pace: none): the steps a second, a standing foot's slide over
	the floor while it is down (mm a stance, 240 frames a second), the legs' jerk (deg a frame a frame at 60)"""
	mob = mob or speed
	tempo = mob / speed
	T = clip["animation_length"]
	way = np.array(WAYS[spec_way])
	floor = GROUND - HIP_Y - drop
	hz = 240
	n = int(round(T / tempo * hz))
	slides, share, deep = [], [], 0.0
	for side in SIDES:
		leg = player(clip, side)
		ps = [pose(leg(T * i / n)) for i in range(2 * n + 1)]
		run, got = 0.0, []
		dn = [p["low"] >= floor - 0.16 for p in ps]
		deep = max(deep, max(p["low"] for p in ps) - floor)
		share.append(sum(dn[:n]) / n)
		for p, q, a, b in zip(ps, ps[1:], dn, dn[1:]):
			if a and b:
				mv = (q["ankle"] - p["ankle"])[[0, 2]] / PX + way * mob / hz
				run += float(np.linalg.norm(mv)) * 1000
			elif run:
				got.append(run)
				run = 0.0
		slides += got
	worst = 0.0
	m = int(round(T / tempo * FPS))
	for side in SIDES:
		leg = player(clip, side)
		boxes = [mats(leg(T * i / m)) for i in range(m + 2)]
		for k in range(2):
			w = [vec(b[k] @ a[k].T) for a, b in zip(boxes, boxes[1:])]
			worst = max(worst, max(float(np.degrees(np.linalg.norm(q - p))) for p, q in zip(w, w[1:])))
	return {"steps_s": round(2 * tempo / T, 2), "slide_mm": round(float(np.median(slides)), 1), "slide_max_mm": round(max(slides), 1),
			"jerk_max": round(worst, 1), "into_floor_px": round(deep, 2), "down": [round(x, 2) for x in share]}


def vec(r: np.ndarray) -> np.ndarray:
	c = math.acos(max(-1.0, min(1.0, (np.trace(r) - 1) / 2)))
	v = np.array([r[2, 1] - r[1, 2], r[0, 2] - r[2, 0], r[1, 0] - r[0, 1]])
	return v * (c / (2 * math.sin(c)) if c > 1e-6 else 0.5)


def make(path: str, spec: Spec) -> tuple[dict, dict]:
	foot, high, down, pace = cut(steps.read(path), spec)
	if pace <= 0:
		raise ValueError(f"{spec.name}: goes {pace:.2f} px a frame its way")
	n = len(foot["right"])
	wide, aside = 0.0, WAYS[spec.way][0] != 0
	while True:
		e, stands = solve(spec, foot, high, down, pace, wide)
		gap = min(shins_apart(e, f) for f in range(n))
		if aside or gap >= APART or wide > 3:
			break
		wide += 0.1
	clip = {"loop": True, "animation_length": round(n / FPS, 4), "bones": keyed(e, n)}
	speed = pace * spec.stride * FPS / PX
	note = {"source": f"{spec.file} {spec.a}-{spec.b}" + (", mirrored" if spec.mirror else ""), "license": spec.terms[0], "credit": spec.terms[1],
			"way": spec.way, "speed_m_s": round(speed, 3), "drop_px": spec.drop, "stride": spec.stride, "cycle_s": round(n / FPS, 4),
			"stands": {s: {"frames": stands[s]["frames"], "along_px": stands[s]["along"]} for s in SIDES}, "track_wider_px": round(wide, 2), "shins_apart_px": round(gap, 2),
			"own_pace": measure(clip, spec.way, speed, spec.drop)}
	return clip, note


def main(argv: list[str]) -> int:
	only = None
	if "--only" in argv:
		i = argv.index("--only")
		only = argv[i + 1].split(",")
		argv = argv[:i] + argv[i + 2:]
		unknown = set(only) - {s.name for s in CANDIDATES}
		if unknown:
			print(f"no such clip: {' '.join(sorted(unknown))}")
			return 2
	if len(argv) < 3:
		print(__doc__)
		return 2
	anims, notes = {}, {}
	for spec in CANDIDATES:
		if only and spec.name not in only:
			continue
		path = next((p for d in argv[2:] if os.path.exists(p := os.path.join(d, spec.file))), None)
		if path is None:
			print(f"{spec.name}: no {spec.file}")
			return 1
		clip, note = make(path, spec)
		anims[spec.name + "_lower"], notes[spec.name] = clip, note
		print(spec.name, note["speed_m_s"], "m/s", note["cycle_s"], "s", note["stands"], "wider", note["track_wider_px"], "apart", note["shins_apart_px"], note["own_pace"])
	os.makedirs(argv[1], exist_ok=True)
	with open(os.path.join(argv[1], "mocap_steps.animation.json"), "w") as f:
		json.dump({"format_version": "1.8.0", "animations": anims}, f, separators=(",", ":"))
		f.write("\n")
	with open(os.path.join(argv[1], "mocap_steps.clips.json"), "w") as f:
		json.dump({"clips": notes}, f, indent=1)
		f.write("\n")
	return 0


if __name__ == "__main__":
	sys.exit(main(sys.argv))
