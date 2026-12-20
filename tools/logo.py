"""Disegna il logo isometrico di Quarto!: scacchiera 4x4 e pezzi ciascuno nella propria casella."""
import math
import sys
from PIL import Image, ImageDraw, ImageFilter

SS = 4                      # supersampling
SIZE = 1024 * SS
A = 118 * SS                # mezza larghezza di una casella in pixel
CX, CY = SIZE // 2, int(SIZE * 0.30)

ORANGE = dict(top=(240, 146, 74), left=(222, 122, 50), right=(187, 97, 34), hole=(120, 58, 18))
GREEN = dict(top=(34, 176, 124), left=(10, 142, 94), right=(3, 108, 71), hole=(1, 60, 40))
BOARD_TOP = (186, 191, 189)
BOARD_LINE = (150, 156, 154)
BOARD_LEFT = (124, 133, 134)
BOARD_RIGHT = (99, 108, 109)


def P(u, v, z=0.0):
    """Coordinate del mondo (u, v in caselle, z in caselle) -> schermo."""
    return (CX + (u - v) * A, CY + (u + v) * A / 2 - z * A * 1.05)


def lerp(c1, c2, t):
    return tuple(round(a + (b - a) * t) for a, b in zip(c1, c2))


img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
d = ImageDraw.Draw(img)

# ---- scacchiera
M, T = 0.22, 0.22   # bordo e spessore
lo, hi = -M, 4 + M
d.polygon([P(lo, hi), P(hi, hi), P(hi, hi, -T), P(lo, hi, -T)], fill=BOARD_LEFT)
d.polygon([P(hi, lo), P(hi, hi), P(hi, hi, -T), P(hi, lo, -T)], fill=BOARD_RIGHT)
d.polygon([P(lo, lo), P(hi, lo), P(hi, hi), P(lo, hi)], fill=BOARD_TOP)
d.polygon([P(0, 0), P(4, 0), P(4, 4), P(0, 4)], fill=BOARD_LINE)
g = 0.05
for i in range(4):
    for j in range(4):
        d.polygon([P(i + g, j + g), P(i + 1 - g, j + g), P(i + 1 - g, j + 1 - g), P(i + g, j + 1 - g)], fill=BOARD_TOP)

# ---- pezzi: (u, v, colore, grande, alto, rotondo, forato)
# Notazione della scacchiera: colonne 1-4 da sinistra a destra, righe a-d dal basso verso l'alto.
# Vista isometrica scelta perché nessun pezzo alto ne nasconda un altro: u = riga (a = 0), v = colonna - 1.
def cell(name):
    col, row = int(name[0]), name[1]
    return ord(row) - ord('a'), col - 1

# (casella, colore, alto, rotondo, forato)
spec = [
    ("2d", ORANGE, True, False, False),
    ("3c", GREEN, False, False, True),
    ("1b", ORANGE, True, True, False),
    ("2b", GREEN, False, True, False),
    ("3b", ORANGE, False, True, True),
    ("4b", GREEN, True, True, True),
    ("2a", GREEN, True, False, False),
]
pieces = [(*cell(c), col, True, tall, rnd, hol) for c, col, tall, rnd, hol in spec]

# ombre morbide
shadow = Image.new("L", (SIZE, SIZE), 0)
sd = ImageDraw.Draw(shadow)
for u, v, col, big, tall, rnd, hol in pieces:
    r = 0.31
    cu, cv = u + 0.5 + 0.10, v + 0.5 + 0.06
    pts = [P(cu + r * 1.15 * math.cos(t), cv + r * 1.15 * math.sin(t)) for t in [i * math.pi / 24 for i in range(48)]]
    sd.polygon(pts, fill=110)
shadow = shadow.filter(ImageFilter.GaussianBlur(14 * SS))
img.paste((40, 46, 48, 255), (0, 0), shadow.point(lambda x: int(x * 0.55)))
d = ImageDraw.Draw(img)


def ellipse_pts(cu, cv, z, r, n=96):
    return [P(cu + r * math.cos(t), cv + r * math.sin(t), z) for t in [i * 2 * math.pi / n for i in range(n)]]


def hole(cu, cv, z, r, col):
    pts = ellipse_pts(cu, cv, z, r)
    d.polygon(pts, fill=col["hole"])
    # parete interna illuminata nella metà lontana
    inner = ellipse_pts(cu + r * 0.18, cv + r * 0.18, z, r * 0.82)
    d.polygon(inner, fill=lerp(col["hole"], (0, 0, 0), 0.35))


def gradient_fill(mask, x0, x1, c_left, c_right):
    grad = Image.new("RGBA", (SIZE, SIZE))
    gd = ImageDraw.Draw(grad)
    for x in range(int(x0), int(x1) + 1):
        t = (x - x0) / max(1, x1 - x0)
        # luce da sinistra: chiaro -> scuro, con un leggero riflesso
        c = lerp(c_left, c_right, min(1, max(0, t)) ** 0.8)
        gd.line([(x, 0), (x, SIZE)], fill=c + (255,))
    img.paste(grad, (0, 0), mask)


for u, v, col, big, tall, rnd, hol in sorted(pieces, key=lambda p: (p[0] + p[1], p[0])):
    s = 0.62                           # lato / diametro nella casella (uguale per tutti)
    h = 0.95 if tall else 0.45         # altezza
    cu, cv = u + 0.5, v + 0.5
    r = s / 2
    if rnd:
        top = ellipse_pts(cu, cv, h, r)
        bottom = ellipse_pts(cu, cv, 0, r)
        xs = [p[0] for p in top]
        x0, x1 = min(xs), max(xs)
        mask = Image.new("L", (SIZE, SIZE), 0)
        md = ImageDraw.Draw(mask)
        md.polygon(bottom, fill=255)
        md.polygon(top, fill=255)
        yt, yb = P(cu, cv, h)[1], P(cu, cv, 0)[1]
        md.rectangle([x0, yt, x1, yb], fill=255)
        gradient_fill(mask, x0, x1, col["left"], col["right"])
        d.polygon(top, fill=col["top"])
        if hol:
            hole(cu, cv, h, r * 0.48, col)
    else:
        a0, a1, b0, b1 = cu - r, cu + r, cv - r, cv + r
        d.polygon([P(a0, b1, 0), P(a1, b1, 0), P(a1, b1, h), P(a0, b1, h)], fill=col["left"])
        d.polygon([P(a1, b0, 0), P(a1, b1, 0), P(a1, b1, h), P(a1, b0, h)], fill=col["right"])
        d.polygon([P(a0, b0, h), P(a1, b0, h), P(a1, b1, h), P(a0, b1, h)], fill=col["top"])
        if hol:
            hole(cu, cv, h, r * 0.48, col)

out = img.resize((SIZE // SS, SIZE // SS), Image.LANCZOS)
bbox = out.getbbox()
out = out.crop(bbox)
w, hgt = out.size
side = int(max(w, hgt) * 1.06)
canvas = Image.new("RGBA", (side, side), (0, 0, 0, 0))
canvas.paste(out, ((side - w) // 2, (side - hgt) // 2))
canvas.save(sys.argv[1])
print(canvas.size)
