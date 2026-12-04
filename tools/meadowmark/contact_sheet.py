#!/usr/bin/env python3
"""Render Jewel Garden previews: each icon at 1x/2x/3x on cloud, sky, birch and night,
plus the desaturated inactive state. Needs cairosvg + Pillow (dev-only)."""
import io, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import cairosvg
from PIL import Image, ImageDraw, ImageEnhance
import jewel_garden as jg

BGS = [("cloud", "#F6FAFD"), ("sky", "#8CCBF4"), ("birch", "#EDE3D1"), ("night", "#1B2440")]

def png(ic, px):
    return Image.open(io.BytesIO(cairosvg.svg2png(bytestring=jg.svg_of(ic, px).encode(), output_width=px, output_height=px))).convert("RGBA")

def sheet(icons, out, scales=(24, 48, 72)):
    cell = 80
    W = 150 + cell * (len(scales) * len(BGS) + 1)
    H = 30 + cell * len(icons)
    im = Image.new("RGBA", (W, H), "#FFFFFF")
    d = ImageDraw.Draw(im)
    for r, ic in enumerate(icons):
        y = 30 + r * cell
        d.text((6, y + 32), ic.title, fill="#333")
        col = 0
        for bname, bg in BGS:
            for s in scales:
                x = 150 + col * cell
                d.rectangle([x, y, x + cell - 2, y + cell - 2], fill=bg)
                g = png(ic, s)
                im.alpha_composite(g, (x + (cell - s) // 2, y + (cell - s) // 2))
                if r == 0:
                    d.text((x + 4, 8), f"{bname}{s}", fill="#333")
                col += 1
        # inactive (desaturated, 0.78 alpha) on cloud @48
        x = 150 + col * cell
        d.rectangle([x, y, x + cell - 2, y + cell - 2], fill="#F6FAFD")
        g = png(ic, 48)
        a = g.split()[3]
        g = ImageEnhance.Color(g).enhance(0.55)
        g.putalpha(a.point(lambda v: int(v * 0.85)))
        im.alpha_composite(g, (x + 16, y + 16))
        if r == 0:
            d.text((x + 4, 8), "inactive", fill="#333")
    im.save(out)
    print(out)

if __name__ == "__main__":
    icons = [fn() for fn in jg.ICONS]
    out = os.path.join(jg.SVG_OUT)
    os.makedirs(out, exist_ok=True)
    sheet(icons[:9], os.path.join(out, "sheet-a.png"))
    sheet(icons[9:], os.path.join(out, "sheet-b.png"))
    # big review: each icon at 192 on cloud
    big = Image.new("RGBA", (6 * 200, 3 * 200), "#F6FAFD")
    for i, ic in enumerate(icons):
        big.alpha_composite(png(ic, 192), ((i % 6) * 200 + 4, (i // 6) * 200 + 4))
    big.save(os.path.join(out, "big.png")); print("big")
