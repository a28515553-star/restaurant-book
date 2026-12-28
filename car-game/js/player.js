import { clamp, lerp, wrapAngle, N, P, HALF, CURB } from './config.js';
import { circles } from './traffic.js';

export const GARAGE = [
  { id: 'taxi', name: 'تاكسي المدينة', price: 0, color: '#f2c12e', power: 5.2, top: 41, grip: 1.0, drift: .9 },
  { id: 'midsize_sedan', name: 'سيدان عائلية', price: 600, color: '#1f3f66', power: 5.8, top: 46, grip: 1.05, drift: .9 },
  { id: 'large_suv', name: 'دفع رباعي', price: 1500, color: '#e8e6df', power: 6.2, top: 48, grip: 1.0, drift: .84 },
  { id: 'midsize_pickup', name: 'بيك أب', price: 2200, color: '#7a2a1c', power: 6.6, top: 47, grip: .97, drift: .8 },
  { id: 'turbo_hatch', name: 'هاتشباك تيربو', price: 3500, color: '#d8521c', power: 8.2, top: 58, grip: 1.18, drift: .92 },
  { id: 'v8_coupe', name: 'كوبيه V8', price: 6000, color: '#b01217', power: 10.5, top: 72, grip: 1.25, drift: .8 }
];
const GEARS = [0, 11, 20, 30, 42, 56, 80];

export class Player {
  constructor(city) { this.city = city; Object.assign(this, { x: 0, z: 0, y: 0, h: 0, vx: 0, vz: 0, w: 0, steer: 0, speed: 0, rpm: .15, gear: 1, slip: 0, pitch: 0, roll: 0, pv: 0, rv: 0, spin: 0, bump: 0, braking: 0, mass: 1400, size: [1.9, 1.5, 4.5] }); this.last = { ax: 0, ay: 0 }; }
  setCar(spec, hero) { this.spec = spec; this.hero = hero; this.size = hero.meta.size; const z = hero.meta.wheels.map(w => w[1]); this.a = Math.max(...z); this.b = -Math.min(...z); }
  put(x, z, h) { Object.assign(this, { x, z, h, vx: 0, vz: 0, w: 0, steer: 0 }); }
  update(dt, inp, traffic, crowd) {
    if (!(dt > 0)) return; // a zero-length frame would divide by zero in step()
    const n = Math.max(1, Math.ceil(dt / .009)), h = dt / n; for (let i = 0; i < n; i++) this.step(h, inp); this.collide(traffic, crowd);
    this.speed = Math.hypot(this.vx, this.vz); const f = this.fwd; this.spin += f * dt; const v = Math.abs(f); let g = 1; while (g < 6 && v > GEARS[g] * this.spec.top / 62) g++; if (g !== this.gear) { this.gear = g; this.shift = .16; } this.shift = Math.max(0, (this.shift || 0) - dt);
    const lo = g > 1 ? GEARS[g - 1] * this.spec.top / 62 * .55 : 0, hi = GEARS[g] * this.spec.top / 62, want = clamp((v - lo) / (hi - lo), 0, 1) * .8 + .15 + (v < 3 ? inp.gas * .22 : 0); this.rpm = lerp(this.rpm, this.shift ? want * .75 : want, 1 - Math.exp(-dt * 9));
    // body motion on its springs, with a kick from kerbs
    const gy = this.ground(this.x + Math.sin(this.h) * 1.3, this.z + Math.cos(this.h) * 1.3), gb = this.ground(this.x - Math.sin(this.h) * 1.3, this.z - Math.cos(this.h) * 1.3), ty = (gy + gb) / 2; this.y += (ty - this.y) * Math.min(1, dt * 14);
    this.pv += ((-this.last.ax * .0065 - (gy - gb) * .33 - this.pitch) * 90 - this.pv * 9) * dt; this.rv += ((this.last.ay * .0075 - this.roll) * 80 - this.rv * 8) * dt; this.pitch += this.pv * dt; this.roll += this.rv * dt;
  }
  step(dt, inp) {
    const s = Math.sin(this.h), c = Math.cos(this.h); let f = this.vx * s + this.vz * c, l = this.vx * c - this.vz * s; const S = this.spec, v = Math.abs(f), L = this.a + this.b; // l > 0 is to the car's left (+x in its own frame)
    const max = lerp(.62, .085, clamp(v / 34, 0, 1) ** .6); this.steer += clamp(inp.steer * max - this.steer, -dt * 2.6, dt * 2.6);
    let ax = 0; const rev = inp.brake > 0 && f < .6 && !inp.gas; if (inp.gas) ax += f < -.5 ? 9 * inp.gas : inp.gas * S.power * clamp(1.15 - (v / S.top) ** 1.6 * 1.15, 0, 1); if (inp.brake) ax += rev ? (f > -9 ? -3.6 * inp.brake : 0) : -10.5 * inp.brake * Math.sign(f); this.braking = inp.brake && !rev ? 1 : inp.hand ? .6 : 0;
    ax -= Math.sign(f) * Math.min(v / dt, .25 + v * .012 + v * v * .0011 + (inp.gas ? 0 : .7)); if (inp.hand && v > .1) ax -= Math.sign(f) * Math.min(v / dt, 5.5); const f0 = f; f += ax * dt; if (!inp.gas && !rev && Math.sign(f) !== Math.sign(f0) && f0 !== 0) f = 0;
    const mu = 9.8 * S.grip, off = this.y > .08 ? .85 : 1; let ay;
    if (v < 4) { const w = f * Math.tan(this.steer) / L, k = 1 - Math.exp(-dt * 14); ay = f * this.w; this.w += (w - this.w) * k; l += (w * this.b - l) * k; this.slip = 0; }
    else { const af = Math.atan2(l + this.w * this.a, v) - this.steer * Math.sign(f), ar = Math.atan2(l - this.w * this.b, v), C = 9.5, tyre = (a, m) => -m * Math.sin(1.35 * Math.atan(C * a)), Fy = tyre(af, mu * off * 1.02), Fr = tyre(ar, mu * off * (inp.hand ? .42 : S.drift > .85 ? 1.12 : inp.gas && v < 22 ? .98 : 1.06));
      ay = (Fy * this.b * Math.cos(this.steer) + Fr * this.a) / L; const Iz = this.a * this.b * 1.25; this.w += (this.a * Fy * this.b / L - this.b * Fr * this.a / L) / Iz * dt; this.w -= this.w * dt * (inp.hand ? .5 : 1.5); l += (ay - this.w * f) * dt; f += this.w * l * dt; this.slip = clamp((Math.abs(ar) - .1) * 5, 0, 1); if (this.slip) f -= Math.sign(f) * this.slip * 2.2 * dt; }
    if (this.braking && v > 6 && inp.brake > .9) this.slip = Math.max(this.slip, .25);
    this.last.ax = lerp(this.last.ax, ax, .12); this.last.ay = lerp(this.last.ay, ay || 0, .12); this.h += this.w * dt; const s2 = Math.sin(this.h), c2 = Math.cos(this.h); this.vx = f * s2 + l * c2; this.vz = f * c2 - l * s2; this.x += this.vx * dt; this.z += this.vz * dt; this.fwd = f;
  }
  collide(traffic, crowd) {
    let hit = 0; const I = this.mass * 1.9;
    for (const [x, z, r] of circles(this)) for (const b of this.city.solids.near(x, z)) { const px = clamp(x, b.x0, b.x1), pz = clamp(z, b.z0, b.z1); let dx = x - px, dz = z - pz, d = Math.hypot(dx, dz); if (d >= r) continue; if (d < 1e-3) { const e = [[x - b.x0, -1, 0], [b.x1 - x, 1, 0], [z - b.z0, 0, -1], [b.z1 - z, 0, 1]].sort((a, q) => a[0] - q[0])[0]; dx = e[1]; dz = e[2]; d = 1; this.x += dx * (e[0] + r); this.z += dz * (e[0] + r); } else { dx /= d; dz /= d; this.x += dx * (r - d); this.z += dz * (r - d); } hit = Math.max(hit, this.impulse(px, pz, dx, dz, null, I)); }
    const near = o => Math.abs(o.x - this.x) < 10 && Math.abs(o.z - this.z) < 10;
    for (const o of [...traffic.cars, ...traffic.parked]) { if (!near(o)) continue; const A = circles(this), B = circles(o); for (const a of A) for (const b of B) { const dx = a[0] - b[0], dz = a[1] - b[1], d = Math.hypot(dx, dz), r = a[2] + b[2]; if (d >= r || d < 1e-4) continue; const nx = dx / d, nz = dz / d, k = o.mass / (o.mass + this.mass); this.x += nx * (r - d) * k; this.z += nz * (r - d) * k; o.x -= nx * (r - d) * (1 - k); o.z -= nz * (r - d) * (1 - k); const v = this.impulse(b[0] + nx * b[2], b[1] + nz * b[2], nx, nz, o, I); if (v > .4 || o.loose) o.loose = true; else if (!o.parked) { o.fx = o.x; o.fz = o.z; o.fh = o.h; o.off = 1; } hit = Math.max(hit, v); A.forEach(q => { q[0] += nx * (r - d) * k; q[1] += nz * (r - d) * k; }); } }
    if (hit > 1.2) { this.onCrash?.(hit); this.pv += (Math.random() - .5) * hit * .05; this.rv += (Math.random() - .5) * hit * .06; }
    const s = Math.sin(this.h), c = Math.cos(this.h); for (const p of crowd.people) { if (p.hidden || p.mode === 'down' || !(p.d < 7)) continue; const dx = p.x - this.x, dz = p.z - this.z, a = dx * s + dz * c, q = dx * c - dz * s; if (Math.abs(a) < this.size[2] / 2 + .22 && Math.abs(q) < this.size[0] / 2 + .18) { if (this.speed > 2.2) { if (crowd.knock(p, this.vx, this.vz, this)) { this.vx *= .93; this.vz *= .93; this.onKnock?.(p); } } else { const k = Math.sign(q) || 1; p.x += c * k * .06; p.z -= s * k * .06; } } }
  }
  /** contact impulse at a point; o null means something that does not move. returns closing speed */
  impulse(px, pz, nx, nz, o, I) {
    const rx = px - this.x, rz = pz - this.z, ox = o ? px - o.x : 0, oz = o ? pz - o.z : 0, vx = this.vx + this.w * rz - (o ? o.vx + o.w * oz : 0), vz = this.vz - this.w * rx - (o ? o.vz - o.w * ox : 0), vn = vx * nx + vz * nz; if (vn >= 0) return 0;
    const rn = rz * nx - rx * nz, on = oz * nx - ox * nz, im = 1 / this.mass, io = o ? 1 / o.mass : 0, Io = o ? o.mass * 1.9 : 1, j = -1.22 * vn / (im + io + rn * rn / I + (o ? on * on / Io : 0)); const tx = -nz, tz = nx, vt = vx * tx + vz * tz, jt = clamp(-vt * this.mass * .3, -j * .28, j * .28), jx = j * nx + jt * tx, jz = j * nz + jt * tz;
    this.vx += jx * im; this.vz += jz * im; this.w += clamp((rz * jx - rx * jz) / I, -2.2, 2.2); if (o) { o.vx -= jx * io; o.vz -= jz * io; o.w -= clamp((oz * jx - ox * jz) / Io, -2.5, 2.5); } return -vn;
  }
  ground(x, z) { const E = N * P / 2, H = P / 2 - HALF, fx = Math.abs(((x + E) % P + P) % P - P / 2), fz = Math.abs(((z + E) % P + P) % P - P / 2); return (fx < H && fz < H && Math.abs(x) < E && Math.abs(z) < E) || Math.abs(x) > E + HALF || Math.abs(z) > E + HALF ? CURB : 0; }
  sync() { const H = this.hero; H.root.position.set(this.x, this.y, this.z); H.root.rotation.y = this.h; H.body.rotation.set(this.pitch, 0, this.roll); H.body.position.y = this.bump; for (const w of H.wheels) { if (w.z > 0) w.steer.rotation.y = this.steer; w.spin.rotation.x = this.spin / w.r; } H.brake(this.braking ? 1 : 0); }
}
