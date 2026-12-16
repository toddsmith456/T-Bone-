#!/usr/bin/env python3
"""
Meadowmark · Jewel Garden icon generator.

Single source of truth for the Jewel Garden flower icons. One geometry
description is emitted two ways:

  * Kotlin  -> app/src/main/kotlin/dev/meadowmark/icons/JewelGarden.kt
               (ImageVector built from SVG path strings via addPathNodes)
  * SVG     -> tools/meadowmark/out/*.svg  (for art review / contact sheets)

Only features that render identically in both are used: absolute path data
(M L C Q Z), solid / linear / radial (no focal point) fills, strokes, and
fill/stroke alpha. Rotations are baked into coordinates, so there are no
group transforms to diverge.

Grid: 24 x 24. Light comes from the top-left in every icon.

    python3 tools/meadowmark/jewel_garden.py
"""
from __future__ import annotations

import math
import os
from dataclasses import dataclass, field
from typing import List, Optional, Sequence, Tuple

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.abspath(os.path.join(HERE, "..", ".."))
KOTLIN_OUT = os.path.join(REPO, "app/src/main/kotlin/dev/meadowmark/icons/JewelGarden.kt")
SVG_OUT = os.path.join(HERE, "out")

Pt = Tuple[float, float]


# ── paint model ──────────────────────────────────────────────────────────────

@dataclass
class Solid:
    color: str  # "#RRGGBB" or "#AARRGGBB"


@dataclass
class Linear:
    x1: float
    y1: float
    x2: float
    y2: float
    stops: Sequence[Tuple[float, str]]


@dataclass
class Radial:
    cx: float
    cy: float
    r: float
    stops: Sequence[Tuple[float, str]]


Paint = object


@dataclass
class P:
    d: str
    fill: Optional[Paint] = None
    stroke: Optional[Paint] = None
    sw: float = 0.0
    alpha: float = 1.0
    evenodd: bool = False


@dataclass
class Icon:
    name: str          # kotlin property name
    title: str         # human name for docs / contact sheet
    doc: str
    paths: List[P] = field(default_factory=list)

    def add(self, *ps: P) -> "Icon":
        self.paths.extend(ps)
        return self


# ── geometry helpers ─────────────────────────────────────────────────────────

def f(v: float) -> str:
    s = f"{v:.2f}".rstrip("0").rstrip(".")
    return "0" if s in ("-0", "") else s


def rot(p: Pt, deg: float, c: Pt) -> Pt:
    a = math.radians(deg)
    x, y = p[0] - c[0], p[1] - c[1]
    return (c[0] + x * math.cos(a) - y * math.sin(a), c[1] + x * math.sin(a) + y * math.cos(a))


def smooth_closed(pts: Sequence[Pt], tension: float = 1.0) -> str:
    """Closed Catmull-Rom spline through pts as cubic Béziers."""
    n = len(pts)
    out = [f"M{f(pts[0][0])} {f(pts[0][1])}"]
    for i in range(n):
        p0, p1, p2, p3 = pts[(i - 1) % n], pts[i], pts[(i + 1) % n], pts[(i + 2) % n]
        c1 = (p1[0] + (p2[0] - p0[0]) / 6 * tension, p1[1] + (p2[1] - p0[1]) / 6 * tension)
        c2 = (p2[0] - (p3[0] - p1[0]) / 6 * tension, p2[1] - (p3[1] - p1[1]) / 6 * tension)
        out.append(f"C{f(c1[0])} {f(c1[1])} {f(c2[0])} {f(c2[1])} {f(p2[0])} {f(p2[1])}")
    out.append("Z")
    return " ".join(out)


def smooth_open(pts: Sequence[Pt], tension: float = 1.0) -> str:
    n = len(pts)
    out = [f"M{f(pts[0][0])} {f(pts[0][1])}"]
    for i in range(n - 1):
        p0 = pts[i - 1] if i > 0 else pts[i]
        p1, p2 = pts[i], pts[i + 1]
        p3 = pts[i + 2] if i + 2 < n else pts[i + 1]
        c1 = (p1[0] + (p2[0] - p0[0]) / 6 * tension, p1[1] + (p2[1] - p0[1]) / 6 * tension)
        c2 = (p2[0] - (p3[0] - p1[0]) / 6 * tension, p2[1] - (p3[1] - p1[1]) / 6 * tension)
        out.append(f"C{f(c1[0])} {f(c1[1])} {f(c2[0])} {f(c2[1])} {f(p2[0])} {f(p2[1])}")
    return " ".join(out)


def circle(cx: float, cy: float, r: float) -> str:
    k = 0.5523 * r
    return (f"M{f(cx)} {f(cy - r)} C{f(cx + k)} {f(cy - r)} {f(cx + r)} {f(cy - k)} {f(cx + r)} {f(cy)} "
            f"C{f(cx + r)} {f(cy + k)} {f(cx + k)} {f(cy + r)} {f(cx)} {f(cy + r)} "
            f"C{f(cx - k)} {f(cy + r)} {f(cx - r)} {f(cy + k)} {f(cx - r)} {f(cy)} "
            f"C{f(cx - r)} {f(cy - k)} {f(cx - k)} {f(cy - r)} {f(cx)} {f(cy - r)} Z")


def ellipse(cx: float, cy: float, rx: float, ry: float, deg: float = 0.0) -> str:
    pts = []
    for i in range(12):
        a = 2 * math.pi * i / 12
        pts.append(rot((cx + rx * math.cos(a), cy + ry * math.sin(a)), deg, (cx, cy)))
    return smooth_closed(pts)


def petal_pts(c: Pt, r0: float, length: float, width: float, deg: float,
              profile, samples: int = 7, bend: float = 0.0) -> List[Pt]:
    """Outline of a petal pointing up (−y) from radius r0, rotated by deg about c.

    profile(s) -> half-width fraction for s in [0, 1] along the petal.
    bend shifts the midline sideways (fraction of width) for a slight curl.
    """
    right, left = [], []
    for i in range(samples + 1):
        s = i / samples
        hw = width * profile(s)
        mid_x = c[0] + bend * width * math.sin(math.pi * s)
        y = c[1] - r0 - length * s
        right.append((mid_x + hw, y))
        left.append((mid_x - hw, y))
    # base → tip on the right, tip → base on the left; drop duplicated tip if hw≈0
    pts = right + list(reversed(left))
    dedup: List[Pt] = []
    for p in pts:
        if not dedup or abs(p[0] - dedup[-1][0]) + abs(p[1] - dedup[-1][1]) > 0.05:
            dedup.append(p)
    if abs(dedup[0][0] - dedup[-1][0]) + abs(dedup[0][1] - dedup[-1][1]) < 0.05:
        dedup.pop()
    return [rot(p, deg, c) for p in dedup]


def petal(c: Pt, r0: float, length: float, width: float, deg: float, profile, **kw) -> str:
    return smooth_closed(petal_pts(c, r0, length, width, deg, profile, **kw))


# petal width profiles ---------------------------------------------------------

def prof_daisy(s: float) -> float:          # narrow base, long, round tip
    base = min(1.0, (s / 0.28) ** 0.55) if s < 0.28 else 1.0
    tip = math.sqrt(max(0.0, 1 - ((s - 0.78) / 0.22) ** 2)) if s > 0.78 else 1.0
    return 0.18 + 0.82 * base * tip if s < 1 else 0.0


def prof_round(s: float) -> float:          # buttercup / forget-me-not: broad, rounded
    return math.sin(math.pi * min(1.0, s * 0.92 + 0.04)) ** 0.55 * (0.55 + 0.45 * s ** 0.35)


def prof_point(s: float) -> float:          # sunflower: lanceolate with a point
    return (math.sin(math.pi * s) ** 0.85) * (1 - 0.25 * s)


def prof_floret(s: float) -> float:         # bee balm tube
    return 0.55 + 0.45 * math.sin(math.pi * s) ** 0.5 if s < 1 else 0.2


# ── palettes ──────────────────────────────────────────────────────────────────

GOLD_CENTER = [(0.0, "#FFF2A6"), (0.45, "#FFC93C"), (1.0, "#D98A0B")]
LEAF = [(0.0, "#A8D86A"), (0.55, "#5FA83A"), (1.0, "#2F6B22")]
LEAF_RIM = "#2B5A1E"
STEM = "#4E8F2E"


def leaf_shape(base: Pt, tip: Pt, width: float, curl: float = 0.25) -> str:
    bx, by = base
    tx, ty = tip
    dx, dy = tx - bx, ty - by
    L = math.hypot(dx, dy)
    ux, uy = dx / L, dy / L
    nx, ny = -uy, ux
    pts = []
    n = 6
    for i in range(n + 1):
        s = i / n
        hw = width * math.sin(math.pi * s) ** 0.8
        cx = bx + dx * s + nx * curl * width * math.sin(math.pi * s)
        cy = by + dy * s + ny * curl * width * math.sin(math.pi * s)
        pts.append((cx + nx * hw, cy + ny * hw))
    for i in range(n - 1, 0, -1):
        s = i / n
        hw = width * math.sin(math.pi * s) ** 0.8
        cx = bx + dx * s + nx * curl * width * math.sin(math.pi * s)
        cy = by + dy * s + ny * curl * width * math.sin(math.pi * s)
        pts.append((cx - nx * hw, cy - ny * hw))
    return smooth_closed(pts)


def leaf(base: Pt, tip: Pt, width: float, curl: float = 0.25) -> List[P]:
    d = leaf_shape(base, tip, width, curl)
    mx, my = (base[0] + tip[0]) / 2, (base[1] + tip[1]) / 2
    vein = f"M{f(base[0])} {f(base[1])} Q{f(mx + (tip[1]-base[1])*-0.06)} {f(my + (tip[0]-base[0])*0.06)} {f(tip[0])} {f(tip[1])}"
    return [
        P(d, fill=Linear(base[0], base[1] - 3, tip[0], tip[1] + 3, LEAF), stroke=Solid(LEAF_RIM), sw=0.35, alpha=1.0),
        P(vein, stroke=Solid("#D9F0B8"), sw=0.35, alpha=0.55),
    ]


def transform(ic: Icon, scale: float, cx: float, cy: float, dx: float = 0.0, dy: float = 0.0) -> Icon:
    """Uniformly scale an icon about (cx, cy) then translate — rewrites path data,
    gradient geometry and stroke widths (all path data here is absolute pairs)."""
    import re

    def tp(x: float, y: float) -> Tuple[float, float]:
        return (cx + (x - cx) * scale + dx, cy + (y - cy) * scale + dy)

    def td(d: str) -> str:
        out = []
        for tok in re.findall(r"[MLCQZ]|-?\d*\.?\d+", d):
            out.append(tok)
        res, nums, cmd = [], [], None
        def flush():
            for i in range(0, len(nums), 2):
                x, y = tp(nums[i], nums[i + 1])
                res.append(f"{f(x)} {f(y)}")
        for tok in out:
            if tok in "MLCQZ":
                flush(); nums.clear(); res.append(tok)
            else:
                nums.append(float(tok))
        flush()
        return " ".join(res).replace("M ", "M").replace("L ", "L").replace("C ", "C").replace("Q ", "Q")

    def tpaint(pt):
        if isinstance(pt, Linear):
            a, b = tp(pt.x1, pt.y1), tp(pt.x2, pt.y2)
            return Linear(a[0], a[1], b[0], b[1], pt.stops)
        if isinstance(pt, Radial):
            a = tp(pt.cx, pt.cy)
            return Radial(a[0], a[1], pt.r * scale, pt.stops)
        return pt

    ic.paths = [P(td(p.d), tpaint(p.fill), tpaint(p.stroke), p.sw * scale, p.alpha, p.evenodd) for p in ic.paths]
    return ic


# ── the icons ────────────────────────────────────────────────────────────────

def daisy() -> Icon:
    ic = Icon("daisy", "Oxeye Daisy", "HOME · bottom bar. Twelve white petals around a golden disc.")
    c = (12.0, 12.0)
    n = 12
    # back ring (slightly offset, cooler) for depth
    for i in range(n):
        d = petal(c, 1.2, 9.4, 1.55, i * 360 / n + 15, prof_daisy)
        ic.add(P(d, fill=Radial(12, 12, 11, [(0.0, "#C7D2E6"), (1.0, "#E9EEF7")]),
                 stroke=Solid("#9AA8C0"), sw=0.3, alpha=0.9))
    for i in range(n):
        d = petal(c, 1.0, 9.6, 1.75, i * 360 / n, prof_daisy)
        ic.add(P(d, fill=Radial(9.5, 8.5, 13, [(0.0, "#FFFFFF"), (0.55, "#FBFCFF"), (1.0, "#DCE4F2")]),
                 stroke=Solid("#8E9CB6"), sw=0.32))
    # disc
    ic.add(P(circle(12, 12, 3.55), fill=Radial(12, 12, 3.6, [(0.0, "#00000000"), (0.8, "#22000000"), (1.0, "#44000000")])))
    ic.add(P(circle(12, 12, 3.2), fill=Radial(10.9, 10.8, 4.2, GOLD_CENTER), stroke=Solid("#B86F05"), sw=0.3))
    # florets texture
    for k in range(13):
        a = k * 137.5
        r = 0.75 * math.sqrt(k + 0.5)
        x, y = 12 + r * math.cos(math.radians(a)), 12 + r * math.sin(math.radians(a))
        ic.add(P(circle(x, y, 0.28), fill=Solid("#C77D08"), alpha=0.55))
    ic.add(P(ellipse(10.9, 10.7, 1.25, 0.75, -35), fill=Solid("#FFFFFF"), alpha=0.55))
    return ic


def buttercup() -> Icon:
    ic = Icon("buttercup", "Buttercup", "WRITE · bottom bar. Five glossy cupped petals.")
    c = (12.0, 12.4)
    for i in range(5):
        deg = i * 72
        d = petal(c, 0.4, 9.0, 3.9, deg, prof_round, samples=8)
        ic.add(P(d, fill=Radial(12, 12.4, 10, [(0.0, "#E09A00"), (0.35, "#FFC51A"), (0.8, "#FFDC3D"), (1.0, "#FFE873")]),
                 stroke=Solid("#B27600"), sw=0.35))
        # gloss streak on each petal (the buttercup's mirror sheen)
        hl = petal_pts(c, 3.6, 4.2, 1.2, deg - 9, prof_round, samples=5)
        ic.add(P(smooth_closed(hl), fill=Solid("#FFFDE8"), alpha=0.75))
    ic.add(P(circle(12, 12.4, 2.7), fill=Radial(11.4, 11.6, 3.2, [(0.0, "#D7E86A"), (0.6, "#9DBA2E"), (1.0, "#6F8C16")]),
             stroke=Solid("#5E7A10"), sw=0.3))
    for k in range(10):
        a = math.radians(k * 36 + 10)
        x, y = 12 + 2.55 * math.cos(a), 12.4 + 2.55 * math.sin(a)
        ic.add(P(circle(x, y, 0.42), fill=Solid("#FFB300"), stroke=Solid("#B27600"), sw=0.15))
    ic.add(P(ellipse(11.3, 11.6, 0.8, 0.45, -30), fill=Solid("#FFFFFF"), alpha=0.6))
    return ic


def bellflower() -> Icon:
    ic = Icon("bellflower", "Bellflower", "NOTIF · bottom bar. A violet campanula bell hanging from an arched stem.")
    # arched stem
    ic.add(P("M4.2 21 C4.6 12.5 8.8 4.2 14.6 3.9 C16.4 3.8 17.4 4.6 17.6 5.8",
             stroke=Solid(STEM), sw=1.15))
    ic.add(P("M4.2 21 C4.6 12.5 8.8 4.2 14.6 3.9", stroke=Solid("#9FD46B"), sw=0.35, alpha=0.6))
    for p in leaf((6.5, 14.6), (3.7, 10.0), 1.45, -0.3):
        ic.add(p)
    # calyx
    ic.add(P(smooth_closed([(16.3, 5.6), (17.6, 5.2), (18.9, 5.6), (18.6, 7.0), (17.6, 7.4), (16.6, 7.0)]),
             fill=Linear(16, 5, 19, 7.5, LEAF), stroke=Solid(LEAF_RIM), sw=0.3))
    # bell body: flared five-point rim
    body = [(15.9, 7.0), (19.3, 7.0), (20.4, 11.0), (21.5, 15.6), (22.4, 17.3), (20.9, 17.0),
            (19.9, 18.4), (18.5, 17.4), (17.4, 18.8), (16.2, 17.5), (14.7, 18.5), (13.9, 17.1),
            (12.4, 17.5), (13.4, 15.7), (14.6, 11.0)]
    ic.add(P(smooth_closed(body, 0.85), fill=Linear(13.5, 7, 21, 18, [(0.0, "#D9CCFF"), (0.45, "#9C86E6"), (1.0, "#5B45A8")]),
             stroke=Solid("#463389"), sw=0.35))
    # mouth shadow (inside of the bell)
    mouth = [(13.9, 16.6), (16.2, 16.0), (18.5, 16.2), (20.9, 16.4), (20.0, 17.6), (17.4, 18.0), (14.8, 17.6)]
    ic.add(P(smooth_closed(mouth), fill=Solid("#2E2160"), alpha=0.55))
    # ribs
    ic.add(P("M17.6 7.2 C17.4 10.5 17.3 14 17.4 17.6", stroke=Solid("#F0EAFF"), sw=0.35, alpha=0.5))
    ic.add(P("M16.2 7.5 C15.4 10.6 14.6 14 13.9 16.9", stroke=Solid("#F0EAFF"), sw=0.3, alpha=0.35))
    ic.add(P("M19.0 7.5 C19.7 10.6 20.4 14 20.9 16.9", stroke=Solid("#2E2160"), sw=0.3, alpha=0.3))
    # highlight
    ic.add(P(ellipse(16.0, 10.4, 0.55, 2.0, 12), fill=Solid("#FFFFFF"), alpha=0.6))
    # pistil
    ic.add(P("M17.5 17.4 L17.5 20.2", stroke=Solid("#F2E7B0"), sw=0.55))
    ic.add(P(circle(17.5, 20.5, 0.65), fill=Radial(17.3, 20.3, 0.8, [(0.0, "#FFF6C8"), (1.0, "#E3C25A")])))
    return transform(ic, 1.14, 13.5, 12.5, -0.55, -0.1)


def sunflower() -> Icon:
    ic = Icon("sunflower", "Sunflower", "TOOLS · bottom bar. Two rings of pointed gold petals around a seed disc.")
    c = (12.0, 12.0)
    n = 14
    for i in range(n):
        d = petal(c, 3.2, 8.2, 1.55, i * 360 / n + 360 / n / 2, prof_point)
        ic.add(P(d, fill=Radial(12, 12, 11.6, [(0.3, "#C46A00"), (1.0, "#E8930E")]), stroke=Solid("#9A5200"), sw=0.28))
    for i in range(n):
        d = petal(c, 3.0, 8.4, 1.7, i * 360 / n, prof_point, bend=0.12)
        ic.add(P(d, fill=Radial(9.5, 9.0, 13, [(0.0, "#FFF0A0"), (0.4, "#FFCF33"), (1.0, "#F2A10F")]),
                 stroke=Solid("#B06A00"), sw=0.3))
    ic.add(P(circle(12, 12, 4.75), fill=Solid("#3A1F08"), alpha=0.35))
    ic.add(P(circle(12, 12, 4.4), fill=Radial(10.8, 10.6, 5.6, [(0.0, "#9A6332"), (0.55, "#5E3514"), (1.0, "#2F1806")]),
             stroke=Solid("#24120A"), sw=0.3))
    for k in range(34):
        a = k * 137.508
        r = 0.7 * math.sqrt(k + 0.6)
        if r > 4.0:
            continue
        x, y = 12 + r * math.cos(math.radians(a)), 12 + r * math.sin(math.radians(a))
        ic.add(P(circle(x, y, 0.27), fill=Solid("#C89058"), alpha=0.55))
    ic.add(P(ellipse(10.6, 10.3, 1.4, 0.7, -35), fill=Solid("#FFE6C0"), alpha=0.35))
    return ic


def hop() -> Icon:
    ic = Icon("hop", "Hop & vine leaf", "CONF · bottom bar. A hop cone of overlapping bracts beside a vine leaf.")
    # vine leaf (three rounded lobes) behind, upper left
    lobe = [(9.4, 11.6), (6.6, 11.4), (3.4, 10.8), (3.0, 8.6), (4.4, 7.4), (3.6, 5.2), (5.6, 3.6), (7.6, 4.6),
            (9.0, 2.6), (11.2, 3.4), (11.4, 5.8), (12.4, 7.6), (11.2, 9.6)]
    ic.add(P(smooth_closed(lobe, 0.9), fill=Linear(4, 3, 11, 12, LEAF), stroke=Solid(LEAF_RIM), sw=0.35))
    ic.add(P("M9.4 11.6 L5.2 6.0 M9.4 11.6 L9.6 4.2 M9.4 11.6 L4.0 9.6", stroke=Solid("#DDF2BF"), sw=0.33, alpha=0.6))
    # tendril
    ic.add(P("M13.6 5.0 C14.8 2.4 19.4 2.0 20.0 4.8 C20.4 6.8 18.2 7.6 17.4 6.4 C16.9 5.6 17.6 4.7 18.4 5.2",
             stroke=Solid(STEM), sw=0.65))
    ic.add(P("M12.2 4.4 C13.6 5.4 14.4 6.2 14.8 7.4", stroke=Solid(STEM), sw=1.0))
    # cone silhouette (soft body behind the bracts)
    top, bot, cx = 7.0, 22.0, 15.0

    def half_w(y: float) -> float:
        t = (y - top) / (bot - top)
        return 4.3 * (math.sin(math.pi * min(1.0, max(0.0, t * 0.92 + 0.04))) ** 0.75) * (1.0 - 0.25 * t)

    body = []
    for i in range(9):
        y = top + (bot - top) * i / 8
        body.append((cx + half_w(y), y))
    for i in range(8, -1, -1):
        y = top + (bot - top) * i / 8
        body.append((cx - half_w(y), y))
    ic.add(P(smooth_closed(body), fill=Linear(10, 7, 19, 22, [(0.0, "#B9DC80"), (1.0, "#4F7A22")]), stroke=Solid("#3E6A1A"), sw=0.35))
    # bracts: bottom rows first so each higher row overlaps the one below
    rows = []
    y = bot - 1.6
    k = 0
    while y > top + 1.0:
        rows.append((y, k))
        y -= 2.05
        k += 1
    for y, k in rows:
        w = half_w(y)
        count = 2 if (k % 2 == 0) else 3
        if w < 1.8:
            count = 1
        span = w * 1.7
        for j in range(count):
            ox = 0.0 if count == 1 else -span / 2 + span * j / (count - 1)
            if count == 3:
                ox *= 1.0
            x = cx + ox
            bw = min(1.75, w * 0.62) if count > 1 else min(1.9, w * 0.95)
            bract = [(x - bw, y - 2.0), (x + bw, y - 2.0), (x + bw * 1.02, y - 0.7), (x + bw * 0.55, y + 0.35),
                     (x, y + 0.75), (x - bw * 0.55, y + 0.35), (x - bw * 1.02, y - 0.7)]
            ic.add(P(smooth_closed(bract, 0.9),
                     fill=Linear(x - 1.6, y - 2.4, x + 1.2, y + 0.9, [(0.0, "#F1FAD4"), (0.45, "#BFE07F"), (1.0, "#73A338")]),
                     stroke=Solid("#4C7A20"), sw=0.28))
            ic.add(P(f"M{f(x - bw * 0.45)} {f(y - 0.6)} Q{f(x)} {f(y + 0.35)} {f(x + bw * 0.4)} {f(y - 0.55)}",
                     stroke=Solid("#4C7A20"), sw=0.22, alpha=0.5))
    ic.add(P(ellipse(13.4, 11.2, 0.6, 2.4, 8), fill=Solid("#FFFFFF"), alpha=0.35))
    return ic


def forget_me_not() -> Icon:
    ic = Icon("forgetMeNot", "Forget-me-not", "Feed tab · Follows. A pair of sky-blue forget-me-nots.")

    def flower(cx: float, cy: float, r: float, rotate: float) -> None:
        c = (cx, cy)
        for i in range(5):
            d = petal(c, r * 0.12, r * 0.88, r * 0.42, rotate + i * 72, prof_round, samples=7)
            ic.add(P(d, fill=Radial(cx - r * 0.3, cy - r * 0.35, r * 1.3, [(0.0, "#D6ECFF"), (0.5, "#7DB8F5"), (1.0, "#3F7FD6")]),
                     stroke=Solid("#2C5FA8"), sw=0.3))
        ic.add(P(circle(cx, cy, r * 0.3), fill=Solid("#FFFFFF"), stroke=Solid("#C9D9EE"), sw=0.2))
        ic.add(P(circle(cx, cy, r * 0.17), fill=Radial(cx - 0.2, cy - 0.2, r * 0.25, [(0.0, "#FFF3A0"), (1.0, "#F2B416")])))

    for p in leaf((10.5, 21.5), (4.0, 17.2), 1.4, 0.2):
        ic.add(p)
    flower(15.4, 15.0, 6.4, 8)
    flower(7.6, 8.2, 5.8, -14)
    return ic


def morning_glory() -> Icon:
    ic = Icon("morningGlory", "Morning glory", "Feed tab · Clock. A trumpet bloom with its pale five-point star.")
    c = (12.0, 12.0)
    rim = []
    for i in range(10):
        a = math.radians(-90 + i * 36)
        r = 9.9 if i % 2 == 0 else 8.9
        rim.append((12 + r * math.cos(a), 12 + r * math.sin(a)))
    ic.add(P(smooth_closed(rim), fill=Radial(12, 12, 10.2, [(0.0, "#FFFFFF"), (0.22, "#F5F0FF"), (0.42, "#9AA6F2"), (0.8, "#5464D8"), (1.0, "#3540A8")]),
             stroke=Solid("#2A3390"), sw=0.35))
    # the pale star
    for i in range(5):
        a = math.radians(-90 + i * 72)
        tip = (12 + 9.4 * math.cos(a), 12 + 9.4 * math.sin(a))
        nx, ny = -math.sin(a), math.cos(a)
        w = 0.75
        d = smooth_closed([(12 + nx * w * 1.3, 12 + ny * w * 1.3), (12 + (tip[0] - 12) * 0.55 + nx * w, 12 + (tip[1] - 12) * 0.55 + ny * w),
                           tip, (12 + (tip[0] - 12) * 0.55 - nx * w, 12 + (tip[1] - 12) * 0.55 - ny * w),
                           (12 - nx * w * 1.3, 12 - ny * w * 1.3)], 0.6)
        ic.add(P(d, fill=Linear(12, 12, tip[0], tip[1], [(0.0, "#FFFFFF"), (1.0, "#C9CEFF")]), alpha=0.7))
    # throat
    ic.add(P(circle(12, 12, 2.2), fill=Radial(12, 12, 2.3, [(0.0, "#FFF6C8"), (0.6, "#FFFDF0"), (1.0, "#FFFFFF00")])))
    ic.add(P(circle(12, 12, 0.7), fill=Solid("#F2D46A")))
    ic.add(P(ellipse(8.4, 6.6, 1.6, 0.7, -40), fill=Solid("#FFFFFF"), alpha=0.35))
    return ic


def bee_balm() -> Icon:
    ic = Icon("beeBalm", "Bee balm", "Feed tab · Suggested. A crown of tubular magenta florets.")
    c = (12.0, 13.0)
    for p in leaf((12, 19.5), (4.0, 21.0), 1.5, 0.3):
        ic.add(p)
    for p in leaf((12, 19.5), (20.0, 21.0), 1.5, -0.3):
        ic.add(p)
    # florets radiating over the upper 260°, back row darker
    for row, (r0, length, w, col, n, off) in enumerate([
        (2.0, 8.0, 0.75, [(0.2, "#A0124A"), (1.0, "#D63D7A")], 11, 8.0),
        (1.6, 8.6, 0.8, [(0.0, "#C21C5E"), (0.7, "#FF5E98"), (1.0, "#FF9CC2")], 11, -8.0),
    ]):
        for i in range(n):
            deg = -130 + i * (260 / (n - 1)) + off
            d = petal(c, r0, length, w, deg, prof_floret, samples=6, bend=0.6 if i % 2 else -0.6)
            ic.add(P(d, fill=Radial(12, 13, 10.5, col), stroke=Solid("#7E0E3A"), sw=0.22))
            tip = rot((12, 13 - r0 - length), deg, c)
            if row == 1:
                ic.add(P(circle(tip[0], tip[1], 0.42), fill=Solid("#FFD3E4"), alpha=0.9))
    # dome
    ic.add(P(ellipse(12, 13.6, 3.6, 3.1), fill=Radial(10.9, 12.4, 4.6, [(0.0, "#E0709C"), (0.5, "#9C1E50"), (1.0, "#5A0C2C")]),
             stroke=Solid("#4A0A24"), sw=0.3))
    for k in range(9):
        a = k * 137.5
        r = 0.9 * math.sqrt(k + 0.5)
        x, y = 12 + r * math.cos(math.radians(a)), 13.6 + 0.85 * r * math.sin(math.radians(a))
        ic.add(P(circle(x, y, 0.3), fill=Solid("#FF9CC2"), alpha=0.5))
    return ic


def dandelion() -> Icon:
    ic = Icon("dandelion", "Dandelion clock", "Feed tab · Global. A seed head, with two seeds drifting away.")
    cx, cy, R = 10.6, 10.0, 7.2
    ic.add(P("M10.6 11.5 C10.8 15.5 11.4 18.8 12.6 22.4", stroke=Solid(STEM), sw=1.0))
    ic.add(P(circle(cx, cy, R + 0.4), fill=Radial(cx - 2, cy - 2.2, R * 1.4, [(0.0, "#FFFFFF"), (0.6, "#EEF5FF"), (1.0, "#C8DAF0")]), alpha=0.9))
    # radiating filaments
    spokes = []
    for i in range(26):
        a = math.radians(i * 360 / 26 + 4)
        x2, y2 = cx + R * math.cos(a), cy + R * math.sin(a)
        spokes.append(f"M{f(cx)} {f(cy)} L{f(x2)} {f(y2)}")
    ic.add(P(" ".join(spokes), stroke=Solid("#8EA4C4"), sw=0.28, alpha=0.75))
    tufts = []
    for i in range(26):
        a = math.radians(i * 360 / 26 + 4)
        x2, y2 = cx + R * math.cos(a), cy + R * math.sin(a)
        tufts.append(circle(x2, y2, 0.55))
    ic.add(P(" ".join(tufts), fill=Solid("#FFFFFF"), stroke=Solid("#9DB2D0"), sw=0.2))
    ic.add(P(circle(cx, cy, 1.25), fill=Radial(cx - 0.3, cy - 0.3, 1.5, [(0.0, "#C9A670"), (1.0, "#7A5A2A")])))
    # drifting seeds
    for (sx, sy, ang) in [(20.2, 6.0, 30), (21.6, 13.2, 55)]:
        a = math.radians(ang)
        hx, hy = sx - 1.9 * math.sin(a), sy - 1.9 * math.cos(a) * -1
        ic.add(P(f"M{f(sx)} {f(sy)} L{f(sx - 1.8 * math.cos(a))} {f(sy + 1.8 * math.sin(a))}", stroke=Solid("#8EA4C4"), sw=0.3))
        fan = []
        for k in range(5):
            b = math.radians(ang + 90 - 50 + k * 25)
            fan.append(f"M{f(sx)} {f(sy)} L{f(sx + 1.3 * math.cos(b))} {f(sy - 1.3 * math.sin(b))}")
        ic.add(P(" ".join(fan), stroke=Solid("#9DB2D0"), sw=0.28))
        ic.add(P(circle(sx - 1.8 * math.cos(a), sy + 1.8 * math.sin(a), 0.32), fill=Solid("#8A6A3A")))
    return ic


def lily_of_the_valley() -> Icon:
    ic = Icon("lilyOfTheValley", "Lily of the valley", "Feed tab · People. Three white bells on one arching stem.")
    for p in leaf((6.6, 22.4), (2.6, 8.0), 2.3, 0.15):
        ic.add(p)
    ic.add(P("M8.0 22.4 C7.8 13.4 10.4 5.4 19.6 3.6", stroke=Solid(STEM), sw=0.9))
    for (bx, by, s, stalk) in [(10.6, 12.6, 1.12, (9.2, 9.2)), (15.0, 10.4, 1.0, (13.6, 5.8)), (19.6, 8.4, 0.84, (18.6, 4.0))]:
        ic.add(P(f"M{f(stalk[0])} {f(stalk[1])} Q{f(bx + 0.4)} {f(stalk[1] - 0.2)} {f(bx)} {f(by - 2.2 * s)}", stroke=Solid(STEM), sw=0.5))
        r = 2.1 * s
        bell = [(bx - r * 0.55, by - r * 1.05), (bx + r * 0.55, by - r * 1.05), (bx + r * 1.0, by - r * 0.35), (bx + r * 1.05, by + r * 0.45),
                (bx + r * 1.32, by + r * 0.95), (bx + r * 0.62, by + r * 0.72), (bx, by + r * 1.0), (bx - r * 0.62, by + r * 0.72),
                (bx - r * 1.32, by + r * 0.95), (bx - r * 1.05, by + r * 0.45), (bx - r * 1.0, by - r * 0.35)]
        ic.add(P(smooth_closed(bell, 0.85), fill=Radial(bx - r * 0.4, by - r * 0.6, r * 2.2, [(0.0, "#FFFFFF"), (0.65, "#F4F8F0"), (1.0, "#BFD0B6")]),
                 stroke=Solid("#71896C"), sw=0.32))
        ic.add(P(ellipse(bx - r * 0.38, by - r * 0.25, r * 0.22, r * 0.45, 12), fill=Solid("#FFFFFF"), alpha=0.95))
    return ic


def lavender() -> Icon:
    ic = Icon("lavender", "Lavender", "Feed tab · Relay. A tapering lavender spike — a tower of buds.")
    ic.add(P("M12 22.4 L12 5.0", stroke=Solid(STEM), sw=0.9))
    for p in leaf((12, 21.0), (6.2, 15.4), 0.9, 0.2):
        ic.add(p)
    for p in leaf((12, 20.4), (17.8, 14.6), 0.9, -0.2):
        ic.add(p)
    y = 15.0
    size = 1.55
    i = 0
    while y > 2.2:
        for side in (-1, 1):
            x = 12 + side * size * 0.7
            ic.add(P(ellipse(x, y, size * 0.72, size, side * 18),
                     fill=Radial(x - 0.4, y - 0.5, size * 1.6, [(0.0, "#E3D2FF"), (0.5, "#A37EE0"), (1.0, "#6440A8")]),
                     stroke=Solid("#4A2E86"), sw=0.25))
        ic.add(P(ellipse(12, y - size * 0.4, size * 0.6, size * 0.85),
                 fill=Radial(11.6, y - size * 0.8, size * 1.4, [(0.0, "#F0E6FF"), (0.5, "#B592EA"), (1.0, "#7450B8")]),
                 stroke=Solid("#4A2E86"), sw=0.25))
        y -= size * 1.35
        size *= 0.9
        i += 1
    return ic


def clover() -> Icon:
    ic = Icon("clover", "Four-leaf clover", "Feed tab · Hashtag. Four heart-shaped leaflets with pale chevrons.")
    ic.add(P("M12 12.5 C12.6 16.5 14.4 19.6 17.4 22", stroke=Solid(STEM), sw=0.9))
    c = (12.0, 12.0)
    for i in range(4):
        deg = 45 + i * 90
        heart = [(12, 11.6), (13.6, 9.6), (14.4, 7.0), (13.6, 4.4), (12.0, 4.0), (12.0, 5.6), (12.0, 4.0), (10.4, 4.4), (9.6, 7.0), (10.4, 9.6)]
        pts = [rot(p, deg, c) for p in heart]
        # notch: replace the duplicated mid with a slight inward point
        pts[5] = rot((12.0, 5.3), deg, c)
        del pts[6]
        ic.add(P(smooth_closed(pts, 0.85), fill=Radial(9.6, 8.6, 12, [(0.0, "#C6EC8E"), (0.5, "#5EB13E"), (1.0, "#2C7A2A")]),
                 stroke=Solid("#22561E"), sw=0.35))
        chev = [rot(p, deg, c) for p in [(10.9, 6.9), (12, 8.9), (13.1, 6.9)]]
        ic.add(P(f"M{f(chev[0][0])} {f(chev[0][1])} L{f(chev[1][0])} {f(chev[1][1])} L{f(chev[2][0])} {f(chev[2][1])}", stroke=Solid("#F2FFE0"), sw=0.5, alpha=0.55))
        mid = [rot(p, deg, c) for p in [(12, 11.2), (12, 6.2)]]
        ic.add(P(f"M{f(mid[0][0])} {f(mid[0][1])} L{f(mid[1][0])} {f(mid[1][1])}", stroke=Solid("#22561E"), sw=0.3, alpha=0.35))
    ic.add(P(circle(12, 12, 0.8), fill=Solid("#3E8A2E")))
    return ic


def pansy() -> Icon:
    ic = Icon("pansy", "Pansy", "Feed tab · Polls. Two violet upper petals over three golden faced ones.")
    c = (12.0, 12.6)
    for deg, col in [(-28, "violet"), (28, "violet")]:
        d = petal(c, 0.5, 9.0, 4.0, deg, prof_round, samples=8)
        ic.add(P(d, fill=Radial(12, 12.6, 9.6, [(0.0, "#3A1C6E"), (0.5, "#6A3FB5"), (1.0, "#A88AE6")]), stroke=Solid("#2C1458"), sw=0.35))
    for deg in (-100, 100):
        d = petal(c, 0.4, 7.6, 3.3, deg, prof_round, samples=8)
        ic.add(P(d, fill=Radial(12, 12.6, 8.2, [(0.0, "#2C1458"), (0.25, "#7A4FC9"), (0.45, "#FFD84A"), (1.0, "#FFE98A")]), stroke=Solid("#A87A00"), sw=0.33))
    d = petal(c, 0.3, 8.6, 4.4, 180, prof_round, samples=8)
    ic.add(P(d, fill=Radial(12, 12.6, 9.2, [(0.0, "#2C1458"), (0.28, "#5A2E9E"), (0.45, "#FFCF2E"), (1.0, "#FFE98A")]), stroke=Solid("#A87A00"), sw=0.33))
    # face lines
    ic.add(P("M12 14.2 L12 17.2 M11 14 L10.0 16.6 M13 14 L14.0 16.6 M10.4 13.2 L8.0 13.8 M13.6 13.2 L16.0 13.8",
             stroke=Solid("#2C1458"), sw=0.32, alpha=0.75))
    ic.add(P(circle(12, 12.9, 0.95), fill=Radial(11.7, 12.6, 1.1, [(0.0, "#FFFFFF"), (1.0, "#F6E27A")])))
    ic.add(P(ellipse(9.0, 6.2, 1.2, 0.55, -35), fill=Solid("#FFFFFF"), alpha=0.35))
    ic.add(P(ellipse(15.0, 6.2, 1.2, 0.55, 35), fill=Solid("#FFFFFF"), alpha=0.25))
    return ic


def fiddlehead() -> Icon:
    ic = Icon("fiddlehead", "Fern fiddlehead", "Feed tab · Unsupported. A fern frond just beginning to unroll.")
    # spiral
    pts = []
    for i in range(46):
        t = i / 45
        a = math.radians(-90 + t * 560)
        r = 7.4 * (1 - t) ** 1.15 + 0.6
        pts.append((12.6 + r * math.cos(a) * 0.95, 9.8 + r * math.sin(a)))
    ic.add(P(smooth_open([(9.0, 22.4), (10.6, 19.4), (12.6, 17.2)]), stroke=Solid("#3E7A26"), sw=1.5))
    spiral = smooth_open(pts)
    ic.add(P(spiral, stroke=Solid("#2E5E1C"), sw=2.3))
    ic.add(P(spiral, stroke=Linear(4, 3, 20, 18, [(0.0, "#C8EE8E"), (0.5, "#7FBF48"), (1.0, "#4C8A2A")]), sw=1.6))
    # leaflet nubs along the outer curl
    for i in range(4, 30, 4):
        x, y = pts[i]
        ic.add(P(circle(x, y, 0.55), fill=Solid("#A6D96A"), stroke=Solid("#3E7A26"), sw=0.2))
    return ic


def sun() -> Icon:
    ic = Icon("sun", "Sun", "Top bar · brightness (day). A warm sun with soft rounded rays.")
    c = (12.0, 12.0)
    for i in range(10):
        d = petal(c, 5.0, 5.8, 1.35, i * 36, lambda s: math.sin(math.pi * min(1.0, s * 0.85 + 0.15)) ** 0.6, samples=6)
        ic.add(P(d, fill=Radial(12, 12, 11, [(0.5, "#FFB21E"), (1.0, "#FFD866")]), stroke=Solid("#C77A00"), sw=0.28))
    ic.add(P(circle(12, 12, 6.0), fill=Solid("#FFB21E"), alpha=0.35))
    ic.add(P(circle(12, 12, 5.5), fill=Radial(10.5, 10.3, 6.4, [(0.0, "#FFF7C2"), (0.5, "#FFD23F"), (1.0, "#F29A0B")]),
             stroke=Solid("#C77A00"), sw=0.3))
    ic.add(P(ellipse(10.4, 10.0, 1.6, 0.9, -35), fill=Solid("#FFFFFF"), alpha=0.55))
    return ic


def moon() -> Icon:
    ic = Icon("moon", "Moon", "Top bar · brightness (night). A silver crescent with a faint glow.")
    cres = ("M15.6 3.6 C10.4 3.6 6.0 7.4 6.0 12.4 C6.0 17.2 10.0 20.8 14.8 20.8 C17.0 20.8 19.0 20.0 20.4 18.6 "
            "C19.6 18.8 18.8 18.9 18.0 18.9 C13.2 18.9 9.6 15.3 9.6 10.8 C9.6 7.6 11.8 4.8 15.6 3.6 Z")
    ic.add(P(cres, fill=Linear(6, 4, 18, 20, [(0.0, "#FFFFFF"), (0.45, "#E4ECFA"), (1.0, "#A9B9D8")]), stroke=Solid("#7D8DB0"), sw=0.35))
    ic.add(P(circle(8.6, 13.4, 0.8), fill=Solid("#9AAACB"), alpha=0.55))
    ic.add(P(circle(10.4, 17.2, 0.55), fill=Solid("#9AAACB"), alpha=0.5))
    ic.add(P(circle(8.2, 9.6, 0.45), fill=Solid("#9AAACB"), alpha=0.45))
    ic.add(P(circle(19.2, 6.2, 0.6), fill=Solid("#FFFFFF"), alpha=0.9))
    ic.add(P(circle(21.0, 10.6, 0.4), fill=Solid("#FFFFFF"), alpha=0.7))
    return ic


def lens() -> Icon:
    ic = Icon("lens", "Search lens", "Top bar · search. A glass lens in a meadow-green ring with a birch handle.")
    ic.add(P("M15.2 15.2 L20.6 20.6", stroke=Solid("#5D432E"), sw=3.4))
    ic.add(P("M15.2 15.2 L20.6 20.6", stroke=Linear(15, 15, 21, 21, [(0.0, "#F3EBDD"), (1.0, "#CBB89A")]), sw=2.4))
    ic.add(P("M17.0 17.6 L17.6 17.0 M18.8 19.4 L19.4 18.8", stroke=Solid("#3B2A1C"), sw=0.45, alpha=0.7))
    ic.add(P(circle(10.0, 10.0, 7.0), fill=Linear(4, 4, 16, 16, [(0.0, "#7FD08A"), (0.5, "#3E9B4F"), (1.0, "#1F5E2C")]), stroke=Solid("#174A22"), sw=0.35))
    ic.add(P(circle(10.0, 10.0, 5.3), fill=Radial(8.2, 7.8, 7.5, [(0.0, "#FFFFFF"), (0.4, "#E8F6FF"), (1.0, "#9FCDEB")]), stroke=Solid("#174A22"), sw=0.3))
    ic.add(P("M6.6 9.4 C6.8 7.6 8.2 6.4 9.8 6.3", stroke=Solid("#FFFFFF"), sw=0.9, alpha=0.9))
    ic.add(P(circle(12.4, 12.6, 0.55), fill=Solid("#FFFFFF"), alpha=0.7))
    return ic


ICONS = [daisy, buttercup, bellflower, sunflower, hop,
         forget_me_not, morning_glory, bee_balm, dandelion,
         lily_of_the_valley, lavender, clover, pansy, fiddlehead,
         sun, moon, lens]


# ── emitters ─────────────────────────────────────────────────────────────────

def _argb(c: str) -> Tuple[str, float]:
    """#RRGGBB / #RRGGBBAA → (#RRGGBB, alpha)."""
    c = c.lstrip("#")
    if len(c) == 6:
        return "#" + c, 1.0
    if len(c) == 8:
        return "#" + c[:6], int(c[6:], 16) / 255.0
    raise ValueError(c)


def _kcolor(c: str) -> str:
    rgb, a = _argb(c)
    aa = round(a * 255)
    return f"Color(0x{aa:02X}{rgb[1:].upper()})"


def svg_of(ic: Icon, size: int = 24, bg: Optional[str] = None) -> str:
    defs, body = [], []
    gid = 0

    def paint(pt) -> str:
        nonlocal gid
        if pt is None:
            return "none"
        if isinstance(pt, Solid):
            rgb, a = _argb(pt.color)
            return rgb if a >= 0.999 else f"{rgb}\" {'' }fill-opacity-placeholder=\"{a}"
        gid += 1
        g = f"g{gid}"
        stops = "".join(
            f'<stop offset="{o}" stop-color="{_argb(col)[0]}" stop-opacity="{_argb(col)[1]:.3f}"/>' for o, col in pt.stops)
        if isinstance(pt, Linear):
            defs.append(f'<linearGradient id="{g}" gradientUnits="userSpaceOnUse" x1="{pt.x1}" y1="{pt.y1}" x2="{pt.x2}" y2="{pt.y2}">{stops}</linearGradient>')
        else:
            defs.append(f'<radialGradient id="{g}" gradientUnits="userSpaceOnUse" cx="{pt.cx}" cy="{pt.cy}" r="{pt.r}">{stops}</radialGradient>')
        return f"url(#{g})"

    for p in ic.paths:
        attrs = []
        if p.fill is not None:
            if isinstance(p.fill, Solid):
                rgb, a = _argb(p.fill.color)
                attrs.append(f'fill="{rgb}" fill-opacity="{a * p.alpha:.3f}"')
            else:
                attrs.append(f'fill="{paint(p.fill)}" fill-opacity="{p.alpha:.3f}"')
        else:
            attrs.append('fill="none"')
        if p.stroke is not None:
            if isinstance(p.stroke, Solid):
                rgb, a = _argb(p.stroke.color)
                attrs.append(f'stroke="{rgb}" stroke-opacity="{a * p.alpha:.3f}"')
            else:
                attrs.append(f'stroke="{paint(p.stroke)}" stroke-opacity="{p.alpha:.3f}"')
            attrs.append(f'stroke-width="{p.sw}" stroke-linecap="round" stroke-linejoin="round"')
        if p.evenodd:
            attrs.append('fill-rule="evenodd"')
        body.append(f'<path d="{p.d}" {" ".join(attrs)}/>')
    bgrect = f'<rect width="24" height="24" fill="{bg}"/>' if bg else ""
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{size}" viewBox="0 0 24 24">'
            f'<defs>{"".join(defs)}</defs>{bgrect}{"".join(body)}</svg>')


def kotlin_brush(pt) -> str:
    if isinstance(pt, Solid):
        return f"SolidColor({_kcolor(pt.color)})"
    stops = ", ".join(f"{o}f to {_kcolor(c)}" for o, c in pt.stops)
    if isinstance(pt, Linear):
        return f"lin({f(pt.x1)}f, {f(pt.y1)}f, {f(pt.x2)}f, {f(pt.y2)}f, {stops})"
    return f"rad({f(pt.cx)}f, {f(pt.cy)}f, {f(pt.r)}f, {stops})"


def kotlin_file(icons: List[Icon]) -> str:
    out = []
    out.append("""// GENERATED by tools/meadowmark/jewel_garden.py — do not edit by hand.
// Change the generator and re-run it; the SVG previews in tools/meadowmark/out
// come from the same geometry, so what you review is exactly what ships.
package dev.meadowmark.icons

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Jewel Garden — Meadowmark's full-colour botanical icon set.
 *
 * Every glyph is a multi-layer vector on a 24-unit grid: gradient petals,
 * a hairline rim in a darker tone of the same hue (so each flower holds its
 * silhouette on both white cloud and blue sky), and a single top-left
 * highlight. They are drawn untinted with `Image(painter = rememberVectorPainter(…))`;
 * inactive states are produced by the caller with a saturation colour filter,
 * never by recolouring the art.
 *
 * Built lazily: an icon's paths are parsed the first time it is shown, and the
 * VectorPainter caches the rasterised result, so steady-state drawing is a
 * single bitmap blit.
 */
public object JewelGarden {
""")
    for ic in icons:
        out.append(f"    /** {ic.title} — {ic.doc} */")
        out.append(f"    public val {ic.name}: ImageVector by lazy {{")
        out.append(f"        icon(\"jewel_{ic.name}\") {{")
        for p in ic.paths:
            args = [f"\"{p.d}\""]
            if p.fill is not None:
                args.append(f"fill = {kotlin_brush(p.fill)}")
            if p.stroke is not None:
                args.append(f"stroke = {kotlin_brush(p.stroke)}")
                args.append(f"sw = {f(p.sw)}f")
            if p.alpha != 1.0:
                args.append(f"alpha = {f(p.alpha)}f")
            out.append(f"            p({', '.join(args)})")
        out.append("        }")
        out.append("    }")
        out.append("")
    out.append("""    /** Every icon, for previews and the isolation/coverage tests. */
    public val all: List<Pair<String, ImageVector>>
        get() = listOf(
""" + "".join(f"            \"{ic.name}\" to {ic.name},\n" for ic in icons) + """        )
}

private inline fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(block).build()

private fun ImageVector.Builder.p(
    d: String,
    fill: Brush? = null,
    stroke: Brush? = null,
    sw: Float = 0f,
    alpha: Float = 1f,
): ImageVector.Builder = addPath(
    pathData = addPathNodes(d),
    fill = fill,
    fillAlpha = alpha,
    stroke = stroke,
    strokeAlpha = alpha,
    strokeLineWidth = sw,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round,
)

private fun lin(x1: Float, y1: Float, x2: Float, y2: Float, vararg stops: Pair<Float, Color>): Brush =
    Brush.linearGradient(*stops, start = Offset(x1, y1), end = Offset(x2, y2))

private fun rad(cx: Float, cy: Float, r: Float, vararg stops: Pair<Float, Color>): Brush =
    Brush.radialGradient(*stops, center = Offset(cx, cy), radius = r)
""")
    return "\n".join(out)


def main() -> None:
    icons = [fn() for fn in ICONS]
    os.makedirs(SVG_OUT, exist_ok=True)
    for ic in icons:
        with open(os.path.join(SVG_OUT, f"{ic.name}.svg"), "w") as fh:
            fh.write(svg_of(ic, 96))
    os.makedirs(os.path.dirname(KOTLIN_OUT), exist_ok=True)
    with open(KOTLIN_OUT, "w") as fh:
        fh.write(kotlin_file(icons))
    print(f"{len(icons)} icons → {KOTLIN_OUT}")


if __name__ == "__main__":
    main()
