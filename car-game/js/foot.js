// The driver on foot: walking relative to the camera, standing on roofs, falling off them.
import { clamp, wrapAngle } from './config.js';
import { circles } from './traffic.js';

export function walk(p, dt, inp, traffic, agents) {
  const W = p.world, m = Math.min(1, Math.hypot(inp.mx, inp.my)), run = m > .62, v = m < .12 ? 0 : run ? 5.4 : 2, dir = p.aim - Math.atan2(inp.mx, inp.my), k = 1 - Math.exp(-dt * 11);
  p.vx += (Math.sin(dir) * v - p.vx) * k; p.vz += (Math.cos(dir) * v - p.vz) * k; p.x += p.vx * dt; p.z += p.vz * dt; p.bound(-4);
  for (const q of W.solids.hits(p.x, p.z, .34, p.y + .1)) { p.x += q.nx * q.d; p.z += q.nz * q.d; }
  if (p.y < 1) for (const c of [...traffic.cars, ...traffic.parked, ...agents]) { if (!(Math.abs(c.x - p.x) < 8) || !(Math.abs(c.z - p.z) < 8)) continue; for (const [x, z, r] of circles(c)) { const dx = p.x - x, dz = p.z - z, d = Math.hypot(dx, dz) || 1, R = r + .3; if (d < R) { p.x += dx / d * (R - d); p.z += dz / d * (R - d); const cv = Math.hypot(c.vx || 0, c.vz || 0); if (cv > 5 && !(p.safe > 0)) { p.safe = 1.2; p.hurt(cv * 2.4); p.vx += c.vx * .5; p.vz += c.vz * .5; p.onBumped?.(cv); } } } }
  p.safe = Math.max(0, (p.safe || 0) - dt); const g = W.floor(p.x, p.z, p.y); if (p.y > g + .02) { p.vy -= 15 * dt; p.y += p.vy * dt; if (p.y <= g) { p.y = g; if (p.vy < -11) p.hurt((-p.vy - 10) * 6); p.vy = 0; } } else { p.y = g; p.vy = 0; }
  p.speed = Math.hypot(p.vx, p.vz); const face = p.armed > 0 ? p.aim : p.speed > .4 ? Math.atan2(p.vx, p.vz) : p.h; p.armed = Math.max(0, (p.armed || 0) - dt); p.h += wrapAngle(face - p.h) * (1 - Math.exp(-dt * 13)); p.fwd = p.speed; p.w = 0;
  p.clip = p.dead > 0 ? 'fall' : p.armed > 0 ? (p.speed > .8 ? 'aimrun' : 'aim') : p.speed > 3 ? 'run' : p.speed > .4 ? 'walk' : 'idle'; if (p.dead > 0) p.f = clamp((2.6 - p.dead) * 2.4, 0, 1); p.ph += p.speed > .4 ? p.speed * dt / (p.clip === 'run' ? 2.5 : p.clip === 'aimrun' ? 2 : 1.42) : dt * .25; p.rpm = 0; p.slip = p.lock = 0; p.braking = 0;
}
