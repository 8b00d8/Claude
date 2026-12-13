"""White BYD Seal 05 seen from above, as separate parts (body, doors, bonnet, boot).

Drawn from the Seal 05's real proportions (4780 x 1837 mm, 2718 mm wheelbase) and its look
(slim swept headlights, full-width rear light bar, long fastback glass). One source for both:
  - the Android vector drawables  app/src/main/res/drawable/car_*.xml
  - the web preview's SVG          web-preview/car.svg.js
Viewport 400 x 1000; the car's nose points up.
"""
import os, re

W, H = 400, 1000
PAINT, PAINT_SHADE, SEAM = "#F5F6F8", "#D7DCE3", "#B9C0CA"
GLASS, GLASS_DEEP, TYRE, LAMP, DRL, TAIL = "#1B2433", "#0E131B", "#16181D", "#1E2C3E", "#EAF6FF", "#D0142C"

# a fill can be a colour or a horizontal gradient: ("lin", [(offset, colour), ...])
BODY_GRAD = ("lin", [(0, "#C9D0DA"), (0.12, "#E9ECF1"), (0.5, "#FBFCFD"), (0.88, "#E9ECF1"), (1, "#C9D0DA")])
DOOR_GRAD_L = ("lin", [(0, "#C9D0DA"), (0.4, "#E4E8EE"), (1, "#F2F4F7")])
DOOR_GRAD_R = ("lin", [(0, "#F2F4F7"), (0.6, "#E4E8EE"), (1, "#C9D0DA")])
GLASS_GRAD = ("lin", [(0, "#0C1118"), (0.5, "#243045"), (1, "#0C1118")])

def mirror(d):
    """Mirror an SVG path left/right (x -> W - x)."""
    out, toks, i = [], re.findall(r"[A-Za-z]|-?\d+(?:\.\d+)?", d), 0
    cmd = None; idx = 0
    for t in toks:
        if t.isalpha():
            cmd = t; idx = 0; out.append(t); continue
        v = float(t)
        if cmd in "MLCSQT" and idx % 2 == 0: v = W - v
        out.append(f"{v:g}"); idx += 1
    return " ".join(out)

def both(d): return [d, mirror(d)]

# widest over the wheel arches, tucked in along the cabin, rounded nose, tapered tail
BODY = ("M200,8 C296,8 360,16 378,46 C388,66 392,110 392,160 C392,200 389,236 385,262 C380,298 377,330 376,380 "
        "L376,640 C376,690 380,712 386,742 C391,778 392,820 392,860 C392,936 382,970 354,986 C318,996 258,998 200,998 "
        "C142,998 82,996 46,986 C18,970 8,936 8,860 C8,820 9,778 14,742 C20,712 24,690 24,640 L24,380 "
        "C23,330 20,298 15,262 C11,236 8,200 8,160 C8,110 12,66 22,46 C40,16 104,8 200,8 Z")
parts = {
  "body": [
    *[(d, TYRE, 1, None) for d in both("M2,150 L22,150 L22,262 L2,262 Z") + both("M2,716 L22,716 L22,830 L2,830 Z")],
    (BODY, BODY_GRAD, 1, SEAM),
    # cabin under the doors: seen only when a door is open
    *[(d, "#2B3038", 1, None) for d in both("M22,330 L60,330 L60,738 L18,738 Z")],
    *[(d, "#4A515C", 1, None) for d in both("M30,420 C30,410 54,410 54,420 L54,516 C54,524 30,524 30,516 Z") + both("M30,604 C30,596 54,596 54,604 L54,700 C54,708 30,708 30,700 Z")],
    # bonnet creases
    *[(d, None, 1, SEAM) for d in both("M128,70 C136,140 144,220 150,292")],
    # headlights: slim, swept back, with the white running-light strip
    *[(d, LAMP, 1, None) for d in both("M28,62 C64,44 118,38 156,42 L154,56 C116,54 70,62 32,78 Z")],
    *[(d, None, 1, DRL) for d in both("M34,68 C70,52 116,46 152,48")],
    # glass: windscreen, panoramic roof, long fastback rear window
    ("M80,300 C122,288 278,288 320,300 L340,420 C280,410 120,410 60,420 Z", GLASS_GRAD, 1, None),
    ("M60,420 C120,410 280,410 340,420 L344,640 C280,648 120,648 56,640 Z", GLASS_DEEP, 1, None),
    ("M56,640 C120,648 280,648 344,640 L322,772 C272,782 128,782 78,772 Z", GLASS_GRAD, 1, None),
    # reflections on the glass
    ("M120,302 L170,298 L120,408 L84,410 Z", "#FFFFFF", .10, None),
    ("M230,650 L280,648 L246,776 L200,778 Z", "#FFFFFF", .08, None),
    ("M90,430 C160,422 240,422 310,430", None, 1, "#2C3647"),
    # wipers and roof rails
    ("M110,300 L190,294 M210,294 L290,300", None, 1, "#3A4352"),
    *[(d, None, 1, "#2A3240") for d in both("M62,424 L58,636")],
    # full-width rear light bar
    ("M30,960 C120,974 280,974 370,960 L368,972 C280,986 120,986 32,972 Z", TAIL, 1, None),
    ("M60,966 C140,977 260,977 340,966", None, 1, "#FF6A7A"),
  ],
  # mirrors sit on the front doors, so they swing with them
  "door_fl": [("M21,330 L58,332 L58,560 L24,560 L24,380 C23,356 22,342 21,330 Z", DOOR_GRAD_L, 1, SEAM),
              ("M42,340 L57,340 L58,552 L44,552 Z", GLASS, 1, None),
              ("M18,318 L2,326 C0,334 0,344 4,352 L20,350 Z", DOOR_GRAD_L, 1, SEAM), ("M28,452 L38,452", None, 1, "#8C95A3")],
  "door_rl": [("M24,562 L58,562 L56,736 C44,740 30,741 17,738 C21,716 24,690 24,640 Z", DOOR_GRAD_L, 1, SEAM),
              ("M44,572 L58,572 L56,700 L46,702 Z", GLASS, 1, None), ("M28,640 L38,640", None, 1, "#8C95A3")],
  "hood": [("M30,40 C80,22 320,22 370,40 C376,120 380,220 380,296 C300,286 100,286 20,296 C20,220 24,120 30,40 Z", None, 1, None)],
  "trunk": [("M78,776 C128,786 272,786 322,776 C340,840 352,900 360,958 C280,970 120,970 40,958 C48,900 60,840 78,776 Z", None, 1, None)],
}
flip = lambda f: DOOR_GRAD_R if f is DOOR_GRAD_L else f
parts["door_fr"] = [(mirror(d), flip(f), o, s) for d, f, o, s in parts["door_fl"]]
parts["door_rr"] = [(mirror(d), flip(f), o, s) for d, f, o, s in parts["door_rl"]]
HINGES = {"door_fl": (21, 330), "door_rl": (24, 562), "door_fr": (379, 330), "door_rr": (376, 562)}

GRAD_IDS = {}
def svg_fill(fill):
    if isinstance(fill, tuple):
        gid = GRAD_IDS.setdefault(id(fill), f"cg{len(GRAD_IDS)}")
        return f"url(#{gid})"
    return fill
def svg_defs():
    out = ""
    for g in (BODY_GRAD, DOOR_GRAD_L, DOOR_GRAD_R, GLASS_GRAD):
        gid = GRAD_IDS.setdefault(id(g), f"cg{len(GRAD_IDS)}")
        stops = "".join(f'<stop offset="{o}" stop-color="{c}"/>' for o, c in g[1])
        out += f'<linearGradient id="{gid}" x1="0" y1="0" x2="1" y2="0">{stops}</linearGradient>'
    return "<defs>" + out + "</defs>"
def bbox(d):
    n = [float(v) for v in re.findall(r"-?\d+(?:\.\d+)?", d)]
    xs = n[0::2]; return min(xs), max(xs)

def svg_paths(items, highlight=None):
    out = []
    for d, fill, op, stroke in items:
        f = highlight or (svg_fill(fill) if fill else None) or "none"
        a = f'<path d="{d}" fill="{f}"' + (f' fill-opacity="{op}"' if op != 1 and fill else "")
        if highlight: a += ' fill-opacity="0.55"'
        if stroke and not highlight: a += f' stroke="{stroke}" stroke-width="2" stroke-linejoin="round" stroke-linecap="round"'
        out.append(a + "/>")
    return "".join(out)

def android(items, highlight=False):
    paths = []
    for d, fill, op, stroke in items:
        attrs = [f'android:pathData="{d}"']
        grad = None
        if highlight: attrs.append('android:fillColor="#FFFFFFFF"')
        elif isinstance(fill, tuple):
            x0, x1 = bbox(d)
            items_xml = "".join(f'<item android:offset="{o}" android:color="{c}"/>' for o, c in fill[1])
            grad = (f'<aapt:attr name="android:fillColor"><gradient android:type="linear" android:startX="{x0:g}" android:startY="0" '
                    f'android:endX="{x1:g}" android:endY="0">{items_xml}</gradient></aapt:attr>')
        elif fill:
            attrs.append(f'android:fillColor="{fill}"')
            if op != 1: attrs.append(f'android:fillAlpha="{op}"')
        if stroke and not highlight:
            attrs += [f'android:strokeColor="{stroke}"', 'android:strokeWidth="2"', 'android:strokeLineJoin="round"', 'android:strokeLineCap="round"']
        paths.append("    <path " + " ".join(attrs) + (f">{grad}</path>" if grad else " />"))
    return ('<?xml version="1.0" encoding="utf-8"?>\n<!-- Generated by tools/carmodel.py: white BYD Seal 05 from above. -->\n'
            f'<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"\n    android:width="{W//4}dp" android:height="{H//4}dp"\n'
            f'    android:viewportWidth="{W}" android:viewportHeight="{H}">\n' + "\n".join(paths) + "\n</vector>\n")

root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
dr = os.path.join(root, "app/src/main/res/drawable"); os.makedirs(dr, exist_ok=True)
for name, items in parts.items():
    open(os.path.join(dr, f"car_{name}.xml"), "w").write(android(items, highlight=name in ("hood", "trunk")))

# web preview: one JS object with every part's SVG markup and the door hinges
import json
js = {k: svg_paths(v) for k, v in parts.items() if k not in ("hood", "trunk")}
js["hood"] = parts["hood"][0][0]; js["trunk"] = parts["trunk"][0][0]; js["defs"] = svg_defs()
open(os.path.join(root, "web-preview/car.svg.js"), "w").write(
    "// Generated by tools/carmodel.py: white BYD Seal 05 from above (viewBox 0 0 400 1000).\n"
    f"const CAR={json.dumps(js)};\nconst CAR_HINGES={json.dumps(HINGES)};\n")

# a standalone picture for checking
def standalone(open_parts=()):
    g = svg_paths(parts["body"])
    for k in ("door_fl", "door_rl", "door_fr", "door_rr"):
        hx, hy = HINGES[k]; ang = (58 if k.endswith("l") else -58) if k in open_parts else 0
        g += f'<g transform="rotate({ang} {hx} {hy})">{svg_paths(parts[k])}</g>'
    for k in ("hood", "trunk"):
        if k in open_parts: g += svg_paths(parts[k], "#FF453A")
    return g
if __name__ == "__main__":
    import sys
    out = sys.argv[1] if len(sys.argv) > 1 else "/tmp/car.html"
    open(out, "w").write(f'<body style="margin:0;background:#20242c;display:flex;gap:40px;padding:30px">'
        f'<svg viewBox="-160 -20 720 1040" width="360" height="520">{svg_defs()}{standalone()}</svg>'
        f'<svg viewBox="-160 -20 720 1040" width="360" height="520">{svg_defs()}{standalone(("door_fl","door_rr","trunk"))}</svg></body>')
