// Where the visible light comes from each frame: headlights, street lamps, police bars, the helicopter, shop signs.
import { clamp } from './config.js';
const SIGN = [[1, .2, .14], [.1, .9, .45], [1, .75, .2], [.2, .45, 1], [1, .9, .7], [1, .42, .1], [1, .8, .45], [1, .3, .6]];
/** v: { cam, player, hero, lights, traffic, agents, cops, city, night, mist, dust, rain, time, heli, aim, bloom, room } */
export function shine(G, v) {
  G.start(); if (v.room) return G.end(v.time, 0); const { cam, player: p, night: N, time: t } = v, thick = clamp(v.mist + v.dust * .9 + v.rain * .45, 0, 1), D = (N * .09 + thick * (.13 + .2 * N)) * (v.bloom ? 1 : .5), far = v.bloom ? 85 : 55, H = v.bloom ? .55 : 1;
  const car = (c, size, main) => {
    const s = Math.sin(c.h), k = Math.cos(c.h), y = (c.y || 0) + .7, L = size[2] / 2, bike = c.bike, dx = cam.x - c.x, dz = cam.z - c.z, d = Math.hypot(dx, dz); if (d > far * 1.6) return; const face = (dx * s + dz * k) / (d || 1), w = bike ? 0 : size[0] / 2 - .3;
    if (D > .01 && d < far) for (const e of main && !bike ? [-1, 1] : [0]) G.beam(c.x + s * (L - .1) + k * e * w, y, c.z + k * (L - .1) - s * e * w, s + k * e * .05, -.045, k - s * e * .05, main ? 30 : 21, main ? 5.2 : 4.6, 1, .92, .78, D * (main ? .5 : .75));
    for (const e of bike ? [0] : [-1, 1]) { if (face > .12) { const f = clamp(face * 1.4, 0, 1) * (.35 + .65 * clamp(1 - d / 130, 0, 1)); G.halo(c.x + s * L + k * e * w, y, c.z + k * L - s * e * w, (.75 + d * .012 + thick * .9) * H, f * 1.5, f * 1.4, f * 1.15, 1.5); } else if (face < -.2 && !main) G.halo(c.x - s * L + k * e * w, y + .12, c.z - k * L - s * e * w, (.34 + d * .006 + thick * .5) * H, c.brake ? 1.3 : .55, .05, .03); }
  };
  for (const c of v.cops) { // the bar throws two beams that sweep round
    if (c.dead) continue; const s = Math.sin(c.h), k = Math.cos(c.h), z = c.barZ ?? -.1, y = 1.62 + (c.y || 0), d = Math.hypot(c.x - cam.x, c.z - cam.z); if (d > 170) continue; const x0 = c.x + s * z, z0 = c.z + k * z, q = (.03 + .2 * N + thick * .16) * clamp(1.4 - d / 130, 0, 1);
    for (const e of [-1, 1]) { const a = t * 7.5 * e + (c.ph || 0) * 3 + (e > 0 ? 0 : 1.6), r = e > 0; G.beam(x0 + k * e * .42, y, z0 - s * e * .42, Math.sin(a), -.03, Math.cos(a), 17, 3.6, r ? 1 : .08, r ? .06 : .2, r ? .04 : 1, q); const on = Math.sin(t * 16 + (r ? 0 : 3.14)) > 0 ? 1 : .15; G.halo(x0 + k * e * .42, y, z0 - s * e * .42, (1.1 + thick * .5 + d * .012) * (.6 + H * .4), r ? 1.7 * on : .06, r ? .08 : .3 * on, r ? .05 : 2 * on, 1.25); }
  }
  if (v.heli) { const a = v.aim, dx = a.x - v.heli.x, dy = Math.max(p.y, 0) - v.heli.y, dz = a.z - v.heli.z, L = Math.hypot(dx, dy, dz) + 4; G.beam(v.heli.x, v.heli.y - .8, v.heli.z, dx, dy, dz, L, 6.4, .86, .93, 1, .1 + .16 * N + thick * .3, true); }
  if (v.lights) { if (v.hero && !p.foot && !p.air && !p.boat) car(p, p.size, true); for (const c of v.traffic) if (!c.dead) car(c, c.size); for (const c of v.agents) if (!c.dead && c.size) car(c, c.size); }
  if (N > .3) {
    for (const l of v.city.lamps) { const d = Math.hypot(l[0] - cam.x, l[1] - cam.z); if (d > far * 1.5) continue; const f = clamp(1.6 - d / far, 0, 1) * N; if (d < far * .8) G.beam(l[0], l[3], l[1], 0, -1, 0, l[3], 4.4, 1, .78, .48, D * .55 * f); G.halo(l[0], l[3] - .1, l[1], (1.3 + thick * 1.8) * H, f * .95, f * .68, f * .36, 1.35); }
    if (!v.bloom || thick > .2) for (const s of v.city.shops) { const d = Math.hypot(s.x - cam.x, s.z - cam.z); if (d > 48 || (cam.x - s.x) * s.nx + (cam.z - s.z) * s.nz < 0) continue; const c = SIGN[(s.i * 5 + (s.i >> 2)) % 8], f = N * .3 * clamp(1.6 - d / 34, 0, 1); G.halo(s.x + s.nx * .3, 3.25, s.z + s.nz * .3, 1.7, c[0] * f, c[1] * f, c[2] * f, 1.9); }
  }
  G.end(t, .25 + v.dust * .7);
}
