import A from './assets.js';
import { clamp, lerp, wrapAngle } from './config.js';

const MODELS = [['compact_hatch', 3], ['taxi', 4], ['midsize_sedan', 4], ['family_hatch', 2], ['fastback_sedan', 3], ['turbo_hatch', 2], ['compact_suv', 3], ['large_suv', 4], ['midsize_pickup', 3], ['cargo_van', 2], ['city_bus', 1], ['v8_coupe', 1], ['police_sedan', .9], ['classic_six_sedan', 1.4], ['delivery_bike', 2.6], ['sport_bike', .9], ['cruiser', .8]];
export const isBike = id => id.endsWith('_bike') || id === 'cruiser';
const LIGHT = new Set(['taxi', 'midsize_sedan', 'compact_hatch', 'large_suv', 'midsize_pickup', 'city_bus', 'police_sedan', 'delivery_bike', 'sport_bike']); let few = false; // fewer models, fewer draw calls
const COLORS = ['#f4f4f1', '#f4f4f1', '#e9eaea', '#b9bdc0', '#8d9296', '#54595d', '#17181a', '#17181a', '#7d1414', '#1c3458', '#c9b48c', '#31473a', '#5e2f22', '#2f6a8c'];
const FIX = { taxi: '#f2f2ee', police_sedan: '#f5f7f8', city_bus: '#2f7d8c' }, TOTAL = MODELS.reduce((a, m) => a + m[1], 0);
export function randomCar(bus = true, R = Math.random) { const parked = !bus; let id; do { let r = R() * TOTAL; for (const [m, w] of MODELS) if ((r -= w) <= 0) { id = m; break; } } while (!id || (parked && (id === 'city_bus' || id === 'police_sedan')) || (few && !LIGHT.has(id))); return { id, color: FIX[id] || COLORS[Math.floor(R() * COLORS.length)], size: A.meta[id].size }; }

/** circles that stand in for a car body */
export function circles(c) { const [w, , l] = c.size, r = w / 2 - .04, n = Math.max(1, Math.ceil(l / (r * 1.5))), out = [], s = Math.sin(c.h), k = Math.cos(c.h); if (n < 2) return [[c.x, c.z, r]]; for (let i = 0; i < n; i++) { const o = lerp(-(l / 2 - r), l / 2 - r, i / (n - 1)); out.push([c.x + s * o, c.z + k * o, r]); } return out; }
const pt = {}, p0 = {}, p2 = {};

export class Traffic {
  constructor(world, count, light) { few = light; this.world = world; this.cars = []; this.parked = []; this.wrecks = []; this.full = this.want = count; this.wet = 0; for (let i = 0; i < count; i++) this.cars.push(this.fresh({ v: 0, spin: 0, steer: 0 })); }
  fresh(c) { Object.assign(c, randomCar(), { hp: 100, dead: false }); c.mass = c.id === 'city_bus' ? 9000 : isBike(c.id) ? 260 : 1350; c.bike = isBike(c.id); return c; }
  /** the cars left along a block, added and taken away with it */
  park(list) { const out = list.map(([x, z, h, R]) => { const c = { ...randomCar(false, R), x, z, h, vx: 0, vz: 0, w: 0, parked: true, mass: 1300 }; if (isBike(c.id)) { c.mass = 220; c.roll = .16; } return c; }); this.parked.push(...out); return out; }
  unpark(l) { if (l?.length) this.parked = this.parked.filter(c => c.own || !l.includes(c)); }
  reset(pl) { for (const c of this.cars) { c.x = undefined; } for (const c of this.cars) this.place(c, pl, 28); }
  /** lanes count from the kerb */
  lane(e, l) { return e.one ? e.w / 2 - e.lw * (l + .5) - .1 : e.w / 2 - e.lw * (l + .5) - .1; }
  place(c, pl, min = 100) {
    if (c.dead) this.fresh(c); const W = this.world;
    for (let k = 0; k < 40; k++) {
      const a = Math.random() * 6.283, r = min + Math.random() * (min < 50 ? 150 : 90), q = W.nearest(pl.x + Math.cos(a) * r, pl.z + Math.sin(a) * r, 45, e => e.ok && e.len > 20 && (e.r >= 2 || Math.random() < .3)); if (!q) continue; const e = q.e; if (c.id === 'city_bus' && e.r < 2) continue;
      Object.assign(c, { e, dir: e.one || Math.random() < .5 ? 1 : -1, l: Math.floor(Math.random() * e.n), turn: null, v: 7, vmax: 8 + e.r * 1.2 + Math.random() * 4.5, loose: false, stuck: 0, off: 0, lat: 0, slow: 0, sig: 0, h: undefined }); c.s = clamp(c.dir > 0 ? q.s : e.len - q.s, this.t0(c), this.t1(c)); this.choose(c); this.pose(c, 1);
      if (Math.hypot(c.x - pl.x, c.z - pl.z) < min * .8) continue; if (this.cars.some(o => o !== c && o.x !== undefined && Math.hypot(o.x - c.x, o.z - c.z) < (c.size[2] + o.size[2]) / 2 + 5)) continue; return;
    }
  }
  t0(c) { return c.dir > 0 ? c.e.t0 : c.e.t1; }
  t1(c) { return c.e.len - (c.dir > 0 ? c.e.t1 : c.e.t0); }
  choose(c) { // where to go at the next junction: mostly on, sometimes round the corner, back only from a dead end
    const n = this.world.nodes[c.dir > 0 ? c.e.b : c.e.a], h = this.world.at(c.e, c.e.len, 0, c.dir, pt).h, o = this.world.exits(n, c.e).map(([e, dir]) => { const a = wrapAngle(this.world.at(e, Math.min(8, e.len), 0, dir, pt).h - h), t = Math.abs(a); return { e, dir, a, w: (t < .5 ? 3 : t < 2.2 ? 1 : .08) * (.4 + e.r) * (c.id === 'city_bus' && e.r < 2 ? .02 : 1) }; }); if (!o.length) { c.next = null; return; } let r = Math.random() * o.reduce((a, q) => a + q.w, 0); c.next = o.find(q => (r -= q.w) <= 0) || o[0]; c.next.l = Math.min(c.l, c.next.e.n - 1); c.node = n;
  }
  pose(c, k = 1) {
    let x, z, h; if (c.turn === null) { const q = this.world.at(c.e, c.s, this.lane(c.e, c.l), c.dir, pt); x = q.x; z = q.z; h = q.h; c.steer = 0; if (c.lat) { x -= Math.cos(h) * c.lat; z += Math.sin(h) * c.lat; h += Math.sign(c.lat) * Math.min(.09, Math.abs(c.lat) * .06) * (c.v > 3 ? 1 : 0); } }
    else { const t = c.turn, u = 1 - t, T = c.bez; x = u * u * T[0] + 2 * u * t * T[2] + t * t * T[4]; z = u * u * T[1] + 2 * u * t * T[3] + t * t * T[5]; h = Math.atan2(2 * u * (T[2] - T[0]) + 2 * t * (T[4] - T[2]), 2 * u * (T[3] - T[1]) + 2 * t * (T[5] - T[3])); c.steer = clamp(c.next.a, -1, 1) * .35 * Math.sin(Math.PI * t); }
    if (c.h !== undefined) h = c.h + wrapAngle(h - c.h) * k; c.tx = x; c.tz = z; if (c.off > 0) { const o = c.off * c.off * (3 - 2 * c.off); c.x = lerp(x, c.fx, o); c.z = lerp(z, c.fz, o); c.h = h + wrapAngle(c.fh - h) * o; } else { c.x = x; c.z = z; c.h = h; }
  }
  /** curve through the junction */
  bend(c) { const W = this.world, a = W.at(c.e, this.t1(c), this.lane(c.e, c.l), c.dir, p0), n = c.next, s0 = n.dir > 0 ? n.e.t0 : n.e.t1, b = W.at(n.e, s0, this.lane(n.e, n.l), n.dir, p2), ax = Math.sin(a.h), az = Math.cos(a.h), bx = Math.sin(b.h), bz = Math.cos(b.h), D = ax * bz - az * bx, dx = b.x - a.x, dz = b.z - a.z, d = Math.hypot(dx, dz); let t = Math.abs(D) > .2 ? (dx * bz - dz * bx) / D : d / 2; t = clamp(t, d * .15, d * 1.1); c.bez = [a.x, a.z, a.x + ax * t, a.z + az * t, b.x, b.z]; c.bl = Math.max(3, d * (1 + Math.abs(n.a) * .12)); }
  update(dt, t, pl, crowd, agents = []) {
    const cars = this.cars, W = this.world, low = pl.y < 3, walkers = crowd.people.filter(p => p.d < 130 && (p.mode === 'cross' || p.mode === 'down' || p.mode === 'dodge' || p.mode === 'flee' || p.mode === 'recover' || (p.job && p.go)));
    let idx = 0; for (const c of cars) {
      const n = idx++; if (c.away) { if ((c.away -= dt) > 0 || n >= this.want) { c.away = Math.max(.5, c.away); continue; } c.away = 0; this.place(c, pl); continue; } if (n >= this.want && Math.hypot(c.x - pl.x, c.z - pl.z) > 140) { c.away = 6; c.x = -1e5; c.z = 0; c.vx = c.vz = c.v = 0; continue; }
      if (c.dead) { this.slide(c, dt); if ((c.gone -= dt) < 0) this.place(c, pl); continue; } const far = Math.hypot(c.x - pl.x, c.z - pl.z); if (!(far < 245) || (c.stuck > 25 && far > 70) || !c.next) { this.place(c, pl); continue; }
      if (c.loose) { this.slide(c, dt); if (Math.hypot(c.vx, c.vz) < .3) { c.rest = (c.rest || 0) + dt; if (c.rest > 2.5) { c.loose = false; c.rest = 0; c.v = 0; if (Math.hypot(c.x - c.tx, c.z - c.tz) > 9) { c.stuck = 99; c.loose = true; } else { c.fx = c.x; c.fz = c.z; c.fh = c.h; c.off = 1; } } } continue; }
      const L = c.turn === null ? this.t1(c) - c.s : 0, bendy = Math.abs(c.next.a) > .5, half = c.size[2] / 2; let want = c.vmax * (1 - this.wet * .3), gap = 1e9, red = 1e9;
      if (c.turn === null) { const s = c.e.len > 26 ? W.light(c.node, c.e, t) : null; if (s) { const d = L - half + 1.2; if (s.s === 0 || (s.s === 1 && d > c.v * c.v / 9)) { if (d > -2) { gap = Math.min(gap, Math.max(0, d)); red = gap; } } } else if (c.e.r < 2 && c.node.e.length > 2) want = Math.min(want, 5 + Math.max(0, L) * .3); if (bendy) want = Math.min(want, 5.5 + Math.max(0, L) * .28); } else if (bendy) want = 5.8;
      if (c.scared > 0) { c.scared -= dt; want = c.vmax * 1.5; } const sx = Math.sin(c.h), cz = Math.cos(c.h); let blocker = null;
      const see = (x, z, r, w) => { const dx = x - c.x, dz = z - c.z, a = dx * sx + dz * cz; if (a < 0 || a > 34) return false; const lat = Math.abs(dx * cz - dz * sx); if (lat > c.size[0] / 2 + w) return false; const g = a - half - r - 1.8; if (g < gap) { gap = Math.max(0, g); return true; } return false; };
      for (const o of agents.length ? cars.concat(agents) : cars) if (o !== c && Math.abs(o.x - c.x) < 34 && Math.abs(o.z - c.z) < 34) { const same = Math.cos(o.h - c.h); if (same > .35 || o.loose || o.agent || o.dead) see(o.x, o.z, o.size[2] / 2 * Math.max(.45, Math.abs(same)), .5); }
      if (far < 40 && low) { const f = Math.abs(Math.cos(pl.h - c.h)); if (see(pl.x, pl.z, pl.foot ? .5 : 1 + 1.3 * f, pl.foot ? .7 : .75 + (1 - f) * 1.4)) blocker = pl; }
      for (const p of walkers) if (Math.abs(p.x - c.x) < 24 && Math.abs(p.z - c.z) < 24) see(p.x, p.z, .4, .8);
      want = Math.min(want, Math.sqrt(2 * (3.2 - this.wet * 1.3) * gap)); const acc = clamp((want - c.v) * 2.2, -8.5, 2.6); c.v = Math.max(0, c.v + acc * dt); c.brake = acc < -.8 || c.v < .4; if (gap < .05) c.v = 0;
      // stuck behind something that is not moving: pull into the next lane when it is clear
      if (c.v < .4 && gap < 4 && c.turn === null && c.off <= 0 && L > 14 && c.e.n > 1 && gap < red - 1 && (c.stuck > 2.5 || c.stuck < 0) && c.id !== 'city_bus') { const nl = c.l ? c.l - 1 : 1, dl = this.lane(c.e, nl) - this.lane(c.e, c.l), ox = c.x - cz * dl, oz = c.z + sx * dl, clear = o => { const dx = o.x - ox, dz = o.z - oz; return Math.abs(dx * cz - dz * sx) > 2 || Math.abs(dx * sx + dz * cz) > 11; }; if (clear(pl) && cars.every(o => o === c || clear(o))) { c.fx = c.x; c.fz = c.z; c.fh = c.h; c.off = 1; c.l = nl; c.stuck = 0; this.choose(c); gap = 4; } }
      if (c.v < .3 && gap < 3 && blocker) { c.stuck += dt; if (c.stuck > 3.5 && far < 30) { this.onHorn?.(c, far); c.stuck = -4 - Math.random() * 5; } } else if (c.v < .2) c.stuck += dt; else c.stuck = 0;
      // held up by someone slower: signal, look, and move over
      if (c.turn === null && !c.lat && c.off <= 0 && c.e.n > 1 && gap < 17 && gap < red - 3 && c.v > 2.5 && c.v < c.vmax * .85 && L > 48 && c.id !== 'city_bus') { if ((c.slow += dt) > 1.1) { c.slow = 0; const nl = c.l ? c.l - 1 : 1, dl = this.lane(c.e, nl) - this.lane(c.e, c.l), ox = c.x - cz * dl, oz = c.z + sx * dl, room = o => { const dx = o.x - ox, dz = o.z - oz, a = dx * sx + dz * cz; return Math.abs(dx * cz - dz * sx) > 1.9 || a > 20 || a < -15; }; if (room(pl) && cars.every(o => o === c || room(o)) && agents.every(room)) { c.lat = -dl; c.l = nl; this.choose(c); if (!c.next) continue; } } } else c.slow = Math.max(0, c.slow - dt);
      if (c.lat) { const k = Math.min(Math.abs(c.lat), dt * Math.min(1.5, c.v * .22)); c.lat -= Math.sign(c.lat) * k; if (Math.abs(c.lat) < .01) c.lat = 0; } c.sig = c.lat ? Math.sign(c.lat) : c.next && Math.abs(c.next.a) > .5 && (c.turn !== null || L < 38) ? Math.sign(c.next.a) : 0;
      const ds = c.v * dt; c.spin += ds; if (c.off > 0) c.off = Math.max(0, c.off - ds / 14 - dt * .06);
      if (c.turn === null) { c.s += ds; if (c.s >= this.t1(c)) { c.lat = 0; this.bend(c); c.turn = 0; } } else { c.turn += ds / c.bl; if (c.turn >= 1) { const n = c.next; c.e = n.e; c.dir = n.dir; c.l = n.l; c.s = this.t0(c); c.turn = null; c.vmax = 8 + c.e.r * 1.2 + (c.vmax * 7.3 % 4.5); this.choose(c); if (!c.next) continue; } }
      const h0 = c.h; this.pose(c, 1 - Math.exp(-dt * (2 + c.v * 1.2))); if (c.bike) c.roll = lerp(c.roll || 0, -clamp(wrapAngle(c.h - h0) / Math.max(dt, .001) * c.v / 9.8, -.6, .6), Math.min(1, dt * 6)); c.vx = Math.sin(c.h) * c.v; c.vz = Math.cos(c.h) * c.v; c.w = 0;
    }
    for (const c of this.parked) if (c.loose) { this.slide(c, dt); if (Math.hypot(c.vx, c.vz) < .1 && Math.abs(c.w) < .05) c.loose = false; }
  }
  slide(c, dt) { const v = Math.hypot(c.vx, c.vz), k = Math.max(0, v - 6.5 * dt) / (v || 1); c.vx *= k; c.vz *= k; c.w *= Math.exp(-dt * 2.4); if (v < .05) return; c.x += c.vx * dt; c.z += c.vz * dt; c.h += c.w * dt; for (const [x, z, r] of circles(c)) for (const q of this.world.solids.hits(x, z, r)) { c.x += q.nx * q.d; c.z += q.nz * q.d; const vn = c.vx * q.nx + c.vz * q.nz; if (vn < 0) { c.vx -= 1.2 * vn * q.nx; c.vz -= 1.2 * vn * q.nz; } } }
  /** clear: metres around the player to leave empty, for the menu's turntable shot */
  draw(fleet, pl, clear = 0) { for (const l of [this.cars, this.parked]) for (const c of l) if (c.x !== undefined && (!clear || Math.hypot(c.x - pl.x, c.z - pl.z) > clear)) fleet.draw(c); }
}
