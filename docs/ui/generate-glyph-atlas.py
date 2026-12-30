"""Regenerate shared SUI Sans atlas using DejaVu Sans 2.37 and Pillow 13.
Usage: python docs/ui/generate-glyph-atlas.py REGULAR.ttf BOLD.ttf
Run only as a development step; game runtime uses the embedded PNG.
"""
import base64
import io
import math
import pathlib
import sys

from PIL import Image, ImageDraw, ImageFont

chars = sorted(set(list(range(32, 127)) + list(range(160, 384)) +
                   [0x2013, 0x2014, 0x2018, 0x2019, 0x201c, 0x201d, 0x2022,
                    0x2026, 0x2190, 0x2192, 0x2713, 0x25a1]))
cols, cell = 32, 24
rows = math.ceil(2 * len(chars) / cols)
img = Image.new("RGBA", (cols * cell, rows * cell), (255, 255, 255, 0))
draw = ImageDraw.Draw(img)
advances = []
for bold, path in enumerate(sys.argv[1:3]):
    font = ImageFont.truetype(path, 16)
    for i, cp in enumerate(chars):
        j = i + len(chars) * bold
        x, y = j % cols * cell, j // cols * cell
        draw.text((x + 2, y + 17), chr(cp), font=font, fill=(255, 255, 255, 255), anchor="ls")
        advances.append(max(1, round(font.getlength(chr(cp)))))
if len(advances) != 2 * len(chars):
    raise SystemExit("Provide regular and bold TTF paths")
buf = io.BytesIO()
img.save(buf, format="PNG", optimize=True)
encoded = base64.b64encode(buf.getvalue()).decode()
parts = [encoded[i:i+8000] for i in range(0, len(encoded), 8000)]
def array(values):
    return ",".join(map(str, values))
root = pathlib.Path(__file__).resolve().parents[2]
output = root / "common/src/main/java/com/saymuc/spotifymod/ui/typography/GlyphAtlasData.java"
output.write_text("""package com.saymuc.spotifymod.ui.typography;

/** Generated SUI Sans bitmap atlas from DejaVu Sans 2.37; see docs/ui/FONT-LICENSE.txt. */
final class GlyphAtlasData {
    static final int WIDTH=%d, HEIGHT=%d, CELL=%d, COLS=%d;
    static final int[] CODE_POINTS={%s};
    static final int[] ADVANCES={%s};
    static final String[] PNG={
%s
    };
    private GlyphAtlasData() {}
}
""" % (img.width, img.height, cell, cols, array(chars), array(advances),
       ",\n".join('        "' + chunk + '"' for chunk in parts)))
