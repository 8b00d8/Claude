"""Single source of truth for the 20 OpenDrive themes.
Run:  python3 tools/themes.py
  -> rewrites app/.../ui/Skins.kt and the `const SKINS = ...;` line in web-preview/index.html

Fields
  style   glass | clear | solid | outline | hud | brutal
          glass/clear = Liquid Glass (blurred, refracting panels); clear blurs less
  corner  corner radius in dp;  cut = 1 for chamfered corners
  font    sans | serif | mono
  gauge   arc | ring | needle | segment | digital
  caps    1 = upper-case labels;  glow 1 = neon glow, 2 = dark drop shadow (clear glass)
  border  border width in dp
  wall    wallpaper: mesh | synth | carbon | vignette | scan | paper | aurora | dots | hex | confetti | topo
Colours: rrggbb or rrggbbaa.
"""
import json, pathlib, re

F = ["bg", "panel", "line", "ink", "dim", "acc", "on", "warm", "cool", "ok"]
#  id, name, apple, light, style, corner, cut, font, gauge, caps, glow, border, wall, wall colours, colours (F order)
T = [
 # ---- Apple-style Liquid Glass ----
 ("glass-dark", "Liquid Glass Dark", 1, 0, "glass", 28, 0, "sans", "arc", 0, 0, 1,
  "mesh", ["0b1a3a", "3a1c71", "0f5c63", "6b2f8f"],
  "05070d 1c1c2459 ffffff38 ffffff ebebf599 0a84ff ffffff ff453a 64d2ff 30d158"),
 ("glass-light", "Liquid Glass Light", 1, 1, "glass", 28, 0, "sans", "arc", 0, 0, 1,
  "mesh", ["a8c8ff", "ffc8e4", "c9f2e1", "fff0b3"],
  "eef1f8 ffffff70 ffffffb0 1c1c1e 3c3c43a0 007aff ffffff ff3b30 32ade6 34c759"),
 ("clear", "Clear Glass", 1, 0, "clear", 30, 0, "sans", "arc", 0, 2, 1,
  "mesh", ["ff6b3d", "ff2e93", "6a3dff", "00c2ff"],
  "1a0a2e ffffff12 ffffff66 ffffff ffffffc0 ffffff 111111 ff453a 64d2ff 30d158"),
 ("tinted", "Tinted Glass", 1, 0, "glass", 28, 0, "sans", "arc", 0, 0, 1,
  "mesh", ["0d2b45", "1f6f8b", "0b3d2e", "2c1a4d"],
  "06121c 0a84ff30 8fc7ff52 ffffff d6e6ffa6 64d2ff 00182a ff453a 64d2ff 30d158"),
 ("sunset-glass", "Sunset Glass", 1, 0, "glass", 28, 0, "sans", "arc", 0, 0, 1,
  "mesh", ["ff7e3d", "c2185b", "4a148c", "ffb74d"],
  "1a0710 2a0f1a4a ffd2b852 ffffff ffe6dcb8 ff9f0a 1a0a00 ff453a 64d2ff 30d158"),
 ("ocean-glass", "Ocean Glass", 1, 0, "glass", 28, 0, "sans", "arc", 0, 0, 1,
  "mesh", ["003b5c", "00838f", "1a237e", "26c6da"],
  "02141c 00222e4a b2ebf252 ffffff d8f6ffb3 5ac8fa 00202c ff453a 5ac8fa 30d158"),
 ("graphite-glass", "Graphite Glass", 1, 0, "glass", 26, 0, "sans", "arc", 0, 0, 1,
  "mesh", ["2b2b30", "55555f", "17171a", "7a7a86"],
  "0e0e10 1c1c1e66 ffffff2e f5f5f7 ebebf599 ff9f0a 000000 ff453a 64d2ff 30d158"),
 ("starlight-glass", "Starlight Glass", 1, 1, "glass", 28, 0, "sans", "arc", 0, 0, 1,
  "mesh", ["f7e7ce", "e3cba8", "fff6e9", "d4b996"],
  "f4ede2 fffaf27a ffffffb8 2b2620 2b2620a0 b07d3a ffffff c8553d 3d84a8 3a9a4a"),
 ("lavender-glass", "Lavender Glass", 1, 1, "glass", 30, 0, "sans", "arc", 0, 0, 1,
  "mesh", ["c7b8ff", "ffc6e8", "b8e1ff", "e8d9ff"],
  "f1eefc ffffff66 ffffffaa 241a3d 241a3da0 7c5cff ffffff ec5b7a 3fa7e0 34c759"),
 ("midnight-glass", "Midnight Glass", 1, 0, "glass", 28, 0, "sans", "arc", 0, 0, 1,
  "mesh", ["050b24", "1b2a6b", "0b1440", "3a2a7a"],
  "03061a 0b10264a aab8ff38 ffffff d0d8ffa6 6ea8ff 06101f ff6b6b 6ea8ff 4cd98a"),
 # ---- Unique, non-Apple themes ----
 ("synthwave", "Synthwave", 0, 0, "outline", 6, 0, "sans", "segment", 1, 1, 1.5,
  "synth", ["140024", "2b0a4a", "ff2bd6", "00e5ff"],
  "0d0019 1a0633b8 ff2bd6 fdf0ff c99be0 00e5ff 001018 ff2bd6 00e5ff 7dff7a"),
 ("carbon", "Carbon Racing", 0, 0, "solid", 12, 1, "sans", "needle", 1, 0, 1,
  "carbon", ["0b0b0b", "1c1c1c"],
  "0b0b0b 141414eb ff2d2d66 ffffff 9c9c9c ff2d2d ffffff ff2d2d 4fc3f7 2ee66b"),
 ("luxe", "Grand Tourer", 0, 0, "solid", 18, 0, "serif", "needle", 0, 0, 1,
  "vignette", ["1a2238", "0a0f1c"],
  "0a0f1c 141b2ee8 c9a96e66 f4ecdf b3a68c c9a96e 1a1206 e07a5f 8fb8de 9cc59a"),
 ("terminal", "Terminal", 0, 0, "outline", 0, 0, "mono", "digital", 1, 1, 1,
  "scan", ["020802", "041204"],
  "020802 03100580 33ff6680 7dff9a 3fa858 33ff66 001a06 ffb000 33ffcc 33ff66"),
 ("paper", "Paper", 0, 1, "outline", 4, 0, "serif", "digital", 0, 0, 2,
  "paper", ["f3efe6", "e6dfcf"],
  "f3efe6 fbf8f1 1a1a1a 111111 5c5850 111111 f3efe6 b3261e 1d4e89 2e6b30"),
 ("aurora", "Aurora", 0, 0, "solid", 36, 0, "sans", "ring", 0, 0, 1,
  "aurora", ["04060f", "00ffa3", "7b2ff7", "00b3ff"],
  "04060f 0b0f1fb0 ffffff1c eefcff 9fb7c9 00ffa3 00140c ff6ec7 00b3ff 00ffa3"),
 ("lcd", "Retro LCD", 0, 0, "solid", 8, 0, "mono", "segment", 1, 1, 1,
  "dots", ["120b02", "221705"],
  "120b02 1a1205e8 ffb00047 ffb000 a06e00 ffb000 1a1000 ff5a1f ffd36b ffb000"),
 ("hud", "Cyber HUD", 0, 0, "hud", 16, 1, "mono", "digital", 1, 1, 1,
  "hex", ["03141a", "06262e"],
  "03141a 0421299c 00e5ff7a d9fbff 5fb3c4 00e5ff 00161c ff3d6e 00e5ff 3dffb5"),
 ("pop", "Candy Pop", 0, 1, "brutal", 18, 0, "sans", "ring", 0, 0, 3,
  "confetti", ["fff3b0", "ff7ac6", "5ad1ff", "7dff9a"],
  "fff3b0 ffffff 111111 111111 4a4a4a ff3ea5 ffffff ff4d4d 2f9bff 1fbf5b"),
 ("evergreen", "Evergreen", 0, 0, "solid", 28, 0, "serif", "ring", 0, 0, 1,
  "topo", ["0b1a12", "13301f", "2e5e3e"],
  "0b1a12 10241ad9 a8d5a038 eef7ea 9fbca3 9be07a 0b1a0f f2a65a 7cc8d8 9be07a"),
]
assert len(T) == 20 and len({t[0] for t in T}) == 20
assert sum(t[2] for t in T) == 10


def argb(h):
    h = h if len(h) == 8 else h + "ff"
    return "0x" + (h[6:8] + h[:6]).upper()


def kt():
    rows = []
    for (i, n, apple, light, style, corner, cut, font, gauge, caps, glow, border, wall, wc, cols) in T:
        c = cols.split()
        assert len(c) == len(F), i
        rows.append(
            f'    Skin("{i}", "{n}", apple = {str(bool(apple)).lower()}, light = {str(bool(light)).lower()}, '
            f'style = Style.{style.upper()}, corner = {corner}, cut = {str(bool(cut)).lower()}, '
            f'font = FontKind.{font.upper()}, gauge = GaugeStyle.{gauge.upper()}, caps = {str(bool(caps)).lower()}, '
            f'glow = {glow}, border = {border}f, wall = Wall.{wall.upper()}, '
            f'wallColors = listOf({", ".join(f"Color({argb(x)})" for x in wc)}),\n'
            f'        ' + ", ".join(f"{k} = Color({argb(v)})" for k, v in zip(F, c)) + "),"
        )
    return ("// Generated by tools/themes.py - edit that file, not this one.\n"
            "package io.github.opendrive.launcher.ui\n\n"
            "import androidx.compose.ui.graphics.Color\n\n"
            "object Skins {\n    val all = listOf(\n" + "\n".join(rows) + "\n    )\n\n"
            "    fun byId(id: String?) = all.firstOrNull { it.id == id } ?: all.first()\n}\n")


def js():
    out = []
    for (i, n, apple, light, style, corner, cut, font, gauge, caps, glow, border, wall, wc, cols) in T:
        d = dict(id=i, name=n, apple=apple, light=light, style=style, corner=corner, cut=cut, font=font,
                 gauge=gauge, caps=caps, glow=glow, border=border, wall=wall, wc=["#" + x for x in wc])
        for k, v in zip(F, cols.split()):
            d[k] = "#" + v
        out.append(d)
    return "const SKINS = " + json.dumps(out, separators=(",", ":")) + ";"


root = pathlib.Path(__file__).resolve().parent.parent
(root / "app/src/main/java/io/github/opendrive/launcher/ui/Skins.kt").write_text(kt())
web = root / "web-preview/index.html"
if web.exists():
    s = web.read_text()
    if "const SKINS = " in s:
        s = re.sub(r"const SKINS = .*?;\n", lambda m: js() + "\n", s, count=1)
        web.write_text(s)
print("wrote", len(T), "themes")
