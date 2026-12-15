#!/usr/bin/env python3
"""Converts a simple SVG (the launcher icon layers) to an Android VectorDrawable.

Supported: <path>, <rect>, <circle>, <ellipse> with fill (#rgb, #rrggbb or url(#gradient)), opacity and
fill-opacity; <linearGradient> and <radialGradient> in userSpaceOnUse units with <stop> colours and
stop-opacity. Anything else stops the script. Shapes become path data, gradients become `aapt:attr`
gradients in the same 108x108 viewport, opacity becomes fillAlpha.

    python3 -I tools/icons/svg_to_vector.py <in.svg> <out.xml>

The launcher icons' sources are tools/icons/launcher/<name>/{background,foreground,monochrome}.svg. Regenerate
every drawable (core/designsystem/src/main/res/drawable/ic_launcher_<name>_<layer>.xml) from the repository root:

    for n in echo cradle embrace fold echo-contacts cradle-contacts embrace-contacts fold-contacts \
      echo-messages cradle-messages embrace-messages fold-messages; do for l in background foreground monochrome; do
      python3 -I tools/icons/svg_to_vector.py tools/icons/launcher/$n/$l.svg \\
        core/designsystem/src/main/res/drawable/ic_launcher_${n//-/_}_$l.xml; done; done

Input outside the list above stops the script instead of being ignored.
"""

import sys
import xml.etree.ElementTree as ET

SVG = "{http://www.w3.org/2000/svg}"


def num(value):
    text = f"{float(value):.4f}".rstrip("0").rstrip(".")
    return text or "0"


def argb(color, opacity):
    color = color.lstrip("#")
    if len(color) == 3:
        color = "".join(c * 2 for c in color)
    alpha = round(float(opacity) * 255)
    return f"#{alpha:02X}{color.upper()}" if alpha != 255 else f"#{color.upper()}"


ALLOWED = {
    "svg": {"xmlns", "viewBox", "width", "height"},
    "path": {"d", "fill", "opacity", "fill-opacity"},
    "rect": {"x", "y", "width", "height", "fill", "opacity", "fill-opacity"},
    "circle": {"cx", "cy", "r", "fill", "opacity", "fill-opacity"},
    "ellipse": {"cx", "cy", "rx", "ry", "fill", "opacity", "fill-opacity"},
    "linearGradient": {"id", "gradientUnits", "x1", "y1", "x2", "y2"},
    "radialGradient": {"id", "gradientUnits", "cx", "cy", "r"},
    "stop": {"offset", "stop-color", "stop-opacity"},
    "defs": set(),
}


def check(el):
    """Stops on any element or attribute this converter does not translate."""
    tag = el.tag.removeprefix(SVG)
    if tag not in ALLOWED:
        raise SystemExit(f"unsupported element <{tag}>")
    for name in el.attrib:
        if name.removeprefix("{http://www.w3.org/2000/svg}") not in ALLOWED[tag]:
            raise SystemExit(f"unsupported attribute {name} on <{tag}>")
    for key in ("offset",):
        if key in el.attrib and el.get(key).endswith("%"):
            raise SystemExit("percent offsets are not supported")
    if el.get("fill", "").startswith(("rgb", "hsl")) or el.get("stop-color", "").startswith(("rgb", "hsl")):
        raise SystemExit("only #hex colours are supported")
    for child in el:
        check(child)


def shape_path(el):
    tag = el.tag.removeprefix(SVG)
    a = el.attrib
    if tag == "path":
        return a["d"]
    if tag == "rect":
        x, y, w, h = (float(a.get(k, 0)) for k in ("x", "y", "width", "height"))
        if "rx" in a or "ry" in a:
            raise SystemExit("rounded rect is not supported")
        return f"M{num(x)},{num(y)}h{num(w)}v{num(h)}h{num(-w)}z"
    if tag in ("circle", "ellipse"):
        cx, cy = float(a["cx"]), float(a["cy"])
        rx = float(a["r"]) if tag == "circle" else float(a["rx"])
        ry = rx if tag == "circle" else float(a["ry"])
        return (
            f"M{num(cx - rx)},{num(cy)}a{num(rx)},{num(ry)} 0 1 0 {num(2 * rx)},0"
            f"a{num(rx)},{num(ry)} 0 1 0 {num(-2 * rx)},0z"
        )
    raise SystemExit(f"unsupported element <{tag}>")


def gradient_xml(grad, indent):
    if grad.get("gradientUnits") != "userSpaceOnUse":
        raise SystemExit("only userSpaceOnUse gradients are supported")
    tag = grad.tag.removeprefix(SVG)
    a = grad.attrib
    if tag == "linearGradient":
        geometry = (
            f'android:type="linear" android:startX="{num(a["x1"])}" android:startY="{num(a["y1"])}" '
            f'android:endX="{num(a["x2"])}" android:endY="{num(a["y2"])}"'
        )
    elif tag == "radialGradient":
        geometry = (
            f'android:type="radial" android:centerX="{num(a["cx"])}" android:centerY="{num(a["cy"])}" '
            f'android:gradientRadius="{num(a["r"])}"'
        )
    else:
        raise SystemExit(f"unsupported gradient <{tag}>")
    pad = " " * indent
    lines = [f"{pad}<gradient {geometry}>"]
    for stop in grad.findall(f"{SVG}stop"):
        color = argb(stop.get("stop-color"), stop.get("stop-opacity", "1"))
        lines.append(f'{pad}    <item android:offset="{num(stop.get("offset"))}" android:color="{color}" />')
    lines.append(f"{pad}</gradient>")
    return "\n".join(lines)


def convert(svg_path):
    root = ET.parse(svg_path).getroot()
    check(root)
    view_w, view_h = root.get("viewBox").split()[2:]
    gradients = {g.get("id"): g for g in root.iter() if g.tag.endswith("Gradient")}
    out = [
        '<?xml version="1.0" encoding="utf-8"?>',
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
        '    xmlns:aapt="http://schemas.android.com/aapt"',
        f'    android:width="{num(root.get("width"))}dp"',
        f'    android:height="{num(root.get("height"))}dp"',
        f'    android:viewportWidth="{num(view_w)}"',
        f'    android:viewportHeight="{num(view_h)}">',
    ]
    for el in root:
        tag = el.tag.removeprefix(SVG)
        if tag == "defs":
            continue
        fill = el.get("fill", "#000")
        alpha = float(el.get("opacity", 1)) * float(el.get("fill-opacity", 1))
        alpha_attr = f'\n        android:fillAlpha="{num(alpha)}"' if alpha != 1 else ""
        data = shape_path(el)
        if fill.startswith("url(#"):
            grad = gradients[fill[5:-1]]
            out.append(f'    <path\n        android:pathData="{data}"{alpha_attr}>')
            out.append('        <aapt:attr name="android:fillColor">')
            out.append(gradient_xml(grad, 12))
            out.append("        </aapt:attr>")
            out.append("    </path>")
        else:
            out.append(
                f'    <path\n        android:fillColor="{argb(fill, 1)}"\n        android:pathData="{data}"{alpha_attr} />'
            )
    out.append("</vector>")
    return "\n".join(out) + "\n"


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit(__doc__)
    with open(sys.argv[2], "w") as f:
        f.write(convert(sys.argv[1]))
