#!/usr/bin/env python3
"""Generate the 내 차 (3D car) screen's Genesis G70 model: apps/dashboard/assets/car3d/g70.bin and its lamp atlas.

    python3 scripts/car3d_g70.py                 write g70.bin, g70_lamp_base.png, g70_lamp_glow.png
    python3 scripts/car3d_g70.py --check         exit 1 if the committed files are not what this script makes
    python3 scripts/car3d_g70.py --preview DIR   also draw review pictures of the written model (software rasteriser)

An original model of the 2019 (pre-facelift, IK) G70 sedan, built here in code from its published overall size:
4,685 x 1,850 x 1,400 mm, 2,835 mm wheelbase, 225/40 R19 tyres. No downloaded model, photo, logo, badge or manufacturer
drawing is used, and nothing but the Python standard library. MIT like the rest of the repository.

Everything else is a drawing decision, not a measurement: the split of the overhangs (0.83 m in front, as in the
fork's top view G70Silhouette), every curve of the body, the track, the same tyre on both axles, where the cut lines
run, and which part of a lamp unit is which lamp (schematic: a light bar, with stop / turn / reverse segments).

How it is built: the body is three smooth sheets (the wall around the car from sill to shoulder, the cap over it
- bonnet, belt and boot deck - and the greenhouse with its roof), each a function of two parameters with normals
from that function, so the paint reflects cleanly at any tessellation. Doors, bonnet, boot lid, glass, lamps and
grille are regions cut out of those sheets along implicit lines, so closed parts leave no holes; each opening part
then gets its thickness and the body its jambs. Wheels, cabin, engine bay and boot are simple solids.

The file format is car3d_model.py's (VN3D version 3), read by CarModel; hinge numbers as in CarModel, with the
rear left door (the Veloster N has none) as 8. The same bytes come out of every run. Positions are rounded to 0.1 mm
and --check compares the mesh to within that rounding, so another machine's maths library may differ in a last bit.
"""
import argparse
import bisect
import math
import struct
import sys
import zlib
from pathlib import Path

OUT = Path(__file__).resolve().parents[1] / 'apps/dashboard/assets/car3d'
VERSION = 3
BODY, LAMP, GLASS, PLATE = 0, 1, 2, 3
FIXED, WHEEL, CALLIPER, HINGE = 0, 1, 2, 3
DOOR_FL, DOOR_FR, DOOR_RR, BONNET, BOOT, MIRROR_L, MIRROR_R, ENGINE, DOOR_RL = range(9)   # CarModel's hinge numbers
GROUPS = {'NONE': 0, 'HEAD': 1, 'POSITION': 2, 'TAIL': 3, 'STOP': 4, 'TURN_L': 5, 'TURN_R': 6, 'REVERSE': 7}
PAINT = 8

# ---- published size -------------------------------------------------------------------------------------------------
LENGTH, WIDTH, HEIGHT, WHEELBASE = 4.685, 1.850, 1.400, 2.835
RIM_R, TYRE_W = 19 * .0254 / 2, .225
TYRE_R = RIM_R + .40 * TYRE_W
# ---- drawing decisions ------------------------------------------------------------------------------------------------
ZF, ZR, HW = LENGTH / 2, -LENGTH / 2, WIDTH / 2
AXLE_F = ZF - .83
AXLE_R = AXLE_F - WHEELBASE
ARCH_R, WELL_X = TYRE_R + .044, .46
GAP = .006                         # half of a cut line: a dark strip on each side of it
Z_D1, Z_B, Y_ROCK = .80, -.27, .30  # front door's leading cut, the B-pillar cut, the door bottoms
X_LID, Y_BUMP = .63, .66           # boot lid: half width, and its lower edge on the tail
Z_COWL, Z_RWB, Z_HDR, Z_RH = 1.20, -1.76, .40, -1.02   # windscreen base and rear window base, roof front and rear (centre line)
MARBLE = (0xec / 255 * .82, 0xed / 255 * .82, 0xe8 / 255 * .82)   # G70Silhouette's Marble White as CarRenderer.setPaint darkens it
# rgb, then gloss (glass: opacity)
STYLE = {'paint': (MARBLE, 1.0), 'dark': ((.02, .02, .025), .35), 'chrome': ((.72, .74, .77), 1.0),
         'grille': ((.035, .035, .04), .5), 'trim': ((.06, .06, .065), .15), 'liner': ((.2, .2, .21), .05),
         'under': ((.015, .015, .018), .05), 'carpet': ((.045, .045, .05), .05), 'seat': ((.085, .08, .075), .12),
         'tyre': ((.035, .035, .035), .05), 'rim': ((.5, .52, .55), .6), 'disc': ((.26, .26, .28), .5),
         'cover': ((.075, .075, .08), .3), 'mirror': ((.75, .78, .82), 1.0), 'glass': ((.02, .025, .03), .62)}
# The lamp atlas: one flat cell per lamp kind, (unlit lens, glow). 64 x 8: powers of two for GLES 2.0 mipmaps.
ATLAS = (((10, 10, 12), (0, 0, 0)), ((150, 155, 165), (255, 247, 230)), ((200, 205, 215), (255, 242, 215)),
         ((90, 6, 10), (255, 16, 10)), ((105, 8, 10), (255, 12, 8)), ((190, 170, 130), (255, 140, 12)),
         ((190, 195, 205), (255, 255, 255)), ((120, 40, 10), (255, 140, 12)))
HOUSING, C_HEAD, C_DRL, C_TAIL, C_STOP, C_TURN, C_REVERSE, C_TURN_REAR = range(8)


# ---- small maths ------------------------------------------------------------------------------------------------------
def lerp(a, b, t): return a + (b - a) * t
def clamp(v, lo=0.0, hi=1.0): return lo if v < lo else hi if v > hi else v
def add(a, b): return (a[0] + b[0], a[1] + b[1], a[2] + b[2])
def sub(a, b): return (a[0] - b[0], a[1] - b[1], a[2] - b[2])
def mul(a, k): return (a[0] * k, a[1] * k, a[2] * k)
def dot(a, b): return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
def cross(a, b): return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
def unit(a):
    l = math.sqrt(dot(a, a))
    return mul(a, 1 / l) if l > 1e-12 else (0.0, 1.0, 0.0)
def key(p): return (round(p[0] * 1e5), round(p[1] * 1e5), round(p[2] * 1e5))


def curve(*knots):
    """A smooth curve through (t, value) knots (Catmull-Rom tangents), constant beyond the ends."""
    ts = [k[0] for k in knots]; vs = [k[1] for k in knots]; n = len(ts)
    if ts[0] > ts[-1]: ts.reverse(); vs.reverse()
    ms = [(vs[min(i + 1, n - 1)] - vs[max(i - 1, 0)]) / (ts[min(i + 1, n - 1)] - ts[max(i - 1, 0)]) for i in range(n)]
    def f(t):
        if t <= ts[0]: return vs[0]
        if t >= ts[-1]: return vs[-1]
        i = bisect.bisect_right(ts, t) - 1
        h = ts[i + 1] - ts[i]; u = (t - ts[i]) / h; u2 = u * u; u3 = u2 * u
        return ((2 * u3 - 3 * u2 + 1) * vs[i] + (u3 - 2 * u2 + u) * h * ms[i] + (3 * u2 - 2 * u3) * vs[i + 1] + (u3 - u2) * h * ms[i + 1])
    return f


class Path2:
    """A plan-view polyline (x, z) by arc length, with its outward normals."""
    def __init__(self, pts):
        self.x = [p[0] for p in pts]; self.z = [p[1] for p in pts]; self.s = [0.0]
        for i in range(1, len(pts)):
            self.s.append(self.s[-1] + math.hypot(self.x[i] - self.x[i - 1], self.z[i] - self.z[i - 1]))
        self.length = self.s[-1]
        seg = [unit((-(self.z[i + 1] - self.z[i]), 0, self.x[i + 1] - self.x[i])) for i in range(len(pts) - 1)]
        self.n = [seg[0]] + [unit(add(seg[i - 1], seg[i])) for i in range(1, len(seg))] + [seg[-1]]
        self.n[0], self.n[-1] = (0.0, 0.0, 1.0), (0.0, 0.0, -1.0)   # the centre line: straight ahead / astern

    def at(self, s):
        i = clamp(bisect.bisect_right(self.s, s) - 1, 0, len(self.s) - 2)
        t = clamp((s - self.s[i]) / (self.s[i + 1] - self.s[i]))
        n = unit((lerp(self.n[i][0], self.n[i + 1][0], t), 0, lerp(self.n[i][2], self.n[i + 1][2], t)))
        return lerp(self.x[i], self.x[i + 1], t), lerp(self.z[i], self.z[i + 1], t), n[0], n[2]

    def s_at_z(self, z):
        """Arc length where the path passes z (z falls along the whole path)."""
        lo, hi = 0, len(self.z) - 1
        while hi - lo > 1:
            m = (lo + hi) // 2
            if self.z[m] >= z: lo = m
            else: hi = m
        return lerp(self.s[lo], self.s[hi], clamp((self.z[lo] - z) / (self.z[lo] - self.z[hi])))

    def s_at_x(self, x, front):
        """Arc length where the front (or rear) face passes x."""
        wide = max(range(len(self.x)), key=lambda i: self.x[i])
        idx = range(0, wide) if front else range(len(self.x) - 2, wide, -1)
        for i in idx:
            a, b = self.x[i], self.x[i + 1]
            if min(a, b) <= x <= max(a, b) and a != b: return lerp(self.s[i], self.s[i + 1], (x - a) / (b - a))
        raise ValueError(x)


# ---- the lower body: a wall around the car and a cap over it --------------------------------------------------------------
ZC = -.60                          # the widest point, between the B-pillar and the rear axle
FA, FB, RA, RB = 10.0, 3.2, 6.0, 4.0   # plan outline exponents: long flat sides and a rounded nose, a squarer tail


def half_width(z):
    t, a, b = ((z - ZC) / (ZF - ZC), FA, FB) if z >= ZC else ((ZC - z) / (ZC - ZR), RA, RB)
    return HW * max(0.0, 1 - min(t, 1.0) ** a) ** (1 / b)


def nose_z(x):
    return ZC + (ZF - ZC) * (1 - min(1.0, x / HW) ** FB) ** (1 / FA)


def _outline():
    n, m, xe = 500, 2400, .80
    tail = lambda x: ZC - (ZC - ZR) * (1 - (x / HW) ** RB) ** (1 / RA)
    pts = [(xe * i / n, nose_z(xe * i / n)) for i in range(n)]   # by x where the outline runs across the car
    pts += [(half_width(lerp(nose_z(xe), tail(xe), i / m)), lerp(nose_z(xe), tail(xe), i / m)) for i in range(m)]
    pts += [(xe * (1 - i / n), tail(xe * (1 - i / n))) for i in range(n + 1)]
    return Path2(pts)


OUTLINE = _outline()
y_sill = curve((ZR, .30), (-1.95, .275), (-1.2, .18), (1.2, .18), (1.95, .19), (ZF, .20))
y_edge = curve((ZR, 1.04), (-2.0, 1.035), (-1.5, 1.0), (-1.0, .965), (-.3, .94), (.4, .925), (.75, .915), (1.0, .90),
               (1.2, .875), (1.5, .815), (2.0, .755), (ZF, .71))
crown = curve((ZR, .035), (-1.5, .04), (0, .05), (.9, .09), (ZF, .08))
top_in = curve((ZR, .08), (-1.9, .09), (-1.3, .075), (-.3, .065), (.6, .07), (1.0, .09), (1.6, .105), (ZF, .11))
top_pw = curve((ZR, 2.0), (-1.6, 1.8), (-1.0, 1.2), (.6, 1.2), (1.1, 2.0), (ZF, 2.4))
# nose and tail profiles, sill to shoulder: how far behind the foremost / rearmost point. Each stands back where its
# number plate sits, so the plates stay inside the published length.
front_in = curve((0, .085), (.10, .05), (.26, .024), (.40, .017), (.50, .012), (.60, 0), (.74, .004), (.86, .02), (1, .05))
rear_in = curve((0, .10), (.10, .05), (.24, .012), (.36, 0), (.48, .006), (.58, .016), (.70, .022), (.84, .035), (.94, .035), (1, .03))
CREASE = .75                       # the shoulder line along the side: upright below it, leaning in above


def y_cap(x, z):
    w = half_width(z)
    return y_edge(z) + crown(z) * max(0.0, w * w - x * x)


def side_in(v, z):
    """How far the body side stands in from the widest outline: tucked under at the sill, leaning in to the shoulder."""
    if v < .3: return .04 * (1 - v / .3) ** 2
    if v < CREASE: return .008 * max(0.0, (v - .42) / (CREASE - .42)) ** 2
    return .008 + (top_in(z) - .008) * ((v - CREASE) / (1 - CREASE)) ** top_pw(z)


def wall(s, v):
    ox, oz, nx, nz = OUTLINE.at(s)
    def plan(v):
        i = nx * nx * side_in(v, oz) + max(nz, 0.0) ** 2 * max(0.0, front_in(v)) + min(nz, 0.0) ** 2 * max(0.0, rear_in(v))
        return max(0.0, ox - nx * i), oz - nz * i
    xt, zt = plan(1.0)
    x, z = plan(v)
    return (x, lerp(y_sill(oz), y_cap(xt, zt), v), z)


def cap(s, a):
    xt, _, zt = wall(s, 1.0)
    return (a * xt, y_cap(a * xt, zt), zt)


def floor(s, a):
    x, y, z = wall(s, 0.0)
    return (a * x, y, z)


def _edge():
    pts = [wall(OUTLINE.length * i / 800, 1.0) for i in range(801)]
    zs = [-p[2] for p in pts]; xs = [p[0] for p in pts]
    def f(z):
        i = clamp(bisect.bisect_right(zs, -z) - 1, 0, len(zs) - 2)
        return lerp(xs[i], xs[i + 1], clamp((-z - zs[i]) / (zs[i + 1] - zs[i])))
    return f


edge_x = _edge()                   # the cap's half width (the shoulder line in plan) at z


# ---- the greenhouse: a ring of glass and pillars from the belt to the roof's edge, and the roof ---------------------------
XF, BF, XR, BR = .78, .40, .70, .30   # windscreen base and rear window base: parabolas across the car (half width, bow)
def cowl_z(x): return Z_COWL - BF * (x / XF) ** 2
def rwb_z(x): return Z_RWB + BR * (x / XR) ** 2
def softmin(*v): return 0.0 if min(v) <= 0 else sum(a ** -12 for a in v) ** (-1 / 12)
def base_side(z): return edge_x(z) - .015 - .11 * max(0.0, (-.5 - z) / .9) ** 2   # the cabin narrows over the rear wheels
def roof_side(z): return .605 - .02 * ((z + .2) / .8) ** 2
roof_c = curve((Z_RH - .3, 1.27), (Z_RH, 1.325), (-.62, 1.383), (-.15, HEIGHT), (Z_HDR, 1.35), (Z_HDR + .3, 1.30))
def y_roof(x, z): return min(HEIGHT, roof_c(z)) - .16 * x * x


def base_x(z):
    if not Z_RWB < z < Z_COWL: return 0.0
    return softmin(base_side(z), XF * math.sqrt((Z_COWL - z) / BF), XR * math.sqrt((z - Z_RWB) / BR))


def roof_x(z):
    if not Z_RH < z < Z_HDR: return 0.0
    return softmin(roof_side(z), .56 * math.sqrt((Z_HDR - z) / .20), .56 * math.sqrt((z - Z_RH) / .16))


class Ring:
    """A greenhouse outline in three stretches: u 0..1 across the front, 1..2 along the side, 2..3 across the rear."""
    def __init__(self, xf, front, side, rear, hi, lo):
        def corner(a, b, other):
            for _ in range(60):
                m = (a + b) / 2
                if other(m) < side(m): a = m
                else: b = m
            return a
        za, zc = corner(hi - 1e-6, (hi + lo) / 2, front), corner(lo + 1e-6, (hi + lo) / 2, rear)
        n = 1500
        zs = sorted(set([hi - (hi - lo) * (1 - math.cos(math.pi * i / n)) / 2 for i in range(n + 1)] + [za, zc]), reverse=True)
        self.paths = []
        for a, b in ((hi, za), (za, zc), (zc, lo)):
            self.paths.append(Path2([(xf(z), z) for z in zs if b <= z <= a]))
        self.lengths = [p.length for p in self.paths]

    def at(self, u):
        k = min(int(u), 2)
        x, z, _, _ = self.paths[k].at((u - k) * self.lengths[k])
        return x, z


RING_B = Ring(base_x, lambda z: XF * math.sqrt(max(0.0, Z_COWL - z) / BF), base_side, lambda z: XR * math.sqrt(max(0.0, z - Z_RWB) / BR), Z_COWL, Z_RWB)
RING_R = Ring(roof_x, lambda z: .56 * math.sqrt(max(0.0, Z_HDR - z) / .20), roof_side, lambda z: .56 * math.sqrt(max(0.0, z - Z_RH) / .16), Z_HDR, Z_RH)
L1, L2, L3 = RING_B.lengths
H_RAIL, HG = .66, .5               # where the glass face ends and the rail rolls into the roof; metres per unit of h


def loft(h):
    """Belt to roof edge: (how far across, how far up). Straight glass, then the rail's roll."""
    if h <= H_RAIL: return .74 * h / H_RAIL, .88 * h / H_RAIL
    t = (h - H_RAIL) / (1 - H_RAIL)
    return (1 - t) ** 2 * .74 + 2 * t * (1 - t) * .841 + t * t, (1 - t) ** 2 * .88 + 2 * t * (1 - t) + t * t


def ring(u, h):
    bx, bz = RING_B.at(u); rx, rz = RING_R.at(u)
    a, b = loft(h)
    return (lerp(bx, rx, a), lerp(y_cap(bx, bz) - .004, y_roof(rx, rz), b), lerp(bz, rz, a))   # the foot sinks into the cap: no crack


def roofcap(u, c):
    x, z = RING_R.at(u)
    return (c * x, y_roof(c * x, z), z)


# ---- sheets and cutting -------------------------------------------------------------------------------------------------
class Sheet:
    def __init__(self, name, fn, us, vs, flip=False):
        self.name, self.fn, self.us, self.vs, self.flip = name, fn, us, vs, flip
        self.pts, self.nrm = {}, {}

    def point(self, q):
        p = self.pts.get(q)
        if p is None: p = self.pts[q] = self.fn(q[0], q[1])
        return p

    def normal(self, q):
        n = self.nrm.get(q)
        if n is None:
            u, v, e = q[0], q[1], 2e-4
            for _ in range(6):   # where a rib shrinks to a point (the centre line's ends), step into the sheet
                du = sub(self.fn(min(u + e, self.us[-1]), v), self.fn(max(u - e, self.us[0]), v))
                dv = sub(self.fn(u, min(v + e, self.vs[-1])), self.fn(u, max(v - e, self.vs[0])))
                n = cross(dv, du) if self.flip else cross(du, dv)
                if dot(n, n) > 1e-18: break
                u = lerp(u, (self.us[0] + self.us[-1]) / 2, .02); v = lerp(v, (self.vs[0] + self.vs[-1]) / 2, .02)
            n = self.nrm[q] = unit(n)
        return n

    def quads(self, style):
        for i in range(len(self.us) - 1):
            for j in range(len(self.vs) - 1):
                q = [(self.us[i], self.vs[j]), (self.us[i + 1], self.vs[j]), (self.us[i + 1], self.vs[j + 1]), (self.us[i], self.vs[j + 1])]
                yield (q[::-1] if self.flip else q, style)

    def faces(self, items):
        return [([self.point(q) for q in poly], [self.normal(q) for q in poly], style, self.name) for poly, style in items]


def cut(sheet, poly, f):
    """Split a convex polygon along f = 0 (f takes the point and its parameters): the part where f <= 0, the rest."""
    vals = [f(sheet.point(q), q) for q in poly]
    vals = [0.0 if abs(v) < 1e-6 else v for v in vals]   # a corner on the line belongs to both sides: no slivers
    if max(vals) <= 0: return poly, None
    if min(vals) >= 0: return None, poly
    neg, pos, n = [], [], len(poly)
    for i in range(n):
        a, fa, b, fb = poly[i], vals[i], poly[(i + 1) % n], vals[(i + 1) % n]
        if fa <= 0: neg.append(a)
        if fa >= 0: pos.append(a)
        if fa * fb < 0:
            if b < a: a, b, fa = b, a, fb   # the same point whichever neighbour asks
            lo, hi = 0.0, 1.0
            for _ in range(20):
                m = (lo + hi) / 2; q = (lerp(a[0], b[0], m), lerp(a[1], b[1], m))
                if (f(sheet.fn(q[0], q[1]), q) > 0) == (fa > 0): lo = m
                else: hi = m
            m = (lo + hi) / 2; c = (round(lerp(a[0], b[0], m), 9), round(lerp(a[1], b[1], m), 9))
            neg.append(c); pos.append(c)
    return (neg if len(neg) > 2 else None), (pos if len(pos) > 2 else None)


def split(sheet, items, fs):
    """(items inside every f <= 0, the rest)."""
    ins, out = items, []
    for f in fs:
        keep = []
        for poly, style in ins:
            a, b = cut(sheet, poly, f)
            if a: keep.append((a, style))
            if b: out.append((b, style))
        ins = keep
    return ins, out


def restyle(sheet, items, fs, style):
    ins, out = split(sheet, items, fs)
    return [(p, style) for p, _ in ins] + out


def carve(sheet, items, fs, core=None):
    """Take a part out of a sheet: (its faces, the rest), with a dark strip along the cut on both sides."""
    ins, out = split(sheet, items, fs)
    mid, rim = split(sheet, ins, [lambda P, q, f=f: f(P, q) + GAP for f in fs])
    near, far = split(sheet, out, [lambda P, q, f=f: f(P, q) - GAP for f in fs])
    if core: mid = [(p, core) for p, _ in mid]
    return mid + [(p, 'dark') for p, _ in rim], far + [(p, 'dark') for p, _ in near]


def half_plane(a, b):
    """f <= 0 to the left of a -> b in the (x, y) plane seen from the front."""
    l = math.hypot(b[0] - a[0], b[1] - a[1])
    return lambda P, q: -((b[0] - a[0]) * (P[1] - a[1]) - (b[1] - a[1]) * (P[0] - a[0])) / l


def rear_cut(y):
    """The rear doors' trailing cut: up from the wheel arch to the belt, then forward along the window's kink."""
    return -1.255 + (.30 * (1.0 - y) if y < 1.0 else .40 * (y - 1.0))


def frange(a, b, n): return [lerp(a, b, i / n) for i in range(n + 1)]


def shell():
    """The body's outer surface, left half: {owner: faces}. Owners: body, door_f, door_r, bonnet, boot."""
    own = {k: [] for k in ('body', 'door_f', 'door_r', 'bonnet', 'boot')}
    S = OUTLINE.length
    ss = frange(0, S, 96)
    W = Sheet('wall', wall, ss, [0, .06, .14, .24, .36, .48, .60, CREASE, .85, .92, .97, 1.0])
    C = Sheet('cap', cap, ss, [0, .22, .44, .64, .80, .91, 1.0], flip=True)
    us = frange(0, 1, 16)[:-1] + frange(1, 2, 34)[:-1] + frange(2, 3, 13)
    G = Sheet('ring', ring, us, [0, .22, .44, H_RAIL, .78, .9, 1.0])
    R = Sheet('roof', roofcap, us, [0, .3, .55, .78, .92, 1.0], flip=True)
    F = Sheet('floor', floor, ss[::4], [0, .55, 1.0])

    # -- wall: wheel arches, grille and lamps, then the doors and the boot lid's tail face
    items = list(W.quads('paint'))
    for axle in (AXLE_F, AXLE_R):
        items = split(W, items, [lambda P, q, c=axle: math.hypot(P[2] - c, P[1] - TYRE_R) - ARCH_R])[1]
    items = restyle(W, items, [lambda P, q: (q[1] - .055) * .6], 'dark')   # the edge turning under the car
    front = lambda P, q: 2.0 - P[2]
    grille = [half_plane((0, .265), (.17, .265)), half_plane((.17, .265), (.395, .50)), half_plane((.395, .50), (.42, .69)),
              half_plane((.42, .69), (0, .69)), front]
    items = restyle(W, items, [lambda P, q, f=f: f(P, q) - .016 for f in grille[:4]] + [front], 'chrome')
    items = restyle(W, items, grille, 'grille')
    items = restyle(W, items, [lambda P, q: .50 - P[0], lambda P, q: P[0] - .80, lambda P, q: .25 - P[1],
                               lambda P, q: (P[1] - .36 - .40 * (P[0] - .50)) * .93], 'grille')   # lower side intakes, taller towards the corners
    items = restyle(W, items, [lambda P, q: (q[1] - .17) * .74, lambda P, q: P[0] - .72, lambda P, q: P[2] + 2.0], 'dark')   # rear valance
    items = restyle(W, items, [lambda P, q: .90 - P[2], lambda P, q: P[2] - 1.07, lambda P, q: (P[1] - .56 - .45 * (P[2] - .90)) * .9,
                               lambda P, q: (.535 + .45 * (P[2] - .90) - P[1]) * .9], 'chrome')   # a garnish on the wing
    for z0, y0, z1, y1 in ((1.88, .68, 1.84, .53), (-1.86, .83, -1.66, .53)):   # bumper seams, from each lamp's tip down to the arch
        line = lambda y, z0=z0, y0=y0, z1=z1, y1=y1: z0 + (z1 - z0) * (y - y0) / (y1 - y0)
        items = restyle(W, items, [lambda P, q, l=line: P[2] - l(P[1]) - GAP, lambda P, q, l=line: l(P[1]) - GAP - P[2],
                                   lambda P, q, y0=y0: P[1] - y0, lambda P, q, y1=y1: y1 - .03 - P[1], lambda P, q: .8 - P[0]], 'dark')
    # headlamps: a slim band under the bonnet's edge, round the corner, tapering to a point on the wing
    h0, h1 = OUTLINE.s_at_x(.46, True), OUTLINE.s_at_z(1.88)
    hc = lambda s: .655 + .03 * (s - h0) / (h1 - h0)                # the band's centre height, rising a little outwards
    th = lambda s: .045 * clamp((h1 - s) / .40) ** .6
    lamp, items = split(W, items, [lambda P, q: h0 - q[0], lambda P, q: P[1] - hc(q[0]) - th(q[0]), lambda P, q: hc(q[0]) - th(q[0]) - P[1]])
    drl, lamp = split(W, lamp, [lambda P, q: hc(q[0]) + .35 * th(q[0]) - P[1]])
    turn, lamp = split(W, lamp, [lambda P, q: P[1] - hc(q[0]) + .4 * th(q[0]), lambda P, q: lerp(h0, h1, .5) - q[0]])
    head, lamp = split(W, lamp, [lambda P, q: q[0] - lerp(h0, h1, .55)])
    for part, style in ((drl, 'L%d:POSITION' % C_DRL), (turn, 'L%d:TURN' % C_TURN), (head, 'L%d:HEAD' % C_HEAD), (lamp, 'L%d:NONE' % HOUSING)):
        items += [(p, style) for p, _ in part]
    # tail lamps: a band across the lid and round the corner; a light bar above, reverse / stop / turn segments below
    t0, t1, tl = OUTLINE.s_at_x(.30, False), OUTLINE.s_at_z(-1.86), OUTLINE.s_at_x(X_LID, False)
    tt = lambda s: .08 * clamp((s - t1) / .40) ** .5 * lerp(1, .55, clamp((s - tl) / (t0 - tl)))   # slimmer towards the middle of the lid
    lamp, items = split(W, items, [lambda P, q: q[0] - t0, lambda P, q: P[1] - .905 - tt(q[0]), lambda P, q: .905 - tt(q[0]) - P[1]])
    bar, lamp = split(W, lamp, [lambda P, q: .91 - P[1]])
    rev, lamp = split(W, lamp, [lambda P, q: (tl + .03) - q[0], lambda P, q: q[0] - (t0 - .03)])
    stop, lamp = split(W, lamp, [lambda P, q: q[0] - (tl - .03), lambda P, q: lerp(t1, tl, .5) - q[0]])
    turn, lamp = split(W, lamp, [lambda P, q: q[0] - (lerp(t1, tl, .5) - .02), lambda P, q: (t1 + .10) - q[0]])
    for part, style in ((bar, 'L%d:TAIL' % C_TAIL), (rev, 'L%d:REVERSE' % C_REVERSE), (stop, 'L%d:STOP' % C_STOP),
                        (turn, 'L%d:TURN' % C_TURN_REAR), (lamp, 'L%d:NONE' % C_TAIL)):
        items += [(p, style) for p, _ in part]
    door_f = [lambda P, q: P[2] - Z_D1, lambda P, q: Z_B - P[2], lambda P, q: Y_ROCK - P[1]]
    door_r = [lambda P, q: P[2] - Z_B, lambda P, q: Y_ROCK - P[1], lambda P, q: rear_cut(P[1]) - P[2],
              lambda P, q: ARCH_R + .045 - math.hypot(P[2] - AXLE_R, P[1] - TYRE_R)]
    part, items = carve(W, items, door_f); own['door_f'].append((W, part))
    part, items = carve(W, items, door_r); own['door_r'].append((W, part))
    part, items = carve(W, items, [lambda P, q: P[0] - X_LID, lambda P, q: Y_BUMP - P[1], lambda P, q: P[2] + 2.0]); own['boot'].append((W, part))
    own['body'].append((W, items))

    # -- cap: the hole under the greenhouse, bonnet, cowl, boot deck, and the belt beside the doors
    items = split(C, list(C.quads('paint')), [lambda P, q: P[0] - base_x(P[2]) + .006])[1]
    wing = lambda P, q: P[0] - (edge_x(P[2]) - .07)
    part, items = carve(C, items, [lambda P, q: P[2] - (nose_z(P[0]) - .105), wing, lambda P, q: cowl_z(P[0]) + .07 - P[2]]); own['bonnet'].append((C, part))
    items = restyle(C, items, [wing, lambda P, q: Z_D1 - P[2], lambda P, q: P[2] - (cowl_z(P[0]) + .07 + GAP)], 'dark')   # the panel under the wipers
    part, items = carve(C, items, [lambda P, q: P[0] - X_LID, lambda P, q: P[2] - (rwb_z(P[0]) - .05)]); own['boot'].append((C, part))
    items = restyle(C, items, [lambda P, q: P[0] - base_x(P[2]) - .02, lambda P, q: P[2] - .72, lambda P, q: -1.40 - P[2]], 'chrome')   # belt moulding
    part, items = carve(C, items, [lambda P, q: P[2] - Z_D1, lambda P, q: Z_B - P[2]]); own['door_f'].append((C, part))
    part, items = carve(C, items, [lambda P, q: P[2] - Z_B, lambda P, q: rear_cut(1.0) - P[2]]); own['door_r'].append((C, part))
    own['body'].append((C, items))

    # -- greenhouse: windscreen, rear window with the high stop lamp, the doors' frames and glass
    u_ws, u_rw, u_df, u_dr = 1 - .06 / L1, 2 + .08 / L3, 1 + .04 / L2, 2 - .02 / L2
    items = list(G.quads('paint'))
    items = restyle(G, items, [lambda P, q: (q[0] - u_ws) * L1 - .025, lambda P, q: (q[1] - H_RAIL + .02) * HG], 'dark')
    items = restyle(G, items, [lambda P, q: (q[0] - u_ws) * L1, lambda P, q: (.045 - q[1]) * HG, lambda P, q: (q[1] - H_RAIL + .045) * HG], 'glass')
    items = restyle(G, items, [lambda P, q: (u_rw - q[0]) * L3 - .025, lambda P, q: (q[1] - H_RAIL + .02) * HG], 'dark')
    items = restyle(G, items, [lambda P, q: (u_rw - q[0]) * L3, lambda P, q: (.05 - q[1]) * HG, lambda P, q: (q[1] - H_RAIL + .045) * HG], 'glass')
    items = restyle(G, items, [lambda P, q: 2.5 - q[0], lambda P, q: P[0] - .22, lambda P, q: (H_RAIL - .115 - q[1]) * HG, lambda P, q: (q[1] - H_RAIL + .06) * HG], 'L%d:STOP' % C_STOP)
    rail = lambda P, q: (q[1] - H_RAIL) * HG
    part, items = carve(G, items, [lambda P, q: (u_df - q[0]) * L2, rail, lambda P, q: Z_B - P[2]], 'dark')
    own['door_f'].append((G, restyle(G, part, [lambda P, q: (u_df - q[0]) * L2 + .035, lambda P, q: (q[1] - H_RAIL + .045) * HG, lambda P, q: Z_B + .045 - P[2]], 'glass')))
    part, items = carve(G, items, [lambda P, q: P[2] - Z_B, rail, lambda P, q: rear_cut(P[1]) - P[2], lambda P, q: (q[0] - u_dr) * L2], 'dark')
    own['door_r'].append((G, restyle(G, part, [lambda P, q: P[2] - Z_B + .045, lambda P, q: (q[1] - H_RAIL + .045) * HG, lambda P, q: rear_cut(P[1]) + .04 - P[2]], 'glass')))
    own['body'].append((G, items))
    own['body'].append((R, list(R.quads('paint'))))
    items = list(F.quads('under'))
    for axle in (AXLE_F, AXLE_R):   # the wheels stand in holes in the floor
        items = split(F, items, [lambda P, q: WELL_X - P[0], lambda P, q, c=axle: abs(P[2] - c) - ARCH_R - .005])[1]
    own['body'].append((F, items))

    # the B-pillar: what the two doors cover, set back into the body
    post = []
    for owner in ('door_f', 'door_r'):
        for sheet, items in own[owner]:
            if sheet is not C:
                ins = split(sheet, items, [lambda P, q: P[2] - Z_B - .05, lambda P, q: Z_B - .05 - P[2]])[0]
                post += [(pts, nrms, 'paint' if sheet is W else 'trim', 'post') for pts, nrms, _, _ in sheet.faces(ins)]
    return {k: [f for sheet, items in v for f in sheet.faces(items)] for k, v in own.items()}, post


# ---- thickness, jambs and linings ---------------------------------------------------------------------------------------
def smooth(owners, crease=math.cos(math.radians(50))):
    """One normal where sheets meet at a soft angle (wing to bonnet, rail to roof); the centre line stays upright."""
    at = {}
    for faces in owners.values():
        for pts, nrms, _, _ in faces:
            for p, n in zip(pts, nrms):
                l = at.setdefault(key(p), [])
                if n not in l: l.append(n)
    def fix(p, n):
        acc = (0.0, 0.0, 0.0)
        for m in at[key(p)]:
            if dot(m, n) > crease: acc = add(acc, m)
        return unit((0.0, acc[1], acc[2]) if abs(p[0]) < 1e-7 else acc)
    return {k: [(pts, [fix(p, n) for p, n in zip(pts, nrms)], style, tag) for pts, nrms, style, tag in faces] for k, faces in owners.items()}


def boundary(faces):
    """Edges used by one face only: (a, b, normal at a, normal at b), in the face's own direction."""
    uses = {}
    for f, face in enumerate(faces):
        pts = face[0]
        for i in range(len(pts)):
            a, b = key(pts[i]), key(pts[(i + 1) % len(pts)])
            if a != b: uses.setdefault((a, b) if a < b else (b, a), []).append((f, i))
    out = []
    for where in uses.values():
        if len(where) == 1:
            f, i = where[0]; pts, nrms = faces[f][0], faces[f][1]; j = (i + 1) % len(pts)
            out.append((pts[i], pts[j], nrms[i], nrms[j]))
    return out


def touching(edges, others, tol=.002):
    """The edges that run along one of the others. Not by shared corners: a later cut may have split either side."""
    cell = lambda p: (int(p[0] // .1), int(p[1] // .1), int(p[2] // .1))
    grid = {}
    for e in others:
        lo, hi = cell(tuple(min(e[0][k], e[1][k]) - tol for k in range(3))), cell(tuple(max(e[0][k], e[1][k]) + tol for k in range(3)))
        for i in range(lo[0], hi[0] + 1):
            for j in range(lo[1], hi[1] + 1):
                for k in range(lo[2], hi[2] + 1): grid.setdefault((i, j, k), []).append(e)
    def near(p, e):
        d = sub(e[1], e[0]); t = clamp(dot(sub(p, e[0]), d) / max(dot(d, d), 1e-18))
        q = sub(p, add(e[0], mul(d, t)))
        return dot(q, q) < tol * tol
    return [e for e in edges if any(near(mul(add(e[0], e[1]), .5), o) for o in grid.get(cell(mul(add(e[0], e[1]), .5)), ()))]


def extrude(edges, depth, style):
    """A strip from each edge into the body (against the surface normal): door edges, jambs, gutters."""
    out = []
    for a, b, na, nb in edges:
        n = unit(cross(sub(b, a), add(na, nb)))
        out.append(([b, a, sub(a, mul(na, depth)), sub(b, mul(nb, depth))], [n] * 4, style, 'edge'))
    return out


def sunk(faces, depth, style=None, flip=True):
    """The same faces set back into the body; flipped they face inwards (door cards, linings)."""
    out = []
    for pts, nrms, was, tag in faces:
        pts = [sub(p, mul(n, depth)) for p, n in zip(pts, nrms)]
        out.append((pts[::-1], [mul(n, -1) for n in nrms][::-1], style or was, tag) if flip else (pts, nrms, style or was, tag))
    return out


def thicken(owners, post):
    body = owners['body']
    shell_edges = boundary([f for f in body if f[3] != 'floor'])
    added = []
    for owner, depth, jamb in (('door_f', .07, .06), ('door_r', .07, .06), ('bonnet', .025, .03), ('boot', .025, .03)):
        faces = owners[owner]; door = owner.startswith('door')
        panel = [f for f in faces if f[3] == 'wall' or not door]   # a door is thick below the belt only
        # A door's edges and jambs are dark like its seals and inner card, so no paint shows inside the cabin; the
        # bonnet and the boot lid show painted edges and their painted underside.
        added += extrude(touching(boundary(faces), shell_edges), jamb, 'trim' if door else 'paint')
        faces += extrude(boundary(panel), depth, 'trim' if door else 'paint') + (sunk(panel, depth, 'trim') if door else [])
    # wheel wells: from each arch's edge in to a wall behind the wheel
    for c in (AXLE_F, AXLE_R):
        arc = [e for e in shell_edges if all(abs(math.hypot(p[2] - c, p[1] - TYRE_R) - ARCH_R) < .003 for p in e[:2])]   # chords split by later cuts sag 1 mm
        hub = (WELL_X, TYRE_R, c)
        for a, b, _, _ in arc:
            a2, b2 = (WELL_X, a[1], a[2]), (WELL_X, b[1], b[2])
            na, nb = unit((0.0, TYRE_R - a[1], c - a[2])), unit((0.0, TYRE_R - b[1], c - b[2]))
            added.append(([a, b, b2, a2], [na, nb, nb, na], 'under', 'well'))
            added.append(([a2, b2, hub], [(1.0, 0.0, 0.0)] * 3, 'under', 'well'))
    # the B-pillar's face and returns; linings under the roof and pillars and inside the fixed sides of the cabin
    face = sunk(post, .055, flip=False)
    added += face + extrude([e for e in boundary(face) if abs(abs(e[0][2] - Z_B) - .05) < 1e-5 and abs(abs(e[1][2] - Z_B) - .05) < 1e-5], .09, 'trim')
    added += sunk([f for f in body if f[3] == 'ring' and f[2] == 'paint'], .02, 'liner')
    lined = lambda p: p[1] > Y_ROCK and (-1.62 < p[2] < -.8 or Z_D1 - .02 < p[2] < 1.08)   # behind the rear doors, and beside the footwells
    added += sunk([f for f in body if f[3] == 'wall' and f[2] == 'paint' and all(lined(p) for p in f[0])], .05, 'trim')
    body += added


# ---- solids ---------------------------------------------------------------------------------------------------------------
def poly(pts, style):
    n = unit(cross(sub(pts[1], pts[0]), sub(pts[-1], pts[0])))
    return (list(pts), [n] * len(pts), style, 'solid')


def box(x0, x1, y0, y1, z0, z1, style):
    c = [(x, y, z) for x in (x0, x1) for y in (y0, y1) for z in (z0, z1)]
    return [poly([c[i] for i in f], style) for f in ((0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3))]


def prism(profile, x0, x1, style):
    """A (z, y) outline pushed across the car from x0 to x1, with its two ends."""
    n = len(profile)
    out = [poly([(x0, profile[i][1], profile[i][0]), (x1, profile[i][1], profile[i][0]), (x1, profile[(i + 1) % n][1], profile[(i + 1) % n][0]),
                 (x0, profile[(i + 1) % n][1], profile[(i + 1) % n][0])], style) for i in range(n)]
    return out + [poly([(x, y, z) for z, y in profile], style) for x in (x0, x1)]


def revolve(profile, segs, style, origin=(0.0, 0.0, 0.0), ex=(1.0, 0.0, 0.0), ey=(0.0, 1.0, 0.0)):
    """Turn (along the axis, radius) points round the axis ex through origin; smooth across the turn, creased along it."""
    ez = cross(ex, ey); out = []
    def at(a, r, k):
        c, s = math.cos(2 * math.pi * k / segs), math.sin(2 * math.pi * k / segs)
        return add(origin, add(mul(ex, a), add(mul(ey, r * c), mul(ez, r * s)))), add(mul(ey, c), mul(ez, s))
    for (a0, r0), (a1, r1) in zip(profile, profile[1:]):
        l = math.hypot(a1 - a0, r1 - r0)
        if l < 1e-9: continue
        na, nr = -(r1 - r0) / l, (a1 - a0) / l   # the profile's own normal, turned with it
        for k in range(segs):
            pts, nrms = [], []
            for a, r, kk in ((a0, r0, k), (a1, r1, k), (a1, r1, k + 1), (a0, r0, k + 1)):
                p, radial = at(a, r, kk)
                pts.append(p); nrms.append(unit(add(mul(ex, na), mul(radial, nr))))
            out.append((pts, nrms, style, 'solid'))
    return out


def wheel(face_x, width):
    """One left wheel about its own centre, x outwards. The pivot sits where CarRenderer's blur disc (RIM_FACE_X, 0.121 m
    out from it) lands just inside the tyre's outer wall, as on the Veloster N mesh."""
    o, i = .123, .123 - width      # the tyre's outer and inner walls
    tyre = [(i + .012, RIM_R + .005), (i, .275), (i + .004, .305), (i + .022, .325), (i + .045, TYRE_R), (o - .045, TYRE_R),
            (o - .022, .325), (o - .004, .305), (o, .275), (o - .012, RIM_R + .005)]
    out = revolve(tyre, 24, 'tyre')
    out += revolve([(o - .012, RIM_R + .005), (o - .016, .228), (o - .034, .222), (o - .05, .06), (o - .042, .0)], 20, 'rim')   # lip, dish, hub
    out += revolve([(i + .012, RIM_R + .005), (i + .03, .20), (i + .03, .0)], 16, 'under')                                  # the inside, closed
    out += revolve([(o - .085, .06), (o - .085, .175), (o - .10, .175)], 16, 'disc')                                        # brake disc
    for k in range(10):   # spokes, standing proud of the dish
        a = 2 * math.pi * k / 10; c, s = math.cos(a), math.sin(a)
        def p(x, r, t): return (x, r * c - t * s, r * s + t * c)
        f0, f1, b0, b1 = p(o - .030, .062, -.020), p(o - .030, .062, .020), p(o - .022, .226, -.013), p(o - .022, .226, .013)
        d0, d1, e0, e1 = p(o - .05, .062, -.026), p(o - .05, .062, .026), p(o - .036, .226, -.018), p(o - .036, .226, .018)
        out += [poly(q, 'rim') for q in ((f0, f1, b1, b0), (f1, d1, e1, b1), (d0, f0, b0, e0))]
    return out


def mirror():
    """The left door mirror about its hinge: a stalk, a painted shell, the glass behind and a repeater in front."""
    out = box(0, .07, 0, .035, -.03, .03, 'dark')
    c, rx, ry, rz, n, m = (.115, .075, -.005), .095, .062, .05, 10, 6
    def at(i, j):
        a, b = 2 * math.pi * i / n, math.pi * (j / m - .5)
        sq = lambda v: math.copysign(abs(v) ** .7, v)   # squarer than an ellipsoid
        d = (sq(math.cos(b) * math.cos(a)), sq(math.sin(b)), sq(math.cos(b) * math.sin(a)))
        return (c[0] + rx * d[0], c[1] + ry * d[1], c[2] + rz * d[2]), unit((d[0] / rx, d[1] / ry, d[2] / rz))
    for i in range(n):
        for j in range(m):
            q = [at(i, j), at(i + 1, j), at(i + 1, j + 1), at(i, j + 1)]
            out.append(([p for p, _ in q], [k for _, k in q], 'paint', 'solid'))
    for z, x0, x1, h, style in ((c[2] + rz + .005, c[0] + .01, c[0] + .085, .012, 'L%d:TURN' % C_TURN), (c[2] - rz - .005, c[0] - .075, c[0] + .075, .042, 'mirror')):
        out.append(poly([(x0, c[1] - h, z), (x1, c[1] - h, z), (x1, c[1] + h, z), (x0, c[1] + h, z)], style))   # clear of the shell: no z-fighting
    return out


def cabin():
    """Floor, dashboard, wheel, console, seats, shelf: plain shapes, enough to sit behind and to see through an open door."""
    out = [poly([(-.86, .31, 1.05), (.86, .31, 1.05), (.86, .31, -1.45), (-.86, .31, -1.45)], 'carpet')]
    xs = frange(-.84, .84, 12)
    # the dashboard's top follows the windscreen's foot; then its face and the panel down to the floor
    rows = [[(x, y_cap(abs(x), cowl_z(abs(x)) - .02) - .03, cowl_z(abs(x)) - .02) for x in xs], [(x, .935, .66) for x in xs],
            [(x, .86, .62) for x in xs], [(x, .62, .64) for x in xs], [(x, .48, .82) for x in xs], [(x, .31, 1.02) for x in xs]]
    for a, b in zip(rows, rows[1:]):
        out += [poly([a[i], a[i + 1], b[i + 1], b[i]], 'trim') for i in range(len(xs) - 1)]
    out += box(.20, .54, .93, 1.0, .60, .80, 'trim')                 # instrument hood, on the left: the driver's side
    out += box(-.13, .13, .95, 1.07, .69, .705, 'dark')              # centre screen
    out += box(-.12, .12, .31, .60, -.60, .66, 'trim')               # console
    # steering wheel: fixed. shortcut: it does not turn with the steering, give CarModel a wheel range for this mesh to change that
    hub, lean = (.37, .90, .47), math.radians(22)
    ax, up = (0.0, math.sin(lean), -math.cos(lean)), (0.0, math.cos(lean), math.sin(lean))
    out += revolve([(-.016, .185), (0, .201), (.016, .185), (0, .169), (-.016, .185)], 20, 'trim', hub, ax, up)
    out += revolve([(-.02, 0), (-.02, .05), (.03, .05), (.03, 0)], 10, 'trim', hub, ax, up)
    side = cross(ax, up)
    for a in (0, 180, 270):
        d = add(mul(side, math.cos(math.radians(a))), mul(up, math.sin(math.radians(a)))); w = cross(ax, d)
        p = lambda r, t: add(hub, add(mul(d, r), mul(w, t)))
        out.append(poly([p(.045, -.02), p(.045, .02), p(.172, .014), p(.172, -.014)], 'trim'))
    for x in (-.38, .38):                                            # front seats
        out += box(x - .25, x + .25, .36, .52, -.30, .22, 'seat')
        out += prism([(-.22, .50), (-.34, .50), (-.54, 1.10), (-.44, 1.12)], x - .24, x + .24, 'seat')
        out += box(x - .12, x + .12, 1.12, 1.29, -.56, -.44, 'seat')
    out += box(-.66, .66, .36, .52, -1.22, -.74, 'seat')            # rear bench
    out += prism([(-1.16, .50), (-1.26, .50), (-1.50, 1.04), (-1.40, 1.06)], -.66, .66, 'seat')
    xs = frange(-.64, .64, 8)                                        # parcel shelf, to the rear window's foot
    a = [(x, 1.03, -1.44) for x in xs]; b = [(x, y_cap(abs(x), rwb_z(abs(x)) + .02) - .03, rwb_z(abs(x)) + .02) for x in xs]
    out += [poly([a[i], a[i + 1], b[i + 1], b[i]], 'trim') for i in range(len(xs) - 1)]
    return out


def tub(x, z0, z1, y0, top, style):
    """An open box: floor at y0, walls up to top(z) (the compartments under the bonnet and the boot lid)."""
    out = [poly([(-x, y0, z0), (x, y0, z0), (x, y0, z1), (-x, y0, z1)], style)]
    for sx in (-x, x): out.append(poly([(sx, y0, z0), (sx, y0, z1), (sx, top(z1), z1), (sx, top(z0), z0)], style))
    for z in (z0, z1): out.append(poly([(-x, y0, z), (x, y0, z), (x, top(z), z), (-x, top(z), z)], style))
    return out


def boot_space():
    return tub(.58, -1.60, -2.22, .58, lambda z: .98 if z > -2 else Y_BUMP, 'carpet')


def engine_bay():
    """What an open bonnet shows: a dark bay with a plain cover and the suspension turrets. Drawn only while it is open."""
    out = tub(.66, 1.22, 2.12, .42, lambda z: y_cap(.66, z) - .06, 'under')
    out += prism([(1.42, .56), (1.95, .56), (1.95, .70), (1.88, .74), (1.50, .74), (1.42, .70)], -.30, .30, 'cover')
    out += box(-.62, .62, .64, .67, 2.0, 2.12, 'trim')
    for x in (-.55, .55): out += revolve([(0, .075), (.05, .07), (.05, 0)], 12, 'trim', (x, .70, 1.50), (0.0, 1.0, 0.0), (1.0, 0.0, 0.0))
    return out


def skin(s, y):
    """The wall's point at height y on the rib at s."""
    lo, hi = 0.0, 1.0
    for _ in range(40):
        m = (lo + hi) / 2
        if wall(s, m)[1] < y: lo = m
        else: hi = m
    return wall(s, lo)


def exhaust():
    """Two oval tips under the bumper, one each side (left one here)."""
    x, y = .56, .335
    z = skin(OUTLINE.s_at_x(x, False), y)[2]
    ring_ = [(x + .065 * math.cos(2 * math.pi * k / 14), y + .034 * math.sin(2 * math.pi * k / 14)) for k in range(14)]
    out = []
    for (xa, ya), (xb, yb) in zip(ring_, ring_[1:] + ring_[:1]):
        na, nb = unit(((xa - x) / .065 ** 2, (ya - y) / .034 ** 2, 0)), unit(((xb - x) / .065 ** 2, (yb - y) / .034 ** 2, 0))
        out.append(([(xa, ya, z + .08), (xb, yb, z + .08), (xb, yb, z - .015), (xa, ya, z - .015)], [na, nb, nb, na], 'chrome', 'solid'))
    out.append(poly([(a, b, z + .03) for a, b in ring_], 'under'))
    return out


def plates():
    """Front plate on the bumper, rear plate on the boot lid: (holder faces, plate quads with uv, lamp spots) per plate.
    Each lies on a plane leaning with the surface behind it, clear of it by a gap (as car3d_model.py lays them)."""
    out = []
    for side, cy, gap in ((1, .40, .012), (-1, .765, .012)):
        surface = lambda x, y: skin(OUTLINE.s_at_x(max(x, 1e-4), side > 0), y)[2]
        ya, yb = cy - .065, cy + .065
        za, zb = (max if side > 0 else min)(surface(0, ya), surface(.27, ya)), (max if side > 0 else min)(surface(0, yb), surface(.27, yb))
        b = (zb - za) / (yb - ya); a = za - b * ya + side * gap
        n = unit((0.0, -b * side, 1.0 * side))
        def quad(w, h, back):
            c = [((u - .5) * w * side, cy + (.5 - v) * h, u, v) for u, v in ((0, 0), (1, 0), (1, 1), (0, 1))]   # u to the viewer's right, v down
            return [((x, y, a + b * y - side * back), (u, v)) for x, y, u, v in c]
        holder = ([p for p, _ in quad(.54, .13, .003)], [n] * 4, 'dark', 'solid')
        top = cy + .055 + .018
        lamps = [((x, top, a + b * top - .01), (0.0, -.6, -.8), .02) for x in (-.12, .12)] if side < 0 else []
        out.append((holder, quad(.52, .11, 0), n, lamps))
    return out


# ---- assembling and packing -------------------------------------------------------------------------------------------------
def flipped(face):
    pts, nrms, style, tag = face
    return ([(-p[0], p[1], p[2]) for p in pts][::-1], [(-n[0], n[1], n[2]) for n in nrms][::-1], style, tag)


def build():
    """(parts {(program, motion, corner): triangles}, pivots {(motion, corner): point}, spots)."""
    owners, post = shell()
    owners = smooth(owners)
    # The bonnet turns about its rear corners and the boot lid about its front corners: both edges bow with the glass,
    # and a hinge at the middle of the edge would sink the corners into the body.
    bonnet = min((p for f in owners['bonnet'] for p in f[0]), key=lambda p: p[2])
    boot = max((p for f in owners['boot'] for p in f[0]), key=lambda p: p[2])
    thicken(owners, post)
    owners['body'] += exhaust()
    side = lambda z, y: skin(OUTLINE.s_at_z(z), y)
    front_face, rear_face = (side(z, 2 * TYRE_R)[0] - .012 for z in (AXLE_F, AXLE_R))   # the tyres stand just inside the arches
    mx = edge_x(.72) - .012
    pivots = {(HINGE, DOOR_FL): side(Z_D1, .62), (HINGE, DOOR_RL): side(Z_B, .62),
              (HINGE, BONNET): (0.0, bonnet[1], bonnet[2]), (HINGE, BOOT): (0.0, boot[1], boot[2]),
              (HINGE, MIRROR_L): (mx, y_cap(mx, .72), .72), (HINGE, ENGINE): (0.0, 0.0, 0.0),
              (WHEEL, 0): (front_face - .123, TYRE_R, AXLE_F), (WHEEL, 2): (rear_face - .123, TYRE_R, AXLE_R)}
    for (m, c), other in (((HINGE, DOOR_FL), DOOR_FR), ((HINGE, DOOR_RL), DOOR_RR), ((HINGE, MIRROR_L), MIRROR_R), ((WHEEL, 0), 1), ((WHEEL, 2), 3)):
        p = pivots[(m, c)]; pivots[(m, other)] = (-p[0], p[1], p[2])
    left = {'body': (FIXED, 0), 'door_f': (HINGE, DOOR_FL), 'door_r': (HINGE, DOOR_RL), 'bonnet': (HINGE, BONNET), 'boot': (HINGE, BOOT),
            'mirror': (HINGE, MIRROR_L), 'wheel_f': (WHEEL, 0), 'wheel_r': (WHEEL, 2)}
    right = dict(left, door_f=(HINGE, DOOR_FR), door_r=(HINGE, DOOR_RR), mirror=(HINGE, MIRROR_R), wheel_f=(WHEEL, 1), wheel_r=(WHEEL, 3))
    move = lambda faces, d: [([add(p, d) for p in pts], nrms, style, tag) for pts, nrms, style, tag in faces]
    owners['mirror'] = move(mirror(), pivots[(HINGE, MIRROR_L)])
    for owner, z in (('door_f', -.13), ('door_r', -1.04)):   # door handles
        x = side(z, .80)[0]
        owners[owner] += box(x - .01, x + .012, .79, .815, z - .075, z + .075, 'chrome')
    owners['wheel_f'] = move(wheel(front_face, TYRE_W), pivots[(WHEEL, 0)])
    owners['wheel_r'] = move(wheel(rear_face, TYRE_W), pivots[(WHEEL, 2)])

    parts, lamps = {}, {}
    def emit(where, face, turn):
        pts, nrms, style, _ = face
        uv, group = (0.0, 0.0), 0
        if style.startswith('L'):
            cell, name = style[1:].split(':')
            program, rgba, uv = LAMP, (0, 0, 0, 0), ((int(cell) + .5) / len(ATLAS), .5)
            group = GROUPS[turn if name == 'TURN' else name]
            if group:   # where this lamp glows: one halo per lamp, side and part
                side = 0 if all(abs(p[0]) < .25 for p in pts) else 1 if pts[1][0] > 0 else -1   # the high stop lamp spans the centre
                front = 1 if pts[0][2] > 1 else -1 if pts[0][2] < -1 else 0
                acc = lamps.setdefault((group, where, side, front), [[0.0] * 3, [0.0] * 3, 0.0, []])
                for i in range(1, len(pts) - 1):
                    n = cross(sub(pts[i], pts[0]), sub(pts[i + 1], pts[0])); w = math.sqrt(dot(n, n)) / 2
                    c = mul(add(add(pts[0], pts[i]), pts[i + 1]), 1 / 3)
                    acc[0] = add(acc[0], mul(c, w)); acc[1] = add(acc[1], mul(unit(add(add(nrms[0], nrms[i]), nrms[i + 1])), w)); acc[2] += w
                    acc[3].append(c)
        else:
            rgb, a = STYLE[style]
            program, rgba, group = (GLASS if style == 'glass' else BODY), rgb + (a,), (PAINT if style == 'paint' else 0)
        tris = parts.setdefault((program,) + where, [])
        v = [(p, n, group, rgba, uv) for p, n in zip(pts, nrms)]
        for i in range(1, len(v) - 1): tris.append((v[0], v[i], v[i + 1]))

    for owner, faces in owners.items():
        for face in faces:
            emit(left[owner], face, 'TURN_L')            # +X is the car's left
            emit(right[owner], flipped(face), 'TURN_R')
    for face in cabin() + boot_space(): emit((FIXED, 0), face, None)
    for face in engine_bay(): emit((HINGE, ENGINE), face, None)

    spots = []
    for (group, where, side, front), (pc, pn, w, pts) in lamps.items():
        c = mul(pc, 1 / w); r = sorted(math.sqrt(dot(sub(p, c), sub(p, c))) for p in pts)[int(len(pts) * .8) - 1 if len(pts) > 1 else 0]
        spots.append((group, where[1] if where[0] == HINGE else -1, 100, c, unit(pn), clamp(r, .03, .12)))
    for k, (holder, plate, n, plate_lamps) in enumerate(plates()):
        where = (FIXED, 0) if k == 0 else (HINGE, BOOT)
        emit(where, holder, None)
        group = 0 if k == 0 else GROUPS['POSITION']        # the rear plate is lit with the tail lamps
        v = [(p, n, group, (1.0, 1.0, 1.0, .5), uv) for p, uv in plate]
        parts.setdefault((PLATE,) + where, []).extend([(v[0], v[1], v[2]), (v[0], v[2], v[3])])
        spots += [(GROUPS['POSITION'], BOOT, 30, p, d, r) for p, d, r in plate_lamps]
    return parts, pivots, spots


def pack(parts, pivots, spots):
    q = lambda v: round(v * 1e4) / 1e4
    blobs, total = [], 0
    for (program, motion, corner) in sorted(parts):
        pivot = tuple(q(c) for c in pivots.get((motion, corner), (0.0, 0.0, 0.0)))
        index, verts, idx = {}, [], []
        for tri in parts[(program, motion, corner)]:
            ids = []
            for p, n, group, rgba, uv in tri:
                rec = struct.pack('<3f3hH4B2H', *[q(p[k]) - pivot[k] for k in range(3)], *[int(round(clamp(c, -1, 1) * 32767)) for c in n], group,
                                  *[int(round(clamp(c) * 255)) for c in rgba], *[int(round(clamp(c) * 65535)) for c in uv])
                ids.append(index.setdefault(rec, len(index)))
                if ids[-1] == len(verts): verts.append(rec)
            if len(set(ids)) == 3: idx += ids
        if not idx: continue
        assert len(verts) < 65536, (program, motion, corner)
        ib = struct.pack('<%dH' % len(idx), *idx)
        blobs.append(struct.pack('<BBBB3fII', program, motion, corner, 0, *pivot, len(verts), len(idx)) + b''.join(verts) + ib + b'\0' * (-len(ib) % 4))
        total += len(idx) // 3
    tail = struct.pack('<I', len(spots)) + b''.join(
        struct.pack('<BBBB7f', g, hinge + 1, 0 if gain >= 100 else gain, 0, *[q(c) for c in p], *[round(c, 4) for c in n], round(r, 4)) for g, hinge, gain, p, n, r in spots)
    return b'VN3D' + struct.pack('<II', VERSION, len(blobs)) + b''.join(blobs) + tail, total


def png(width, height, rgb, level=9):
    def chunk(tag, data): return struct.pack('>I', len(data)) + tag + data + struct.pack('>I', zlib.crc32(tag + data))
    rows = b''.join(b'\0' + bytes(rgb[y * width * 3:(y + 1) * width * 3]) for y in range(height))
    return b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', width, height, 8, 2, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(rows, level)) + chunk(b'IEND', b'')


def atlas(which):
    # stored, not deflated: 1.5 kB either way, and the same bytes from every zlib
    return png(64, 8, bytes(c for _ in range(8) for cell in ATLAS for _ in range(8) for c in cell[which]), 0)


# ---- review pictures: a small software rasteriser over the written file ------------------------------------------------
# How CarRenderer places the parts (CarState.HINGE_AXIS, HINGE_DEG, HINGE_PARENT), so the pictures check hinges and pivots too.
AXIS = {DOOR_FL: (0, -1, 0), DOOR_FR: (0, 1, 0), DOOR_RR: (0, 1, 0), BONNET: (-1, 0, 0), BOOT: (1, 0, 0), MIRROR_L: (0, 1, 0),
        MIRROR_R: (0, -1, 0), DOOR_RL: (0, -1, 0)}
SWING = {DOOR_FL: 62, DOOR_FR: 62, DOOR_RR: 60, BONNET: 52, BOOT: 72, MIRROR_L: 68, MIRROR_R: 68, DOOR_RL: 60}
PARENT = {MIRROR_L: DOOR_FL, MIRROR_R: DOOR_FR}
LIGHT = unit((.45, .8, .4))
SKY_TOP, SKY_LOW, GROUND = (.10, .16, .30), (.62, .70, .80), (.15, .16, .18)
# CarView.VIEWS and CarCamera.RAILS with the G70's wheel shot (start and end of each rail: eye, target, field of view)
VIEWS = {'front': (35, 5, 6.0), 'rear': (215, 6, 6.0), 'side': (90, 3, 6.4), 'top': (180, 82, 10.4)}
RAILS = ((2.4, 1.21, 5.75, 0, .58, 0, 36, 4.85, .88, 3.15, 0, .54, .05, 36), (2.46, .35, 2.68, .73, .39, 1.42, 37, 2.32, .19, .53, .78, .46, 1.50, 39),
         (.37, 1.16, -.25, .42, .94, 1.00, 63, .39, 1.18, -.20, .17, .96, 1.05, 60), (-3.9, 1.1, -4.9, 0, .59, -.25, 36, .45, 1.65, -5.65, 0, .62, -.4, 35),
         (-5.1, .80, -2.35, 0, .58, -.14, 36, -5.35, 1.50, 1.47, 0, .6, .06, 36), (3.20, 9.1, -4.7, 0, .42, .28, 43, 5.35, 6.25, 2.6, 0, .45, .14, 41))


def read(data):
    """The file as CarModel reads it: [(program, motion, corner, pivot, vertices, indices)], spots."""
    assert data[:4] == b'VN3D' and struct.unpack_from('<I', data, 4)[0] == VERSION
    count, = struct.unpack_from('<I', data, 8); o = 12; chunks = []
    for _ in range(count):
        program, motion, corner, _, px, py, pz, nv, ni = struct.unpack_from('<4B3f2I', data, o); o += 24
        verts = [struct.unpack_from('<3f3hH4B2H', data, o + 28 * i) for i in range(nv)]; o += 28 * nv
        idx = struct.unpack_from('<%dH' % ni, data, o); o += (2 * ni + 3) & ~3
        assert max(idx) < nv
        chunks.append((program, motion, corner, (px, py, pz), verts, idx))
    n, = struct.unpack_from('<I', data, o)
    assert o + 4 + 32 * n == len(data)
    return chunks, [struct.unpack_from('<4B7f', data, o + 4 + 32 * i) for i in range(n)]


def rotation(axis, deg):
    x, y, z = axis; c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg)); t = 1 - c
    return ((t * x * x + c, t * x * y - s * z, t * x * z + s * y), (t * x * y + s * z, t * y * y + c, t * y * z - s * x), (t * x * z - s * y, t * y * z + s * x, t * z * z + c))


def turn(m, p): return (dot(m[0], p), dot(m[1], p), dot(m[2], p))
def env(d): return GROUND if d[1] < 0 else tuple(lerp(a, b, d[1] ** .6) for a, b in zip(SKY_LOW, SKY_TOP))


def shade(base, gloss, n, v):
    """CarRenderer's LIGHTING without the highlight, a plain gradient for the backdrop."""
    ndv = dot(n, v)
    if ndv < 0: n, ndv = mul(n, -1), -ndv
    sky = env(sub(mul(n, 2 * ndv), v)); fres = .06 + .94 * (1 - min(ndv, 1.0)) ** 5
    lit = (.14 + .32 * (.5 + .5 * n[1])) + .78 * max(dot(n, LIGHT), 0.0)   # no highlight: shaded per corner it would blotch
    return tuple(b * lit * (1 - gloss * .2) + gloss * s * 1.05 * lerp(.12, 1, fres) * .8 for b, s in zip(base, sky))


def render(chunks, eye, target, fov, opens=(), lamps=(), paint=None, steer=0.0, inside=False, windows=(), size=(800, 480), ss=2):
    """RGB bytes of the model seen from eye. opens: hinge numbers swung fully open; lamps: lamp groups lit."""
    W, H = size[0] * ss, size[1] * ss
    f = unit(sub(target, eye)); r = unit(cross(f, (0, 1, 0))); up = cross(r, f)
    fl = H / 2 / math.tan(math.radians(fov) / 2); near = .045 if fov > 50 else .25
    col = bytearray(W * H * 3); depth = [0.0] * (W * H)
    for py in range(size[1]):   # backdrop and floor, with CarRenderer's shadow under the car
        row = bytearray()
        for px in range(size[0]):
            d = unit(add(mul(f, fl), add(mul(r, (px + .5) * ss - W / 2), mul(up, H / 2 - (py + .5) * ss))))
            c = env(d)
            if d[1] < -1e-4:
                t = -eye[1] / d[1]; x, z = eye[0] + d[0] * t, eye[2] + d[2] * t
                sh = clamp((math.hypot(x, (z + .08) / 2.15) - .55) / .70); sh = sh * sh * (3 - 2 * sh)
                far = clamp((math.hypot(x, z) - 6) / 14)
                c = tuple(lerp(g * lerp(.18, 1, sh), s, far) for g, s in zip(GROUND, SKY_LOW))
            row += bytes(int(clamp(v) * 255) for v in c) * ss
        for k in range(ss): col[(py * ss + k) * W * 3:(py * ss + k + 1) * W * 3] = row
    pivot = {c[2]: c[3] for c in chunks if c[1] == HINGE}
    def place(motion, corner, at):
        """(rotation, translation) of a part, as CarRenderer.hingeMatrices / drawChunk build them."""
        ident = ((1, 0, 0), (0, 1, 0), (0, 0, 1))
        if motion == WHEEL or motion == CALLIPER: return (rotation((0, 1, 0), steer) if corner < 2 else ident), at
        if motion != HINGE or corner == ENGINE: return ident, at
        m = rotation(AXIS[corner], SWING[corner] if corner in opens else 0)
        if corner not in PARENT: return m, at
        pm, pt = place(HINGE, PARENT[corner], pivot[PARENT[corner]])
        return tuple(tuple(sum(pm[i][k] * m[k][j] for k in range(3)) for j in range(3)) for i in range(3)), add(pt, turn(pm, sub(at, pivot[PARENT[corner]])))
    def draw(a, b, c, blend):
        """One triangle of (x, y, 1/depth, r, g, b, alpha) corners; pixels sampled at their centres."""
        area = (b[0] - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (b[1] - a[1])
        if abs(area) < 1e-9: return
        def plane(k):
            A = ((b[k] - a[k]) * (c[1] - a[1]) - (c[k] - a[k]) * (b[1] - a[1])) / area
            B = ((c[k] - a[k]) * (b[0] - a[0]) - (b[k] - a[k]) * (c[0] - a[0])) / area
            return A, B, a[k] - A * a[0] - B * a[1]
        planes = [plane(k) for k in range(2, 7)]
        for y in range(max(0, math.ceil(min(a[1], b[1], c[1]) - .5)), min(H - 1, math.floor(max(a[1], b[1], c[1]) - .5)) + 1):
            yc = y + .5; xs = []
            for p, q in ((a, b), (b, c), (c, a)):
                if (p[1] <= yc) != (q[1] <= yc): xs.append(p[0] + (yc - p[1]) * (q[0] - p[0]) / (q[1] - p[1]))
            if len(xs) < 2: continue
            x0, x1 = max(0, math.ceil(min(xs) - .5)), min(W - 1, math.floor(max(xs) - .5))
            if x0 > x1: continue
            w, cr, cg, cb, ca = (A * (x0 + .5) + B * yc + C for A, B, C in planes)
            dw, dr, dg, db, da = (p[0] for p in planes)
            i = y * W + x0
            for _ in range(x1 - x0 + 1):
                if w > depth[i]:
                    j = i * 3
                    if blend:
                        k = 1 - min(max(ca, 0.0), 1.0)
                        col[j] = min(255, int(cr * 255 + col[j] * k)); col[j + 1] = min(255, int(cg * 255 + col[j + 1] * k)); col[j + 2] = min(255, int(cb * 255 + col[j + 2] * k))
                    else:
                        depth[i] = w
                        col[j] = min(255, max(0, int(cr * 255))); col[j + 1] = min(255, max(0, int(cg * 255))); col[j + 2] = min(255, max(0, int(cb * 255)))
                w += dw; cr += dr; cg += dg; cb += db; ca += da; i += 1
    for glass in (False, True):
        for program, motion, corner, at, verts, idx in chunks:
            if (program == GLASS) != glass or (glass and inside) or (motion == HINGE and corner == ENGINE and BONNET not in opens): continue
            if glass and motion == HINGE and corner in windows: continue   # a window that is down: the viewer leaves its glass out
            m, t = place(motion, corner, at)
            out = []
            for x, y, z, nx, ny, nz, group, cr, cg, cb, ca, u, v in verts:
                p = add(turn(m, (x, y, z)), t); n = unit(turn(m, (nx, ny, nz))); view = unit(sub(eye, p)); a = 1.0
                if program == LAMP:
                    cell = ATLAS[min(7, u * 8 // 65536)]; k = 1.0 if group in lamps else 0.0
                    c = tuple(s * (1 - .5 * k) + e / 255 * (.05 + 1.9 * k) for s, e in zip(shade(tuple(b / 255 * .75 for b in cell[0]), .5, n, view), cell[1]))
                elif program == PLATE: c = tuple(.9 * .92 + s * .25 for s in shade((0, 0, 0), .4, n, view))
                elif program == GLASS:
                    ndv = abs(dot(n, view)); a = clamp(ca / 255 + (.05 + .95 * (1 - ndv) ** 5) * .35)
                    c = tuple(b / 255 * ca / 255 + s * .6 for b, s in zip((cr, cg, cb), shade((0, 0, 0), 1.0, n, view)))
                else:
                    base = paint if paint and group == PAINT else (cr / 255, cg / 255, cb / 255)
                    c = shade(base, ca / 255, n, view) if not inside else tuple(k + b * .3 for k, b in zip(shade(base, ca / 255, n, view), base))
                d = sub(p, eye)
                out.append((dot(d, r), dot(d, up), dot(d, f)) + c + (a,))
            for k in range(0, len(idx), 3):
                tri = [out[idx[k]], out[idx[k + 1]], out[idx[k + 2]]]
                if all(p[2] < near for p in tri): continue
                if any(p[2] < near for p in tri):   # cut at the near plane
                    cut_, n = [], len(tri)
                    for i in range(n):
                        p, q = tri[i], tri[(i + 1) % n]
                        if p[2] >= near: cut_.append(p)
                        if (p[2] < near) != (q[2] < near): cut_.append(tuple(lerp(p[j], q[j], (near - p[2]) / (q[2] - p[2])) for j in range(7)))
                    tri = cut_
                pts = [(W / 2 + p[0] / p[2] * fl, H / 2 - p[1] / p[2] * fl, 1 / p[2]) + p[3:] for p in tri]
                for i in range(1, len(pts) - 1): draw(pts[0], pts[i], pts[i + 1], glass)
    out = bytearray(size[0] * size[1] * 3)
    for y in range(size[1]):
        for x in range(size[0]):
            for c in range(3):
                out[(y * size[0] + x) * 3 + c] = sum(col[((y * ss + j) * W + x * ss + i) * 3 + c] for j in range(ss) for i in range(ss)) // (ss * ss)
    return bytes(out)


def orbit(yaw, pitch, dist, target=(0.0, .58, -.1)):
    """CarRenderer's free camera."""
    y, p = math.radians(yaw), math.radians(pitch)
    return add(target, (math.sin(y) * math.cos(p) * dist, math.sin(p) * dist, math.cos(y) * math.cos(p) * dist)), target, 36.0


def preview(folder, out, only=None):
    chunks, _ = read((folder / 'g70.bin').read_bytes())
    out.mkdir(parents=True, exist_ok=True)
    every = (DOOR_FL, DOOR_FR, DOOR_RR, DOOR_RL, BONNET, BOOT)
    blue = (0x17 / 255 * .82, 0x2a / 255 * .82, 0x52 / 255 * .82)   # G70Silhouette's Royal Blue
    shots = {'front34': dict(cam=orbit(35, 12, 6.0)), 'rear34': dict(cam=orbit(215, 12, 6.0)), 'side': dict(cam=orbit(90, 3, 6.4)),
             'top': dict(cam=orbit(180, 82, 7.6)), 'open': dict(cam=orbit(40, 24, 7.4), opens=every),
             'open-rear': dict(cam=orbit(215, 24, 7.4), opens=every, paint=blue), 'front': dict(cam=orbit(0, 4, 6.0)), 'rear': dict(cam=orbit(180, 4, 6.0)),
             'lamps-front': dict(cam=orbit(35, 5, 6.0), paint=blue, lamps=(1, 2, 3, 5, 6)), 'lamps-rear': dict(cam=orbit(215, 6, 6.0), paint=blue, lamps=(2, 3, 4, 5, 6, 7)),
             'steer-folded': dict(cam=orbit(20, 10, 5.0), opens=(MIRROR_L, MIRROR_R), steer=25),
             'windows': dict(cam=orbit(70, 14, 5.6), windows=(DOOR_FL, DOOR_FR, DOOR_RR, DOOR_RL)),
             'doors-inside': dict(cam=((2.6, 1.3, -.9), (.75, .7, 0.0), 30.0), opens=(DOOR_FL, DOOR_RL))}
    for i, name in enumerate(('front', 'wheel', 'driver', 'rear', 'side', 'overhead')):   # the automatic camera's six shots, halfway along
        p = [lerp(RAILS[i][k], RAILS[i][k + 7], .5) for k in range(7)]
        shots['camera-%d-%s' % (i + 1, name)] = dict(cam=(tuple(p[:3]), tuple(p[3:6]), p[6]), inside=i == 2)
    for name, shot in shots.items():
        if only and name not in only: continue
        cam = shot.pop('cam')
        (out / (name + '.png')).write_bytes(png(800, 480, render(chunks, *cam, **shot)))
        print('wrote', out / (name + '.png'))


def same(a, b):
    """Two meshes alike to within the file's rounding (a float's 0.1 mm, one step of a normal)."""
    try: (ca, sa), (cb, sb) = read(a), read(b)
    except (AssertionError, struct.error, ValueError): return False
    near = lambda x, y, tol: all(abs(p - q) <= tol for p, q in zip(x, y))
    return (len(ca) == len(cb) and len(sa) == len(sb) and all(s[:4] == t[:4] and near(s[4:], t[4:], 2e-4) for s, t in zip(sa, sb))
            and all(x[:3] == y[:3] and near(x[3], y[3], 2e-4) and x[5] == y[5] and len(x[4]) == len(y[4])
                    and all(near(v[:3], w[:3], 2e-4) and near(v[3:6], w[3:6], 1) and v[6:] == w[6:] for v, w in zip(x[4], y[4])) for x, y in zip(ca, cb)))


def outputs():
    data, triangles = pack(*build())
    return {'g70.bin': data, 'g70_lamp_base.png': atlas(0), 'g70_lamp_glow.png': atlas(1)}, triangles


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('--out', type=Path, default=OUT)
    ap.add_argument('--check', action='store_true', help='compare with the files in --out instead of writing them')
    ap.add_argument('--preview', type=Path, metavar='DIR', help='draw review pictures of the model into DIR')
    ap.add_argument('--only', nargs='*', help='names of the pictures to draw (default: all)')
    args = ap.parse_args()
    files, triangles = outputs()
    if args.check:
        stale = [name for name, data in files.items() if not (args.out / name).is_file()
                 or not (same(data, (args.out / name).read_bytes()) if name.endswith('.bin') else data == (args.out / name).read_bytes())]
        if stale: sys.exit('out of date, run scripts/car3d_g70.py: ' + ', '.join(stale))
    else:
        args.out.mkdir(parents=True, exist_ok=True)
        for name, data in files.items(): (args.out / name).write_bytes(data)
    print('g70.bin: %d triangles, %d bytes' % (triangles, len(files['g70.bin'])))
    if args.preview:
        preview(args.out, args.preview, args.only)


if __name__ == '__main__':
    main()
