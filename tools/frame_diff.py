#!/usr/bin/env python3
"""Compares FrameStand's pictures of two versions of the game: what one draws otherwise than the other.

frame_diff.py <dir A> <dir B> <out dir>     A: the reference (26.2), B: the port
frame_diff.py --selftest [<dir A>]          faults made on purpose must be found, and none where there is none
                                            (on made-up pictures; with a dir, on its own too)

The two games light and shade blocks a little differently, so their frames are never compared pixel by pixel. An effect
is what a frame changed from the "bg" of its own run (the same view before the scene began). Each effect is measured:
  area    the share of the picture it takes
  place   its centre
  shape   how well the two silhouettes lie on each other (intersection over union)
  colour  the mean change of red, green and blue where it is
  cells   the change in each cell of a 32 x 18 grid, of the whole picture: something added elsewhere
  part    the same, of the effect's own cells and of all runs together: a hole in smoke, a part missing
  dark    the area of its small spots darker than what is round them, too small for a cell; "light": the lighter ones
and "bg", the pictures before anything happened, in the same cells less their overall difference in light.
A version's runs differ among themselves (other seeds): that is the noise. Reported is only what is both more than the
noise and more than an eye would pass over. Scenes in which nothing happened in either version are named apart.
<out>/diff.tsv: all measures, the reported marked and first; <out>/<...>.png for the reported frames: A, B, and the
cells that differ.
"""
import collections
import concurrent.futures
import functools
import pathlib
import re
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

NAME = re.compile(r"(?P<scene>.+)-r(?P<run>\d+)-(?P<view>[a-z]+)-(?P<label>bg|f\d+)\.png$")
CHANGED = 14            # a pixel is the effect's when a channel changed by more (of 255)
GRID = (18, 32)
TIMES = 3.0             # more than the noise so many times
# less than this nobody would see
SEEN = {"area": 0.30, "place": 0.04, "shape": 0.20, "colour": 14.0, "cells": 0.012, "part": 0.12, "bg": 0.02,
        "dark": 0.7, "light": 0.7}
CELL = 12.0             # a cell differs when its mean change does by more
SMALL = 0.0004          # an effect of fewer pixels has no shape, colour or place
SPOT = 45               # a spot is so much darker or lighter than the mean of the ROUND pixels about it
ROUND = 41
FEW = 0.00002           # fewer pixels of spots are none
WORKERS = 4             # scenes at a time: other work shares the machine


def load(folder):
    out = collections.defaultdict(dict)
    for p in sorted(pathlib.Path(folder).glob("*.png")):
        m = NAME.match(p.name)
        if m:
            out[m["scene"], m["view"], int(m["run"])][m["label"]] = p
    return out


@functools.lru_cache(maxsize=8)  # the tool's own check reads a frame as both versions'
def picture(p):
    return np.asarray(Image.open(p).convert("RGB"), dtype=np.float32)


def cells(a):
    h, w = a.shape[:2]
    ys, xs = np.linspace(0, h, GRID[0] + 1).astype(int), np.linspace(0, w, GRID[1] + 1).astype(int)
    s = np.add.reduceat(np.add.reduceat(a, ys[:-1], axis=0), xs[:-1], axis=1)
    return s / (np.diff(ys)[:, None] * np.diff(xs)[None, :]).reshape(GRID + (1,) * (a.ndim - 2))


def brightest(a):
    """Of the three channels; max(axis=2) takes several times as long."""
    return np.maximum(np.maximum(a[:, :, 0], a[:, :, 1]), a[:, :, 2])


def spots(a):
    """How much lighter each pixel is than those round it. By its brightest channel: an orange cube on grey smoke is no
    dark spot, a black one is."""
    g = Image.fromarray(brightest(a).astype(np.uint8))
    return np.asarray(g, dtype=np.int16) - np.asarray(g.filter(ImageFilter.BoxBlur(ROUND // 2)), dtype=np.int16)


class Effect:
    def __init__(self, frame, bg, was):  # was: spots(bg)
        d = frame - bg
        self.mask = brightest(np.abs(d)) > CHANGED
        self.area = float(self.mask.mean())
        self.cells = cells(d)
        self.whole = cells(frame)
        now = spots(frame)
        # the room's own pattern is no spot of the effect, nor is what the effect hid of it
        self.dark = float((self.mask & (now < -SPOT) & (now - was < -SPOT)).mean())
        self.light = float((self.mask & (now > SPOT) & (now - was > SPOT)).mean())
        self.any = self.area >= SMALL
        if self.any:
            ys, xs = np.nonzero(self.mask)
            h, w = self.mask.shape
            self.place = np.array([xs.mean() / w, ys.mean() / h])
            self.colour = d[self.mask].mean(axis=0)


def iou(a, b):
    u = np.count_nonzero(a.mask | b.mask)
    return np.count_nonzero(a.mask & b.mask) / u if u else 1.0


def apart(a, b):
    """How far the cells are from each other. The rooms' light differs, so the same thin effect gives the same change
    but another picture, and the same dense smoke the same picture but another change: a cell differs when both do."""
    return np.minimum(np.abs(a.cells - b.cells), np.abs(a.whole - b.whole))


def distance(a, b):
    """How far two effects are from each other, by each measure; more is worse."""
    d = {"area": abs(np.log((a.area + SMALL) / (b.area + SMALL))),
         "cells": float((apart(a, b).max(axis=2) > CELL).mean())}
    for k in ("dark", "light"):
        d[k] = abs(np.log((getattr(a, k) + FEW) / (getattr(b, k) + FEW)))
    if a.any and b.any:
        d["place"] = float(np.hypot(*(a.place - b.place)))
        d["shape"] = 1 - iou(a, b)
        d["colour"] = float(np.abs(a.colour - b.colour).max())
    return d


def part(ea, eb):
    """The share of the effect's cells that differ between the versions by more than among one version's runs."""
    bad = True
    for kind in ("cells", "whole"):  # both, as in apart()
        a, b = np.array([getattr(e, kind) for e in ea]), np.array([getattr(e, kind) for e in eb])
        spread = np.maximum(np.ptp(a, axis=0), np.ptp(b, axis=0))
        a, b = a.mean(axis=0), b.mean(axis=0)
        if kind == "cells":
            own = (np.abs(a).max(axis=2) > CELL) | (np.abs(b).max(axis=2) > CELL)
        bad = bad & (np.abs(a - b) > np.maximum(CELL, 1.5 * spread))
    bad = own & bad.any(axis=2)
    n = np.count_nonzero(bad)
    v = n / np.count_nonzero(own) if n > 1 else 0.0
    return "part", v, 0.0, v > SEEN["part"]


def middle(pairs):
    """The middle of each measure over pairs of runs."""
    seen = collections.defaultdict(list)
    for d in pairs:
        for k, v in d.items():
            seen[k].append(v)
    return {k: float(np.median(v)) for k, v in seen.items()}, {k: float(np.max(v)) for k, v in seen.items()}


def judge(across, within):
    """(measure, value, noise, reported) of the versions' runs against each other and among themselves."""
    value, _ = middle(across)
    _, noise = middle(within)
    rows = []
    for k, v in value.items():
        n = noise.get(k, 0.0)
        # shape is bounded by 1: no multiple of a large noise could ever be passed
        limit = max(SEEN[k], n + 0.5 * (1 - n) if k == "shape" and n > 0.25 else TIMES * n)
        rows.append((k, v, n, v > limit))
    return rows


def backs(a, b):
    d = cells(a) - cells(b)
    d -= np.median(d.reshape(-1, 3), axis=0)
    return {"bg": float((np.abs(d).max(axis=2) > CELL).mean())}


def pairs(xs):
    return [(xs[i], xs[j]) for i in range(len(xs)) for j in range(i + 1, len(xs))]


def scene(a, b, s, v, faults=(None,)):
    """{fault: [(scene, view, label, [(measure, value, noise, reported)])]} of a scene's view; the faults: put in b."""
    ra, rb = ([r for (s2, v2, r) in sorted(x) if (s2, v2) == (s, v) and "bg" in x[s2, v2, r]] for x in (a, b))
    if not ra or not rb:
        return {k: [(s, v, "-", [("missing", 1.0, 0.0, True)])] for k in faults}
    ba, bb = [picture(a[s, v, r]["bg"]) for r in ra], [picture(b[s, v, r]["bg"]) for r in rb]
    if ba[0].shape != bb[0].shape:
        return {k: [(s, v, "-", [("size", 1.0, 0.0, True)])] for k in faults}
    bg = judge([backs(x, y) for x in ba for y in bb], [backs(x, y) for g in (ba, bb) for x, y in pairs(g)])
    out = {k: [(s, v, "bg", bg)] for k in faults}
    sa, sb = [spots(g) for g in ba], [spots(g) for g in bb]
    for label in sorted({f for r in ra for f in a[s, v, r]} | {f for r in rb for f in b[s, v, r]}):
        if label == "bg":
            continue
        ea = [Effect(picture(a[s, v, r][label]), g, w) for r, g, w in zip(ra, ba, sa) if label in a[s, v, r]]
        fb = [(picture(b[s, v, r][label]), g, w) for r, g, w in zip(rb, bb, sb) if label in b[s, v, r]]
        within = [distance(x, y) for x, y in pairs(ea)]
        for k in faults:
            if not ea or not fb:
                out[k].append((s, v, label, [("missing", 1.0, 0.0, True)]))
                continue
            eb = [Effect(FAULTS[k](f, g) if k else f, g, w) for f, g, w in fb]
            out[k].append((s, v, label, judge([distance(x, y) for x in ea for y in eb],
                                              within + [distance(x, y) for x, y in pairs(eb)])
                           + [(*part(ea, eb), max(e.area for e in ea + eb))]))
    return out


def compare(a, b, faults=(None,)):
    """{fault: the rows of all scenes} of two folders' frames."""
    scenes = sorted({(s, v) for s, v, _ in a} | {(s, v) for s, v, _ in b})
    out = {k: [] for k in faults}
    with concurrent.futures.ThreadPoolExecutor(min(WORKERS, len(scenes))) as pool:
        only = [[{k: f for k, f in x.items() if k[:2] == sv} for x in (a, b)] for sv in scenes]
        for got in pool.map(scene, *zip(*only), *zip(*scenes), [faults] * len(scenes)):
            for k in faults:
                out[k] += got[k]
    return out


def sheet(a, b, s, v, label, out):
    """A | B | where they differ, each from its own bg, of the first run both have."""
    r = next((r for r in range(99) if label in a.get((s, v, r), {}) and label in b.get((s, v, r), {})), None)
    if r is None:
        return
    fa, fb = picture(a[s, v, r][label]), picture(b[s, v, r][label])
    if fa.shape != fb.shape:
        return
    da, db = cells(fa - picture(a[s, v, r]["bg"])), cells(fb - picture(b[s, v, r]["bg"]))
    if label == "bg":
        da, db = cells(fa), cells(fb)
        db = db + np.median((da - db).reshape(-1, 3), axis=0)
    size = (640, 360)
    parts = [Image.fromarray(x.astype(np.uint8)).resize(size) for x in (fa, fb)]
    d = np.clip(128 + (db - da) * 2, 0, 255).astype(np.uint8)
    parts.append(Image.fromarray(d).resize(size, Image.NEAREST))
    page = Image.new("RGB", (size[0] * 3, size[1] + 16))
    for i, (p, t) in enumerate(zip(parts, ("A", "B", "B - A, grey: the same"))):
        page.paste(p, (i * size[0], 16))
        ImageDraw.Draw(page).text((i * size[0] + 4, 2), f"{t}  {s} {v} {label} r{r}", fill="white")
    page.save(out / f"{s}-{v}-{label}.png")


def report(rows):
    lines = [(any(m[3] for m in ms), s, v, l, ms) for s, v, l, ms in rows]
    lines.sort(key=lambda x: (not x[0], x[1], x[2], x[3]))
    text = ["reported\tscene\tview\tframe\tmeasure\tvalue\tnoise"]
    for _, s, v, l, ms in lines:
        for k, value, noise, bad in (m[:4] for m in ms):
            text.append(f"{'YES' if bad else ''}\t{s}\t{v}\t{l}\t{k}\t{value:.4f}\t{noise:.4f}")
    return text


def main(da, db, out):
    a, b = load(da), load(db)
    if not a or not b:
        sys.exit(f"FAIL no frames in {da if not a else db}")
    out = pathlib.Path(out)
    out.mkdir(parents=True, exist_ok=True)
    rows = compare(a, b)[None]
    (out / "diff.tsv").write_text("\n".join(report(rows)) + "\n")
    bad = [(s, v, l, [m[0] for m in ms if m[3]]) for s, v, l, ms in rows if any(m[3] for m in ms)]
    for s, v, l, ks in bad:
        if l != "-":
            sheet(a, b, s, v, l, out)
        print(f"{s}\t{v}\t{l}\t{','.join(ks)}")
    # the same in both, but not a pass: the scene shows nothing, so nothing was compared
    seen = collections.defaultdict(float)
    for s, v, l, ms in rows:
        if l != "bg":
            seen[s] = max([seen[s]] + [m[4] for m in ms if len(m) > 4])
    empty = sorted(s for s, x in seen.items() if x < SMALL)
    if empty:
        print("NOTHING HAPPENED in either version: " + ", ".join(empty))
    print(f"{len(bad)} of {len(rows)} frames differ")


# ---- the check of the tool itself ----

def moved(px):
    def f(frame, bg):
        d = frame - bg
        return np.clip(bg + np.roll(d, px, axis=1), 0, 255)
    return f


def tinted(frame, bg):  # not red and blue changed over: grey smoke would stay as it is
    m = brightest(np.abs(frame - bg)) > CHANGED
    return np.clip(frame + m[:, :, None] * np.float32([30, 0, -30]), 0, 255)


def faint(frame, bg):
    return bg + (frame - bg) * 0.4


def holed(frame, bg):  # the effect's middle cut out
    d = frame - bg
    m = brightest(np.abs(d)) > CHANGED
    if not m.any():
        return frame
    ys, xs = np.nonzero(m)
    y0, y1 = np.percentile(ys, [15, 85]).astype(int)
    x0, x1 = np.percentile(xs, [30, 70]).astype(int)
    r = frame.copy()
    r[y0:y1 + 1, x0:x1 + 1] = bg[y0:y1 + 1, x0:x1 + 1]
    return r


def speckled(frame, bg):  # as small as fire's cubes, black
    ys, xs = np.nonzero(brightest(np.abs(frame - bg)) > CHANGED)
    r = frame.copy()
    if len(ys):
        rng = np.random.default_rng(7)
        for i in rng.integers(0, len(ys), 40):
            r[ys[i]:ys[i] + 6, xs[i]:xs[i] + 6] *= 0.2
    return r


FAULTS = {"gone": lambda f, g: g, "a warmer tint": tinted, "moved 80 px": moved(80), "40 % as strong": faint,
          "a hole in it": holed, "black specks": speckled}


def madeup(folder, light, seed):
    """A flame of cubes and a thin streak over a grey room; light: the version's own shading."""
    for run in range(3):
        rng = np.random.default_rng(seed + run)
        bg = np.full((360, 640, 3), 110.0) + np.linspace(0, 40, 360)[:, None, None] + light
        Image.fromarray(bg.astype(np.uint8)).save(folder / f"fire-r{run}-gun-bg.png")
        Image.fromarray(bg.astype(np.uint8)).save(folder / f"streak-r{run}-gun-bg.png")
        f = bg.copy()
        for _ in range(500):
            x, y = int(rng.normal(320, 45)), int(rng.normal(190, 30))
            f[max(y, 0):y + 9, max(x, 0):x + 9] = (250, rng.integers(120, 200), 40)
        Image.fromarray(np.clip(f, 0, 255).astype(np.uint8)).save(folder / f"fire-r{run}-gun-f010.png")
        f = bg.copy()
        y = 180 + int(rng.integers(-2, 3))
        f[y:y + 4, 330:480] = (255, 220, 120)
        Image.fromarray(np.clip(f, 0, 255).astype(np.uint8)).save(folder / f"streak-r{run}-gun-f002.png")


def selftest(folder):
    import tempfile
    ok = True
    with tempfile.TemporaryDirectory() as t:
        x, y = pathlib.Path(t, "a"), pathlib.Path(t, "b")
        x.mkdir(), y.mkdir()
        madeup(x, 0, 1)
        madeup(y, 9, 50)
        sets = [("made up", load(x), load(y))]
        if folder:
            real = load(folder)
            sets.append((folder, real, real))
        for name, a, b in sets:
            got = compare(a, b, (None, *FAULTS))
            n = [r for r in got[None] if any(m[3] for m in r[3])]
            ok &= not n
            print(f"{'PASS' if not n else 'FAIL'} {name}: no fault, reported {len(n)} {[r[:3] for r in n]}")
            for fault in FAULTS:
                rows = got[fault]
                scenes = {r[0] for r in rows}
                found = {r[0] for r in rows if r[2] != "bg" and any(m[3] for m in r[3])}
                ok &= found == scenes
                print(f"{'PASS' if found == scenes else 'FAIL'} {name}: {fault}: found in {len(found)} of {len(scenes)}"
                      + ("" if found == scenes else f" scenes, not in {sorted(scenes - found)}"))
    print("PASS" if ok else "FAIL")
    return ok


if __name__ == "__main__":
    if len(sys.argv) in (2, 3) and sys.argv[1] == "--selftest":
        sys.exit(0 if selftest(sys.argv[2] if len(sys.argv) == 3 else None) else 1)
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    main(*sys.argv[1:])
