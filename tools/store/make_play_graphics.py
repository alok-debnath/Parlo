#!/usr/bin/env python3
"""Builds Parlo's Google Play graphics: the 512 px icon, the 1024x500 feature graphic and seven
2160x3840 phone screenshots, written to docs/store/play/images/, plus smaller copies for F-Droid
and the README in fastlane/metadata/android/en-US/images/.

The screenshots are one canvas cut into seven panels: flat brand fields in a fixed rhythm (navy, navy,
cream, navy, cream, navy, coral), one type scale on one grid, phones on a shared baseline at 0 or -6
degrees, and real UI pieces from the captures crossing the seams so the panels read as one strip.
Text is set in Geist, the app's own font. Rendering uses ImageMagick 7 with librsvg (`magick`).

Captures come from the play debug build on an emulator set to 1440x3200 (`adb shell wm size 1440x3200`,
`adb shell wm density 560`), with the system UI demo mode on (clock 14:12, full battery, Wi-Fi only)
and the demo contacts, calls and messages loaded. Save these screens, as PNG, into one folder:

    poster.png       an incoming call from a contact with a photo (Poster call screen)
    incall.png       the same call answered
    recents.png      Recents
    calldisplay.png  Settings, Call display while using apps
    contacts.png     Contacts, with photo favourites
    messages.png     Messages, All filter
    thread.png       a conversation with a verification code ("Copy code" chip showing)
    keypad.png       the keypad after typing 8

Then run, from the repository root:

    python3 -I tools/store/make_play_graphics.py <captures folder>

The crop boxes in PIECES are in capture pixels; check them if a screen's layout changes.
"""

import base64
import os
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
OUT = os.path.join(ROOT, "docs/store/play/images")
# Smaller copies for F-Droid's listing, which the README shows too.
FASTLANE = os.path.join(ROOT, "fastlane/metadata/android/en-US/images")
DRAWABLES = os.path.join(ROOT, "core/designsystem/src/main/res/drawable")
FONTS = os.path.join(ROOT, "core/designsystem/src/main/res/font")

W, H, N, SCALE = 1080, 1920, 7, 2
CAPTURE_W, CAPTURE_H = 1440, 3200
NAVY, CREAM, CORAL = "#161B45", "#F5F1EA", "#EE5F53"
THEMES = {
    NAVY: dict(l1="#FFFFFF", l2="#FF8C7D", sub="#C3C9EE", shadow=0.55),
    CREAM: dict(l1="#161B45", l2="#E2524A", sub="#5B6183", shadow=0.22),
    CORAL: dict(l1="#FFFFFF", l2="#161B45", sub="#FFE6E1", shadow=0.35),
}
PANELS = [
    (NAVY, "Your phone,", "reimagined.", "Calls, contacts and texts in one open app"),
    (NAVY, "Every call,", "in order.", "Grouped history with filters and search"),
    (CREAM, "Calls that", "look like you.", "Poster, Aurora or Classic call screens"),
    (NAVY, "Your people,", "up front.", "Favourites with photos, one tap away"),
    (CREAM, "Texts,", "sorted for you.", "People, codes, updates and offers"),
    (NAVY, "Codes in", "one tap.", "Copy them straight from the message"),
    (CORAL, "Private", "by design.", "No ads. No tracking. No internet."),
]

# UI pieces cut from the captures: (name, capture, crop box w x h + x + y, how to clear the background).
# "corners" flood-fills the screen background from the four corners; "colour" clears every pixel of it.
PIECES = [
    ("picker", "calldisplay", "1387x845+27+1920", "corners"),
    ("chips", "messages", "1147x170+0+702", "colour"),
    ("code", "thread", "613x187+27+2488", "corners"),
]

# Phone screens are 560 panel units wide; every phone's screen top sits on y=540.
PHONE_W = 560
PHONE_H = PHONE_W * CAPTURE_H / CAPTURE_W
PHONE_CY = 540 + PHONE_H / 2
BEZEL, RADIUS = 12, 56
UNIT = PHONE_W / CAPTURE_W


def magick(*args, **kw):
    return subprocess.run(["magick", *args], check=True, capture_output=True, text=True, **kw).stdout


def data_uri(path):
    return "data:image/png;base64," + base64.b64encode(open(path, "rb").read()).decode()


def font_env(tmp):
    """A fontconfig that also sees the app's Geist font, without installing it."""
    conf = os.path.join(tmp, "fonts.conf")
    with open(conf, "w") as f:
        f.write(f'<?xml version="1.0"?><!DOCTYPE fontconfig SYSTEM "fonts.dtd"><fontconfig><dir>{FONTS}</dir>'
                f'<include ignore_missing="yes">/etc/fonts/fonts.conf</include><cachedir>{tmp}/cache</cachedir>'
                "</fontconfig>")
    return dict(os.environ, FONTCONFIG_FILE=conf)


def render(svg, png, env, *extra):
    path = png[:-4] + ".svg"
    with open(path, "w") as f:
        f.write(svg)
    magick(path, *extra, "-alpha", "off", "-strip", png, env=env)


# --- Icon -----------------------------------------------------------------------------------------

A = "{http://schemas.android.com/apk/res/android}"
AAPT = "{http://schemas.android.com/aapt}"


def vector_to_svg(layers, crop):
    """Stacks VectorDrawable layers (paths, solid or gradient fills) into an SVG of their centre `crop`."""
    defs, body, size = [], [], None

    def colour(c):
        c = c.lstrip("#")
        return ("#" + c[2:], int(c[:2], 16) / 255) if len(c) == 8 else ("#" + c, 1.0)

    for layer in layers:
        root = ET.parse(layer).getroot()
        size = size or float(root.get(A + "viewportWidth"))
        for p in root.iter("path"):
            d, alpha = p.get(A + "pathData"), float(p.get(A + "fillAlpha", "1"))
            if p.get(A + "fillColor"):
                rgb, a = colour(p.get(A + "fillColor"))
                body.append(f'<path d="{d}" fill="{rgb}" fill-opacity="{a * alpha}"/>')
                continue
            g = p.find(AAPT + "attr/gradient")
            if g is None:
                continue
            gid = f"g{len(defs)}"
            stops = "".join(
                f'<stop offset="{i.get(A + "offset")}" stop-color="{colour(i.get(A + "color"))[0]}" '
                f'stop-opacity="{colour(i.get(A + "color"))[1]}"/>' for i in g.findall("item"))
            if g.get(A + "type") == "radial":
                defs.append(f'<radialGradient id="{gid}" gradientUnits="userSpaceOnUse" cx="{g.get(A + "centerX")}" '
                            f'cy="{g.get(A + "centerY")}" r="{g.get(A + "gradientRadius")}">{stops}</radialGradient>')
            else:
                defs.append(f'<linearGradient id="{gid}" gradientUnits="userSpaceOnUse" x1="{g.get(A + "startX")}" '
                            f'y1="{g.get(A + "startY")}" x2="{g.get(A + "endX")}" y2="{g.get(A + "endY")}">'
                            f'{stops}</linearGradient>')
            body.append(f'<path d="{d}" fill="url(#{gid})" fill-opacity="{alpha}"/>')
    off = (size - crop) / 2
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="{off} {off} {crop} {crop}">'
            f'<defs>{"".join(defs)}</defs>{"".join(body)}</svg>')


def make_icon(env):
    """The default "cradle" launcher icon, cropped to the 72 dp an adaptive icon shows."""
    svg = vector_to_svg([os.path.join(DRAWABLES, "ic_launcher_cradle_background.xml"),
                         os.path.join(DRAWABLES, "ic_launcher_cradle_foreground.xml")], 72)
    render(svg, os.path.join(OUT, "icon.png"), env)


# --- Screenshots ----------------------------------------------------------------------------------

def cut_pieces(captures, tmp):
    paths = {}
    for name, capture, box, mode in PIECES:
        src, out = os.path.join(captures, f"{capture}.png"), os.path.join(tmp, f"piece-{name}.png")
        background = magick(src, "-format", "%[pixel:p{5,400}]", "info:").strip()
        w, h = (int(v) for v in box.split("+")[0].split("x"))
        if mode == "corners":
            clear = ["-fill", "none"] + [a for x, y in [(0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)]
                                          for a in ("-draw", f"color {x},{y} floodfill")]
        else:
            clear = ["-transparent", background]
        magick(src, "-crop", box, "+repage", "-alpha", "set", "-fuzz", "3%" if mode == "corners" else "2%",
               *clear, "-trim", "+repage", out)
        paths[name] = out
    return paths


def make_screenshots(captures, tmp, env):
    pieces = cut_pieces(captures, tmp)
    shot = lambda name: data_uri(os.path.join(captures, f"{name}.png"))
    alpha = lambda panel: round(THEMES[PANELS[panel][0]]["shadow"] * 100)
    count = iter(range(1000))

    def phone(panel, name, cx, rot=0, dy=0):
        i, gx, cy = next(count), panel * W + cx, PHONE_CY + dy
        x, y = gx - PHONE_W / 2, cy - PHONE_H / 2
        return (f'<g transform="rotate({rot} {gx} {cy})">'
                f'<rect x="{x - BEZEL}" y="{y - BEZEL}" width="{PHONE_W + 2 * BEZEL}" height="{PHONE_H + 2 * BEZEL}" '
                f'rx="{RADIUS + BEZEL}" fill="#0B0C14" filter="url(#sh{alpha(panel)})"/>'
                f'<clipPath id="s{i}"><rect x="{x}" y="{y}" width="{PHONE_W}" height="{PHONE_H}" rx="{RADIUS}"/></clipPath>'
                f'<image href="{shot(name)}" x="{x}" y="{y}" width="{PHONE_W}" height="{PHONE_H}" clip-path="url(#s{i})"/></g>')

    def piece(panel, name, gcx, cy, zoom):
        pw, ph = (int(v) for v in magick("identify", "-format", "%w %h", pieces[name]).split())
        w, h = pw * UNIT * zoom, ph * UNIT * zoom
        return (f'<image href="{data_uri(pieces[name])}" x="{gcx - w / 2}" y="{cy - h / 2}" width="{w}" height="{h}" '
                f'filter="url(#sh{alpha(panel)}p)"/>')

    def headline(panel):
        colour, l1, l2, sub = PANELS[panel]
        t, x = THEMES[colour], panel * W + 96
        return (f'<text x="{x}" y="232" font-family="Geist" font-weight="700" font-size="92" letter-spacing="-2.5" '
                f'fill="{t["l1"]}">{l1}</text>'
                f'<text x="{x}" y="336" font-family="Geist" font-weight="700" font-size="92" letter-spacing="-2.5" '
                f'fill="{t["l2"]}">{l2}</text>'
                f'<text x="{x}" y="420" font-family="Geist" font-weight="400" font-size="38" fill="{t["sub"]}">{sub}</text>')

    seam = lambda k: k * W
    layers = [
        phone(0, "incall", 1080, 0, dy=40),  # sits on the 1-2 seam, behind the incoming call
        phone(0, "poster", 420, -6),
        phone(1, "recents", 650),
        phone(2, "calldisplay", 400),
        phone(3, "contacts", 720, -6),
        piece(2, "picker", seam(3), 1520, 1.25),  # steps out of its phone, across the 3-4 seam
        phone(4, "messages", 390),
        phone(5, "thread", 690),
        piece(4, "chips", seam(5) + 70, 1330, 1.9),
        phone(6, "keypad", 650, -6),
        piece(5, "code", seam(6) - 20, 1590, 2.1),
    ]
    filters = "".join(
        f'<filter id="sh{a}{s}" x="-40%" y="-60%" width="180%" height="220%">'
        f'<feGaussianBlur in="SourceAlpha" stdDeviation="{blur}"/><feOffset dy="{dy}"/>'
        f'<feComponentTransfer><feFuncA type="linear" slope="{a / div}"/></feComponentTransfer>'
        f'<feMerge><feMergeNode/><feMergeNode in="SourceGraphic"/></feMerge></filter>'
        for a in {round(t["shadow"] * 100) for t in THEMES.values()}
        for s, blur, dy, div in [("", 34, 34, 100), ("p", 12, 10, 200)])
    total = W * N
    svg = (f'<svg xmlns="http://www.w3.org/2000/svg" width="{total * SCALE}" height="{H * SCALE}" '
           f'viewBox="0 0 {total} {H}"><defs>{filters}</defs>'
           + "".join(f'<rect x="{i * W}" y="0" width="{W}" height="{H}" fill="{p[0]}"/>' for i, p in enumerate(PANELS))
           + "".join(layers) + "".join(headline(i) for i in range(N)) + "</svg>")
    strip = os.path.join(tmp, "strip.png")
    render(svg, strip, env)
    for i in range(N):
        magick(strip, "-crop", f"{W * SCALE}x{H * SCALE}+{i * W * SCALE}+0", "+repage", "-strip",
               os.path.join(OUT, f"phone-{i + 1}.png"))


def make_feature(captures, env):
    pw = 300
    ph = pw * CAPTURE_H / CAPTURE_W
    x, y = 706, 70
    cx, cy = x + pw / 2, y + ph / 2
    svg = f'''<svg xmlns="http://www.w3.org/2000/svg" width="2048" height="1000" viewBox="0 0 1024 500">
<defs><filter id="sh" x="-40%" y="-40%" width="180%" height="180%"><feGaussianBlur in="SourceAlpha" stdDeviation="18"/>
<feOffset dy="18"/><feComponentTransfer><feFuncA type="linear" slope="0.55"/></feComponentTransfer>
<feMerge><feMergeNode/><feMergeNode in="SourceGraphic"/></feMerge></filter>
<clipPath id="s"><rect x="{x}" y="{y}" width="{pw}" height="{ph}" rx="30"/></clipPath>
<clipPath id="i"><rect x="64" y="96" width="96" height="96" rx="24"/></clipPath></defs>
<rect width="1024" height="500" fill="{NAVY}"/>
<g transform="rotate(-6 {cx} {cy})"><rect x="{x - 7}" y="{y - 7}" width="{pw + 14}" height="{ph + 14}" rx="37" fill="#0B0C14" filter="url(#sh)"/>
<image href="{data_uri(os.path.join(captures, "poster.png"))}" x="{x}" y="{y}" width="{pw}" height="{ph}" clip-path="url(#s)"/></g>
<image href="{data_uri(os.path.join(OUT, "icon.png"))}" x="64" y="96" width="96" height="96" clip-path="url(#i)"/>
<text x="184" y="170" font-family="Geist" font-weight="700" font-size="64" letter-spacing="-1.5" fill="#FFFFFF">Parlo</text>
<text x="64" y="288" font-family="Geist" font-weight="700" font-size="37" letter-spacing="-1" fill="#FFFFFF">Phone, contacts and texts.</text>
<text x="64" y="340" font-family="Geist" font-weight="700" font-size="37" letter-spacing="-1" fill="#FF8C7D">Open source. Private by design.</text>
</svg>'''
    render(svg, os.path.join(OUT, "feature-graphic.png"), env, "-resize", "1024x500")


def make_fastlane_copies():
    shots = os.path.join(FASTLANE, "phoneScreenshots")
    os.makedirs(shots, exist_ok=True)
    magick(os.path.join(OUT, "icon.png"), "-strip", os.path.join(FASTLANE, "icon.png"))
    magick(
        os.path.join(OUT, "feature-graphic.png"),
        *("-depth", "8", "-strip"),
        os.path.join(FASTLANE, "featureGraphic.png"),
    )
    for i in range(1, 8):
        magick(
            os.path.join(OUT, f"phone-{i}.png"),
            *("-resize", "1080x1920", "-strip", "-sampling-factor", "4:2:0", "-quality", "85"),
            os.path.join(shots, f"{i}.jpg"),
        )


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    captures = os.path.abspath(sys.argv[1])
    os.makedirs(OUT, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        env = font_env(tmp)
        make_icon(env)
        make_screenshots(captures, tmp, env)
        make_feature(captures, env)
    for f in sorted(os.listdir(OUT)):
        if f.endswith(".svg"):
            os.remove(os.path.join(OUT, f))
    make_fastlane_copies()
    print("Wrote", OUT, "and", FASTLANE)


if __name__ == "__main__":
    main()
