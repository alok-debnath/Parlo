#!/usr/bin/env python3
"""Generates core/designsystem's ParloIcons.kt from the Solar icon set.

Parlo draws its icons with Solar by 480 Design (CC BY 4.0, https://www.figma.com/community/file/1166831539721848736),
read from the Iconify package @iconify-json/solar 1.2.18 (`icons.json`). Plain names use the Linear style with
the stroke widened from 1.5 to 1.75; names ending in `Fill` use Bold Duotone for selected states, or solid Bold for media and call glyphs.
A few glyphs Solar lacks are drawn here (the keypad, voicemail) and WhatsApp comes from Phosphor (MIT,
phosphor-icons/core @ 2b75f3ad12b4, Fill weight and Bold weight). Every icon, whatever its source, is a small SVG
body that is converted to ImageVector builder code, so they all live in one table.

Supported SVG: <g>, <path>, <circle>, <ellipse>, <rect> (with rx/ry) and <line>, with fill, stroke, stroke-width,
stroke-linecap, stroke-linejoin, fill-rule, and opacity, fill-opacity and stroke-opacity. Anything else stops the
script. `currentColor` becomes black; the Icon composable tints it.

To add an icon, add a line to ICONS (or a drawing to HAND) and run, from the repository root:

    npm pack @iconify-json/solar@1.2.18   # then extract it
    python3 -I tools/icons/generate_icons.py <package>/icons.json [preview.svg]

The optional second argument writes a preview sheet (SVG) of every icon for a visual check.
"""

import json
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

SOLAR_VERSION = "1.2.18"
LINEAR_STROKE = 1.75
SOLAR_LINEAR_STROKE = 1.5

# Kotlin name, Solar icon name or "hand:<key>", style ("linear" or "duo"), mirror in right-to-left layouts.
ICONS = [
    ("AddressBook", "notebook", "linear", False),
    ("ArrowSquareOut", "square-arrow-right-up", "linear", True),
    ("ArrowsMerge", "git-merge", "linear", False),
    ("Backspace", "backspace", "linear", True),
    ("Bluetooth", "bluetooth", "linear", False),
    ("EmptyTrash", "trash-bin-minimalistic", "linear", False),
    ("Camera", "camera", "linear", False),
    ("CaretDown", "alt-arrow-down", "linear", False),
    ("CaretLeft", "alt-arrow-left", "linear", True),
    ("CaretUp", "alt-arrow-up", "linear", False),
    ("ChatCircleDots", "chat-round-dots", "linear", False),
    ("ChatCircleDotsFill", "chat-round-dots", "duo", False),
    ("Check", "check", "linear", False),
    ("ClockCounterClockwise", "history", "linear", False),
    ("ClockCounterClockwiseFill", "history", "duo", False),
    ("Copy", "copy", "linear", False),
    ("DeviceMobile", "smartphone", "linear", False),
    ("DotsThreeVertical", "menu-dots-vertical", "linear", False),
    ("EnvelopeSimple", "letter", "linear", False),
    ("FunnelSimple", "filter", "linear", False),
    ("Headset", "headphones-round", "linear", False),
    ("Keypad", "hand:keypad", "linear", False),
    ("KeypadFill", "hand:keypad", "duo", False),
    ("ListBullets", "list", "linear", True),
    ("LockSimple", "lock", "linear", False),
    ("MagnifyingGlass", "magnifer", "linear", False),
    ("MagnifyingGlassMinus", "magnifer-zoom-out", "linear", False),
    ("Microphone", "microphone", "linear", False),
    ("MicrophoneSlash", "microphone-off", "linear", False),
    ("MinusCircle", "minus-circle", "linear", False),
    ("PaperPlaneRightFill", "plain", "bold", True),
    ("Pause", "pause", "linear", False),
    ("PauseFill", "pause", "bold", False),
    ("PencilSimple", "pen", "linear", False),
    ("Phone", "phone-rounded", "linear", False),
    ("PhoneFill", "phone-rounded", "bold", False),
    ("PhoneDisconnect", "end-call-rounded", "linear", False),
    ("PhoneDisconnectFill", "end-call-rounded", "bold", False),
    ("PhoneTransfer", "monitor-smartphone", "linear", False),
    ("Play", "play", "linear", False),
    ("PlayFill", "play", "bold", False),
    ("Plus", "add", "linear", False),
    ("Prohibit", "forbidden", "linear", False),
    ("Record", "hand:record", "linear", False),
    ("RecordFill", "hand:record", "duo", False),
    ("Screencast", "screencast", "linear", False),
    ("ShareNetwork", "share", "linear", False),
    ("SimCard", "sim-card", "linear", False),
    ("SpeakerHigh", "volume-loud", "linear", True),
    ("Star", "star", "linear", False),
    ("StarFill", "star", "duo", False),
    ("StopFill", "stop", "bold", False),
    ("Trash", "trash-bin-trash", "linear", False),
    ("TrayArrowDown", "download-minimalistic", "linear", False),
    ("TrayArrowUp", "upload-minimalistic", "linear", False),
    ("User", "user-rounded", "linear", False),
    ("UserFill", "user-rounded", "duo", False),
    ("UserPlus", "user-plus-rounded", "linear", False),
    ("UsersThree", "users-group-rounded", "linear", False),
    ("Voicemail", "hand:voicemail", "linear", False),
    ("VoicemailFill", "hand:voicemail", "duo", False),
    ("WarningCircle", "danger-circle", "linear", False),
    ("Waveform", "soundwave", "linear", False),
    ("WhatsappLogo", "hand:whatsapp", "linear", False),
    ("WhatsappLogoFill", "hand:whatsapp", "duo", False),
    ("X", "close", "linear", False),
]

SVG_NS = "{http://www.w3.org/2000/svg}"
WHATSAPP_BOLD = "M187.3,159.06A36.09,36.09,0,0,1,152,188a84.09,84.09,0,0,1-84-84A36.09,36.09,0,0,1,96.94,68.7,12,12,0,0,1,110,75.1l11.48,23a12,12,0,0,1-.75,12l-8.52,12.78a44.56,44.56,0,0,0,20.91,20.91l12.78-8.52a12,12,0,0,1,12-.75l23,11.48A12,12,0,0,1,187.3,159.06ZM236,128A108,108,0,0,1,78.77,224.15L46.34,235A20,20,0,0,1,21,209.66l10.81-32.43A108,108,0,1,1,236,128Zm-24,0A84,84,0,1,0,55.27,170.06a12,12,0,0,1,1,9.81l-9.93,29.79,29.79-9.93a12.1,12.1,0,0,1,3.8-.62,12,12,0,0,1,6,1.62A84,84,0,0,0,212,128Z"
WHATSAPP_FILL = "M152.58,145.23l23,11.48A24,24,0,0,1,152,176a72.08,72.08,0,0,1-72-72A24,24,0,0,1,99.29,80.46l11.48,23L101,118a8,8,0,0,0-.73,7.51,56.47,56.47,0,0,0,30.15,30.15A8,8,0,0,0,138,155ZM232,128A104,104,0,0,1,79.12,219.82L45.07,231.17a16,16,0,0,1-20.24-20.24l11.35-34.05A104,104,0,1,1,232,128Zm-40,24a8,8,0,0,0-4.42-7.16l-32-16a8,8,0,0,0-8,.5l-14.69,9.8a40.55,40.55,0,0,1-16-16l9.8-14.69a8,8,0,0,0,.5-8l-16-32A8,8,0,0,0,104,64a40,40,0,0,0-40,40,88.1,88.1,0,0,0,88,88A40,40,0,0,0,192,152Z"

# Drawings Solar doesn't have: key -> {style: (viewport, SVG body)}. Strokes here are final, not scaled.
HAND = {
    # A phone keypad: three rows of three round keys and the "0" key centred below.
    "keypad": {
        "linear": (
            24,
            '<g fill="currentColor">'
            + "".join(
                f'<circle cx="{x}" cy="{y}" r="1.9"/>'
                for y in (3.9, 9.3, 14.7)
                for x in (6.5, 12, 17.5)
            )
            + '<circle cx="12" cy="20.1" r="1.9"/></g>',
        ),
        "duo": (
            24,
            '<rect x="2" y="2" width="20" height="20" rx="6.5" opacity=".5"/>'
            '<g fill="currentColor">'
            + "".join(
                f'<circle cx="{x}" cy="{y}" r="1.55"/>'
                for y in (5.9, 10.3, 14.7)
                for x in (7.6, 12, 16.4)
            )
            + '<circle cx="12" cy="19.1" r="1.55"/></g>',
        ),
    },
    # A record button: a ring around a solid dot.
    "record": {
        "linear": (
            24,
            '<circle cx="12" cy="12" r="9.1" fill="none" stroke="currentColor" stroke-width="1.75"/>'
            '<circle cx="12" cy="12" r="4.4"/>',
        ),
        "duo": (
            24,
            '<circle cx="12" cy="12" r="10" opacity=".5"/><circle cx="12" cy="12" r="5.2"/>',
        ),
    },
    # Two tape reels over a line.
    "voicemail": {
        "linear": (
            24,
            '<g fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round">'
            '<circle cx="6.5" cy="10.5" r="4"/><circle cx="17.5" cy="10.5" r="4"/>'
            '<path d="M6.5 18H17.5"/></g>',
        ),
        "duo": (
            24,
            '<rect x="2" y="13" width="20" height="8" rx="4" opacity=".5"/>'
            '<g fill="currentColor"><circle cx="6.5" cy="10.5" r="4.5"/><circle cx="17.5" cy="10.5" r="4.5"/></g>'
            '<path d="M6.5 17H17.5" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round"/>',
        ),
    },
    # Phosphor's WhatsApp logo (MIT), on its own 256 grid.
    "whatsapp": {
        "linear": (256, f'<path d="{WHATSAPP_BOLD}"/>'),
        "duo": (256, f'<path d="{WHATSAPP_FILL}"/>'),
    },
}

OUT = Path("core/designsystem/src/main/kotlin/io/github/alokdebnath/parlo/core/designsystem/icon/ParloIcons.kt")

HEADER = '''@file:Suppress("ktlint:standard:max-line-length")

package io.github.alokdebnath.parlo.core.designsystem.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import kotlin.LazyThreadSafetyMode.PUBLICATION

// Generated by tools/icons/generate_icons.py from Solar (CC BY 4.0, 480 Design, @iconify-json/solar {version}).
// Don't edit by hand: add the icon to the script and run it again.

/**
 * Parlo's icons, from Solar: rounded, drawn on one grid. Plain names are the Linear style, for
 * outlines; names ending in `Fill` are Bold Duotone for selected states such as the selected tab,
 * or solid Bold for media and call glyphs such as play or the call button. Each icon is built once, the first time it is used.
 */
object ParloIcons {{
'''

FOOTER = '''}

private fun icon(
    name: String,
    viewport: Float = 24f,
    autoMirror: Boolean = false,
    build: ImageVector.Builder.() -> Unit,
): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, viewport, viewport, autoMirror = autoMirror).apply(build).build()

private fun ImageVector.Builder.solid(d: String, alpha: Float = 1f, evenOdd: Boolean = false) {
    addPath(
        addPathNodes(d),
        pathFillType = if (evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
        fill = SolidColor(Color.Black),
        fillAlpha = alpha,
    )
}

private fun ImageVector.Builder.line(
    d: String,
    width: Float,
    alpha: Float = 1f,
    round: Boolean = false,
    roundJoin: Boolean = false,
) {
    addPath(
        addPathNodes(d),
        stroke = SolidColor(Color.Black),
        strokeAlpha = alpha,
        strokeLineWidth = width,
        strokeLineCap = if (round) StrokeCap.Round else StrokeCap.Butt,
        strokeLineJoin = if (roundJoin) StrokeJoin.Round else StrokeJoin.Miter,
    )
}
'''

INHERITED = ("fill", "stroke", "stroke-width", "stroke-linecap", "stroke-linejoin", "fill-rule", "fill-opacity", "stroke-opacity")
ALLOWED = set(INHERITED) | {"opacity", "d", "cx", "cy", "r", "rx", "ry", "x", "y", "width", "height", "x1", "y1", "x2", "y2", "clip-rule", "id"}


def fmt(v: float) -> str:
    return f"{v:.4f}".rstrip("0").rstrip(".") or "0"


def alpha(v: str | None) -> float:
    return 1.0 if v is None else float(v)


def geometry(tag: str, a: dict, where: str) -> str:
    f = lambda k, default=0.0: float(a.get(k, default))
    if tag == "path":
        return a["d"]
    if tag == "circle":
        cx, cy, r = f("cx"), f("cy"), f("r")
        return f"M{fmt(cx - r)} {fmt(cy)}a{fmt(r)} {fmt(r)} 0 1 0 {fmt(2 * r)} 0a{fmt(r)} {fmt(r)} 0 1 0 {fmt(-2 * r)} 0Z"
    if tag == "ellipse":
        cx, cy, rx, ry = f("cx"), f("cy"), f("rx"), f("ry")
        return f"M{fmt(cx - rx)} {fmt(cy)}a{fmt(rx)} {fmt(ry)} 0 1 0 {fmt(2 * rx)} 0a{fmt(rx)} {fmt(ry)} 0 1 0 {fmt(-2 * rx)} 0Z"
    if tag == "rect":
        x, y, w, h = f("x"), f("y"), f("width"), f("height")
        rx = f("rx", a.get("ry", 0)) 
        ry = f("ry", rx)
        if rx == 0 and ry == 0:
            return f"M{fmt(x)} {fmt(y)}h{fmt(w)}v{fmt(h)}h{fmt(-w)}Z"
        return (
            f"M{fmt(x + rx)} {fmt(y)}h{fmt(w - 2 * rx)}a{fmt(rx)} {fmt(ry)} 0 0 1 {fmt(rx)} {fmt(ry)}"
            f"v{fmt(h - 2 * ry)}a{fmt(rx)} {fmt(ry)} 0 0 1 {fmt(-rx)} {fmt(ry)}h{fmt(-(w - 2 * rx))}"
            f"a{fmt(rx)} {fmt(ry)} 0 0 1 {fmt(-rx)} {fmt(-ry)}v{fmt(-(h - 2 * ry))}a{fmt(rx)} {fmt(ry)} 0 0 1 {fmt(rx)} {fmt(-ry)}Z"
        )
    if tag == "line":
        return f"M{fmt(f('x1'))} {fmt(f('y1'))}L{fmt(f('x2'))} {fmt(f('y2'))}"
    raise SystemExit(f"{where}: unsupported element <{tag}>")


def shapes(body: str, where: str, stroke_scale: float) -> list[dict]:
    """Flattens an SVG body into fill and stroke shapes with their style resolved."""
    root = ET.fromstring(f'<svg xmlns="http://www.w3.org/2000/svg">{body}</svg>')
    out: list[dict] = []

    def walk(el: ET.Element, inherited: dict, opacity: float) -> None:
        for child in el:
            tag = child.tag.removeprefix(SVG_NS)
            bad = set(child.attrib) - ALLOWED
            if bad:
                raise SystemExit(f"{where}: unsupported attribute {sorted(bad)} on <{tag}>")
            style = {**inherited, **{k: v for k, v in child.attrib.items() if k in INHERITED}}
            op = opacity * alpha(child.attrib.get("opacity"))
            if tag == "g":
                walk(child, style, op)
                continue
            d = geometry(tag, child.attrib, where)
            fill = style.get("fill", "currentColor")
            stroke = style.get("stroke", "none")
            for color in (fill, stroke):
                if color not in ("none", "currentColor", "black", "#000", "#000000"):
                    raise SystemExit(f"{where}: unsupported colour {color}")
            evenodd = style.get("fill-rule") == "evenodd"
            if fill != "none" and tag != "line":
                out.append({"kind": "fill", "d": d, "alpha": op * alpha(style.get("fill-opacity")), "evenodd": evenodd})
            if stroke != "none":
                cap = style.get("stroke-linecap", "butt")
                join = style.get("stroke-linejoin", "miter")
                if cap not in ("butt", "round") or join not in ("miter", "round"):
                    raise SystemExit(f"{where}: unsupported stroke cap or join {cap}/{join}")
                out.append(
                    {
                        "kind": "line",
                        "d": d,
                        "alpha": op * alpha(style.get("stroke-opacity")),
                        "width": float(style.get("stroke-width", 1)) * stroke_scale,
                        "round": cap == "round",
                        "roundJoin": join == "round",
                    }
                )

    walk(root, {}, 1.0)
    if not out:
        raise SystemExit(f"{where}: no shapes")
    return out


def kotlin_call(s: dict) -> str:
    a = "" if s["alpha"] == 1 else f", alpha = {fmt(s['alpha'])}f"
    if s["kind"] == "fill":
        return f'solid("{s["d"]}"{a}{", evenOdd = true" if s["evenodd"] else ""})'
    return f'line("{s["d"]}", {fmt(s["width"])}f{a}{", round = true" if s["round"] else ""}{", roundJoin = true" if s["roundJoin"] else ""})'


def svg_of(s: dict, color: str) -> str:
    if s["kind"] == "fill":
        rule = ' fill-rule="evenodd"' if s["evenodd"] else ""
        return f'<path d="{s["d"]}" fill="{color}" fill-opacity="{fmt(s["alpha"])}"{rule}/>'
    return (
        f'<path d="{s["d"]}" fill="none" stroke="{color}" stroke-opacity="{fmt(s["alpha"])}" stroke-width="{fmt(s["width"])}"'
        f' stroke-linecap="{"round" if s["round"] else "butt"}" stroke-linejoin="{"round" if s["roundJoin"] else "miter"}"/>'
    )


# Solar style per mapping style: outlines, solid media/call glyphs, two-tone selected states.
SOLAR_STYLE = {"linear": "linear", "bold": "bold", "duo": "bold-duotone"}


def main() -> None:
    data = json.loads(Path(sys.argv[1]).read_text())
    icons, aliases = data["icons"], data.get("aliases", {})
    lines = [HEADER.format(version=SOLAR_VERSION)]
    sheet: list[tuple[str, int, list[dict]]] = []
    for name, source, style, mirror in sorted(ICONS):
        where = f"{name} ({source})"
        if source.startswith("hand:"):
            viewport, body = HAND[source.removeprefix("hand:")][style]
            found = shapes(body, where, 1.0)
        else:
            viewport = 24
            key = f"{source}-{SOLAR_STYLE[style]}"
            key = aliases.get(key, {}).get("parent", key)
            if key not in icons:
                raise SystemExit(f"{where}: {key} not in icons.json")
            found = shapes(icons[key]["body"], where, LINEAR_STROKE / SOLAR_LINEAR_STROKE)
        args = [f'"{name}"']
        if viewport != 24:
            args.append(f"viewport = {viewport}f")
        if mirror:
            args.append("autoMirror = true")
        lines.append(f"    val {name}: ImageVector by lazy(PUBLICATION) {{\n        icon({', '.join(args)}) {{\n")
        lines.extend(f"            {kotlin_call(s)}\n" for s in found)
        lines.append("        }\n    }\n")
        sheet.append((name, viewport, found))
    lines.append(FOOTER)
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("".join(lines))
    print(f"wrote {len(ICONS)} icons to {OUT}")
    if len(sys.argv) > 2:
        write_preview(Path(sys.argv[2]), sheet)


def write_preview(path: Path, sheet: list[tuple[str, int, list[dict]]]) -> None:
    cols, cell, size = 8, 130, 72
    rows = -(-len(sheet) // cols)
    parts = [
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{cols * cell}" height="{rows * cell}">'
        f'<rect width="100%" height="100%" fill="#111114"/>'
    ]
    for i, (name, viewport, found) in enumerate(sheet):
        x, y = (i % cols) * cell + (cell - size) / 2, (i // cols) * cell + 14
        parts.append(f'<rect x="{x}" y="{y}" width="{size}" height="{size}" fill="none" stroke="#2a2a30" stroke-width="0.5"/>')
        parts.append(f'<g transform="translate({x} {y}) scale({size / viewport})">' + "".join(svg_of(s, "#ececf1") for s in found) + "</g>")
        parts.append(
            f'<text x="{(i % cols) * cell + cell / 2}" y="{y + size + 18}" fill="#8a8a94" font-size="11" '
            f'font-family="sans-serif" text-anchor="middle">{name}</text>'
        )
    parts.append("</svg>")
    path.write_text("".join(parts))
    print(f"wrote preview {path}")


if __name__ == "__main__":
    main()
