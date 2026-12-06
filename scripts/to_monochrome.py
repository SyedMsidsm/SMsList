"""Convert the prototype's colours to black and white.

Every hex colour becomes a neutral grey with the same relative luminance (so contrast
ratios are unchanged). The blue accent family is mapped to near-black (light mode)
or near-white (dark mode) so primary actions stay the strongest element.
Usage: python scripts/to_monochrome.py design/design.css design/design.js design/motion.html
"""
import re, sys, pathlib

OVERRIDES = {
    # light-mode accent and its hover/pressed shades -> black
    '2f5bff': '111111', '284dc5': '000000', '254fd9': '000000', '254bcc': '000000',
    '244bbf': '000000', '3458c9': '000000', '2d51c8': '000000',
    # dark-mode accents -> near white
    'a4b9ff': 'f2f2f2', '9bb2ff': 'f2f2f2', '7c98ff': 'f2f2f2', 'bbcaff': 'e8e8e8', 'bacaff': 'e8e8e8',
}

def lin(c):
    c /= 255
    return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4

def srgb(y):
    v = 12.92 * y if y <= 0.0031308 else 1.055 * y ** (1 / 2.4) - 0.055
    return max(0, min(255, round(v * 255)))

def grey(hex6):
    r, g, b = (int(hex6[i:i + 2], 16) for i in (0, 2, 4))
    y = 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b)
    return f'{srgb(y):02x}' * 3

def convert(m):
    h = m.group(1)
    if len(h) in (3, 4):                      # #abc / #abcd shorthand
        base, alpha = ''.join(ch * 2 for ch in h[:3]), (h[3] * 2 if len(h) == 4 else '')
    else:                                     # #aabbcc / #aabbccdd
        base, alpha = h[:6], h[6:]
    base = base.lower()
    out = OVERRIDES.get(base) or grey(base)
    return '#' + out + alpha.lower()

HEX = re.compile(r'#([0-9a-fA-F]{8}|[0-9a-fA-F]{6}|[0-9a-fA-F]{4}|[0-9a-fA-F]{3})(?![0-9a-zA-Z_-])')

for name in sys.argv[1:]:
    p = pathlib.Path(name)
    s = p.read_text(encoding='utf-8')
    n = len(HEX.findall(s))
    p.write_text(HEX.sub(convert, s), encoding='utf-8')
    print(f'{name}: {n} colours converted')
