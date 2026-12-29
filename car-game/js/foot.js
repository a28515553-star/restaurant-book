// The driver on foot: walking relative to the camera, standing on roofs, falling off them.
import { clamp, wrapAngle } from './config.js';
import { circles } from './traffic.js';
import { wave, LEVEL } from './sea.js';
import { air } from './weather.js';
import { uniforms } from './city.js';

export function walk(p, dt, inp, traffic, agents) {
  const W = p.world, R = p.room, m = Math.min(1, Math.hypot(inp.mx, inp.my)); if (p.sit) { if (m > .4 || inp.up || p.dead > 0) { p.sit = null; } else { p.vx = p.vz = p.vy = p.speed = p.fwd = 0; p.x = p.sit.x; p.z = p.sit.z; p.y = p.sit.y; p.h = p.sit.h; if (p.eat > 0) p.eat -= dt; p.clip = p.eat > 0 ? 'eat' : 'sit'; p.ph += dt * (p.eat > 0 ? .35 : .1); return; } }
  const top = LEVEL + wave(p.x, p.z, uniforms.uTime.value, air.uWind.value), bed = R ? 0 : W.floor(p.x, p.z, p.y); if (!R && bed < top - 1.25 && p.y < top - 1.15) return swim(p, dt, inp, m, top, bed); if (p.swim) { p.swim = false; p.under = 0; p.onWater?.(false); }
  const wade = !R && p.y < top ? .55 : 1, run = inp.run ?? m > .62, v = (m < .12 ? 0 : inp.run ? 5.6 : run ? (R ? 3.4 : 5.4) : 2) * wade, dir = p.aim - Math.atan2(inp.mx, inp.my), k = 1 - Math.exp(-dt * (p.air0 ? 3 : 11));
  p.vx += (Math.sin(dir) * v - p.vx) * k; p.vz += (Math.cos(dir) * v - p.vz) * k; p.x += p.vx * dt; p.z += p.vz * dt; if (!R) p.bound(-4);
  if (R) { p.dtr = dt; R.push(p); } else for (const q of W.solids.hits(p.x, p.z, .34, p.y + .1)) { if (q.b.car) continue; p.x += q.nx * q.d; p.z += q.nz * q.d; }
  if (p.y < 1) for (const c of [...traffic.cars, ...traffic.parked, ...agents]) { if (!(Math.abs(c.x - p.x) < 8) || !(Math.abs(c.z - p.z) < 8)) continue; for (const [x, z, r] of circles(c)) { const dx = p.x - x, dz = p.z - z, d = Math.hypot(dx, dz) || 1, R = r + .3; if (d < R) { p.x += dx / d * (R - d); p.z += dz / d * (R - d); const cv = Math.hypot(c.vx || 0, c.vz || 0); if (cv > 5 && !(p.safe > 0)) { p.safe = 1.2; p.hurt(cv * 2.4); p.vx += c.vx * .5; p.vz += c.vz * .5; p.onBumped?.(cv); } } } }
  p.safe = Math.max(0, (p.safe || 0) - dt); const g = R ? R.floor(p.x, p.z, p.y) : W.floor(p.x, p.z, p.y); p.air0 = p.y > g + .3; if (inp.up && !p.jumped && p.y <= g + .05 && !(p.dead > 0)) { p.vy = 5; p.y = g + .06; p.onJump?.(); } p.jumped = inp.up; if (p.y > g + (p.vy > 0 ? .02 : p.vy < -1 ? .02 : .28)) { p.vy -= 15 * dt; p.y += p.vy * dt; if (p.y <= g) { p.y = g; if (p.vy < -11) p.hurt((-p.vy - 10) * 6); p.vy = 0; } } else { p.y = g; p.vy = 0; }
  p.speed = Math.hypot(p.vx, p.vz); const face = p.armed > 0 ? p.aim : p.speed > .4 ? Math.atan2(p.vx, p.vz) : p.h; p.armed = Math.max(0, (p.armed || 0) - dt); p.h += wrapAngle(face - p.h) * (1 - Math.exp(-dt * 13)); p.fwd = p.speed; p.w = 0;
  p.clip = p.dead > 0 ? 'fall' : p.air0 && p.vy > -7 && p.armed <= 0 ? 'jump' : p.armed > 0 ? (p.speed > .8 ? 'aimrun' : 'aim') : p.speed > 3 ? 'run' : p.speed > .4 ? 'walk' : 'idle'; if (p.dead > 0) p.f = clamp((2.6 - p.dead) * 2.4, 0, 1); p.ph += p.speed > .4 ? p.speed * dt / (p.clip === 'run' ? 2.5 : p.clip === 'aimrun' ? 2 : 1.42) : dt * .25; p.rpm = 0; p.slip = p.lock = 0; p.braking = 0;
}
/** in the water: float by default, down to dive, up to surface, air for half a minute */
function swim(p, dt, inp, m, top, bed) {
  if (!p.swim) { p.swim = true; p.breath = 1; p.onWater?.(true, Math.min(1, -p.vy / 8 + .3)); p.vy *= .3; }
  const W = p.world, fast = inp.run ?? m > .75, v = m < .12 ? 0 : fast ? 2.7 : 1.5, dir = p.aim - Math.atan2(inp.mx, inp.my), k = 1 - Math.exp(-dt * 2.6); p.vx += (Math.sin(dir) * v - p.vx) * k; p.vz += (Math.cos(dir) * v - p.vz) * k; p.x += p.vx * dt; p.z += p.vz * dt; p.bound(500);
  for (const q of W.solids.hits(p.x, p.z, .4, p.y + 1.2)) { if (q.b.car) continue; p.x += q.nx * q.d; p.z += q.nz * q.d; }
  const float = top - 1.42, dive = inp.down && !(p.dead > 0), under = p.y < float - .45, want = dive ? -1.7 : inp.up ? 1.9 : under ? .35 : (float - p.y) * 3.5; p.vy += (want - p.vy) * (1 - Math.exp(-dt * 3)); p.y += p.vy * dt; if (p.y > float + .12) { p.y = float + .12; p.vy = 0; } p.y = Math.max(p.y, bed - .75); p.under = p.y < float - .3 ? 1 : 0; p.breath = p.under ? Math.max(0, p.breath - dt / 30) : Math.min(1, p.breath + dt / 3); if (!p.breath) p.hurt(dt * 14); if (p.under) p.calm = 0;
  p.speed = Math.hypot(p.vx, p.vz); if (p.speed > .3) p.h += wrapAngle(Math.atan2(p.vx, p.vz) - p.h) * (1 - Math.exp(-dt * 4)); p.fwd = p.speed; p.w = 0; p.armed = 0; p.clip = p.dead > 0 ? 'fall' : p.speed > .55 || p.under ? 'swim' : 'tread'; if (p.dead > 0) p.f = clamp((2.6 - p.dead) * 2.4, 0, 1); const was = Math.floor(p.ph * 2); p.ph += dt * (p.speed > .55 ? .45 + p.speed * .22 : .5); if (Math.floor(p.ph * 2) !== was && p.speed > .55 && !p.under) p.onStroke?.(); p.rpm = 0; p.slip = p.lock = 0; p.braking = 0; p.air0 = false;
}
