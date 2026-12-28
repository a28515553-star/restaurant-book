// Drivers with somewhere to be: police in pursuit, street racers and a getaway car. Real velocities, so they can be shoved.
import { N, P, EDGE, HALF, DIRS, nodeX, clamp, lerp, wrapAngle } from './config.js';
import { circles } from './traffic.js';

const ok = (i, j) => i >= 0 && j >= 0 && i <= N && j <= N, cl = v => clamp(Math.round((v + EDGE) / P), 0, N);
/** the street a point is on, as the junctions at its two ends */
function ends(x, z) { const i = cl(x), j = cl(z), ox = Math.abs(x - nodeX(i)), oz = Math.abs(z - nodeX(j)); if (ox < 13 && oz < 13) return [[i, j]]; if (ox < oz) { const a = clamp(Math.floor((z + EDGE) / P), 0, N - 1); return [[i, a], [i, a + 1]]; } const a = clamp(Math.floor((x + EDGE) / P), 0, N - 1); return [[a, j], [a + 1, j]]; }
const dn = (n, x, z) => Math.abs(nodeX(n[0]) - x) + Math.abs(nodeX(n[1]) - z);
/** next point to aim at on the way to (tx,tz); null when the target is on the same street */
export function gridNext(x, z, h, tx, tz) {
  const A = ends(x, z), B = ends(tx, tz); if (A.length === 2 && B.length === 2 && A.every((a, k) => a[0] === B[k][0] && a[1] === B[k][1])) return null; if (A.some(a => B.some(b => a[0] === b[0] && a[1] === b[1])) && (A.length === 1)) return null;
  let best = null, m = 1e9; for (const a of A) for (const b of B) { const da = dn(a, x, z), turn = da > 6 ? (1 - ((nodeX(a[0]) - x) * Math.sin(h) + (nodeX(a[1]) - z) * Math.cos(h)) / da) * 9 : 0, c = da + (Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1])) * P + dn(b, tx, tz) + turn; if (c < m) m = c, best = [a, b]; }
  const [a, b] = best; if (dn(a, x, z) > 15) return [nodeX(a[0]), nodeX(a[1])]; if (a[0] === b[0] && a[1] === b[1]) return null;
  const sx = Math.sign(b[0] - a[0]), sz = Math.sign(b[1] - a[1]), alongX = sx && (!sz || Math.sin(h) * sx > Math.cos(h) * sz); return alongX ? [nodeX(a[0] + sx), nodeX(a[1])] : [nodeX(a[0]), nodeX(a[1] + sz)];
}

export class Agent {
  constructor(o) { Object.assign(this, { x: 0, z: 0, y: 0, h: 0, vx: 0, vz: 0, w: 0, spin: 0, steer: 0, brake: 0, stuck: 0, rev: 0, agent: true, mass: 1700, top: 30, acc: 7, lane: 2.6, color: '#ffffff' }, o); }
  put(x, z, h) { Object.assign(this, { x, z, h, vx: 0, vz: 0, w: 0, stuck: 0, rev: 0 }); }
  get v() { return Math.hypot(this.vx, this.vz); }
  /** drive towards a point; want = speed to hold */
  drive(dt, tx, tz, want, city, others) {
    const s = Math.sin(this.h), c = Math.cos(this.h); let f = this.vx * s + this.vz * c, l = this.vx * c - this.vz * s; const a = Math.atan2(tx - this.x, tz - this.z), e = wrapAngle(a - this.h), v = Math.abs(f);
    // swerve round what is ahead
    let dodge = 0; for (const o of others) { if (o === this) continue; const dx = o.x - this.x, dz = o.z - this.z; if (Math.abs(dx) > 26 || Math.abs(dz) > 26) continue; const al = dx * s + dz * c, la = dx * c - dz * s; if (al > 1 && al < 6 + v * .9 && Math.abs(la) < 2.5) { const rel = v - ((o.vx || 0) * s + (o.vz || 0) * c); if (rel > 1) { dodge -= (Math.sign(la) || 1) * (.5 - al / (12 + v * 1.8)) * 1.1; if (al < 5 + rel * .32) want = Math.min(want, Math.max(3, v - rel * .5)); } } }
    let aim = clamp(e * 1.9 + dodge, -1, 1); want = Math.min(want, lerp(want, 8.5, clamp((Math.abs(e) - .22) * 1.5, 0, 1)));
    if (this.rev > 0) { this.rev -= dt; aim = -this.revS; f = lerp(f, -6, 1 - Math.exp(-dt * 3)); } else { const u = clamp((want - f) * 1.6, -11, this.acc * clamp(1.2 - f / (this.top * 1.25), .1, 1)); f += u * dt; this.brake = u < -2; if (want > 4 && v < 1.2) { this.stuck += dt; if (this.stuck > 1.3) { this.stuck = 0; this.tries = (this.tries || 0) + 1; this.rev = 1.1; this.revS = Math.sign(e) || 1; } } else { this.stuck = 0; if (v > 6) this.tries = 0; } }
    const wMax = Math.min(2.1, 10.5 / Math.max(v, 1), v * .42), wWant = aim * wMax * (f < 0 ? -1 : 1) * (this.rev > 0 ? -1 : 1); this.w += (wWant - this.w) * (1 - Math.exp(-dt * 7)); this.steer = clamp(aim * .45, -.5, .5); l *= Math.exp(-dt * 5.5); this.h += this.w * dt; const s2 = Math.sin(this.h), c2 = Math.cos(this.h); this.vx = f * s2 + l * c2; this.vz = f * c2 - l * s2; this.x += this.vx * dt; this.z += this.vz * dt; this.spin += f * dt; this.roll = lerp(this.roll || 0, clamp(this.w * f * .006, -.06, .06), .1);
    for (const [x, z, r] of circles(this)) for (const b of city.solids.near(x, z)) { const px = clamp(x, b.x0, b.x1), pz = clamp(z, b.z0, b.z1), dx = x - px, dz = z - pz, d = Math.hypot(dx, dz); if (d < r && d > .001) { const nx = dx / d, nz = dz / d; this.x += nx * (r - d); this.z += nz * (r - d); const vn = this.vx * nx + this.vz * nz; if (vn < 0) { this.vx -= 1.25 * vn * nx; this.vz -= 1.25 * vn * nz; } } }
    const H = P / 2 - HALF, fx = Math.abs(((this.x + EDGE) % P + P) % P - P / 2), fz = Math.abs(((this.z + EDGE) % P + P) % P - P / 2), g = (fx < H && fz < H && Math.abs(this.x) < EDGE && Math.abs(this.z) < EDGE) || Math.abs(this.x) > EDGE + HALF || Math.abs(this.z) > EDGE + HALF ? .15 : 0; this.y += (g - this.y) * Math.min(1, dt * 12);
    for (const o of others) { if (o === this || Math.abs(o.x - this.x) > 8 || Math.abs(o.z - this.z) > 8) continue; this.bump(o); }
  }
  bump(o) { const A = circles(this), B = circles(o); for (const a of A) for (const b of B) { const dx = a[0] - b[0], dz = a[1] - b[1], d = Math.hypot(dx, dz), r = a[2] + b[2]; if (d >= r || d < 1e-3) continue; const nx = dx / d, nz = dz / d, p = r - d, k = o.mass / (o.mass + this.mass); this.x += nx * p * k; this.z += nz * p * k; o.x -= nx * p * (1 - k); o.z -= nz * p * (1 - k); const vn = (this.vx - (o.vx || 0)) * nx + (this.vz - (o.vz || 0)) * nz; if (vn < 0) { const j = -1.2 * vn; this.vx += nx * j * k; this.vz += nz * j * k; if (!o.agent) { o.vx = (o.vx || 0) - nx * j * (1 - k); o.vz = (o.vz || 0) - nz * j * (1 - k); o.w = (o.w || 0) + (Math.random() - .5) * j * .1; if (-vn > 1.2) o.loose = true; } else { o.vx -= nx * j * (1 - k); o.vz -= nz * j * (1 - k); } this.onBump?.(o, -vn); } return; } }
  /** along the streets to a place, keeping right */
  go(dt, tx, tz, speed, city, others, straight = false) {
    const n = straight ? null : gridNext(this.x, this.z, this.h, tx, tz); if (!n) { this.drive(dt, tx, tz, speed, city, others); return; }
    const dx = n[0] - this.x, dz = n[1] - this.z, ax = Math.abs(dx) > Math.abs(dz), d = Math.hypot(dx, dz), far = d > 24; const ux = ax ? Math.sign(dx) : 0, uz = ax ? 0 : Math.sign(dz), o = far ? this.lane : 0; // aim along the lane, not at the junction's middle
    const look = Math.min(d, 16 + this.v * .6), px = ax ? this.x + ux * look : n[0] - uz * o, pz = ax ? n[1] + ux * o : this.z + uz * look; const after = gridNext(n[0], n[1], ax ? (ux > 0 ? 1.571 : -1.571) : (uz > 0 ? 0 : 3.1416), tx, tz) || [tx, tz], turn = Math.abs(wrapAngle(Math.atan2(after[0] - n[0], after[1] - n[1]) - Math.atan2(dx, dz))) > .5; this.drive(dt, far ? px : n[0], far ? pz : n[1], turn ? Math.min(speed, 12 + Math.max(0, d - 18) * .42) : speed, city, others);
  }
}
/** an empty bit of street `r` metres away */
export function streetSpot(pl, r, busy = []) { for (let k = 0; k < 80; k++) { const a = Math.random() * 6.283, i = cl(pl.x + Math.cos(a) * r), j = cl(pl.z + Math.sin(a) * r), d = Math.floor(Math.random() * 4), [dx, dz] = DIRS[d]; if (!ok(i + dx, j + dz)) continue; const t = 28 + Math.random() * 40, x = nodeX(i) + dx * t - dz * 2.6, z = nodeX(j) + dz * t + dx * 2.6, q = Math.hypot(x - pl.x, z - pl.z); if (q < r * .6 || q > r * 1.7 || busy.some(o => Math.hypot(o.x - x, o.z - z) < 9)) continue; return [x, z, Math.atan2(pl.x - x, pl.z - z)].map((v, n) => n === 2 ? (Math.sin(v) * dx + Math.cos(v) * dz > 0 ? Math.atan2(dx, dz) : Math.atan2(-dx, -dz)) : v); } return [nodeX(3) + 2.6, nodeX(3) + 40, 0]; }

export class Police {
  constructor(city, traffic, ui) { Object.assign(this, { city, traffic, ui, cars: [], stars: 0, heat: 0, clear: 0, bust: 0, on: true, floor: 0 }); }
  reset() { this.cars = []; this.stars = 0; this.heat = 0; this.clear = 0; this.bust = 0; this.floor = 0; this.ui.wanted(0); }
  /** heat adds up; every full point is one more star */
  add(n, why) { if (!this.on || this.quiet) return; this.heat = Math.min(5, this.heat + n); const s = Math.floor(this.heat + 1e-6); this.clear = 0; if (s > this.stars) { this.stars = s; this.ui.wanted(s); if (why) this.ui.toast(why, 'bad'); this.onStar?.(s); } }
  set(n) { this.heat = this.stars = n; this.clear = 0; this.ui.wanted(n); }
  near(pl, r) { return this.cars.some(c => Math.hypot(c.x - pl.x, c.z - pl.z) < r) || this.traffic.cars.some(c => c.id === 'police_sedan' && Math.hypot(c.x - pl.x, c.z - pl.z) < r); }
  update(dt, pl, others) {
    if (!this.stars) { if (this.heat > 0) this.heat = Math.max(0, this.heat - dt * .02); if (this.cars.length) this.cars = this.cars.filter(c => { c.go(dt, c.x + Math.sin(c.h) * 40, c.z + Math.cos(c.h) * 40, 10, this.city, others, true); return Math.hypot(c.x - pl.x, c.z - pl.z) < 110 && (c.t = (c.t || 0) + dt) < 12; }); return; }
    const want = [0, 1, 2, 3, 4, 5][this.stars]; while (this.cars.length < want) { const c = new Agent({ id: 'police_sedan', color: '#f5f7f8', size: this.size, top: 40, acc: 8.5, ph: Math.random(), police: true, side: (this.cars.length % 3 - 1) * 2.4 }); c.put(...streetSpot(pl, 85 + this.cars.length * 12, others)); c.onBump = (o, v) => { if (o === pl) this.onHit?.(v, c); }; this.cars.push(c); }
    let close = 1e9; for (const c of this.cars) {
      const dx = pl.x - c.x, dz = pl.z - c.z, d = Math.hypot(dx, dz); close = Math.min(close, d); if (d > 260 || (c.tries > 3 && d > 45)) { c.put(...streetSpot(pl, 95, others)); c.tries = 0; continue; }
      const lead = Math.min(1.1, d / 34), tx = pl.x + pl.vx * lead, tz = pl.z + pl.vz * lead, sight = d < 60 && this.sees(c, pl), top = Math.min(c.top, 15 + this.stars * 3.2 + pl.speed * .42 + Math.max(0, d - 40) * .12);
      if (sight) { const sp = d < 13 ? Math.min(top, pl.speed + (pl.speed < 2 ? Math.max(0, d - 5.5) * .9 : 3.5 + this.stars)) : top, s = d > 9 ? c.side : 0; c.drive(dt, tx + Math.cos(pl.h) * s, tz - Math.sin(pl.h) * s, sp, this.city, others.filter(o => o !== pl)); c.bump(pl); } else c.go(dt, pl.x, pl.z, top, this.city, others.filter(o => o !== pl));
    }
    // caught when stopped next to a patrol car; gone when none has been near for a while
    if (pl.speed < 1.8 && close < 8.5) { this.bust += dt; if (this.bust > 2.6) { this.bust = 0; this.onBust?.(); return; } } else this.bust = Math.max(0, this.bust - dt * 1.5);
    if (close > 78 && this.stars > this.floor) { this.clear += dt; if (this.clear > 7) { this.clear = 3; this.stars--; this.heat = this.stars; this.ui.wanted(this.stars); while (this.cars.length > this.stars) { let k = 0, m = 0; this.cars.forEach((c, i) => { const d = Math.hypot(c.x - pl.x, c.z - pl.z); if (d > m) m = d, k = i; }); this.cars.splice(k, 1); } if (!this.stars) { this.onEscape?.(); } } } else this.clear = 0;
    this.ui.chase(this.stars ? this.bust / 2.6 : 0, this.clear > 0);
  }
  sees(c, pl) { const d = Math.hypot(pl.x - c.x, pl.z - c.z), n = Math.ceil(d / 6); for (let k = 1; k < n; k++) { const x = c.x + (pl.x - c.x) * k / n, z = c.z + (pl.z - c.z) * k / n; for (const b of this.city.solids.near(x, z)) if (b.x1 - b.x0 > 3 && x > b.x0 && x < b.x1 && z > b.z0 && z < b.z1) return false; } return true; }
}
