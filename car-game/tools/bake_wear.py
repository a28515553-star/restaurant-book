"""Bakes the wear every car and lamp post shares. wear.webp: R scratches, G rust, B dust and grime. wear_n.webp: their relief. rust_c.webp: the rust itself.
Run: python3 tools/bake_wear.py"""
import os, importlib.util
import numpy as np
from PIL import Image, ImageDraw
here = os.path.dirname(os.path.abspath(__file__)); src = open(os.path.join(here, 'bake_textures.py')).read(); ns = {'__file__': os.path.join(here, 'bake_textures.py')}
exec(src[:src.index('class Sheet')], ns); noise, blur, OUT = ns['noise'], ns['blur'], ns['OUT']; N = 1024; rng = np.random.default_rng(11)
# scratches: long hairlines, short key marks and scuffed patches, wrapped at the edges
im = Image.new('L', (N * 3, N * 3)); d = ImageDraw.Draw(im)
for i in range(330):
    x, y = rng.uniform(N, 2 * N, 2); big = rng.random() < .16; L = rng.uniform(120, 520) if big else rng.uniform(12, 90); a = rng.normal(0, .5) if rng.random() < .75 else rng.uniform(0, 6.3); b = a + rng.normal(0, .12); v = int(rng.uniform(90, 255)); w = 2 if big and rng.random() < .5 else 1
    P = [(x, y)]
    for k in range(10): t = k / 9; q = a * (1 - t) + b * t; P.append((P[-1][0] + np.cos(q) * L / 10, P[-1][1] + np.sin(q) * L / 10))
    for ox in (-N, 0, N):
        for oy in (-N, 0, N): d.line([(p + ox, r + oy) for p, r in P], fill=v, width=w)
s = np.asarray(im, float)[N:2 * N, N:2 * N] / 255
scuff = np.clip(noise(N, 1.6, 6, .8) * 2.6 - 1.55, 0, 1) * np.clip(noise(N, 2.4) * 3 - 1.7, 0, 1); s = np.clip(np.maximum(blur(s, .7) * 1.5, scuff), 0, 1)
# rust: cells that eat outward, with a frayed edge and runs below
base = noise(N, 2.7); fine = noise(N, 1.5); g = np.clip(base * .72 + fine * .28, 0, 1); run = g.copy()
for k in range(1, 46): run = np.maximum(run, np.roll(g, k * 2, 0) - k * .006 - .05 * noise(N, 1.2, .5, 8) * (k > 1) if k % 9 == 0 else run)
r = np.argsort(np.argsort(run.ravel())).reshape(N, N) / N ** 2  # even spread: the shader picks how much of it shows
dust = np.clip(noise(N, 2.2) * .7 + noise(N, 1.1) * .3, 0, 1)
def sv(a, n, q): Image.fromarray((np.clip(a, 0, 1) * 255).astype('uint8')).resize((512, 512), Image.LANCZOS).save(f'{OUT}/{n}.webp', quality=q, method=6)
sv(np.stack([s, r, dust], -1), 'wear', 90)
z = np.clip(r - .5, 0, 1) * 7 * (.6 + .8 * noise(N, 1.3)) - s * 2.2; gx = np.roll(z, -1, 1) - np.roll(z, 1, 1); gy = np.roll(z, -1, 0) - np.roll(z, 1, 0); n = np.stack([-gx, gy, np.full_like(gx, .55)], -1); n /= np.linalg.norm(n, axis=-1, keepdims=True); sv(n * .5 + .5, 'wear_n', 88)
t = noise(N, 1.7)[..., None]; u = noise(N, 1.1)[..., None]; H = ns['np'].array
sv((H([.20, .085, .045]) * (1 - t) + H([.58, .27, .11]) * t) * (.62 + .75 * u) + np.clip(u - .62, 0, 1) * H([.5, .32, .12]), 'rust_c', 86)
