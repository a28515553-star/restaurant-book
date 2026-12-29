import { clamp, lerp, wrapAngle } from './config.js';
import { circles } from './traffic.js';
import { fly, syncAir } from './air.js';
import { walk } from './foot.js';
import { sail } from './sea.js';
import { air as sky } from './weather.js';

/** model: body to use; dr: rear tyres that let go under power; snd: engine recordings */
export const GARAGE = [
  { id: 'taxi', name: 'تاكسي المدينة', price: 0, color: '#f2c12e', power: 5.2, top: 41, grip: 1.0, drift: .9, snd: 'car' },
  { id: 'classic_drift', model: 'classic_six_sedan', name: 'كلاسيك درفت', tag: 'درفت', price: 0, color: '#d9d4c7', power: 8.4, top: 50, grip: 1.05, dr: .62, snd: 'turbo', wing: 1 },
  { id: 'delivery_bike', name: 'دراجة التوصيل', tag: 'دراجة', price: 0, color: '#d8301f', power: 5.6, top: 34, grip: 1.05, drift: .9, snd: 'scooter', mass: 230 },
  { id: 'midsize_sedan', name: 'سيدان عائلية', price: 600, color: '#1f3f66', power: 5.8, top: 46, grip: 1.05, drift: .9, snd: 'car' },
  { id: 'cruiser', name: 'دراجة كروزر', tag: 'دراجة', price: 1200, color: '#5b0f12', power: 7.4, top: 50, grip: 1.05, drift: .9, snd: 'cruiser', mass: 340 },
  { id: 'large_suv', name: 'دفع رباعي', price: 1500, color: '#e8e6df', power: 6.2, top: 48, grip: 1.0, drift: .84, snd: 'suv' },
  { id: 'drift_sedan', model: 'fastback_sedan', name: 'سيدان تفحيط', tag: 'درفت', price: 2000, color: '#1553c7', power: 9.6, top: 58, grip: 1.12, dr: .58, snd: 'turbo', wing: 1 },
  { id: 'midsize_pickup', name: 'بيك أب', price: 2200, color: '#7a2a1c', power: 6.6, top: 47, grip: .97, drift: .8, snd: 'suv' },
  { id: 'turbo_hatch', name: 'هاتشباك تيربو', price: 3500, color: '#d8521c', power: 8.2, top: 58, grip: 1.18, drift: .92, snd: 'turbo' },
  { id: 'sport_bike', name: 'دراجة رياضية', tag: 'دراجة', price: 4500, color: '#0fa35a', power: 11.5, top: 76, grip: 1.22, drift: .9, snd: 'bike', mass: 260 },
  { id: 'v8_coupe', name: 'كوبيه V8', price: 6000, color: '#b01217', power: 10.5, top: 72, grip: 1.25, drift: .9, snd: 'v8' },
  { id: 'v8_drift', model: 'v8_coupe', name: 'وحش الدرفت V8', tag: 'درفت', price: 7500, color: '#5a1d9c', power: 12, top: 68, grip: 1.2, dr: .54, snd: 'v8', wing: 1 },
  { id: 'heli', model: 'turbine_helicopter', air: 'heli', name: 'هليكوبتر', tag: 'طائرة', price: 0, color: '#c9252b', top: 58, power: 9, grip: 1.1, climb: 13, hull: 160, snd: 'heli', mass: 2200 },
  { id: 'plane', model: 'light_attack_turboprop', air: 'plane', name: 'طائرة مروحية', tag: 'طائرة', price: 0, color: '#2f6f9f', top: 95, slow: 38, power: 9, grip: 1, hull: 160, snd: 'plane', mass: 3000, armed: 1 },
  { id: 'attack_heli', model: 'attack_helicopter', air: 'heli', name: 'هليكوبتر هجومية', tag: 'مسلحة', price: 5000, color: '#5d6450', top: 74, power: 11, grip: 1.2, climb: 16, hull: 320, snd: 'heli', mass: 6000, armed: 1 },
  { id: 'jet', model: 'light_jet', air: 'plane', name: 'طائرة نفاثة', tag: 'طائرة', price: 8000, color: '#e9ecee', top: 150, slow: 52, power: 11, grip: 1.05, hull: 200, snd: 'jet', mass: 5000 }
];
export const POLICE = { id: 'police', model: 'police_sedan', name: 'دورية الشرطة', price: 0, color: '#f5f7f8', power: 9.5, top: 58, grip: 1.2, drift: .92, snd: 'suv' };
const GEARS = [0, 11, 20, 30, 42, 56, 80];

export class Player {
  constructor(world) { this.world = world; Object.assign(this, { hp: 100, hull: 100, calm: 0, vy: 0, foot: false, air: null, clip: 'idle', ph: 0, x: 0, z: 0, y: 0, h: 0, vx: 0, vz: 0, w: 0, steer: 0, speed: 0, rpm: .15, gear: 1, slip: 0, pitch: 0, roll: 0, pv: 0, rv: 0, spin: 0, bump: 0, braking: 0, mass: 1400, size: [1.9, 1.5, 4.5] }); this.last = { ax: 0, ay: 0 }; }
  setCar(spec, hero) { this.spec = spec; this.hero = hero; this.size = hero.meta.size; this.air = spec.air || null; this.plane = spec.air === 'plane'; this.boat = !!spec.boat; this.room = this.sit = null; this.swim = false; this.under = 0; this.foot = false; this.hullMax = this.hull = spec.hull || 100; this.mass = spec.mass || 1400; this.down = 0; this.lean = 0; this.bike = false; if (this.boat) { this.a = this.b = 1; return; } if (this.air) { this.rotor = 0; this.thr = .55; this.a = this.b = 1.4; return; } const z = hero.meta.wheels.map(w => w[1]); this.a = Math.max(...z); this.b = -Math.min(...z); this.bike = hero.bike; this.bump = this.bv = 0; this.sus = hero.wheels.map(() => 0); }
  put(x, z, h) { this.room = this.sit = null; this.swim = false; this.under = 0; Object.assign(this, { x, z, h, y: 0, vx: 0, vz: 0, vy: 0, w: 0, steer: 0, fwd: 0, speed: 0, slip: 0, angle: 0, down: 0, pitch: 0, roll: 0, lock: 0, landed: true }); if (this.plane) { this.y = 120; this.speed = this.spec.slow * 1.4; this.thr = .55; this.rotor = 1; this.landed = false; this.vx = Math.sin(h) * this.speed; this.vz = Math.cos(h) * this.speed; } }
  /** stay on the map */
  bound(m) { const [a, b] = this.world.half, X = a + m, Z = b + m; if (Math.abs(this.x) > X) { this.x = Math.sign(this.x) * X; this.vx = 0; return true; } if (Math.abs(this.z) > Z) { this.z = Math.sign(this.z) * Z; this.vz = 0; return true; } return false; }
  /** a knock or a bullet; the vehicle takes it first */
  hurt(n, crash) { if (this.dead > 0) return; this.calm = 0; if (this.foot) this.hp -= n; else { this.hull -= n; if (crash && !this.air) this.hull = Math.max(8, this.hull); } if ((this.foot ? this.hp : this.hull) <= 0) this.onDie?.(); }
  update(dt, inp, traffic, crowd, agents = []) {
    if (!(dt > 0)) return; // a zero-length frame would divide by zero in step()
    if ((this.calm += dt) > 6) { this.hp = Math.min(100, this.hp + dt * 9); this.hull = Math.min(this.hullMax, this.hull + dt * 4); } if (this.dead > 0) { this.dead -= dt; inp = { steer: 0, gas: 0, brake: 1, hand: 1, mx: 0, my: 0 }; if (this.dead <= 0) { this.onRespawn?.(); return; } }
    if (this.foot) return walk(this, dt, inp, traffic, agents); if (this.air) return fly(this, dt, inp); if (this.boat) return sail(this, dt, inp);
    this.rough = this.world.off(this.x, this.z) > 2.9; this.bound(-6); { const b = this.world.beachAt(this.x, this.z); this.y = b ? this.world.slope(b.d) : 0; }
    if (this.down > 0) { this.down -= dt; inp = { steer: 0, gas: 0, brake: 0, hand: 1 }; const k = Math.exp(-dt * 1.6); this.vx *= k; this.vz *= k; if (this.down <= 0) this.onUp?.(); }
    const n = Math.max(1, Math.ceil(dt / .009)), h = dt / n; for (let i = 0; i < n; i++) this.step(h, inp); this.collide(traffic, crowd, agents);
    this.speed = Math.hypot(this.vx, this.vz); const f = this.fwd; this.spin += f * dt; const v = Math.abs(f); let g = 1; while (g < 6 && v > GEARS[g] * this.spec.top / 62) g++; if (g !== this.gear) { this.gear = g; this.shift = .16; } this.shift = Math.max(0, (this.shift || 0) - dt);
    const lo = g > 1 ? GEARS[g - 1] * this.spec.top / 62 * .55 : 0, hi = GEARS[g] * this.spec.top / 62, want = clamp((v - lo) / (hi - lo), 0, 1) * .8 + .15 + (v < 3 ? inp.gas * .22 : 0); this.rpm = lerp(this.rpm, this.shift ? want * .75 : want, 1 - Math.exp(-dt * 9));
    // body motion on its springs, with a kick from kerbs
    const jolt = this.rough ? Math.min(1, this.speed / 14) * (Math.random() - .5) * .9 : 0;
    this.pv += jolt * dt * 14; this.pv += ((-this.last.ax * .0065 - this.pitch) * 90 - this.pv * 9) * dt; this.rv += ((this.last.ay * .0075 - this.roll) * 80 - this.rv * 8) * dt; this.pitch += this.pv * dt; this.roll += this.rv * dt;
    // each wheel follows its own bumps; the body floats over them
    if (this.sus && !this.bike) { const e = (this.rough ? .034 : .0045) * Math.min(1, this.speed / 12); let m = 0; this.sus.forEach((s, i) => { const w = this.hero.wheels[i], x = this.spin * (this.rough ? 1.7 : 2.6) + (w ? w.z * 1.3 + w.x * 2.1 : 0), t = (Math.sin(x) + .6 * Math.sin(x * 2.3 + i)) * e; this.sus[i] = s + (t - s) * Math.min(1, dt * 28); m += this.sus[i] / this.sus.length; }); this.bv += ((m * .7 - this.bump) * 120 - this.bv * 9) * dt; this.bump = clamp(this.bump + this.bv * dt, -.05, .05); }
    if (this.bike) { const L = this.down > 0 ? 1.32 * (this.side || 1) : clamp(this.w * f / 9.8 * 1.05, -.82, .82); this.lean += (L - this.lean) * (1 - Math.exp(-dt * (this.down > 0 ? 9 : 7))); this.lift = lerp(this.lift || 0, inp.gas > .9 && this.spec.power > 11 && v > 2 && v < 17 && Math.abs(this.steer) < .12 && !this.down ? .2 : 0, Math.min(1, dt * 4)); }
  }
  step(dt, inp) {
    const s = Math.sin(this.h), c = Math.cos(this.h); let f = this.vx * s + this.vz * c, l = this.vx * c - this.vz * s; const S = this.spec, v = Math.abs(f), L = this.a + this.b; // l > 0 is to the car's left (+x in its own frame)
    const D = S.dr, beta = v > 4 ? Math.atan2(l, v) * Math.sign(f) : 0; this.angle = beta; const max = this.bike ? lerp(.5, .05, clamp(v / 30, 0, 1) ** .5) : D ? lerp(.66, .3, clamp(v / 30, 0, 1)) : lerp(.62, .085, clamp(v / 34, 0, 1) ** .6); { const go = D && v > 4 && f > 0 ? clamp(inp.steer * max + beta * .92, -.72, .72) : inp.steer * max, q = dt * (D ? 6 : 2.6); this.steer += clamp(go - this.steer, -q, q); } // drift cars counter-steer into the slide by themselves
    let ax = 0; const rev = inp.brake > 0 && f < .6 && !inp.gas; if (inp.gas) ax += f < -.5 ? 9 * inp.gas : inp.gas * S.power * (this.bike || this.shift <= 0 || !this.shift ? .93 + .15 * Math.sin(Math.PI * clamp(this.rpm, 0, 1)) : .5) * (this.boost || 1) * (this.dry ? .22 : 1) * clamp(1.15 - (v / (S.top * (this.dry ? .3 : 1))) ** 1.6 * 1.15, 0, 1); if (inp.brake) ax += rev ? (f > -9 ? -3.6 * inp.brake : 0) : -10.5 * inp.brake * Math.sign(f); this.braking = inp.brake && !rev ? 1 : inp.hand ? .6 : 0;
    ax -= Math.sign(f) * Math.min(v / dt, .25 + v * .012 + (this.rough ? v * .1 : 0) + v * v * .0011 + (inp.gas ? 0 : .7)); if (inp.hand && v > .1) ax -= Math.sign(f) * Math.min(v / dt, 5.5); const f0 = f; f += ax * dt; if (!inp.gas && !rev && Math.sign(f) !== Math.sign(f0) && f0 !== 0) f = 0;
    const mu = 9.8 * S.grip * (this.stick || 1) * (1 - .24 * sky.uWet.value) * (S.dr ? 1.45 : 1), off = this.rough ? .8 : 1; let ay;
    if (v < (D ? 2.2 : 4)) { const w = f * Math.tan(this.steer) / L, k = 1 - Math.exp(-dt * 14); ay = f * this.w; this.w += (w - this.w) * k; l += (w * this.b - l) * k; this.slip = 0; }
    else { const af = Math.atan2(l + this.w * this.a, v) - this.steer * Math.sign(f), ar = Math.atan2(l - this.w * this.b, v), C = D ? 12 : 9.5, tyre = (a, m) => -m * Math.sin(1.35 * Math.atan(C * a)), Fy = tyre(af, mu * off * (D ? 1.16 : 1.02)), loose = D && f > 0 ? 1.04 - (1.04 - D) * clamp(inp.gas * (Math.abs(inp.steer) > .15 || Math.abs(ar) > .13 ? 1 : .15) + (inp.hand ? 1 : 0), 0, 1) : 1, Fr = tyre(ar, mu * off * (D && f > 0 ? (inp.hand ? D * .8 : loose) : inp.hand ? .42 : S.drift > .85 ? 1.12 : inp.gas && v < 22 ? .98 : 1.06));
      ay = (Fy * this.b * Math.cos(this.steer) + Fr * this.a) / L; const Iz = this.a * this.b * 1.25; this.w += (this.a * Fy * this.b / L - this.b * Fr * this.a / L) / Iz * dt; this.w -= this.w * dt * (D ? 2.1 + Math.max(0, Math.abs(ar) - .62) * 26 * (Math.sign(ar) !== Math.sign(this.w) ? 1 : 0) : inp.hand ? .5 : 1.5); l += (ay - this.w * f) * dt; f += this.w * l * dt; this.slip = clamp((Math.abs(ar) - .1) * 5, 0, 1); if (this.slip) f -= Math.sign(f) * this.slip * (D ? inp.gas ? Math.max(-1, (v - 15.5) * .95) : 2.4 : 2.2) * dt; }
    if (this.braking && v > 6 && inp.brake > .9) this.lock = 1; else this.lock = 0;
    this.last.ax = lerp(this.last.ax, ax, .12); this.last.ay = lerp(this.last.ay, ay || 0, .12); this.h += this.w * dt; const s2 = Math.sin(this.h), c2 = Math.cos(this.h); this.vx = f * s2 + l * c2; this.vz = f * c2 - l * s2; this.x += this.vx * dt; this.z += this.vz * dt; this.fwd = f;
  }
  collide(traffic, crowd, agents) {
    let hit = 0; const I = this.mass * 1.9;
    for (const [x, z, r] of circles(this)) for (const q of this.world.solids.hits(x, z, r)) { this.x += q.nx * q.d; this.z += q.nz * q.d; const v = this.impulse(q.px, q.pz, q.nx, q.nz, null, I); if (v > hit) { hit = v; this.hitAt = [q.px, q.pz, q.nx, q.nz]; } }
    const near = o => Math.abs(o.x - this.x) < 10 && Math.abs(o.z - this.z) < 10;
    for (const o of [...traffic.cars, ...traffic.parked, ...agents]) { if (!near(o)) continue; const A = circles(this), B = circles(o); for (const a of A) for (const b of B) { const dx = a[0] - b[0], dz = a[1] - b[1], d = Math.hypot(dx, dz), r = a[2] + b[2]; if (d >= r || d < 1e-4) continue; const nx = dx / d, nz = dz / d, k = o.mass / (o.mass + this.mass); this.x += nx * (r - d) * k; this.z += nz * (r - d) * k; o.x -= nx * (r - d) * (1 - k); o.z -= nz * (r - d) * (1 - k); const v = this.impulse(b[0] + nx * b[2], b[1] + nz * b[2], nx, nz, o, I); if (o.agent) { if (v > .6) this.onAgent?.(o, v); } else if (v > .4 || o.loose) { o.loose = true; if (v > 2.5) this.onHitCar?.(o, v); } else if (!o.parked) { o.fx = o.x; o.fz = o.z; o.fh = o.h; o.off = 1; } if (v > hit) { hit = v; this.hitAt = [b[0] + nx * b[2], b[1] + nz * b[2], nx, nz]; } A.forEach(q => { q[0] += nx * (r - d) * k; q[1] += nz * (r - d) * k; }); } }
    if (hit > 9 && this.bike && !(this.down > 0)) { this.down = 3.4; this.side = Math.random() < .5 ? -1 : 1; this.onFall?.(); }
    if (hit > 1.2) { this.onCrash?.(hit); this.pv += (Math.random() - .5) * hit * .05; this.rv += (Math.random() - .5) * hit * .06; }
    const s = Math.sin(this.h), c = Math.cos(this.h); for (const p of crowd.people) { if (p.hidden || p.mode === 'down' || !(p.d < 7)) continue; const dx = p.x - this.x, dz = p.z - this.z, a = dx * s + dz * c, q = dx * c - dz * s; if (Math.abs(a) < this.size[2] / 2 + .22 && Math.abs(q) < this.size[0] / 2 + .18) { if (this.speed > 2.2) { if (crowd.knock(p, this.vx, this.vz, this)) { this.vx *= .93; this.vz *= .93; this.onKnock?.(p); } } else { const k = Math.sign(q) || 1; p.x += c * k * .06; p.z -= s * k * .06; } } }
  }
  /** contact impulse at a point; o null means something that does not move. returns closing speed */
  impulse(px, pz, nx, nz, o, I) {
    const rx = px - this.x, rz = pz - this.z, ox = o ? px - o.x : 0, oz = o ? pz - o.z : 0, vx = this.vx + this.w * rz - (o ? o.vx + o.w * oz : 0), vz = this.vz - this.w * rx - (o ? o.vz - o.w * ox : 0), vn = vx * nx + vz * nz; if (vn >= 0) return 0;
    const rn = rz * nx - rx * nz, on = oz * nx - ox * nz, im = 1 / this.mass, io = o ? 1 / o.mass : 0, Io = o ? o.mass * 1.9 : 1, j = -1.22 * vn / (im + io + rn * rn / I + (o ? on * on / Io : 0)); const tx = -nz, tz = nx, vt = vx * tx + vz * tz, jt = clamp(-vt * this.mass * .3, -j * .28, j * .28), jx = j * nx + jt * tx, jz = j * nz + jt * tz;
    this.vx += jx * im; this.vz += jz * im; this.w += clamp((rz * jx - rx * jz) / I, -2.2, 2.2); if (o) { o.vx -= jx * io; o.vz -= jz * io; o.w -= clamp((oz * jx - ox * jz) / Io, -2.5, 2.5); } return -vn;
  }
  sync() { const H = this.hero; if (this.foot || !H) return; if (this.air) return syncAir(this, H); if (this.boat) { H.root.position.set(this.x, this.y, this.z); H.root.rotation.order = 'YXZ'; H.root.rotation.set(this.pitch, this.h, this.roll); return; } H.root.position.set(this.x, this.y, this.z); H.root.rotation.order = 'YXZ'; H.root.rotation.set(this.bike ? -(this.lift || 0) : 0, this.h, this.bike ? -this.lean : 0); if (this.bike) { H.root.position.y += (this.lift || 0) * this.b + (this.down > 0 ? .12 : 0); H.body.rotation.set(this.pitch * .5, 0, 0); } else H.body.rotation.set(this.pitch, 0, this.roll); H.body.position.y = this.bump; for (let i = 0; i < H.wheels.length; i++) { const w = H.wheels[i]; if (this.sus && !this.bike) w.steer.position.y = w.r + (this.sus[i] || 0); if (w.z > 0) w.steer.rotation.y = this.bike ? this.steer * .6 : this.steer; w.spin.rotation.x = this.spin / w.r; } H.brake(this.braking ? 1 : 0); }
}
