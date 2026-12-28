import A from './assets.js';
import { N, P, LANES, STOP, DIRS, nodeX, signal, clamp, lerp, wrapAngle } from './config.js';

const MODELS = [['compact_hatch', 3], ['taxi', 4], ['midsize_sedan', 4], ['family_hatch', 2], ['fastback_sedan', 3], ['turbo_hatch', 2], ['compact_suv', 3], ['large_suv', 4], ['midsize_pickup', 3], ['cargo_van', 2], ['city_bus', 1], ['v8_coupe', 1], ['police_sedan', .9], ['classic_six_sedan', 1.4], ['delivery_bike', 2.6], ['sport_bike', .9], ['cruiser', .8]];
export const isBike = id => id.endsWith('_bike') || id === 'cruiser';
const LIGHT = new Set(['taxi', 'midsize_sedan', 'compact_hatch', 'large_suv', 'midsize_pickup', 'city_bus', 'police_sedan', 'delivery_bike', 'sport_bike']); let few = false; // fewer models, fewer draw calls
const COLORS = ['#f4f4f1', '#f4f4f1', '#e9eaea', '#b9bdc0', '#8d9296', '#54595d', '#17181a', '#17181a', '#7d1414', '#1c3458', '#c9b48c', '#31473a', '#5e2f22', '#2f6a8c'];
const FIX = { taxi: '#f2f2ee', police_sedan: '#f5f7f8', city_bus: '#2f7d8c' };
const START = 15, LEN = P - START - STOP, TOTAL = MODELS.reduce((a, m) => a + m[1], 0);
export function randomCar(bus = true) { const parked = !bus; let id; do { let r = Math.random() * TOTAL; for (const [m, w] of MODELS) if ((r -= w) <= 0) { id = m; break; } } while (!id || (parked && (id === 'city_bus' || id === 'police_sedan')) || (few && !LIGHT.has(id))); return { id, color: FIX[id] || COLORS[Math.floor(Math.random() * COLORS.length)], size: A.meta[id].size }; }
const ok = (i, j) => i >= 0 && j >= 0 && i <= N && j <= N;

/** circles that stand in for a car body */
export function circles(c) { const [w, , l] = c.size, r = w / 2 - .04, n = Math.max(3, Math.ceil(l / (r * 1.5))), out = [], s = Math.sin(c.h), k = Math.cos(c.h); for (let i = 0; i < n; i++) { const o = lerp(-(l / 2 - r), l / 2 - r, i / (n - 1)); out.push([c.x + s * o, c.z + k * o, r]); } return out; }

export class Traffic {
  constructor(city, count, light) { few = light;
    this.city = city; this.cars = []; this.parked = city.parked.map(([x, z, h]) => ({ ...randomCar(false), x, z, h, vx: 0, vz: 0, w: 0, parked: true, mass: 1300 })); for (const c of this.parked) if (isBike(c.id)) { c.mass = 220; c.roll = .16; }
    for (let i = 0; i < count; i++) { const c = { ...randomCar(), v: 0, spin: 0, steer: 0 }; c.mass = c.id === 'city_bus' ? 9000 : isBike(c.id) ? 260 : 1350; c.bike = isBike(c.id); this.cars.push(c); }
  }
  reset(pl) { for (const c of this.cars) this.place(c, pl, 28); }
  place(c, pl, min = 100) {
    for (let k = 0; k < 60; k++) {
      const a = Math.random() * 6.283, r = min + Math.random() * (min < 50 ? 170 : 90), i = Math.round((pl.x + Math.cos(a) * r + N * P / 2) / P), j = Math.round((pl.z + Math.sin(a) * r + N * P / 2) / P), d = Math.floor(Math.random() * 4); if (!ok(i, j) || !ok(i + DIRS[d][0], j + DIRS[d][1])) continue;
      Object.assign(c, { i, j, d, l: Math.random() < .5 ? 0 : 1, s: Math.random() * LEN, turn: null, v: 7, vmax: 9 + Math.random() * 4.5, loose: false, stuck: 0, off: 0 }); this.choose(c); this.pose(c);
      if (Math.hypot(c.x - pl.x, c.z - pl.z) < min * .8) continue; if (this.cars.some(o => o !== c && o.x !== undefined && Math.hypot(o.x - c.x, o.z - c.z) < (c.size[2] + o.size[2]) / 2 + 5)) continue; return;
    }
  }
  choose(c) { const ni = c.i + DIRS[c.d][0], nj = c.j + DIRS[c.d][1], go = t => { const [x, z] = DIRS[(c.d + t) & 3]; return ok(ni + x, nj + z); }; c.next = go(0) && !(c.l === 1 && c.id !== 'city_bus' && Math.random() < .32 && go(1)) ? 0 : go(1) ? 1 : 3; }
  pose(c) {
    const [dx, dz] = DIRS[c.d], rx = -dz, rz = dx, o = LANES[c.l]; let x, z, h;
    if (c.turn === null) { const s = START + c.s; x = nodeX(c.i) + dx * s + rx * o; z = nodeX(c.j) + dz * s + rz * o; h = Math.atan2(dx, dz); c.steer = 0; }
    else { const nx = nodeX(c.i + dx), nz = nodeX(c.j + dz), t = c.turn, x0 = nx - dx * STOP + rx * o, z0 = nz - dz * STOP + rz * o, [ex, ez] = DIRS[(c.d + c.next) & 3], qx = -ez, qz = ex, x2 = nx + ex * START + qx * o, z2 = nz + ez * START + qz * o;
      if (!c.next) { x = lerp(x0, x2, t); z = lerp(z0, z2, t); h = Math.atan2(dx, dz); }
      else { const cx = nx + rx * o + qx * o, cz = nz + rz * o + qz * o, u = 1 - t; x = u * u * x0 + 2 * u * t * cx + t * t * x2; z = u * u * z0 + 2 * u * t * cz + t * t * z2; h = Math.atan2(2 * u * (cx - x0) + 2 * t * (x2 - cx), 2 * u * (cz - z0) + 2 * t * (z2 - cz)); c.steer = (c.next === 1 ? -1 : 1) * .35 * Math.sin(Math.PI * t); } }
    c.tx = x; c.tz = z; c.th = h; if (c.off > 0) { const k = c.off; c.x = lerp(x, c.fx, k); c.z = lerp(z, c.fz, k); c.h = h + wrapAngle(c.fh - h) * k; } else { c.x = x; c.z = z; c.h = h; }
  }
  update(dt, t, pl, crowd, agents = []) {
    const cars = this.cars, walkers = crowd.people.filter(p => p.d < 130 && (p.mode === 'cross' || p.mode === 'down' || p.mode === 'dodge' || p.mode === 'recover' || (p.job && p.go)));
    for (const c of cars) {
      const far = Math.hypot(c.x - pl.x, c.z - pl.z); if (far > 235 || (c.stuck > 25 && far > 70)) { this.place(c, pl); continue; }
      if (c.loose) { this.slide(c, dt); if (Math.hypot(c.vx, c.vz) < .3) { c.rest = (c.rest || 0) + dt; if (c.rest > 2.5) { c.loose = false; c.rest = 0; c.v = 0; if (Math.hypot(c.x - c.tx, c.z - c.tz) > 9) { c.stuck = 99; c.loose = true; } else { c.fx = c.x; c.fz = c.z; c.fh = c.h; c.off = 1; } } } continue; }
      const L = c.turn === null ? LEN - c.s : 0, turning = c.next !== 0, half = c.size[2] / 2; let want = c.vmax, gap = 1e9, red = 1e9;
      if (c.turn === null) { const s = signal(c.i + DIRS[c.d][0], c.j + DIRS[c.d][1], DIRS[c.d][0] ? 1 : 0, t); const d = L - half + 1.6; if (s.s === 0 || (s.s === 1 && d > c.v * c.v / 9)) { gap = Math.min(gap, Math.max(0, d)); red = gap; } if (turning) want = Math.min(want, 5.5 + Math.max(0, L) * .28); } else if (turning) want = 5.5;
      const sx = Math.sin(c.h), cz = Math.cos(c.h); let blocker = null;
      const see = (x, z, r, w) => { const dx = x - c.x, dz = z - c.z, a = dx * sx + dz * cz; if (a < 0 || a > 34) return false; const lat = Math.abs(dx * cz - dz * sx); if (lat > c.size[0] / 2 + w) return false; const g = a - half - r - 1.8; if (g < gap) { gap = Math.max(0, g); return true; } return false; };
      for (const o of agents.length ? cars.concat(agents) : cars) if (o !== c && Math.abs(o.x - c.x) < 34 && Math.abs(o.z - c.z) < 34) { const same = Math.cos(o.h - c.h); if (same > .35 || o.loose || o.agent) see(o.x, o.z, o.size[2] / 2 * Math.max(.45, Math.abs(same)), .55); }
      if (far < 40) { const f = Math.abs(Math.cos(pl.h - c.h)); if (see(pl.x, pl.z, 1 + 1.3 * f, .75 + (1 - f) * 1.4)) blocker = pl; }
      for (const p of walkers) if (Math.abs(p.x - c.x) < 24 && Math.abs(p.z - c.z) < 24) see(p.x, p.z, .4, .8);
      want = Math.min(want, Math.sqrt(2 * 3.2 * gap)); const acc = clamp((want - c.v) * 2.2, -8.5, 2.6); c.v = Math.max(0, c.v + acc * dt); c.brake = acc < -.8 || c.v < .4; if (gap < .05) c.v = 0;
      // stuck behind something that is not moving: pull into the other lane when it is clear
      if (c.v < .4 && gap < 4 && c.turn === null && c.off <= 0 && L > 14 && gap < red - 1 && (c.stuck > 2.5 || c.stuck < 0) && c.id !== 'city_bus') { const nl = 1 - c.l, dl = LANES[nl] - LANES[c.l], ox = c.x - cz * dl, oz = c.z + sx * dl, clear = o => { const dx = o.x - ox, dz = o.z - oz; return Math.abs(dx * cz - dz * sx) > 2 || Math.abs(dx * sx + dz * cz) > 11; }; if (clear(pl) && cars.every(o => o === c || clear(o))) { c.fx = c.x; c.fz = c.z; c.fh = c.h; c.off = 1; c.l = nl; c.stuck = 0; this.choose(c); gap = 4; } }
      if (c.v < .3 && gap < 3 && blocker) { c.stuck += dt; if (c.stuck > 3.5 && far < 30) { this.onHorn?.(c, far); c.stuck = -4 - Math.random() * 5; } } else if (c.v < .2) c.stuck += dt; else c.stuck = 0;
      const ds = c.v * dt; c.spin += ds; if (c.off > 0) c.off = Math.max(0, c.off - ds / 9 - dt * .06);
      if (c.turn === null) { c.s += ds; if (c.s >= LEN) { c.turn = 0; } } else { c.turn += ds / (c.next === 0 ? 31.5 : c.next === 1 ? 17 + (1 - c.l) * 5 : 34); if (c.turn >= 1) { const [dx, dz] = DIRS[c.d]; c.i += dx; c.j += dz; c.d = (c.d + c.next) & 3; c.s = 0; c.turn = null; this.choose(c); } }
      const h0 = c.h; this.pose(c); if (c.bike) c.roll = lerp(c.roll || 0, -clamp(wrapAngle(c.h - h0) / Math.max(dt, .001) * c.v / 9.8, -.6, .6), Math.min(1, dt * 6)); c.vx = Math.sin(c.h) * c.v; c.vz = Math.cos(c.h) * c.v; c.w = 0;
    }
    for (const c of this.parked) if (c.loose) { this.slide(c, dt); if (Math.hypot(c.vx, c.vz) < .1 && Math.abs(c.w) < .05) c.loose = false; }
  }
  slide(c, dt) { const v = Math.hypot(c.vx, c.vz), k = Math.max(0, v - 6.5 * dt) / (v || 1); c.vx *= k; c.vz *= k; c.w *= Math.exp(-dt * 2.4); c.x += c.vx * dt; c.z += c.vz * dt; c.h += c.w * dt; for (const [x, z, r] of circles(c)) for (const b of this.city.solids.near(x, z)) { const px = clamp(x, b.x0, b.x1), pz = clamp(z, b.z0, b.z1), dx = x - px, dz = z - pz, d = Math.hypot(dx, dz); if (d < r && d > .001) { c.x += dx / d * (r - d); c.z += dz / d * (r - d); const vn = (c.vx * dx + c.vz * dz) / d; if (vn < 0) { c.vx -= 1.2 * vn * dx / d; c.vz -= 1.2 * vn * dz / d; } } } }
  /** clear: metres around the player to leave empty, for the menu's turntable shot */
  draw(fleet, pl, clear = 0) { for (const l of [this.cars, this.parked]) for (const c of l) if (!clear || Math.hypot(c.x - pl.x, c.z - pl.z) > clear) fleet.draw(c); }
}
