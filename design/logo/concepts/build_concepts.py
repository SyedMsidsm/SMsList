"""Generate the three SM concept marks (black, monoline) on a 256 canvas."""
import math, pathlib
OUT = pathlib.Path(__file__).parent
W = 22  # stroke width

def svg(path, title, extra=''):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 256 256" role="img" aria-label="{title}">'
            f'<title>{title}</title><path d="{path}" fill="none" stroke="#000" stroke-width="{W}" '
            f'stroke-linecap="round" stroke-linejoin="round"/>{extra}</svg>\n')

def pt(cx, cy, r, deg):
    a = math.radians(deg); return f'{cx + r*math.cos(a):.2f} {cy + r*math.sin(a):.2f}'

# shared metrics: cap height 112, top 72, bottom 184
TOP, BOT = 72, 184
r = (BOT - TOP) / 4  # 28

# --- A: Tick-M ligature. S + an M whose second half is a rising check mark.
sx, mx = 70, 124
s_path = (f'M {pt(sx, TOP+r, r, -35)} A {r} {r} 0 1 0 {sx} {TOP+2*r} '
          f'A {r} {r} 0 1 1 {pt(sx, BOT-r, r, 145)}')
m_path = f'M {mx} {BOT+6} L {mx} {TOP+6} L {mx+32} {BOT-28} L {mx+84} {TOP-24} L {mx+84} {BOT+6}'
(OUT/'a-tick-m-v2.svg').write_text(svg(s_path + ' ' + m_path, 'SM concept A, Tick M'))

# --- B: One line. S and M written in a single continuous stroke joined along the baseline.
sx, mx = 72, 134
b_path = (f'M {pt(sx, TOP+r, r, -35)} A {r} {r} 0 1 0 {sx} {TOP+2*r} '
          f'A {r} {r} 0 0 1 {sx} {BOT} L {mx} {BOT} L {mx} {TOP} L {mx+39.26} {BOT-44} L {mx+78.52} {TOP} L {mx+78.52} {BOT}')
(OUT/'b-one-line-v2.svg').write_text(svg(b_path, 'SM concept B, One line'))

# --- C: Rows. S drawn as three list rows linked by round turns; m as two soft arches.
sx0, sx1 = 34, 96         # S row extent (centerlines)
t = (BOT - TOP) / 4       # turn radius 28
c_s = (f'M {sx1} {TOP} L {sx0+t} {TOP} A {t} {t} 0 0 0 {sx0+t} {TOP+2*t} '
       f'L {sx1-t} {TOP+2*t} A {t} {t} 0 0 1 {sx1-t} {BOT} L {sx0} {BOT}')
mx, aw = 128, 47          # m left stem, arch width
c_m = (f'M {mx} {BOT} L {mx} {TOP+aw/2} A {aw/2} {aw/2} 0 0 1 {mx+aw} {TOP+aw/2} L {mx+aw} {BOT} '
       f'M {mx+aw} {TOP+aw/2} A {aw/2} {aw/2} 0 0 1 {mx+2*aw} {TOP+aw/2} L {mx+2*aw} {BOT}')
(OUT/'c-rows-v2.svg').write_text(svg(c_s + ' ' + c_m, 'SM concept C, Rows'))
print('written')
