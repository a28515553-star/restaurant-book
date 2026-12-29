// Drivers with somewhere to be: police in pursuit, street racers, a getaway car and armed gangs. Real velocities, so they can be shoved.
import { clamp, lerp, wrapAngle } from './config.js';
import { circles } from './traffic.js';

export class Agent {
  constructor(o) { Object.assign(this, { x: 0, z: 0, y: 0, h: 0, vx: 0, vz: 0, w: 0, spin: 0, steer: 0, brake: 0, stuck: 0, rev: 0, agent: true, mass: 1700, top: 30, acc: 7, lane: 2.6, color: '#ffffff', hp: 100, gun: 1 + Math.random() * 2 }, o); }
  put(x, z, h) { Object.assign(this, { x, z, h, vx: 0, vz: 0, w: 0, stuck: 0, rev: 0, path: null, tries: 0 }); }
  get v() { return Math.hypot(this.vx, this.vz); }
  /** drive towards a point; want = speed to hold */
  drive(dt, tx, tz, want, world, others) {
    if (this.dead) want = 0; const s = Math.sin(this.h), c = Math.cos(this.h); let f = this.vx * s + this.vz * c, l = this.vx * c - this.vz * s; const a = Math.atan2(tx - this.x, tz - this.z), e = this.dead ? 0 : wrapAngle(a - this.h), v = Math.abs(f);
    // swerve round what is ahead
    let dodge = 0; for (const o of others) { if (o === this) continue; const dx = o.x - this.x, dz = o.z - this.z; if (Math.abs(dx) > 26 || Math.abs(dz) > 26) continue; const al = dx * s + dz * c, la = dx * c - dz * s; if (al > 1 && al < 6 + v * .9 && Math.abs(la) < 2.5) { const rel = v - ((o.vx || 0) * s + (o.vz || 0) * c); if (rel > 1) { dodge -= (Math.sign(la) || 1) * (.5 - al / (12 + v * 1.8)) * 1.1; if (al < 5 + rel * .32) want = Math.min(want, Math.max(3, v - rel * .5)); } } }
    let aim = clamp(e * 1.9 + dodge, -1, 1); want = Math.min(want, lerp(want, 8.5, clamp((Math.abs(e) - .22) * 1.5, 0, 1)));
    if (this.rev > 0) { this.rev -= dt; aim = -this.revS; f = lerp(f, -6, 1 - Math.exp(-dt * 3)); } else { const u = clamp((want - f) * 1.6, -11, this.acc * clamp(1.2 - f / (this.top * 1.25), .1, 1)); f += u * dt; this.brake = u < -2; if (want > 4 && v < 1.2) { this.stuck += dt; if (this.stuck > 1.3) { this.stuck = 0; this.tries = (this.tries || 0) + 1; this.rev = 1.1; this.revS = Math.sign(e) || 1; this.path = null; } } else { this.stuck = 0; if (v > 6) this.tries = 0; } }
    const wMax = Math.min(2.1, 10.5 / Math.max(v, 1), v * .42), wWant = aim * wMax * (f < 0 ? -1 : 1) * (this.rev > 0 ? -1 : 1); this.w += (wWant - this.w) * (1 - Math.exp(-dt * 7)); this.steer = clamp(aim * .45, -.5, .5); l *= Math.exp(-dt * 5.5); this.h += this.w * dt; const s2 = Math.sin(this.h), c2 = Math.cos(this.h); this.vx = f * s2 + l * c2; this.vz = f * c2 - l * s2; this.x += this.vx * dt; this.z += this.vz * dt; this.spin += f * dt; this.roll = lerp(this.roll || 0, clamp(this.w * f * .006, -.06, .06), .1);
    for (const [x, z, r] of circles(this)) for (const q of world.solids.hits(x, z, r)) { this.x += q.nx * q.d; this.z += q.nz * q.d; const vn = this.vx * q.nx + this.vz * q.nz; if (vn < 0) { this.vx -= 1.25 * vn * q.nx; this.vz -= 1.25 * vn * q.nz; } }
    for (const o of others) { if (o === this || Math.abs(o.x - this.x) > 8 || Math.abs(o.z - this.z) > 8) continue; this.bump(o); }
  }
  bump(o) { if ((o.y || 0) > 2.5) return; const A = circles(this), B = circles(o); for (const a of A) for (const b of B) { const dx = a[0] - b[0], dz = a[1] - b[1], d = Math.hypot(dx, dz), r = a[2] + b[2]; if (d >= r || d < 1e-3) continue; const nx = dx / d, nz = dz / d, p = r - d, k = o.mass / (o.mass + this.mass); this.x += nx * p * k; this.z += nz * p * k; o.x -= nx * p * (1 - k); o.z -= nz * p * (1 - k); const vn = (this.vx - (o.vx || 0)) * nx + (this.vz - (o.vz || 0)) * nz; if (vn < 0) { const j = -1.2 * vn; this.vx += nx * j * k; this.vz += nz * j * k; if (!o.agent) { o.vx = (o.vx || 0) - nx * j * (1 - k); o.vz = (o.vz || 0) - nz * j * (1 - k); o.w = (o.w || 0) + (Math.random() - .5) * j * .1; if (-vn > 1.2) o.loose = true; } else { o.vx -= nx * j * (1 - k); o.vz -= nz * j * (1 - k); } this.onBump?.(o, -vn); } return; } }
  /** along the streets to a place, keeping right */
  go(dt, tx, tz, speed, world, others, straight = false) {
    if (straight) { this.drive(dt, tx, tz, speed, world, others); return; }
    if (!this.path || (this.re -= dt) < 0) { this.path = world.route(this.x, this.z, this.h, tx, tz); this.k = 1; this.re = 1.4 + Math.random() * .5; const q = world.nearest(this.x, this.z, 25); this.offs = !q ? 0 : q.e.one ? clamp((this.lane - 2.6) * 1.2, -q.e.w / 2 + 1.6, q.e.w / 2 - 1.6) : Math.min(this.lane, Math.max(0, q.e.w / 2 - 1.2)); }
    const P = this.path; let k = this.pk = this.re > 1.38 ? 1 : this.pk || 1; const dist = i => Math.hypot(P[i][0] - this.x, P[i][1] - this.z); while (k < P.length - 1) { const a = P[k - 1], b = P[k], ex = b[0] - a[0], ez = b[1] - a[1], t = ((this.x - a[0]) * ex + (this.z - a[1]) * ez) / (ex * ex + ez * ez || 1); if (t > .98 || dist(k) < 3) k++; else break; } this.pk = k;
    if (k >= P.length - 1 && Math.hypot(tx - this.x, tz - this.z) < 26) { this.drive(dt, tx, tz, speed, world, others); return; }
    const a = P[k - 1], b = P[k], ex = b[0] - a[0], ez = b[1] - a[1], L = Math.hypot(ex, ez) || 1, t0 = clamp(((this.x - a[0]) * ex + (this.z - a[1]) * ez) / L, 0, L); let need = 9 + this.v * .55, i = k, from = [a[0] + ex / L * t0, a[1] + ez / L * t0], dx = ex / L, dz = ez / L; const h0 = Math.atan2(dx, dz); let slow = speed, run = 0;
    while (i < P.length) { const q = P[i], d = Math.hypot(q[0] - from[0], q[1] - from[1]); if (d > .01) { dx = (q[0] - from[0]) / d; dz = (q[1] - from[1]) / d; } if (d >= need) { from = [from[0] + dx * need, from[1] + dz * need]; break; } need -= d; from = q; i++; }
    let hp = h0, m = k; let pt = [a[0] + ex / L * t0, a[1] + ez / L * t0]; while (m < P.length && run < 75) { const q = P[m], d = Math.hypot(q[0] - pt[0], q[1] - pt[1]); if (d > .5) { const h = Math.atan2(q[0] - pt[0], q[1] - pt[1]), turn = Math.abs(wrapAngle(h - hp)); if (turn > .12) { const vt = turn > 1 ? 9.5 : 9.5 + (1 - turn) * 17; slow = Math.min(slow, Math.sqrt(vt * vt + 2 * 7 * Math.max(0, run - 9))); } hp = h; } run += d; pt = q; m++; } // brake for the bends ahead
    this.drive(dt, from[0] - dz * this.offs, from[1] + dx * this.offs, slow, world, others);
  }
}

export class Police {
  constructor(world, traffic, ui) { Object.assign(this, { world, traffic, ui, cars: [], stars: 0, heat: 0, clear: 0, bust: 0, on: true, floor: 0, block: 8, heli: { on: false, x: 0, y: 0, z: 0, h: 0, vx: 0, vz: 0, t: 0, cool: 0, p: 0, r: 0 } }); }
  reset() { this.cars = []; this.stars = 0; this.heat = 0; this.clear = 0; this.bust = 0; this.floor = 0; this.block = 8; this.heli.cool = 0; this.eye = false; this.ui.wanted(0); }
  /** heat adds up; every full point is one more star */
  add(n, why) { if (!this.on || this.quiet) return; this.heat = Math.min(5, this.heat + n); const s = Math.floor(this.heat + 1e-6); this.clear = 0; if (s > this.stars) { this.stars = s; this.ui.wanted(s); if (why) this.ui.toast(why, 'bad'); this.onStar?.(s); } }
  set(n) { this.heat = this.stars = n; this.clear = 0; this.ui.wanted(n); }
  near(pl, r) { return this.cars.some(c => Math.hypot(c.x - pl.x, c.z - pl.z) < r) || this.traffic.cars.some(c => c.id === 'police_sedan' && !c.dead && Math.hypot(c.x - pl.x, c.z - pl.z) < r); }
  /** cars across the road ahead of a fast driver, with a gap to thread */
  barrier(pl, others) {
    const W = this.world, v = Math.hypot(pl.vx, pl.vz), n = clamp(v * 6.5, 95, 170), q = W.nearest(pl.x + pl.vx / v * n, pl.z + pl.vz / v * n, 45, e => e.ok && e.len > 30 && e.w >= 6.5); if (!q) return false; const e = q.e, s = clamp(q.s, 14, e.len - 14), k = e.w > 11 ? 3 : 2, made = []; if (Math.hypot(q.x - pl.x, q.z - pl.z) < 70) return false;
    for (let i = 0; i < k; i++) { const m = W.at(e, s + (i % 2 ? 2.5 : -2.5), (i - (k - 1) / 2) * (e.w / k + .6), 1), c = new Agent({ id: 'police_sedan', color: '#f5f7f8', size: this.size, police: true, hold: true, ph: i / k, t: 0, mass: 1900 }); if (others.some(o => Math.hypot(o.x - m.x, o.z - m.z) < 5)) continue; c.put(m.x, m.z, m.h + Math.PI / 2 + (i % 2 ? .3 : -.3)); c.onBump = (o, u) => { if (o === pl) this.onHit?.(u, c); }; made.push(c); }
    if (!made.length) return false; this.cars.push(...made); this.ui.toast('حاجز شرطة أمامك!', 'bad'); return true;
  }
  /** the helicopter keeps above the player; while it sees them there is no slipping away */
  fly(dt, pl) {
    const H = this.heli, want = this.stars >= 4; H.cool = Math.max(0, H.cool - dt); if (!H.on) { this.eye = false; if (want && !H.cool) { const a = Math.random() * 6.28; Object.assign(H, { on: true, x: pl.x + Math.sin(a) * 260, z: pl.z + Math.cos(a) * 260, y: 70, vx: 0, vz: 0, t: 0 }); this.ui.toast('هليكوبتر الشرطة فوقك!', 'bad'); } return; }
    H.t += dt; const stay = want && H.t < 55, dx = pl.x + pl.vx * .7 - H.x, dz = pl.z + pl.vz * .7 - H.z, d = Math.hypot(dx, dz) || 1, go = stay ? clamp((d - 15) * .7, -8, 46) : -40, vx = dx / d * go, vz = dz / d * go, k = 1 - Math.exp(-dt * 1.3); H.vx += (vx - H.vx) * k; H.vz += (vz - H.vz) * k; H.x += H.vx * dt; H.z += H.vz * dt; H.y = lerp(H.y, stay ? Math.max(36, pl.y + 26) : 95, 1 - Math.exp(-dt * .7)); const v = Math.hypot(H.vx, H.vz); if (v > 3) H.h += wrapAngle(Math.atan2(H.vx, H.vz) - H.h) * (1 - Math.exp(-dt * 2)); H.p = lerp(H.p, clamp(v * .006, 0, .24), .05); H.spin = (H.spin || 0) + dt * 30;
    this.eye = stay && d < 95 && this.world.solids.sees(H.x, H.y, H.z, pl.x, pl.y + 1.2, pl.z); if (!stay && d > 330) { H.on = false; H.cool = want ? 32 : 0; }
  }
  update(dt, pl, others) {
    const W = this.world; this.fly(dt, pl); if (this.stars >= 3 && !this.floor && !pl.foot && !pl.air && pl.speed > 9 && (this.block -= dt) < 0) this.block = this.barrier(pl, others) ? 24 + Math.random() * 14 : 2; for (const c of this.cars) if (c.dead) c.gone -= dt; if (this.cars.some(c => c.gone < 0)) this.cars = this.cars.filter(c => !(c.gone < 0));
    if (!this.stars) { if (this.heat > 0) this.heat = Math.max(0, this.heat - dt * .02); if (this.cars.length) this.cars = this.cars.filter(c => { c.go(dt, c.x + Math.sin(c.h) * 40, c.z + Math.cos(c.h) * 40, 10, W, others, true); return Math.hypot(c.x - pl.x, c.z - pl.z) < 110 && (c.t = (c.t || 0) + dt) < 12; }); this.ui.chase(0, false); return; }
    const live = this.cars.filter(c => !c.dead && !c.hold); for (let n = live.length; n < this.stars; n++) { const c = new Agent({ id: 'police_sedan', color: '#f5f7f8', size: this.size, top: 40, acc: 8.5, ph: Math.random(), police: true, side: (live.length % 3 - 1) * 2.4 }); c.put(...W.spot(pl, 85 + n * 12, others)); c.onBump = (o, v) => { if (o === pl) this.onHit?.(v, c); }; this.cars.push(c); live.push(c); }
    const up = pl.y > 12; let close = 1e9; for (const c of this.cars) {
      const dx = pl.x - c.x, dz = pl.z - c.z, d = Math.hypot(dx, dz); if (c.dead) { c.drive(dt, c.x, c.z, 0, W, []); continue; } if (c.hold) { c.t += dt; if (Math.abs(dx) < 9 && Math.abs(dz) < 9 && !pl.foot) c.bump(pl); if (c.v > .05) { c.x += c.vx * dt; c.z += c.vz * dt; c.vx *= Math.exp(-dt * 3); c.vz *= Math.exp(-dt * 3); } if (c.t > 6 && (d > 210 || (d > 70 && dx * pl.vx + dz * pl.vz > 0))) { c.dead = true; c.gone = 0; } continue; } close = Math.min(close, Math.hypot(d, pl.y)); if (d > 260 || (c.tries > 3 && d > 45)) { c.put(...W.spot(pl, 95, others)); continue; }
      const lead = Math.min(1.1, d / 34), tx = pl.x + pl.vx * lead, tz = pl.z + pl.vz * lead, sight = d < 60 && this.sees(c, pl), top = Math.min(c.top, 12 + this.stars * 1.8 + pl.speed * .4 + Math.max(0, d - 40) * .12);
      if (sight && this.stars >= 3 && (c.gun -= dt) < 0) { c.gun = 2.9 + Math.random() * 2.4; this.onShoot?.(c, d); }
      if (sight && !up) { const sp = d < 13 ? Math.min(top, pl.speed + (pl.speed < 2 ? Math.max(0, d - (pl.foot ? 7.5 : 5.5)) * .9 : 3.5 + this.stars)) : top, s = d > 9 ? c.side : 0; c.drive(dt, tx + Math.cos(pl.h) * s, tz - Math.sin(pl.h) * s, sp, W, others.filter(o => o !== pl)); if (!pl.foot) c.bump(pl); } else if (up && d < 30) c.drive(dt, c.x + Math.sin(c.h) * 9, c.z + Math.cos(c.h) * 9, 0, W, others); else c.go(dt, pl.x, pl.z, top, W, others.filter(o => o !== pl));
    }
    // caught when stopped next to a patrol car; gone when none has been near for a while
    if (!up && pl.speed < (pl.foot ? 1 : 1.8) && close < 8.5) { this.bust += dt; if (this.bust > 6.5) { this.bust = 0; this.onBust?.(); return; } } else this.bust = Math.max(0, this.bust - dt * 1.5);
    if (close > 78 && !this.eye && this.stars > this.floor) { this.clear += dt; if (this.clear > 7) { this.clear = 3; this.stars--; this.heat = this.stars; this.ui.wanted(this.stars); while (this.cars.filter(c => !c.hold).length > this.stars) { let k = 0, m = 0; this.cars.forEach((c, i) => { const d = c.hold ? 0 : Math.hypot(c.x - pl.x, c.z - pl.z); if (d > m) m = d, k = i; }); this.cars.splice(k, 1); } if (!this.stars) { this.onEscape?.(); } } } else this.clear = 0;
    this.ui.chase(this.stars ? this.bust / 6.5 : 0, this.clear > 0);
  }
  sees(c, pl) { return this.world.solids.sees(c.x, 1.2, c.z, pl.x, pl.y + 1.2, pl.z); }
}
