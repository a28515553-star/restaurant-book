import * as T from '../vendor/three.bundle.js';
import A, { loadHi } from './assets.js';
import { worn } from './wear.js';

export const lightGain = { uHead: { value: 1 } };
/** cheap: no clear coat, no normal detail; phones spend most of their time on these */
let cheap = false;
const paint = () => { const m = new T.MeshPhysicalMaterial({ vertexColors: true, metalness: .35, roughness: .38, clearcoat: 1, clearcoatRoughness: .04, envMapIntensity: 1.15 }); m.userData.plain = cheap; return worn(m, 'paint'); };
/** cheap: no clear coat, no normal detail; phones spend most of their time on these */

const trim = () => new T.MeshStandardMaterial({ vertexColors: true, metalness: .1, roughness: .72 });
const metal = () => new T.MeshStandardMaterial({ vertexColors: true, metalness: .9, roughness: .28 });
const glass = () => new T.MeshPhysicalMaterial({ color: '#0b1012', metalness: .1, roughness: .03, transparent: true, opacity: .66, side: T.DoubleSide, forceSinglePass: true, depthWrite: false, envMapIntensity: 1.6, clearcoat: 1 });
/** lamps: red vertices glow with the brake, the others with the headlights. colour attribute r = brake, g = head */
function lamp(inst) {
  const m = new T.MeshBasicMaterial({ vertexColors: true });
  m.userData.brake = { value: 0 };
  m.onBeforeCompile = s => {
    s.uniforms.uHead = lightGain.uHead; s.uniforms.uBrake = m.userData.brake;
    s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\nattribute float aBrake; uniform float uHead,uBrake;').replace('#include <color_vertex>', `vColor=vec4(color,1.0); { float red=step(color.g*2.2,color.r)*step(color.b*2.2,color.r); float br=${inst ? 'aBrake' : 'uBrake'}; vColor.rgb*=mix(.75+uHead*2.6,.45+uHead*.9+br*5.0,red); }`);
  };
  m.customProgramCacheKey = () => 'lamp' + inst; return m;
}
const M = { paint: paint(), trim: trim(), metal: metal(), glass: glass(), light: lamp(true) };
export function carQuality(low) { cheap = low; M.paint.userData.plain = low; for (const m of [M.paint, M.glass]) { m.clearcoat = low ? 0 : 1; m.needsUpdate = true; } }
const PARTS = ['paint', 'trim', 'metal', 'light', 'plate', 'glass'];
const MAT = p => M[p === 'plate' ? 'trim' : p];
/** soft contact shadow: the sun's shadow map alone leaves cars floating */
const blob = (() => { const c = document.createElement('canvas'); c.width = 64; c.height = 128; const g = c.getContext('2d'); g.filter = 'blur(9px)'; g.fillStyle = '#000'; g.fillRect(13, 14, 38, 100); const m = new T.MeshBasicMaterial({ map: new T.CanvasTexture(c), transparent: true, opacity: .8, depthWrite: false, polygonOffset: true, polygonOffsetFactor: -3, polygonOffsetUnits: -3 }); return { g: new T.PlaneGeometry(1, 1).rotateX(-Math.PI / 2), m }; })();
const BLOB = [1.5, 1.22];

/** one mesh out of several: the chrome of distant cars does not need a material of its own */
function join(...a) { a = a.filter(Boolean); if (!a.length) return null; return a.length === 1 ? a[0] : T.mergeGeometries(a.map(g => { const q = g.clone(); q.deleteAttribute('uv'); return q; })); }

/** every traffic / parked car of one model, drawn with one instanced mesh per material */
class Model {
  constructor(id, max, scene) {
    const g0 = A.cars[id].lo, g = { paint: g0.paint, light: g0.light, glass: g0.glass, trim: join(g0.trim, g0.metal, g0.plate), wheel: join(g0.wheel_trim, g0.wheel_metal), rear: join(g0.rear_trim, g0.rear_metal) }; this.meta = A.meta[id]; this.n = 0; this.max = max; this.meshes = []; this.wheels = [];
    const mk = (geo, mat, count, color) => { const m = new T.InstancedMesh(geo, mat, count); m.frustumCulled = false; m.castShadow = mat !== M.glass; m.receiveShadow = true; if (color) m.instanceColor = new T.InstancedBufferAttribute(new Float32Array(count * 3), 3); scene.add(m); return m; };
    for (const p of PARTS) if (g[p]) { const m = mk(g[p], MAT(p), max, p === 'paint'); m.userData.part = p; if (p === 'light') { this.brake = new T.InstancedBufferAttribute(new Float32Array(max), 1); g[p].setAttribute('aBrake', this.brake); m.castShadow = false; } if (p === 'paint') { this.wear = new T.InstancedBufferAttribute(new Float32Array(max), 1); m.geometry = g[p].clone(); m.geometry.setAttribute('aWear', this.wear); } this.meshes.push(m); }
    this.per = g.rear ? 1 : this.meta.wheels.length; this.wheels.push(mk(g.wheel, M.trim, max * this.per)); if (g.rear) this.wheels.push(mk(g.rear, M.trim, max));
  }
}
const q = new T.Quaternion(), e = new T.Euler(0, 0, 0, 'YXZ'), v = new T.Vector3(), one = new T.Vector3(1, 1, 1), m0 = new T.Matrix4(), m1 = new T.Matrix4(), flip = new T.Vector3(-1, 1, 1), col = new T.Color(), bs = new T.Vector3();
export class Fleet {
  constructor(scene, max = 34) { this.shadows = true; this.models = {}; for (const id in A.cars) this.models[id] = new Model(id, max, scene); this.sphere = new T.Sphere(new T.Vector3(), 4.5); this.blobs = new T.InstancedMesh(blob.g, blob.m, 260); this.blobs.frustumCulled = false; this.blobs.renderOrder = 2; scene.add(this.blobs); }
  begin(cam, frustum, far) { this.cam = cam; this.fr = frustum; this.far = far; this.b = 0; for (const k in this.models) this.models[k].n = 0; }
  /** car: {id,x,z,y,h,pitch,roll,color,brake,steer,spin} */
  draw(c) {
    const d = Math.hypot(c.x - this.cam.x, c.z - this.cam.z); if (d > this.far) return; this.sphere.center.set(c.x, 1, c.z); this.sphere.radius = c.id === 'city_bus' ? 9 : 4.5; if (d > 28 && !this.fr.intersectsSphere(this.sphere)) return;
    const M0 = this.models[c.id]; if (M0.n >= M0.max) return; const i = M0.n++;
    q.setFromEuler(e.set(c.pitch || 0, c.h, c.roll || 0)); m0.compose(v.set(c.x, c.y || 0, c.z), q, one);
    if (this.b < 260 && d < 120) { m1.compose(v.set(c.x, (c.y || 0) + .03, c.z), q, bs.set(M0.meta.size[0] * BLOB[0], 1, M0.meta.size[2] * BLOB[1])); this.blobs.setMatrixAt(this.b++, m1); }
    for (const m of M0.meshes) { m.setMatrixAt(i, m0); if (m.userData.part === 'paint') { col.set(c.color); m.instanceColor.setXYZ(i, col.r, col.g, col.b); } }
    if (M0.brake) M0.brake.setX(i, c.brake ? 1 : 0); if (M0.wear) M0.wear.setX(i, c.wear ??= /police/.test(c.id) ? .14 : .12 + Math.random() ** 3 * .8);
    const W = M0.meta.wheels, n = W.length;
    for (let k = 0; k < n; k++) { const [x, z, r] = W[k]; q.setFromEuler(e.set((c.spin || 0) / r * 1, z > 0 && k < 2 ? c.steer || 0 : 0, 0)); m1.compose(v.set(x, r, z), q, x < 0 ? flip : one).premultiply(m0); if (M0.per === 1) M0.wheels[k].setMatrixAt(i, m1); else M0.wheels[0].setMatrixAt(i * n + k, m1); }
  }
  /** dynamic shadows on or off for everything that moves */
  cast(on) { for (const k in this.models) { const m = this.models[k]; for (const x of [...m.meshes, ...m.wheels]) x.castShadow = on && x.material !== M.glass && x.userData.part !== 'light'; } }
  end() { const up = (a, n) => { a.clearUpdateRanges(); a.addUpdateRange(0, n * a.itemSize); a.needsUpdate = true; }; this.blobs.count = this.b; if (this.b) up(this.blobs.instanceMatrix, this.b); for (const k in this.models) { const m = this.models[k], n = m.n, w = m.per; for (const x of m.meshes) { x.count = n; x.visible = n > 0; if (n) { up(x.instanceMatrix, n); if (x.instanceColor) up(x.instanceColor, n); } } if (n && m.brake) up(m.brake, n); if (n && m.wear) up(m.wear, n); for (const x of m.wheels) { x.count = n * w; x.visible = n > 0; if (n) up(x.instanceMatrix, n * w); } } }
}

/** the player's car: full detail, turning wheels, headlight beams */
export async function heroCar(id, color, o = {}) {
  const g = await loadHi(id), meta = A.meta[id], root = new T.Group(), body = new T.Group(), mats = { paint: paint(), trim: M.trim, metal: M.metal, glass: M.glass, light: lamp(false), plate: M.trim }; root.add(body); const sh = new T.Mesh(blob.g, blob.m); sh.scale.set(meta.size[0] * BLOB[0], 1, meta.size[2] * BLOB[1]); sh.position.y = .03; sh.renderOrder = 2; root.add(sh); mats.paint.color.set(color); mats.paint.name = 'hero'; if (cheap) mats.paint.clearcoat = 0; const bike = meta.wheels.length === 2;
  for (const p of PARTS) if (g[p]) { const m = new T.Mesh(g[p], mats[p]); m.castShadow = p !== 'glass' && p !== 'light'; m.receiveShadow = p !== 'glass'; body.add(m); }
  if (o.wing) body.add(...wing(meta, mats.paint));
  const wheels = meta.wheels.map(([x, z, r]) => { const pre = z < 0 && g.rear_trim ? 'rear_' : 'wheel_'; const steer = new T.Group(), spin = new T.Group(); steer.position.set(x, r, z); if (x < 0) spin.scale.x = -1; const s = new T.Group(); s.add(spin); steer.add(s); for (const [G, p] of cheap ? [[g[pre + 'one'] ??= join(g[pre + 'trim'], g[pre + 'metal']), 'trim']] : [[g[pre + 'trim'], 'trim'], [g[pre + 'metal'], 'metal']]) if (G) { const m = new T.Mesh(G, mats[p]); m.castShadow = m.receiveShadow = true; spin.add(m); } root.add(steer); return { steer, spin: s, r, x, z }; });
  const beams = (cheap || bike ? [0] : [-1, 1]).map(s => { const l = new T.SpotLight('#fff1d6', 0, 70, .5, .65, 1.1), hz = meta.size[2] / 2; l.position.set(s * .6, .7, hz - .15); l.target.position.set(s * 1.1, -.1, hz + 16); l.visible = false; root.add(l, l.target); return l; }); const helmet = bike ? helm() : null; if (helmet) root.add(helmet);
  // bodywork gives way where it is struck, on copies of the panels so other cars keep theirs
  const panels = () => body.children.filter(m => m.isMesh && m.geometry.attributes.position.count > 60); let bent = false;
  const dent = (x, z, nx, nz, v) => { if (bike) return; bent = true; const R = .42 + Math.min(.5, v * .03), D = Math.min(.2, v * .0105); for (const m of panels()) { if (!m.userData.own) { m.userData.old = m.geometry; m.geometry = m.geometry.clone(); m.userData.own = true; } const p = m.geometry.attributes.position, o = m.userData.old.attributes.position; let n = 0; for (let i = 0; i < p.count; i++) { const px = p.getX(i), pz = p.getZ(i), dx = px - x, dz = pz - z, py = p.getY(i), d = Math.sqrt(dx * dx + dz * dz + Math.max(0, Math.abs(py - .62) - .25) ** 2 * 2.2); if (d > R) continue; const j = .65 + .5 * Math.sin(px * 23 + py * 31) * Math.sin(pz * 19 - py * 17), k = D * (1 - d / R) ** 1.4 * j, gone = Math.hypot(px - o.getX(i), pz - o.getZ(i)); if (gone > .3) continue; p.setXYZ(i, px + nx * k, py - k * .16, pz + nz * k); n++; } if (n) p.needsUpdate = true; } };
  const fix = () => { if (!bent) return; bent = false; for (const m of panels()) if (m.userData.own) { m.geometry.dispose(); m.geometry = m.userData.old; m.userData.own = false; } };
  return { id, bike, helmet, dent, fix, wear(k) { mats.paint.userData.wear.value = k; }, cast(on) { root.traverse(m => { if (m.isMesh && m !== sh && m.material !== M.glass && m.material !== mats.light) m.castShadow = on; }); }, root, body, wheels, meta, mats, beams, setLights(on) { for (const b of beams) { b.visible = on; b.intensity = on ? (beams.length > 1 ? 190 : 300) : 0; } }, brake(k) { mats.light.userData.brake.value = k; }, dispose() { fix(); mats.paint.dispose(); mats.light.dispose(); } };
}

/** boot spoiler and side skirts for the drift cars */
function wing(meta, paint) {
  const [w, , l] = meta.size, z = -l / 2 + .3, B = meta.boot || 1, black = new T.MeshStandardMaterial({ color: '#0c0d0e', roughness: .45 }), out = [], add = (g, m, x, y, zz, rx = 0) => { const q = new T.Mesh(g, m); q.position.set(x, y, zz); q.rotation.x = rx; q.castShadow = true; out.push(q); };
  add(new T.BoxGeometry(w * .78, .03, .24), black, 0, B + .17, z, -.12); for (const s of [-1, 1]) { add(new T.BoxGeometry(.03, .2, .13), black, s * w * .27, B + .07, z + .02); add(new T.BoxGeometry(.02, .11, .25), paint, s * w * .39, B + .17, z); add(new T.BoxGeometry(.05, .09, l * .42), black, s * (w / 2 - .17), .2, .1); } add(new T.BoxGeometry(w * .82, .03, .22), black, 0, .19, l / 2 - .2); return out;
}
export { M as carMats, paint as carPaint, lamp as carLamp };
function helm() {
  const g = new T.Group(), shell = new T.Mesh(new T.SphereGeometry(.152, 24, 18), new T.MeshPhysicalMaterial({ color: '#17191c', roughness: .25, clearcoat: 1, metalness: .1 })), visor = new T.Mesh(new T.SphereGeometry(.156, 20, 8, -Math.PI / 2 + -1.1 + Math.PI, 2.2, 1.25, .55), new T.MeshStandardMaterial({ color: '#0a1420', roughness: .06, metalness: .8 })); shell.scale.set(.93, 1.08, 1.08); visor.scale.copy(shell.scale); shell.castShadow = true; g.add(shell, visor); return g;
}
