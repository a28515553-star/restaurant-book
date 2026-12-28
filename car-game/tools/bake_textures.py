"""Bakes the tileable facade / ground textures (colour, normal, ORM) used by the game.
ORM channels: R = window mask (lit at night), G = roughness, B = metalness.
Run: python3 tools/bake_textures.py <folder with ez-tree assets>"""
import sys, os
import numpy as np
from PIL import Image, ImageDraw
OUT = os.path.join(os.path.dirname(__file__), '..', 'assets', 'tex')
rng = np.random.default_rng(7)

def noise(n, beta=2.0, sx=1.0, sy=1.0, lo=0, m=None):
    """tileable 1/f noise in 0..1; sx/sy stretch it"""
    m = m or n
    fy = np.fft.fftfreq(m)[:, None] * m * sy; fx = np.fft.fftfreq(n)[None, :] * n * sx
    f = np.hypot(fx, fy); f[0, 0] = 1
    a = f ** (-beta / 2); a[f < lo] = 0; a[0, 0] = 0
    z = np.fft.ifft2(np.fft.fft2(rng.standard_normal((m, n))) * a).real
    return np.clip((z - z.mean()) / (z.std() * 5) + .5, 0, 1)

def blur(a, s, sy=None):
    sy = s if sy is None else sy
    fy = np.fft.fftfreq(a.shape[0])[:, None]; fx = np.fft.fftfreq(a.shape[1])[None, :]
    return np.fft.ifft2(np.fft.fft2(a) * np.exp(-2 * np.pi ** 2 * (fx ** 2 * s * s + fy ** 2 * sy * sy))).real

class Sheet:
    def __init__(s, w=2048, h=2048):
        s.w, s.h = w, h
        s.c = np.zeros((h, w, 3)); s.z = np.zeros((h, w)); s.r = np.full((h, w), .9); s.m = np.zeros((h, w)); s.win = np.zeros((h, w))
    def rect(s, x0, y0, x1, y1, col=None, z=None, r=None, m=None, win=None, add=None):
        q = (slice(max(0, int(y0)), max(0, int(y1))), slice(max(0, int(x0)), max(0, int(x1))))
        if col is not None: s.c[q] = col
        if z is not None: s.z[q] = z
        if add is not None: s.z[q] += add
        if r is not None: s.r[q] = r
        if m is not None: s.m[q] = m
        if win is not None: s.win[q] = win
        return q
    def save(s, name, strength=2.0, ao=.55, out=1024, q=84, orm=True):
        # cavity shading: what lies below its blurred surroundings is darker, more so under ledges
        up = np.roll(blur(s.z, 10, 14), 16, 0)
        cav = np.clip(np.maximum(blur(s.z, 9), up) - s.z, 0, None)
        c = s.c * (1 - ao * (1 - np.exp(-cav * .13)))[..., None]
        gx = (np.roll(s.z, -1, 1) - np.roll(s.z, 1, 1)) * strength * .12; gy = (np.roll(s.z, -1, 0) - np.roll(s.z, 1, 0)) * strength * .12
        n = np.stack([-gx, gy, np.ones_like(gx)], -1); n /= np.linalg.norm(n, axis=-1, keepdims=True)
        def sv(a, tag, qq):
            im = Image.fromarray((np.clip(a, 0, 1) * 255).astype('uint8')); im = im.resize((out, int(out * s.h / s.w)), Image.LANCZOS)
            im.save(f'{OUT}/{name}_{tag}.webp', quality=qq, method=6)
        sv(c, 'c', q); sv(n * .5 + .5, 'n', 88)
        if orm: sv(np.stack([s.win, s.r, s.m], -1), 'o', 82)

H = lambda h: np.array([int(h[i:i + 2], 16) / 255 for i in (1, 3, 5)])

def glazing(s, x0, y0, x1, y1, z, curtain=None, tint='#1d262b', mullions=(1, 0), frame='#e9e6df', fw=9, fm=.0):
    """a window: recessed frame, dark glass with a room behind it, maybe a curtain"""
    x0, y0, x1, y1 = map(int, (x0, y0, x1, y1)); w, h = x1 - x0, y1 - y0
    s.rect(x0, y0, x1, y1, H(frame), z + 3, .5, fm)
    gx0, gy0, gx1, gy1 = x0 + fw, y0 + fw, x1 - fw, y1 - fw
    gh, gw = gy1 - gy0, gx1 - gx0
    g = np.ones((gh, gw, 3)) * H(tint)
    yy = np.linspace(0, 1, gh)[:, None, None]; g = g * (1.25 - .55 * yy) + .05 * (1 - yy)
    g += (np.linspace(0, 1, gw)[None, :, None] - .5) * .03
    if curtain is not None:
        col, side = curtain; xs = np.arange(gw)
        fold = .72 + .16 * np.sin(xs / 5.5 + rng.random() * 9) + .08 * np.sin(xs / 2.3)
        cover = {'l': xs < gw * .38, 'r': xs > gw * .62, 'b': (xs < gw * .27) | (xs > gw * .73), 'f': xs >= 0}[side]
        cc = (H(col) * .75)[None, None, :] * fold[None, :, None] * (1 - .25 * yy)
        g = np.where(cover[None, :, None], g * .3 + cc * .7, g)
    q = s.rect(gx0, gy0, gx1, gy1, None, z, .07, .35, 1); s.c[q] = g
    a, b = mullions
    for i in range(1, a + 1): xm = gx0 + gw * i // (a + 1); s.rect(xm - fw // 2, gy0, xm + fw // 2, gy1, H(frame), z + 3, .5, fm, 0)
    for i in range(1, b + 1): ym = gy0 + gh * i // (b + 1); s.rect(gx0, ym - fw // 2, gx1, ym + fw // 2, H(frame), z + 3, .5, fm, 0)

def shutter(s, x0, y0, x1, y1, col, z):
    x0, y0, x1, y1 = map(int, (x0, y0, x1, y1))
    s.rect(x0, y0, x1, y1, H(col), z + 5, .75, 0, 0)
    for y in range(y0 + 10, y1 - 12, 9):
        s.rect(x0 + 8, y, x1 - 8, y + 6, H(col) * .82, z + 2); s.rect(x0 + 8, y, x1 - 8, y + 2, H(col) * 1.08, z + 5)

def wall(s, base, grain=.05, blotch=.10, rough=.92, zn=1.2):
    n = s.w; big = noise(n, 2.6, m=s.h); fine = noise(n, .7, m=s.h)
    s.c[:] = H(base) * (1 + (big - .5) * blotch * 4 + (fine - .5) * grain * 4)[..., None]
    s.z += (fine - .5) * zn * 2; s.r[:] = rough - (fine - .5) * .1

def grime(s, amt=.35, sills=()):
    """rain streaks running down below sills and slab edges"""
    st = noise(s.w, 1.6, 1, 14, m=s.h); st = np.clip((st - .5) * 3.2, 0, 1)
    mask = np.zeros((s.h, s.w))
    for x0, x1, y, l in sills:
        l = int(l); y = int(y); f = np.exp(-np.arange(l) / (l * .4))[:, None]
        idx = (np.arange(y, y + l) % s.h); mask[np.ix_(idx, np.arange(max(0, int(x0)), min(s.w, int(x1))))] += f
    k = np.clip(st * np.clip(mask, 0, 1) * amt * 2.2 + (noise(s.w, 2.2, m=s.h) - .52).clip(0) * amt * .9, 0, .75) * (1 - s.win)
    s.c = s.c * (1 - k[..., None]) + s.c * H('#5a4a38') * k[..., None]

CUR = ['#d9c9a8', '#b9c4c9', '#a8544a', '#e8e4da', '#6f7f63', '#c9a35e']
B = 512  # one bay / one floor in pixels (4x4 per sheet)

def f_plaster():
    s = Sheet(); wall(s, '#cdb48d'); sills = []
    for j in range(4):
        y = j * B; s.rect(0, y + B - 30, s.w, y + B, H('#b79c74'), 5, .9); sills.append((0, s.w, y + B - 2, 190))
        for i in range(4):
            x = i * B; k = rng.integers(0, 9)
            if i % 2 == 0:
                s.rect(x + 138, y + 96, x + 374, y + 384, H('#a98f69'), 6); sills.append((x + 128, x + 384, y + 396, 130))
                glazing(s, x + 156, y + 114, x + 356, y + 368, -26, (CUR[k % 6], 'lrbf'[k % 4]) if k < 7 else None, frame='#6b4a2e', mullions=(1, 1))
                op = rng.random()
                if op < .45: shutter(s, x + 156, y + 114, x + 256, y + 368, '#6e5a3c', -8)
                if op < .3 or op > .82: shutter(s, x + 256, y + 114, x + 356, y + 368, '#6e5a3c', -8)
                s.rect(x + 126, y + 384, x + 386, y + 400, H('#d8c6a4'), 16)
            else:
                s.rect(x + 100, y + 70, x + 412, y + B - 30, H('#a98f69'), 6)
                glazing(s, x + 118, y + 88, x + 394, y + B - 30, -30, (CUR[k % 6], 'lrbf'[k % 4]) if k < 7 else None, frame='#5d4229', mullions=(2, 0))
    grime(s, .42, sills); s.save('plaster')

def f_brick():
    s = Sheet(); bh, bw = 16, 44; jt = noise(2048, 1.2)
    yy, xx = np.mgrid[0:2048, 0:2048]; bw = 2048 / 46
    row = yy // bh; off = (row % 2) * bw / 2; bx = ((xx + off) // bw).astype(int) % 46
    tone = rng.random((128, 46))[row, bx]; hue = rng.random((128, 46))[row, bx]
    mort = ((yy % bh) < 2.4) | (((xx + off) % bw) < 2.6)
    c = H('#96472f') * (.72 + .5 * tone)[..., None]; c = c * (1 - .25 * hue[..., None]) + H('#b8764f') * .25 * hue[..., None]
    c *= (.86 + .3 * jt)[..., None]; s.c = np.where(mort[..., None], H('#a99c89') * (.8 + .3 * jt)[..., None], c); s.z = np.where(mort, -2.5, tone * 1.2 + jt)
    n = noise(2048, 1.4); sills = []
    for i in range(4):
        for j in range(4):
            x, y, k = i * B, j * B, rng.integers(0, 9)
            q = s.rect(x, y + B - 48, x + B, y + B, None, 9, .95); s.c[q] = H('#a39a8c') * (.75 + .5 * n[q])[..., None]
            q = s.rect(x - 24, y, x + 24, y + B, None, 9, .95); s.c[q] = H('#a39a8c') * (.75 + .5 * n[q])[..., None]
            if i == 0: q = s.rect(2048 - 24, y, 2048, y + B, None, 9, .95); s.c[q] = H('#a39a8c') * (.75 + .5 * n[q])[..., None]
            sills.append((x, x + B, y + B, 170))
            if i % 2: glazing(s, x + 110, y + 84, x + 402, y + B - 48, -28, (CUR[k % 6], 'lrbf'[k % 4]) if k < 6 else None, mullions=(2, 0), frame='#c9c9c6', fm=.4)
            else:
                glazing(s, x + 150, y + 130, x + 370, y + 360, -28, (CUR[k % 6], 'lrbf'[k % 4]) if k < 6 else None, mullions=(1, 0), frame='#c9c9c6', fm=.4)
                s.rect(x + 134, y + 360, x + 386, y + 378, H('#b3aa9b'), 14); sills.append((x + 134, x + 386, y + 376, 110))
    grime(s, .38, sills); s.save('brick')

def f_stone():
    s = Sheet(); wall(s, '#d6c8ab', .04, .09)
    for y in range(0, 2048, 64):
        s.rect(0, y, 2048, y + 4, H('#a8987a'), -5)
        o = 64 if (y // 64) % 2 else 0
        for x in range(o, 2048, 128): s.rect(x, y, x + 4, y + 64, H('#a8987a'), -5)
        for x in range(o, 2048, 128): s.c[y + 4:y + 64, x + 4:x + 128] *= .9 + .16 * rng.random()
    sills = []; im = lambda: Image.new('L', (2048, 2048), 0)
    for j in range(4):
        y = j * B; s.rect(0, y + B - 26, 2048, y + B, H('#dccfb4'), 18); s.rect(0, y + B - 40, 2048, y + B - 26, H('#cbbd9f'), 9); sills.append((0, 2048, y + B, 170))
        for i in range(4):
            x, k = i * B, rng.integers(0, 9); cx = x + 256
            arch = im(); d = ImageDraw.Draw(arch); d.rectangle([cx - 122, y + 168, cx + 122, y + 430], fill=255); d.pieslice([cx - 122, y + 46, cx + 122, y + 290], 180, 360, fill=255)
            a = np.asarray(arch) > 0; s.c[a] = H('#e3d8c0'); s.z[a] = 14
            glazing(s, cx - 92, y + 76, cx + 92, y + 424, -30, (CUR[k % 6], 'lrbf'[k % 4]) if k < 7 else None, mullions=(1, 2), frame='#3f4a3e', fw=10)
            inner = im(); d = ImageDraw.Draw(inner); d.rectangle([cx - 92, y + 168, cx + 92, y + 424], fill=255); d.pieslice([cx - 92, y + 76, cx + 92, y + 260], 180, 360, fill=255)
            cut = np.zeros_like(a); cut[y + 76:y + 168, cx - 92:cx + 92] = True; cut &= ~(np.asarray(inner) > 0)
            s.c[cut] = H('#e3d8c0'); s.z[cut] = 14; s.win[cut] = 0; s.r[cut] = .9; s.m[cut] = 0
            s.rect(cx - 16, y + 40, cx + 16, y + 80, H('#efe5cf'), 26)
            s.rect(cx - 140, y + 430, cx + 140, y + 448, H('#e6dbc3'), 26); sills.append((cx - 140, cx + 140, y + 446, 90))
            for e in (-1, 1): s.rect(cx + e * 200 - 26, y + 20, cx + e * 200 + 26, y + B - 40, H('#dccfb4'), 11); s.rect(cx + e * 200 - 34, y + 14, cx + e * 200 + 34, y + 44, H('#e6dbc3'), 18)
    grime(s, .34, sills); s.save('stone')

def f_glass():
    s = Sheet(); wall(s, '#8b9298', .01, .02, .35)
    refl = noise(2048, 2.8); s.m[:] = .8
    for i in range(8):
        for j in range(8):
            x, y = i * 256, j * 256; sp = j % 2 == 1; t = .85 + .3 * rng.random()
            yy = np.linspace(0, 1, 244)[:, None]; tilt = (rng.random(2) - .5) * 5
            col = H('#23475a') * t if not sp else H('#2c3f4a') * t
            q = s.rect(x + 6, y + 6, x + 250, y + 250, None, None, .05 if not sp else .16, .85, 0 if sp else 1)
            s.c[q] = col * (1.25 - .5 * yy)[..., None] * (.75 + .5 * refl[q])[..., None]
            s.z[q] = -5 + (np.linspace(-1, 1, 244)[:, None] * tilt[0] + np.linspace(-1, 1, 244)[None, :] * tilt[1]) + (refl[q] - .5) * 9
            if not sp and rng.random() < .4: # blinds
                h = int(60 + 150 * rng.random()); q = s.rect(x + 10, y + 10, x + 246, y + h, None); s.c[q] = s.c[q] * .5 + .22 + .04 * (np.arange(h - 10) % 10 < 5)[:, None, None]
    s.save('glass', 1.1, .3)

def f_office():
    s = Sheet(); wall(s, '#b5b1a8', .04, .07); sills = []
    for j in range(4):
        y = j * B
        for i in range(4):
            x = i * B; s.rect(x, y, x + 5, y + B, H('#6f6b64'), -6)
            for h in range(2):
                k = rng.integers(0, 9); glazing(s, x + 12 + h * 248, y + 130, x + 256 + h * 246, y + 400, -34, ('#c9ccc8', 'f') if k < 3 else None, mullions=(0, 0), frame='#3b3f42', fw=8, fm=.6)
        s.rect(0, y + 110, 2048, y + 128, H('#c6c2b8'), 22); s.rect(0, y + 402, 2048, y + 416, H('#c6c2b8'), 16); s.rect(0, y + 506, 2048, y + 512, H('#6f6b64'), -6); sills.append((0, 2048, y + 416, 120))
    grime(s, .36, sills); s.save('office')

def f_modern():
    s = Sheet(); wall(s, '#dedbd4', .02, .04, .8, .6); sills = []
    for j in range(4):
        y = j * B; s.rect(0, y + B - 22, 2048, y + B, H('#85868a'), 7, .6)
        for i in range(4):
            x, k = i * B, rng.integers(0, 9)
            if i % 2: glazing(s, x + 34, y + 60, x + 478, y + B - 22, -34, (CUR[k % 6], 'lrbf'[k % 4]) if k < 7 else None, mullions=(2, 0), frame='#2b2d30', fw=9, fm=.5)
            else:
                g = noise(512, 1.6, 12, 1)
                for p in range(8):
                    q = s.rect(x + 20 + p * 24, y, x + 42 + p * 24, y + B - 22, None, 5, .6); s.c[q] = H('#8a5a34') * (.7 + .6 * g[:B - 22, p * 24:p * 24 + 22])[..., None] * (.9 + .2 * rng.random())
                glazing(s, x + 250, y + 120, x + 470, y + 380, -34, (CUR[k % 6], 'lrbf'[k % 4]) if k < 7 else None, mullions=(0, 0), frame='#2b2d30', fw=9, fm=.5); sills.append((x + 240, x + 480, y + 380, 120))
    grime(s, .2, sills); s.save('modern')

def f_shops():
    s = Sheet(4096, 1024); wall(s, '#8f8a82', .04, .06)
    GOODS = ['#c2452d', '#e0a526', '#3d7a4a', '#2e5f8a', '#efe9dc', '#7b3f6b', '#d8743a', '#8fb7c4']
    for i in range(4):
        x = i * 1024; s.rect(x, 0, x + 1024, 190, H('#3a3b3d'), 14, .6); s.rect(x, 190, x + 44, 1024, H('#a79f92'), 14); s.rect(x + 980, 190, x + 1024, 1024, H('#a79f92'), 14)
        s.rect(x + 44, 940, x + 980, 1024, H('#6e6a66'), 2, .5)
        if i == 3: # roller shutter, down
            for y in range(196, 1016, 20): s.rect(x + 50, y, x + 974, y + 14, H('#8d9498') * (.9 + .1 * rng.random()), 6, .5, .7); s.rect(x + 50, y + 14, x + 974, y + 20, H('#5d6366'), 0, .6, .7)
            s.rect(x + 480, 940, x + 545, 965, H('#333333'), 10); continue
        for a, b in ((50, 640), (650, 974)):
            q = s.rect(x + a, 200, x + b, 1016 if a > 600 else 940, H('#17191b'), -30, .06, .3, 1)
            hh, ww = s.c[q].shape[:2]; light = np.linspace(1.15, .55, hh)[:, None, None]
            s.c[q] = H(['#5d4c38', '#54585a', '#6a4a3a'][i]) * light
        for sh in range(5):
            y1 = 330 + sh * 130; xx = x + 66
            while xx < x + 610:
                w = rng.integers(16, 44); h = rng.integers(40, 98); c = H(GOODS[rng.integers(0, 8)]) * (.55 + .35 * rng.random())
                s.rect(xx, y1 - h, xx + w, y1, c); s.rect(xx + 2, y1 - h * .7, xx + w - 2, y1 - h * .4, np.clip(c * 1.5, 0, 1)); xx += w + rng.integers(2, 12)
            s.rect(x + 56, y1, x + 634, y1 + 8, H('#c9b79a') * .7)
        for a, b in ((50, 640), (650, 974)):
            for e in (a, b - 12): s.rect(x + e, 200, x + e + 12, 1016 if a > 600 else 940, H('#c3c6c8'), -12, .3, .8, 0)
            s.rect(x + a, 200, x + b, 214, H('#c3c6c8'), -12, .3, .8, 0)
        s.rect(x + 806, 214, x + 818, 1016, H('#c3c6c8'), -12, .3, .8, 0); s.rect(x + 780, 600, x + 792, 720, H('#e2e4e6'), 0, .2, .9, 0); s.rect(x + 832, 600, x + 844, 720, H('#e2e4e6'), 0, .2, .9, 0)
    s.save('shops', out=2048, q=80)

def f_asphalt():
    s = Sheet(); a = noise(2048, .35); b = noise(2048, 1.0); big = noise(2048, 2.4)
    v = .235 + (a - .5) * .30 + (b - .5) * .10 + (big - .5) * .13
    s.c = v[..., None] * np.array([1.0, .985, .96]); s.z = (a - .5) * 10 + (b - .5) * 4; s.r = .86 + (a - .5) * .25 - (big - .5) * .25
    im = Image.new('L', (2048, 2048), 0); d = ImageDraw.Draw(im)
    for _ in range(7):  # hairline cracks, some sealed with tar
        x, y = rng.random(2) * 2048; ang = rng.random() * 6.28; pts = []
        for _ in range(60): pts.append((x, y)); ang += rng.normal() * .35; x += np.cos(ang) * 16; y += np.sin(ang) * 16
        w = int(rng.integers(2, 9))
        for ox in (-2048, 0, 2048):
            for oy in (-2048, 0, 2048): d.line([(p[0] + ox, p[1] + oy) for p in pts], fill=255, width=w)
    c = blur(np.asarray(im) / 255., 1.2).clip(0, 1); s.c *= (1 - .55 * c)[..., None]; s.z -= c * 5
    s.save('asphalt', 1.0, .25, q=80)

def f_paver():
    s = Sheet(1024, 1024); n = noise(1024, 1.0); big = noise(1024, 2.4)
    for j in range(16):
        for i in range(8):
            x = i * 128 + (64 if j % 2 else 0); t = .85 + .25 * rng.random(); col = H('#a8a198' if rng.random() < .8 else '#9a7f70') * t
            for ox in (0, -1024): s.rect(x + ox + 3, j * 64 + 3, x + ox + 125, j * 64 + 61, col, 5 + rng.random() * 2)
    gap = s.z == 0; s.c[gap] = H('#5f584f'); s.c *= (.72 + .4 * n + .25 * (big - .3))[..., None]; s.z += n * 3; s.r = .85 + (n - .5) * .2
    s.save('paver', 1.4, .3, q=80)

def f_roof():
    s = Sheet(1024, 1024); wall(s, '#a59c8d', .07, .16); grime(s, .24); s.save('roof', 1.2, .2, out=512, orm=False)

def f_water():
    z = noise(512, 2.0, lo=3) * 40; gx = np.roll(z, -1, 1) - np.roll(z, 1, 1); gy = np.roll(z, -1, 0) - np.roll(z, 1, 0)
    n = np.stack([-gx, gy, np.ones_like(gx)], -1); n /= np.linalg.norm(n, axis=-1, keepdims=True)
    Image.fromarray(((n * .5 + .5) * 255).astype('uint8')).save(f'{OUT}/water_n.webp', quality=90)

def f_worn():
    a = noise(512, 1.1); w = np.clip((a - .33) * 6, 0, 1); im = np.concatenate([np.ones((512, 512, 3)) * .93, (w * .9)[..., None]], -1)
    Image.fromarray((im * 255).astype('uint8')).save(f'{OUT}/worn.webp', quality=80)

def f_palm():
    im = Image.new('RGBA', (512, 2048), (74, 92, 44, 0)); d = ImageDraw.Draw(im)
    for k in range(150):
        y = 1990 - k * 12.6; t = k / 150; L = 235 * np.sin(np.pi * min(1, .16 + t * .86)) ** .6
        for e in (-1, 1):
            sh = .75 + .4 * rng.random(); c = (int(78 * sh), int(98 * sh), int(42 * sh), 255); up = 70 + 60 * t + rng.normal() * 12
            d.polygon([(256, y), (256, y - 13), (256 + e * L * .6, y - up * .62 - 10), (256 + e * L, y - up), (256 + e * L * .55, y - up * .5 + 7)], fill=c)
    d.line([(256, 2048), (256, 60)], fill=(132, 122, 70, 255), width=9)
    im.resize((256, 1024), Image.LANCZOS).save(f'{OUT}/palm.webp', quality=86)

def from_eztree(src):
    def g(p, o, w, q=82):
        im = Image.open(p); im = im.convert('RGBA' if 'leaves' in p else 'RGB'); im.resize((w, int(w * im.height / im.width)), Image.LANCZOS).save(f'{OUT}/{o}.webp', quality=q)
    g(f'{src}/lib/assets/leaves/ash_color.png', 'leaf_ash', 512); g(f'{src}/lib/assets/leaves/oak_color.png', 'leaf_oak', 512)
    g(f'{src}/lib/assets/bark/oak_color_1k.jpg', 'bark', 512); g(f'{src}/app/public/grass.jpg', 'grass', 1024)

if __name__ == '__main__':
    only = sys.argv[2:]
    for f in (f_plaster, f_brick, f_stone, f_glass, f_office, f_modern, f_shops, f_asphalt, f_paver, f_roof, f_water, f_worn, f_palm):
        if not only or f.__name__ in only: f(); print(f.__name__)
    from_eztree(sys.argv[1])
