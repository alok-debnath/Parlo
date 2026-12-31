#!/usr/bin/env python3
"""Generates core/designsystem's ParloIcons.kt from the Solar icon set.

Parlo draws its icons with Solar by 480 Design (CC BY 4.0, https://www.figma.com/community/file/1166831539721848736),
read from the Iconify package @iconify-json/solar 1.2.18 (`icons.json`). Icons use the solid Bold style; line
glyphs that read better as strokes (chevrons, check, close, plus, search) use Linear with the stroke widened
from 1.5 to 1.75. Names ending in `Fill` are kept for selected states and use Bold too.
A few glyphs Solar lacks are drawn here (the keypad, voicemail) and WhatsApp comes from Phosphor (MIT,
phosphor-icons/core @ 2b75f3ad12b4, Fill weight). Every icon, whatever its source, is a small SVG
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

# Kotlin name, Solar icon name or "hand:<key>", style ("bold" or "linear"), mirror in right-to-left layouts.
ICONS = [
    ("AddressBook", "notebook", "bold", False),
    ("Archive", "archive-down-minimalistic", "bold", False),
    ("ArrowUp", "arrow-up", "linear", False),
    ("BellOff", "bell-off", "bold", False),
    ("Calendar", "calendar", "bold", False),
    ("ClockCircle", "clock-circle", "bold", False),
    ("Gallery", "gallery", "bold", False),
    ("Paperclip", "paperclip-2", "bold", False),
    ("Pin", "pin", "bold", False),
    ("Restore", "restart", "bold", True),
    ("ShieldWarning", "shield-warning", "bold", False),
    ("Unarchive", "archive-up-minimalistic", "bold", False),
    ("Upload", "upload-minimalistic", "bold", False),
    ("ArrowSquareOut", "square-arrow-right-up", "bold", True),
    ("ArrowsMerge", "git-merge", "bold", False),
    ("Backspace", "backspace", "bold", True),
    ("Bluetooth", "bluetooth", "bold", False),
    ("Bolt", "bolt", "bold", False),
    ("EmptyTrash", "trash-bin-minimalistic", "bold", False),
    ("Camera", "camera", "bold", False),
    ("CaretDown", "alt-arrow-down", "linear", False),
    ("CaretLeft", "alt-arrow-left", "linear", True),
    ("CaretUp", "alt-arrow-up", "linear", False),
    ("ChatCircleDots", "chat-round-dots", "bold", False),
    ("ChatCircleDotsFill", "chat-round-dots", "bold", False),
    ("Check", "check", "linear", False),
    ("CheckCircle", "check-circle", "bold", False),
    ("ClockCounterClockwise", "history", "bold", False),
    ("ClockCounterClockwiseFill", "history", "bold", False),
    ("Copy", "copy", "bold", False),
    ("DeviceMobile", "smartphone", "bold", False),
    ("DotsThreeVertical", "menu-dots-vertical", "bold", False),
    ("EnvelopeSimple", "letter", "bold", False),
    ("FunnelSimple", "filter", "bold", False),
    ("Headset", "headphones-round", "bold", False),
    ("Keypad", "hand:keypad", "bold", False),
    ("KeypadFill", "hand:keypad", "bold", False),
    ("Laptop", "laptop-minimalistic", "bold", False),
    ("ListBullets", "list", "bold", True),
    ("LockSimple", "lock", "bold", False),
    ("MagnifyingGlass", "magnifer", "linear", False),
    ("MagnifyingGlassMinus", "magnifer-zoom-out", "linear", False),
    ("Microphone", "microphone", "bold", False),
    ("MicrophoneSlash", "microphone-off", "bold", False),
    ("MinusCircle", "minus-circle", "bold", False),
    ("PlusCircle", "add-circle", "bold", False),
    ("PaperPlaneRightFill", "plain", "bold", True),
    ("Pause", "pause", "bold", False),
    ("PauseFill", "pause", "bold", False),
    ("PencilSimple", "pen", "bold", False),
    ("Phone", "phone-rounded", "bold", False),
    ("PhoneFill", "phone-rounded", "bold", False),
    ("PhoneDisconnect", "end-call-rounded", "bold", False),
    ("PhoneDisconnectFill", "end-call-rounded", "bold", False),
    ("PhoneTransfer", "monitor-smartphone", "bold", False),
    ("Play", "play", "bold", False),
    ("PlayFill", "play", "bold", False),
    ("Plus", "add", "linear", False),
    ("Prohibit", "forbidden", "bold", False),
    ("Record", "hand:record", "bold", False),
    ("Restart", "restart", "bold", False),
    ("Screencast", "screencast", "bold", False),
    ("ShareNetwork", "share", "bold", False),
    ("ShieldKeyhole", "shield-keyhole", "bold", False),
    ("SimCard", "sim-card", "bold", False),
    ("SpeakerHigh", "volume-loud", "bold", True),
    ("Star", "star", "bold", False),
    ("StarFill", "star", "bold", False),
    ("StopFill", "stop", "bold", False),
    ("TextSelection", "text-selection", "bold", False),
    ("Trash", "trash-bin-trash", "bold", False),
    ("TrayArrowDown", "download-minimalistic", "bold", False),
    ("TrayArrowUp", "upload-minimalistic", "bold", False),
    ("User", "user-rounded", "bold", False),
    ("UserFill", "user-rounded", "bold", False),
    ("UserPlus", "user-plus-rounded", "bold", False),
    ("UsersThree", "users-group-rounded", "bold", False),
    ("Voicemail", "hand:voicemail", "bold", False),
    ("WarningCircle", "danger-circle", "bold", False),
    ("Waveform", "soundwave", "bold", False),
    ("WhatsappLogoFill", "hand:whatsapp", "bold", False),
    ("WifiRouter", "wi-fi-router-minimalistic", "bold", False),
    ("X", "close", "linear", False),
]

SVG_NS = "{http://www.w3.org/2000/svg}"
WHATSAPP_FILL = "M152.58,145.23l23,11.48A24,24,0,0,1,152,176a72.08,72.08,0,0,1-72-72A24,24,0,0,1,99.29,80.46l11.48,23L101,118a8,8,0,0,0-.73,7.51,56.47,56.47,0,0,0,30.15,30.15A8,8,0,0,0,138,155ZM232,128A104,104,0,0,1,79.12,219.82L45.07,231.17a16,16,0,0,1-20.24-20.24l11.35-34.05A104,104,0,1,1,232,128Zm-40,24a8,8,0,0,0-4.42-7.16l-32-16a8,8,0,0,0-8,.5l-14.69,9.8a40.55,40.55,0,0,1-16-16l9.8-14.69a8,8,0,0,0,.5-8l-16-32A8,8,0,0,0,104,64a40,40,0,0,0-40,40,88.1,88.1,0,0,0,88,88A40,40,0,0,0,192,152Z"

# Drawings Solar doesn't have: key -> {style: (viewport, SVG body)}. Strokes here are final, not scaled.
HAND = {
    # A phone keypad: three rows of three round keys and the "0" key centred below.
    "keypad": {
        "bold": (
            24,
            '<g fill="currentColor">'
            + "".join(
                f'<circle cx="{x}" cy="{y}" r="2.05"/>'
                for y in (3.9, 9.3, 14.7)
                for x in (6.5, 12, 17.5)
            )
            + '<circle cx="12" cy="20.1" r="2.05"/></g>',
        ),
    },
    # A record button: a ring around a solid dot.
    "record": {
        "bold": (
            24,
            '<circle cx="12" cy="12" r="8.9" fill="none" stroke="currentColor" stroke-width="2.4"/>'
            '<circle cx="12" cy="12" r="4.6"/>',
        ),
    },
    # Two tape reels over a line.
    "voicemail": {
        "bold": (
            24,
            '<g fill="currentColor"><circle cx="6.5" cy="10.5" r="4.5"/><circle cx="17.5" cy="10.5" r="4.5"/></g>'
            '<path d="M6.5 17.5H17.5" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round"/>',
        ),
    },
    # Phosphor's WhatsApp logo (MIT), on its own 256 grid.
    "whatsapp": {
        "bold": (256, f'<path d="{WHATSAPP_FILL}"/>'),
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
 * Parlo's icons, from Solar: rounded, solid shapes drawn on one grid. Chevrons, check, close,
 * plus and search stay as lines. Names ending in `Fill` mark selected states. Each icon is built
 * once, the first time it is used.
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


# Solar style per mapping style: solid shapes, or lines for glyphs that read better as strokes.
SOLAR_STYLE = {"linear": "linear", "bold": "bold"}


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
