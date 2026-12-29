// Helicopters and planes: easy to fly, honest about walls and the ground.
import * as T from '../vendor/three.bundle.js';
import A from './assets.js';
import { clamp, lerp, wrapAngle } from './config.js';
import { carMats, carPaint, carLamp } from './cars.js';

const blur = new T.ShaderMaterial({ transparent: true, depthWrite: false, side: T.DoubleSide, uniforms: { k: { value: 1 } }, vertexShader: 'varying vec2 q; void main(){ q=uv*2.-1.; gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.); }', fragmentShader: 'varying vec2 q; uniform float k; void main(){ float r=length(q); if(r>1.) discard; gl_FragColor=vec4(vec3(.05),(.1+.1*smoothstep(.9,1.,r))*k); }' });

/** plain wings: the source model carries another country's roundels */
function plain(g) { if (g.plain) return; g.plain = true; const c = g.trim.attributes.color; for (let i = 0; i < c.count; i++) { const r = c.getX(i), b = c.getZ(i), n = c.getY(i); if (r + n + b > 1 || b > r * 1.5) c.setXYZ(i, .1, .12, .13); } }
export function heroAir(id, color) {
  const g = A.air[id], M = A.airmeta[id], root = new T.Group(), body = new T.Group(), mats = { ...carMats, paint: carPaint(), light: carLamp(false) }; root.add(body); mats.paint.color.set(color); mats.paint.clearcoat = 0; const solid = []; if (id === 'light_attack_turboprop') plain(g);
  const rotors = M.rotors.map(([x, y, z, ax], i) => { const o = new T.Group(); o.position.set(x, y, z); body.add(o); let r = 0; for (const k in g) if (k.startsWith('rotor' + i)) { const m = new T.Mesh(g[k], mats[k.split('_')[1]]); o.add(m); solid.push(m); g[k].computeBoundingSphere(); r = Math.max(r, g[k].boundingSphere.radius); } const d = new T.Mesh(new T.PlaneGeometry(r * 2, r * 2), blur); if (ax === 1) d.rotation.x = Math.PI / 2; else if (ax === 0) d.rotation.y = Math.PI / 2; const h = new T.Group(); h.position.copy(o.position); h.add(d); h.visible = false; d.renderOrder = 4; body.add(h); return { o, ax, disc: h }; });
  for (const k of ['paint', 'trim', 'metal', 'light', 'glass']) if (g[k]) { const m = new T.Mesh(g[k], mats[k]); body.add(m); if (k !== 'glass' && k !== 'light') solid.push(m); }
  const cast = on => { for (const m of solid) { m.castShadow = on; m.receiveShadow = true; } }; cast(true);
  return { id, air: true, bike: false, helmet: null, root, body, rotors, wheels: [], meta: { size: M.size, wheels: [] }, mats, beams: [], cast, setLights() { }, brake() { }, dispose() { mats.paint.dispose(); mats.light.dispose(); } };
}

const body = [1.5, -1.5, 0];
export function fly(p, dt, inp) {
  const W = p.world, S = p.spec, s0 = Math.sin(p.h), c0 = Math.cos(p.h), high = W.floor(p.x, p.z, p.y + .3), sea = !W.dry(p.x, p.z) && !high; let floor = sea ? .6 : Math.max(0, high), hit = 0;
  if (p.plane) plane(p, dt, inp, floor, sea); else {
    p.rotor = clamp((p.rotor || 0) + dt * (p.dead > 0 ? -.4 : p.landed && !inp.up ? .25 : .6), 0, 1); const lift = clamp((p.rotor - .55) / .4, 0, 1), f = p.vx * s0 + p.vz * c0, l = p.vx * c0 - p.vz * s0; const air = p.y > floor + .05;
    const wy = p.dead > 0 ? -16 : inp.up ? S.climb * lift : inp.down ? -S.climb * .8 : air ? 0 : 0; p.vy += clamp(wy - p.vy, -13 * dt, 11 * dt * lift + (p.vy < 0 ? 9 * dt : 0)); const wf = air ? (inp.my > 0 ? inp.my * S.top : inp.my * S.top * .35) : 0, acc = S.power * (1 + (Math.sign(wf - f) !== Math.sign(f) ? .8 : 0)), nf = f + clamp(wf - f, -acc * dt, acc * dt), wl = air ? 0 : 0, nl = l + clamp(wl - l, -12 * dt, 12 * dt);
    const yaw = air ? -inp.mx * (1.35 - Math.min(.55, Math.abs(f) / 110)) : 0; p.w += (yaw - p.w) * (1 - Math.exp(-dt * 5)); p.h += p.w * dt; const s = Math.sin(p.h), c = Math.cos(p.h), carry = Math.exp(-dt * .9); // turns carry the speed round with them
    const kf = nf, kl = nl * carry; p.vx = s * kf + c * kl; p.vz = c * kf - s * kl; p.fwd = nf; p.pitch = lerp(p.pitch, air ? clamp((wf - f) * .012 + f * .0032, -.3, .38) : 0, 1 - Math.exp(-dt * 3.5)); p.roll = lerp(p.roll, air ? clamp(p.w * (.18 + Math.abs(f) * .009), -.55, .55) : 0, 1 - Math.exp(-dt * 4)); p.landed = !air;
    p.y += p.vy * dt; if (p.y > 420) { p.y = 420; p.vy = Math.min(0, p.vy); }
    if (p.y <= floor) { if (p.vy < -8) hit = -p.vy; p.y = floor; p.vy = Math.max(0, p.vy); if (Math.hypot(p.vx, p.vz) > 9) hit = Math.max(hit, Math.hypot(p.vx, p.vz) * .4); const k = Math.exp(-dt * 5); p.vx *= k; p.vz *= k; }
  }
  p.x += p.vx * dt; p.z += p.vz * dt; if (p.bound(620)) { p.edge = true; if (p.plane) p.h += dt * 2; }
  const r = p.plane ? 2.2 : 1.9, s = Math.sin(p.h), c = Math.cos(p.h); for (const o of body) { const x = p.x + s * o * (p.plane ? 1.6 : 1.3), z = p.z + c * o * (p.plane ? 1.6 : 1.3); for (const q of W.solids.hits(x, z, r, p.y + .25)) { p.x += q.nx * q.d; p.z += q.nz * q.d; const vn = p.vx * q.nx + p.vz * q.nz; if (vn < 0) { hit = Math.max(hit, -vn); p.vx -= 1.5 * vn * q.nx; p.vz -= 1.5 * vn * q.nz; if (p.plane) p.h += wrapAngle(Math.atan2(p.vx, p.vz) - p.h) * .6; } } }
  p.speed = p.plane ? p.speed : Math.hypot(p.vx, p.vz); p.rpm = p.plane ? .25 + p.thr * .7 : p.rotor * (.6 + Math.min(.35, p.speed / 200)); p.slip = 0; p.lock = 0; p.gear = 1; p.braking = 0; p.spin = (p.spin || 0) + (p.plane ? .4 + p.thr : p.rotor ** 2) * dt * 34;
  if (hit > 3 && !(p.dead > 0)) { p.onCrash?.(hit); if (hit > 7) p.hurt((hit - 5) * (p.plane ? 7 : 4)); }
}
function plane(p, dt, inp, floor, sea) {
  const S = p.spec, air = p.y > floor + .1; if (p.dead > 0) { p.thr = 0; inp = { mx: .4, my: -.8 }; } p.thr = clamp(p.thr + ((inp.gas || 0) - (inp.brake || 0)) * dt * .7, 0, 1);
  const want = S.slow * .92 + p.thr * (S.top - S.slow * .92), drag = air ? 0 : p.thr < .1 ? 14 : 2; p.speed += clamp((air || p.thr > .1 ? want : 0) - p.speed, -(9 + drag) * dt, S.power * dt) - Math.sin(p.pitch) * -6 * dt * (air ? 1 : 0);
  // stick up climbs. pitch > 0 is nose down, as the model turns about x
  const roll = air ? clamp(inp.mx, -1, 1) * 1.05 : 0; p.roll += (roll - p.roll) * (1 - Math.exp(-dt * 3)); const wp = air ? -(inp.my || 0) * .55 : Math.min(0, -(inp.my || 0) * .3); p.pitch += (wp - p.pitch) * (1 - Math.exp(-dt * 2.6)); if (air && p.speed < S.slow * .8) p.pitch = Math.max(p.pitch, .18);
  p.w = air ? -Math.tan(clamp(p.roll, -1.1, 1.1)) * 9.8 / Math.max(30, p.speed) * 2.6 : -inp.mx * Math.min(.7, p.speed * .05); p.h += p.w * dt; const cp = Math.cos(p.pitch); p.vy = air || p.speed > S.slow * .8 ? -Math.sin(p.pitch) * p.speed : 0; p.vx = Math.sin(p.h) * cp * p.speed; p.vz = Math.cos(p.h) * cp * p.speed; p.fwd = p.speed; p.y += p.vy * dt; if (p.y > 640) { p.y = 640; p.pitch = Math.max(0, p.pitch); }
  if (p.y <= floor) { p.y = floor; const hard = p.vy < -9 || Math.abs(p.roll) > .45 || sea; if (air && hard && !(p.dead > 0)) { p.pitch = -.3; p.y = floor + .3; p.onCrash?.(12); p.hurt(45); } else { p.pitch = Math.min(0, p.pitch); p.roll *= .8; } } p.landed = p.y <= floor + .1;
}
export function syncAir(p, H) { H.root.position.set(p.x, p.y, p.z); H.root.rotation.order = 'YXZ'; H.root.rotation.set(p.pitch, p.h, p.roll * (p.plane ? 1 : -1)); spin(H, p.spin, p.plane ? 1 : p.rotor); }
export function spin(H, a, k) { for (const r of H.rotors) { r.o.rotation[['x', 'y', 'z'][r.ax]] = a; r.disc.visible = k > .55; } blur.uniforms.k.value = 1; }
