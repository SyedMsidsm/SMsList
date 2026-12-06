"""Build the final Sms List "Tick M" logo kit.

Run:  python design/logo/build_logo.py
Writes SVG masters, colour variants, the lockup, Android adaptive-icon XML,
and logo-geometry.json (path data reused by the prototype and the animation).

The mark is stroke-based by design: one monoline weight with round caps/joins.
Strokes are kept (not expanded) so the same geometry drives the draw-on
animation and Android vector drawables, which support strokes natively.
"""
import json, math, pathlib

OUT = pathlib.Path(__file__).parent
# Black-and-white brand (Block 4). INK matches the app's primary colour; PAPER is its dark-mode primary.
INK, PAPER, WHITE, BLACK = '#111111', '#F2F2F2', '#FFFFFF', '#000000'

# ---------------------------------------------------------------- geometry
# 256 canvas. Cap height 112 (TOP..BOT). Tick peak rises 24 above cap height.
# Vertical centre is optical: bbox centre sits ~4 units above 128.
TOP, BOT, W = 80, 192, 22
r = (BOT - TOP) / 4 + 0.25          # 28.25: S bowls overshoot cap/base by 0.5 each (round forms)
SY_TOP, SY_MID, SY_BOT = TOP + r - 0.5, TOP + 2 * r - 0.5, BOT - r + 0.5
sx, mx = 66, 134.5                   # S centre x, M left-stem x (optically even margins)
VX, VY = mx + 32, BOT - 28           # M vertex = bottom of the check mark
PX, PY = mx + 84, TOP - 24           # tick peak = top of the right stem


def p(cx, cy, rad, deg):
    a = math.radians(deg)
    return f'{cx + rad * math.cos(a):.2f} {cy + rad * math.sin(a):.2f}'


def segments(w=W):
    """Four strokes in drawing order (also the animation order)."""
    s = (f'M {p(sx, SY_TOP, r, -35)} A {r:.2f} {r:.2f} 0 1 0 {sx} {SY_MID:.2f} '
         f'A {r:.2f} {r:.2f} 0 1 1 {p(sx, SY_BOT, r, 145)}')
    return {
        's': s,
        'm': f'M {mx} {BOT} L {mx} {TOP} L {VX} {VY}',
        'tick': f'M {VX} {VY} L {PX} {PY}',
        'stem': f'M {PX} {PY} L {PX} {BOT}',
    }


def paths_xml(colour, w=W, segs=None):
    segs = segs or segments(w)
    return ''.join(f'<path d="{d}"/>' for d in segs.values()).join(
        [f'<g fill="none" stroke="{colour}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round">', '</g>'])


def svg(body, title, vb='0 0 256 256'):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{vb}" role="img" aria-label="{title}">'
            f'<title>{title}</title>{body}</svg>\n')


def tile(bg, fg, title, w=W, scale=0.80, radius=56):
    """Mark on a rounded square (app icon / in-app brandmark). Mark scaled about the centre."""
    t = 128 * (1 - scale)
    return svg(f'<rect width="256" height="256" rx="{radius}" fill="{bg}"/>'
               f'<g transform="translate({t:.2f} {t:.2f}) scale({scale})">{paths_xml(fg, w)}</g>', title)

# ---------------------------------------------------------------- wordmark
# Monoline "Sms List" in the same construction: cap 100, x-height 72, stroke 17.
WC, WX, WS = 100, 72, 17


def wordmark(x0=0, base=0, list_only=False):
    """Return (path list, advance width). Baseline at `base`, letters start at x0.
    list_only=True draws just "List" (used under the mark, where SM already says "Sms")."""
    d, x = [], x0
    cap_top, x_top = base - WC, base - WX
    def s_letter(h, cx):
        rr = h / 4
        t, m, b = base - h + rr, base - h + 2 * rr, base - rr
        return (f'M {p(cx, t, rr, -35)} A {rr} {rr} 0 1 0 {cx} {m} '
                f'A {rr} {rr} 0 1 1 {p(cx, b, rr, 145)}')
    if not list_only:
      # S
      d.append(s_letter(WC, x + WC / 4)); x += WC / 2 + 22
      # m (two arches)
      a = 30
      d.append(f'M {x} {base} L {x} {x_top + a/2} A {a/2} {a/2} 0 0 1 {x+a} {x_top + a/2} L {x+a} {base} '
             f'M {x+a} {x_top + a/2} A {a/2} {a/2} 0 0 1 {x+2*a} {x_top + a/2} L {x+2*a} {base}'); x += 2 * a + 24
      # s
      d.append(s_letter(WX, x + WX / 4)); x += WX / 2 + 44
    # L
    d.append(f'M {x} {cap_top} L {x} {base} L {x+44} {base}'); x += 44 + 24
    # i
    d.append(f'M {x} {x_top} L {x} {base} M {x} {cap_top + 4} L {x} {cap_top + 4.01}'); x += 22
    # s
    d.append(s_letter(WX, x + WX / 4)); x += WX / 2 + 24
    # t
    d.append(f'M {x} {cap_top + 14} L {x} {base - 14} A 14 14 0 0 0 {x+14} {base} L {x+22} {base} '
             f'M {x-14} {x_top} L {x+26} {x_top}'); x += 26
    return d, x - x0


STACK_K = 0.55                                # stacked "List" scale: cap 55 ≈ 49 % of the mark's cap
STACK_GAP = 34                                # mark ink bottom -> wordmark cap top


def stacked_geometry():
    """Wordmark placement for the stacked lockup: (paths, translate_x, baseline_y, scale)."""
    wpaths, adv = wordmark(list_only=True)
    tx = 128 - adv * STACK_K / 2               # centre the wordmark under the mark (x=128)
    base = BOT + W / 2 + STACK_GAP + WC * STACK_K
    return wpaths, tx, base, STACK_K


def lockup_stacked(colour, title):
    """Mark on top, "List" centred underneath (reads SM / List)."""
    wpaths, tx, base, k = stacked_geometry()
    word = (f'<g transform="translate({tx:.2f} {base:.2f}) scale({k})" fill="none" stroke="{colour}" '
            f'stroke-width="{WS}" stroke-linecap="round" stroke-linejoin="round">'
            + ''.join(f'<path d="{q}"/>' for q in wpaths) + '</g>')
    bottom = base + WS * k / 2 + 24
    return svg(paths_xml(colour) + word, title, vb=f'0 20 256 {bottom - 20:.2f}')


def lockup(colour, title):
    """Horizontal lockup: symbol + wordmark. Wordmark cap = 56% of the mark's cap height."""
    sym = paths_xml(colour)
    k = 0.56 * 112 / WC                       # wordmark scale
    wpaths, adv = wordmark()
    gap = 40                                  # clear gap ≈ 1.8 × stroke
    sym_right = PX + W / 2                    # 229.5
    sym_left = sx - r - W / 2                 # ~26.75
    wx = sym_right + gap
    width = wx + adv * k + 28
    word = (f'<g transform="translate({wx:.2f} {BOT}) scale({k:.4f})" fill="none" stroke="{colour}" '
            f'stroke-width="{WS}" stroke-linecap="round" stroke-linejoin="round">'
            + ''.join(f'<path d="{q}"/>' for q in wpaths) + '</g>')
    return svg(sym + word, title, vb=f'{sym_left - 20:.2f} 0 {width - sym_left + 20:.2f} 256')

# ---------------------------------------------------------------- Android adaptive icon
# 108 dp canvas; keep the mark inside the 66 dp safe circle (Android masks the rest).


def android_vector(colour, scale):
    segs = segments()
    t = 54 - 128 * scale
    paths = ''.join(
        f'\n        <path android:pathData="{d}" android:strokeColor="{colour}" android:strokeWidth="{W}" '
        f'android:strokeLineCap="round" android:strokeLineJoin="round" android:fillColor="#00000000"/>'
        for d in segs.values())
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            '<!-- Generated by design/logo/build_logo.py. Sms List "Tick M" mark. -->\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:width="108dp" android:height="108dp"\n'
            '    android:viewportWidth="108" android:viewportHeight="108">\n'
            f'    <group android:translateX="{t:.3f}" android:translateY="{t:.3f}" '
            f'android:scaleX="{scale}" android:scaleY="{scale}">{paths}\n    </group>\n</vector>\n')


def main():
    (OUT / 'android').mkdir(exist_ok=True)
    files = {
        'sm-symbol.svg': svg(paths_xml(BLACK), 'Sms List'),
        'sm-symbol-small.svg': svg(paths_xml(BLACK, 26), 'Sms List (small sizes)'),
        'sm-symbol-white.svg': svg(paths_xml(WHITE, 20), 'Sms List'),   # reversed: thinned
        'sm-app-icon.svg': tile(INK, WHITE, 'Sms List app icon', w=20),
        'sm-app-icon-dark.svg': tile(PAPER, INK, 'Sms List app icon, dark mode', w=20),
        'sm-app-icon-small.svg': tile(INK, WHITE, 'Sms List favicon', w=26, scale=0.86),
        'sm-lockup.svg': lockup(BLACK, 'Sms List'),
        'sm-lockup-stacked.svg': lockup_stacked(BLACK, 'Sms List'),
        'sm-lockup-stacked-white.svg': lockup_stacked(WHITE, 'Sms List'),
        'sm-lockup-white.svg': lockup(WHITE, 'Sms List'),
    }
    for name, body in files.items():
        (OUT / name).write_text(body, encoding='utf-8')
    # The farthest ink (tick peak + round cap) is ~129 units from the mark centre; Android only guarantees a
    # 33 dp-radius safe circle, so scale 0.25 keeps every point inside it (mark ≈ 51 × 37 dp).
    (OUT / 'android' / 'ic_launcher_foreground.xml').write_text(android_vector('#FFFFFF', 0.25), encoding='utf-8')
    (OUT / 'android' / 'ic_launcher_monochrome.xml').write_text(android_vector('#FFFFFF', 0.25), encoding='utf-8')
    (OUT / 'android' / 'ic_launcher_background.xml').write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
        f'    <color name="ic_launcher_background">{INK}</color>\n</resources>\n', encoding='utf-8')
    (OUT / 'android' / 'ic_launcher.xml').write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <background android:drawable="@color/ic_launcher_background"/>\n'
        '    <foreground android:drawable="@drawable/ic_launcher_foreground"/>\n'
        '    <monochrome android:drawable="@drawable/ic_launcher_monochrome"/>\n'
        '</adaptive-icon>\n', encoding='utf-8')
    (OUT / 'logo-geometry.json').write_text(json.dumps(
        {'viewBox': '0 0 256 256', 'strokeWidth': W, 'order': list(segments()), 'paths': segments(),
         'wordmark': dict(zip(('paths', 'translateX', 'baseline', 'scale', 'strokeWidth'), (*stacked_geometry(), WS))),
         'colours': {'ink': INK, 'paper': PAPER}}, indent=2), encoding='utf-8')
    print('\n'.join(sorted(files)) + '\nandroid/*.xml\nlogo-geometry.json')


if __name__ == '__main__':
    main()
