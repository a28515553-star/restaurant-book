// Draws Jeddah a 256 m tile at a time: far tiles are walls, roofs and tarmac; the near ones get kerbs, lamps, trees, signs and parked cars.
import * as T from '../vendor/three.bundle.js';
import A, { FACADES } from './assets.js';
import { mulberry, clamp } from './config.js';
import { GF, FH } from './world.js';

export const uniforms = { uNight: { value: 0 }, uTime: { value: 0 } };
const V3 = T.Vector3, M4 = T.Matrix4;

/** growing vertex buffers */
class Buf {
  constructor(seed = false) { this.p = []; this.n = []; this.u = []; this.c = []; this.i = []; this.s = seed ? [] : null; }
  get k() { return this.p.length / 3; }
  v(x, y, z, nx, ny, nz, u, v, c, s) { this.p.push(x, y, z); this.n.push(nx, ny, nz); this.u.push(u, v); this.c.push(c[0], c[1], c[2]); if (this.s) this.s.push(s || 0); }
  /** upright wall from (ax,az) to (bx,bz), seen with a on its left */
  wall(ax, az, bx, bz, y0, y1, u0, v0, u1, v1, c0, c1 = c0, s) { const L = Math.hypot(bx - ax, bz - az) || 1, nx = -(bz - az) / L, nz = (bx - ax) / L, k = this.k; this.v(ax, y0, az, nx, 0, nz, u0, v0, c0, s); this.v(bx, y0, bz, nx, 0, nz, u1, v0, c0, s); this.v(bx, y1, bz, nx, 0, nz, u1, v1, c1, s); this.v(ax, y1, az, nx, 0, nz, u0, v1, c1, s); this.i.push(k, k + 1, k + 2, k, k + 2, k + 3); }
  /** any quad: four corners counter-clockwise */
  quad(a, b, c, d, uv, col, s) { const k = this.k, e = [b[0] - a[0], b[1] - a[1], b[2] - a[2]], f = [d[0] - a[0], d[1] - a[1], d[2] - a[2]]; let nx = e[1] * f[2] - e[2] * f[1], ny = e[2] * f[0] - e[0] * f[2], nz = e[0] * f[1] - e[1] * f[0]; const L = Math.hypot(nx, ny, nz) || 1; nx /= L; ny /= L; nz /= L; this.v(...a, nx, ny, nz, uv[0], uv[1], col, s); this.v(...b, nx, ny, nz, uv[2], uv[1], col, s); this.v(...c, nx, ny, nz, uv[2], uv[3], col, s); this.v(...d, nx, ny, nz, uv[0], uv[3], col, s); this.i.push(k, k + 1, k + 2, k, k + 2, k + 3); }
  /** a box standing on y, turned by h, without its underside */
  box(x, y, z, w, H, d, h, c) { const s = Math.sin(h), k = Math.cos(h), q = (a, b) => [x + k * a + s * b, z - s * a + k * b], P = [q(-w / 2, d / 2), q(w / 2, d / 2), q(w / 2, -d / 2), q(-w / 2, -d / 2)]; for (let i = 0; i < 4; i++) { const a = P[i], b = P[(i + 1) % 4]; this.wall(a[0], a[1], b[0], b[1], y, y + H, 0, 0, 1, 1, c); } this.quad([P[0][0], y + H, P[0][1]], [P[1][0], y + H, P[1][1]], [P[2][0], y + H, P[2][1]], [P[3][0], y + H, P[3][1]], [0, 0, 1, 1], c); }
  tube(x, y, z, r0, r1, H, n, c, cap = true) { const k = this.k; for (let i = 0; i <= n; i++) { const a = i / n * 6.2832, s = Math.sin(a), q = Math.cos(a); this.v(x + s * r0, y, z + q * r0, s, 0, q, 0, 0, c); this.v(x + s * r1, y + H, z + q * r1, s, 0, q, 0, 0, c); if (i) { const o = k + i * 2; this.i.push(o - 2, o, o + 1, o - 2, o + 1, o - 1); } } if (cap && r1 > .01) { const m = this.k; this.v(x, y + H, z, 0, 1, 0, 0, 0, c); for (let i = 0; i <= n; i++) { const a = i / n * 6.2832; this.v(x + Math.sin(a) * r1, y + H, z + Math.cos(a) * r1, 0, 1, 0, 0, 0, c); if (i) this.i.push(m, m + i, m + i + 1); } } }
  /** turned shape: [radius, height] pairs from the bottom up */
  lathe(x, y, z, pts, n, c) { const k = this.k, m = pts.length; pts.forEach(([r, h], j) => { const a = pts[Math.max(0, j - 1)], b = pts[Math.min(m - 1, j + 1)], dy = b[1] - a[1], dr = b[0] - a[0], L = Math.hypot(dy, dr) || 1; for (let i = 0; i <= n; i++) { const t = i / n * 6.2832, s = Math.sin(t), q = Math.cos(t); this.v(x + s * r, y + h, z + q * r, s * dy / L, -dr / L, q * dy / L, 0, 0, c); } }); for (let j = 0; j < m - 1; j++) for (let i = 0; i < n; i++) { const a = k + j * (n + 1) + i, b = a + n + 1; this.i.push(a, a + 1, b + 1, a, b + 1, b); } }
  geo(g, M, col) { const k = this.k, p = g.attributes.position, n = g.attributes.normal, c = g.attributes.color, e = M.elements; for (let i = 0; i < p.count; i++) { const x = p.getX(i), y = p.getY(i), z = p.getZ(i), a = n.getX(i), b = n.getY(i), d = n.getZ(i); this.v(e[0] * x + e[4] * y + e[8] * z + e[12], e[1] * x + e[5] * y + e[9] * z + e[13], e[2] * x + e[6] * y + e[10] * z + e[14], e[0] * a + e[4] * b + e[8] * d, e[1] * a + e[5] * b + e[9] * d, e[2] * a + e[6] * b + e[10] * d, 0, 0, c ? [c.getX(i) * (col ? col[0] : 1), c.getY(i) * (col ? col[1] : 1), c.getZ(i) * (col ? col[2] : 1)] : col); } if (g.index) for (let i = 0; i < g.index.count; i++) this.i.push(k + g.index.getX(i)); else for (let i = 0; i < p.count; i++) this.i.push(k + i); }
  mesh(mat, o = {}) {
    const g = new T.BufferGeometry(), n = new Int8Array(this.k * 4), c = new Uint8Array(this.k * 4); c.fill(255); for (let i = 0; i < this.k; i++) for (let j = 0; j < 3; j++) { n[i * 4 + j] = this.n[i * 3 + j] * 127; c[i * 4 + j] = Math.min(255, Math.sqrt(this.c[i * 3 + j]) * 200); }
    g.setAttribute('position', new T.BufferAttribute(new Float32Array(this.p), 3)); g.setAttribute('normal', new T.BufferAttribute(n, 4, true)); g.setAttribute('color', new T.BufferAttribute(c, 4, true)); g.setAttribute('uv', new T.BufferAttribute(new Float32Array(this.u), 2)); if (this.s) g.setAttribute('seed', new T.BufferAttribute(new Float32Array(this.s), 1)); g.setIndex(new T.BufferAttribute(this.k > 65535 ? new Uint32Array(this.i) : new Uint16Array(this.i), 1)); g.computeBoundingSphere();
    const m = new T.Mesh(g, mat); m.receiveShadow = o.recv !== false; m.castShadow = !!o.cast; m.renderOrder = o.order || 0; m.matrixAutoUpdate = false; return m;
  }
}
/** colours travel as rounded square roots: 200 steps to 1.0, so tints can go a little over white */
const packed = m => { const old = m.onBeforeCompile, key = m.customProgramCacheKey?.() ?? ''; m.vertexColors = true; m.onBeforeCompile = (s, r) => { old?.call(m, s, r); s.vertexShader = s.vertexShader.replace('#include <color_vertex>', '#include <color_vertex>\n vColor.rgb*=vColor.rgb*1.6256;'); }; m.customProgramCacheKey = () => 'pk' + key; return m; };
const rgb = h => { const c = new T.Color(h); return [c.r, c.g, c.b]; }, mulc = (c, f) => [c[0] * f, c[1] * f, c[2] * f], W1 = [1, 1, 1];

/** facade material: ORM's red channel marks windows, which light up one by one after dark */
export function facadeMat(name, cells, warm = [1, .72, .42], gain = 1) {
  const m = new T.MeshStandardMaterial({ map: A.tex[name + '_c'], normalMap: A.tex[name + '_n'], roughnessMap: A.tex[name + '_o'], metalnessMap: A.tex[name + '_o'], roughness: 1, metalness: 1, vertexColors: true, envMapIntensity: name === 'glass' ? 1.5 : 1 });
  m.onBeforeCompile = s => {
    Object.assign(s.uniforms, uniforms);
    s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\nattribute float seed; varying float vSeed;').replace('#include <begin_vertex>', '#include <begin_vertex>\nvSeed=seed;');
    s.fragmentShader = s.fragmentShader.replace('#include <common>', `#include <common>\nvarying float vSeed; uniform float uNight; float h21(vec2 p){p=fract(p*vec2(123.34,456.21));p+=dot(p,p+45.32);return fract(p.x*p.y);}`)
      .replace('#include <emissivemap_fragment>', `#include <emissivemap_fragment>
      { vec4 orm=texture2D(roughnessMap,vMapUv); vec2 cell=floor(vMapUv*vec2(${cells[0].toFixed(1)},${cells[1].toFixed(1)}));
        float r=h21(cell+floor(vSeed+.5)*17.0); float on=step(1.0-${gain > 1 ? '.95' : '.46'},r)*uNight*smoothstep(.4,.8,orm.r);
        vec3 tone=mix(vec3(${warm.join(',')}),vec3(.75,.85,1.0),step(.86,fract(r*7.3)));
        totalEmissiveRadiance+=on*tone*(diffuseColor.rgb*1.6+.16)*${(1.6 * gain).toFixed(2)}*(.5+.7*fract(r*13.7)); }`);
  };
  m.customProgramCacheKey = () => 'facade' + name; return packed(m);
}

const box = (w, h, d, x = 0, y = 0, z = 0, c) => paint(new T.BoxGeometry(w, h, d).translate(x, y, z), c);
const cyl = (r0, r1, h, x = 0, y = 0, z = 0, c, n = 10, open = false) => paint(new T.CylinderGeometry(r0, r1, h, n, 1, open).translate(x, y, z), c);
function paint(g, c = '#ffffff') { const k = new T.Color(c), n = g.attributes.position.count, a = new Float32Array(n * 3); for (let i = 0; i < n; i++) a.set([k.r, k.g, k.b], i * 3); g.setAttribute('color', new T.BufferAttribute(a, 3)); return g; }
const join = a => T.mergeGeometries(a.map(g => g.index ? g.toNonIndexed() : g));

const SHOPS = ['مطعم البيت', 'صيدلية الشفاء', 'مخبز السنابل', 'مكتبة المعرفة', 'بقالة الحي', 'عصائر الفواكه', 'قهوة الصباح', 'حلويات الشام', 'ورود الربيع', 'أزياء الأناقة', 'جوالات المستقبل', 'مغسلة النظافة', 'حلاق الأصدقاء', 'فول وفلافل', 'مشويات الديرة', 'عطور الشرق', 'بصريات النور', 'أحذية الخطوة', 'لحوم طازجة', 'خضار وفواكه', 'مجوهرات اللؤلؤ', 'أدوات منزلية', 'سوبر ماركت', 'شاورما الركن'];
const SIGNC = [['#b3261e', '#fff'], ['#0b6b3a', '#fff'], ['#f2c230', '#2b1a00'], ['#123a6b', '#fff'], ['#f6f1e6', '#7a1f1f'], ['#d95b1a', '#fff'], ['#2a1d17', '#f3d9a4'], ['#6b2147', '#ffe3ef']];
function signAtlas() {
  const c = document.createElement('canvas'); c.width = 2048; c.height = 1536; const g = c.getContext('2d'); g.textAlign = 'center'; g.textBaseline = 'middle'; g.direction = 'rtl';
  SHOPS.forEach((s, i) => { const x = (i % 4) * 512, y = Math.floor(i / 4) * 256, [bg, fg] = SIGNC[(i * 5 + (i >> 2)) % 8]; g.fillStyle = bg; g.fillRect(x, y, 512, 128); g.fillStyle = fg; g.globalAlpha = .9; g.fillRect(x + 10, y + 114, 492, 4); g.globalAlpha = 1; g.font = '700 74px "Alexandria","Noto Kufi Arabic","Segoe UI",Tahoma,sans-serif'; g.fillText(s, x + 256, y + 58, 470); });
  // the unused half rows hold striped awnings and advertising hoardings
  SHOPS.forEach((s, i) => { const x = (i % 4) * 512, y = Math.floor(i / 4) * 256 + 128, c0 = SIGNC[i % 8][0]; if (i < 8) for (let k = 0; k < 16; k++) { g.fillStyle = k % 2 ? '#f1ece0' : c0; g.fillRect(x + k * 32, y, 32, 128); } });
  const ads = [['قهوة على الطريق', 'أقرب مما تتوقع', '#3a2116', '#f0c987'], ['سُق بهدوء', 'أهلك ينتظرونك', '#0f5e63', '#f4f0df'], ['إطارات الصقر', 'ثبات في كل منعطف', '#c23a16', '#fff4dc'], ['بحر ومطر وسمك', 'مطعم المرسى', '#0d3b66', '#faf0ca']];
  ads.forEach(([a, b, bg, fg], i) => { const x = i * 512, y = 1152 - 384 + 128; g.fillStyle = bg; g.fillRect(x, y, 512, 128); g.fillStyle = fg; g.font = '800 58px "Alexandria","Noto Kufi Arabic",Tahoma,sans-serif'; g.fillText(a, x + 256, y + 46, 480); g.font = '500 32px "Alexandria","Noto Kufi Arabic",Tahoma,sans-serif'; g.fillText(b, x + 256, y + 98, 480); });
  const t = new T.CanvasTexture(c); t.colorSpace = T.SRGBColorSpace; t.anisotropy = 8; return t;
}


const TINT = { plaster: ['#ffffff', '#f6e7d2', '#efeae0', '#f3dcc4', '#e9e7e2'], brick: ['#fff4e2', '#f0dcc4'], stone: ['#ffffff', '#f3e8d6', '#eceae4'], glass: ['#ffffff', '#c7e0d5', '#e6d9c6'], office: ['#ffffff', '#efe6d6', '#dfe3e4'], modern: ['#ffffff', '#f3ebdf', '#e4e4e2'] };
for (const k in TINT) TINT[k] = TINT[k].map(rgb).map(c => k === 'plaster' ? [c[0] * 1.32, c[1] * 1.56, c[2] * 1.9] : k === 'stone' || k === 'modern' ? mulc(c, 1.15) : c);
const WOOD = ['#6b4426', '#7d5a36', '#4f6b52', '#5a7f86'].map(rgb), RAIL = ['#e9e2d4', '#d8cbb4', '#c9c4ba'].map(rgb);
const smooth = o => new T.MeshStandardMaterial({ vertexColors: true, roughness: .8, ...o });

export class City {
  constructor(scene, world, traffic, cheap) {
    Object.assign(this, { scene, world, traffic, cheap }); this.solids = world.solids; this.root = new T.Group(); this.root.matrixAutoUpdate = false; scene.add(this.root); this.tiles = new Map(); this.lamps = []; this.posted = new Set(); this.phase = -1; this.t = 0;
    const TT = world.T, key = (x, z) => Math.floor(x / TT) + ',' + Math.floor(z / TT), put = (m, x, z, v) => { const k = key(x, z); (m.get(k) || m.set(k, []).get(k)).push(v); };
    this.b = new Map(); this.r = new Map(); this.n = new Map(); this.g = new Map(); this.c = new Map(); for (const b of world.buildings) put(this.b, (b.x0 + b.x1) / 2, (b.z0 + b.z1) / 2, b);
    for (const e of world.edges) for (let k = 1; k < e.c.length; k++) put(this.r, (e.p[k * 2] + e.p[k * 2 - 2]) / 2, (e.p[k * 2 + 1] + e.p[k * 2 - 1]) / 2, [e, k]); for (const n of world.nodes) if (n.e.length) put(this.n, n.x, n.z, n); for (const p of world.parks) put(this.g, p.p[0], p.p[1], p); for (const c of world.coast) for (let i = 2; i < c.length; i += 2) put(this.c, c[i], c[i + 1], [c[i - 2], c[i - 1], c[i], c[i + 1]]);
    this.materials(); this.trees(); this.sea(); this.landmarks();
  }
  materials() {
    const flat = (n, o = {}) => { const m = new T.MeshStandardMaterial({ map: A.tex[n + '_c'], normalMap: A.tex[n + '_n'], roughnessMap: A.tex[n + '_o'], roughness: 1, metalness: 0, ...o }); m.depthFunc = T.AlwaysDepth; return m; }; // the ground is painted in layers, back to front
    const asphalt = flat('asphalt', { color: '#dcdcdc' }); asphalt.color.multiplyScalar(2.1); asphalt.onBeforeCompile = s => { s.fragmentShader = s.fragmentShader.replace('#include <map_fragment>', '#include <map_fragment>\n vec3 mac=texture2D(map,vMapUv*.073).rgb; diffuseColor.rgb*=.78+mac.r*5.0; '); }; asphalt.customProgramCacheKey = () => 'asphalt';
    const cv = (w, h, f) => { const c = document.createElement('canvas'); c.width = w; c.height = h; f(c.getContext('2d')); const t = new T.CanvasTexture(c); t.wrapS = t.wrapT = T.RepeatWrapping; t.colorSpace = T.SRGBColorSpace; t.anisotropy = 4; return t; };
    const kerb = cv(64, 8, g => { g.fillStyle = '#e8d9a8'; g.fillRect(0, 0, 32, 8); g.fillStyle = '#26282a'; g.fillRect(32, 0, 32, 8); }), grass = new T.MeshStandardMaterial({ map: A.tex.grass, roughness: 1, color: '#cfd8b4' }); grass.depthFunc = T.AlwaysDepth; const paint = new T.MeshStandardMaterial({ map: A.tex.worn, transparent: true, roughness: .7, depthWrite: false }); paint.depthFunc = T.LessEqualDepth; paint.polygonOffset = true; paint.polygonOffsetFactor = -2; paint.polygonOffsetUnits = -2;
    const sign = new T.MeshStandardMaterial({ map: signAtlas(), roughness: .5, emissive: '#ffffff', emissiveIntensity: 0 }); sign.emissiveMap = sign.map;
    const pool = cv(128, 128, g => { const r = g.createRadialGradient(64, 64, 0, 64, 64, 64); r.addColorStop(0, 'rgba(255,205,140,.75)'); r.addColorStop(.35, 'rgba(255,190,120,.32)'); r.addColorStop(1, 'rgba(255,180,100,0)'); g.fillStyle = r; g.fillRect(0, 0, 128, 128); });
    const cells = { plaster: [4, 4], brick: [4, 4], stone: [4, 4], glass: [8, 8], office: [8, 4], modern: [4, 4] };
    this.m = { land: packed(flat('roof', { normalMap: null, roughnessMap: null })), walk: packed(flat('paver')), grass: packed(grass), road: packed(asphalt), paint: packed(paint), kerb: packed(new T.MeshStandardMaterial({ map: kerb, roughness: .85, side: T.DoubleSide })), sign: packed(sign), roof: packed(new T.MeshStandardMaterial({ map: A.tex.roof_c, roughness: .95, side: T.DoubleSide })), weld: packed(smooth()), shops: facadeMat('shops', [4, 1], [1, .84, .6], 1.5), lamp: new T.MeshStandardMaterial({ color: '#e9e4d6', emissive: '#ffcf8a', emissiveIntensity: 0, roughness: .4 }), pool: new T.MeshBasicMaterial({ map: pool, transparent: true, blending: T.AdditiveBlending, depthWrite: false, opacity: .5, fog: false }), bulb: new T.MeshBasicMaterial() };
    for (const f of FACADES) this.m[f] = facadeMat(f, cells[f]);
  }
  trees() {
    const leaf = (map, tint) => { const m = new T.MeshStandardMaterial({ map, alphaTest: .42, side: T.DoubleSide, roughness: .75, color: tint, envMapIntensity: .7 }); m.onBeforeCompile = s => { s.uniforms.uTime = uniforms.uTime; s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\nuniform float uTime;').replace('#include <begin_vertex>', '#include <begin_vertex>\n{ vec3 w0=(modelMatrix*instanceMatrix*vec4(position,1.)).xyz; transformed.xz+=vec2(sin(uTime*1.7+w0.x*.7+w0.y),cos(uTime*1.3+w0.z*.6))*.012*position.y; }'); s.fragmentShader = s.fragmentShader.replace('#include <normal_fragment_begin>', 'float faceDirection=1.0; vec3 normal=normalize(vNormal); vec3 nonPerturbedNormal=normal;'); }; return m; };
    const trunk = new T.CylinderGeometry(.17, .27, 8, this.cheap ? 6 : 9, this.cheap ? 4 : 10), p = trunk.attributes.position; for (let i = 0; i < p.count; i++) { const y = p.getY(i) + 4; p.setX(i, p.getX(i) + Math.sin(y * .16) * .5); } trunk.translate(0, 4, 0); const u = trunk.attributes.uv; for (let i = 0; i < u.count; i++) u.setXY(i, u.getX(i) * 2, u.getY(i) * 12);
    this.kinds = { palm: [[trunk, new T.MeshStandardMaterial({ map: A.tex.bark, color: '#c9b295', roughness: 1 })], [palmCrown(this.cheap ? 15 : 22, this.cheap ? 4 : 6), leaf(A.tex.palm, '#dfe3bd')]], ash: [[A.trees.ash.bark, new T.MeshStandardMaterial({ map: A.tex.bark, roughness: .95 })], [A.trees.ash.leaves, leaf(A.tex.leaf_ash, '#c6d3a2')]] };
    this.bulbG = new T.SphereGeometry(.15, 7, 3, 0, 6.3, 0, 1.6).rotateX(Math.PI / 2); this.poolG = new T.PlaneGeometry(19, 19).rotateX(-Math.PI / 2);
    // one of everything, never shown, so shaders exist before they are needed
    const sw = this.swatch = new T.Group(), one = new Buf(true); one.quad([0, -50, 0], [.1, -50, 0], [.1, -50, -.1], [0, -50, -.1], [0, 0, 1, 1], W1); for (const k in this.m) { if (k === 'pool' || k === 'bulb' || k === 'lamp') continue; const m = one.mesh(this.m[k], { cast: true }); m.visible = false; sw.add(m); } const im = (g, m) => { const x = new T.InstancedMesh(g, m, 1); x.setMatrixAt(0, new M4().makeTranslation(0, -60, 0)); x.castShadow = true; x.visible = false; sw.add(x); return x; }; for (const k in this.kinds) for (const [g, m] of this.kinds[k]) im(g, m).receiveShadow = true; im(this.poolG, this.m.pool); im(this.bulbG, this.m.bulb).setColorAt(0, new T.Color(1, 1, 1)); im(new T.BoxGeometry(.26, .04, .66), this.m.lamp); this.scene.add(sw);
  }
  sea() {
    const n = this.wn = A.tex.water_n; n.repeat.set(1, 1); const g = new T.PlaneGeometry(14000, 14000).rotateX(-Math.PI / 2), u = g.attributes.uv; for (let i = 0; i < u.count; i++) u.setXY(i, u.getX(i) * 1100, u.getY(i) * 1100);
    this.water = new T.MeshStandardMaterial({ color: '#17616e', roughness: .12, metalness: .1, normalMap: n, normalScale: new T.Vector2(.55, .55), envMapIntensity: 1.3 }); this.water.userData.keep = true; const m = new T.Mesh(g, this.water); m.position.y = -1.5; m.frustumCulled = false; this.scene.add(m);
  }
  landmarks() {
    // King Fahd's Fountain: a 260 m jet standing in the sea
    const [fx, fz] = this.world.marks.fountain, jm = this.jet = new T.ShaderMaterial({ transparent: true, depthWrite: false, side: T.DoubleSide, uniforms: { t: uniforms.uTime, k: { value: 3 } }, vertexShader: 'varying vec2 q; varying vec3 vn,vv; void main(){ q=uv; vec4 p=modelViewMatrix*vec4(position,1.); vn=normalMatrix*normal; vv=-p.xyz; gl_Position=projectionMatrix*p; }', fragmentShader: `varying vec2 q; varying vec3 vn,vv; uniform float t,k; float h(vec2 p){p=fract(p*vec2(123.34,345.45));p+=dot(p,p+34.345);return fract(p.x*p.y);} float n(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);return mix(mix(h(i),h(i+vec2(1,0)),f.x),mix(h(i+vec2(0,1)),h(i+vec2(1,1)),f.x),f.y);}
      void main(){ float e=abs(dot(normalize(vn),normalize(vv))); float s=n(vec2(q.x*26.,q.y*9.-t*1.5))*.6+n(vec2(q.x*60.,q.y*30.-t*3.))*.4; float a=smoothstep(.0,.75,e)*(.35+.75*s)*mix(1.,.0,smoothstep(.72,1.,q.y+(s-.5)*.35)); gl_FragColor=vec4(vec3(k),a*.95);
      #include <tonemapping_fragment>
      #include <colorspace_fragment>
      }` });
    const plume = new T.Mesh(new T.LatheGeometry([[2, 0], [3.2, 60], [5.5, 130], [9, 190], [14, 232], [17, 252], [10, 262], [0, 266]].map(a => new T.Vector2(...a)), 18), jm), fall = new T.Mesh(new T.LatheGeometry([[60, 0], [48, 40], [34, 110], [23, 180], [15, 240]].map(a => new T.Vector2(...a)), 18), jm.clone()); fall.material.uniforms.t = { value: 0 }; fall.material.uniforms.k = jm.uniforms.k; fall.material.fragmentShader = jm.fragmentShader.replace('a*.95', 'a*.3'); this.fall = fall.material.uniforms.t; for (const m of [plume, fall]) { m.position.set(fx, -1.5, fz); m.renderOrder = 5; this.scene.add(m); } const base = new Buf(); base.lathe(fx, -2, fz, [[6, 0], [6, 2.2], [4, 3], [2, 5], [1.4, 5.2]], 20, rgb('#e7ddc8')); this.scene.add(base.mesh(this.m.weld)); this.solids.post(fx, fz, 6, 260);
    // the flagpole of King Abdullah Square, 171 m
    const [px, pz] = this.world.marks.flag, pole = new Buf(); pole.tube(px, 0, pz, 1.7, .55, 171, 14, rgb('#dfe3e4')); pole.tube(px, 0, pz, 9, 9, .8, 28, rgb('#d9cfba')); this.scene.add(pole.mesh(this.m.weld, { cast: true })); this.solids.post(px, pz, 9, 1); this.solids.post(px, pz, 1.8, 171);
    const face = flip => { const c = document.createElement('canvas'); c.width = 1024; c.height = 683; const g = c.getContext('2d'); g.fillStyle = '#00623a'; g.fillRect(0, 0, 1024, 683); if (flip) { g.translate(1024, 0); g.scale(-1, 1); } g.fillStyle = g.strokeStyle = '#fff'; g.direction = 'rtl'; g.textAlign = 'center'; g.textBaseline = 'middle'; g.font = '700 104px "Aref Ruqaa","Noto Naskh Arabic","Traditional Arabic",serif'; g.fillText('لا إله إلا الله', 512, 210, 760); g.fillText('محمد رسول الله', 512, 345, 760); g.fillRect(250, 484, 480, 13); g.beginPath(); g.moveTo(250, 484); g.lineTo(205, 490); g.lineTo(250, 497); g.fill(); g.fillRect(724, 462, 14, 56); g.fillRect(738, 483, 62, 16); g.beginPath(); g.arc(806, 491, 13, 0, 7); g.fill(); const t = new T.CanvasTexture(c); t.colorSpace = T.SRGBColorSpace; t.anisotropy = 4; return t; };
    for (const back of [0, 1]) { const m = new T.MeshStandardMaterial({ map: face(back), side: back ? T.BackSide : T.FrontSide, roughness: .8 }); m.onBeforeCompile = s => { s.uniforms.uTime = uniforms.uTime; s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\nuniform float uTime;').replace('#include <begin_vertex>', '#include <begin_vertex>\n transformed.z+=sin(position.x*.19-uTime*1.9+position.y*.05)*position.x*.075; transformed.y-=position.x*.05;'); }; m.customProgramCacheKey = () => 'flag'; const f = new T.Mesh(new T.PlaneGeometry(49.5, 33, 24, 6).translate(24.75, 0, 0), m); f.position.set(px + .5, 152, pz); f.rotation.y = -.5; f.frustumCulled = false; this.scene.add(f); }
  }
  // ---------- tiles ----------
  /** keep the tiles round p: one step of building work a call. far: metres; near: metres for the detail; all: finish now */
  stream(p, far, near, cull, all) {
    const TT = this.world.T, ci = Math.floor(p.x / TT), cj = Math.floor(p.z / TT), R = Math.ceil(far / TT), D = (i, j) => Math.max(0, Math.hypot((i + .5) * TT - p.x, (j + .5) * TT - p.z) - TT * .7);
    let busy = null, bd = 1e9; for (let i = ci - R; i <= ci + R; i++) for (let j = cj - R; j <= cj + R; j++) { const d = D(i, j); if (d > far) continue; const k = i + ',' + j; let t = this.tiles.get(k); if (!t) { if (!this.world.land[k]) continue; this.tiles.set(k, t = { k, i, j, at: 0, far: [], near: null, ns: 0, R: null }); } t.d = d; const todo = t.at < 2 ? d : !t.near && d < near ? d + 60 : t.near && t.ns < 2 ? d + 60 : 1e9; if (todo < bd) { bd = todo; busy = t; } }
    if (busy) { const end = performance.now() + (all ? 1e9 : this.cheap ? 3 : 4); while (this.work(busy) && performance.now() < end); if (all) return this.stream(p, far, near, cull, all); }
    for (const [k, t] of this.tiles) { t.d = D(t.i, t.j); if (t.d > far + 420) { this.drop(t); this.tiles.delete(k); continue; } if (t.near && t.d > near + 130) this.dropNear(t); const on = t.d <= far; for (const m of t.far) { m.visible = on && (!m.userData.far || t.d < m.userData.far * cull); m.castShadow = m.userData.sh && t.d < 110; } if (t.near) for (const m of t.near) { m.visible = t.d < (m.userData.far || near + 60) && (!m.userData.lit || this.lit); m.castShadow = m.userData.sh && t.d < 60; } }
  }
  /** one slice of a tile's job; false when the job is done */
  work(t) { if (!t.gen) t.gen = t.at === 0 ? this.ground(t) : t.at === 1 ? this.shell(t) : !t.near ? (t.near = [], this.street(t)) : this.dress(t); if (!t.gen.next().done) return true; t.gen = null; if (t.at < 2) t.at++; else t.ns++; return false; }
  add(t, list, buf, mat, o = {}) { if (!buf.i.length) return; const m = buf.mesh(mat, o); m.userData.far = o.far; m.userData.sh = !!o.cast; m.userData.lit = o.lit; this.root.add(m); list.push(m); return m; }
  drop(t) { t.gen = null; this.dropNear(t); for (const m of t.far) { this.root.remove(m); m.geometry.dispose(); } t.far = []; }
  dropNear(t) { if (!t.near) return; t.gen = null; for (const m of t.near) { this.root.remove(m); if (m.isInstancedMesh) m.dispose(); else m.geometry.dispose(); } t.near = null; t.ns = 0; this.traffic?.unpark(t.cars); t.cars = null; this.lamps = this.lamps.filter(l => l[2] !== t.k); }
  *ground(t) {
    const W = this.world, TT = W.T, x0 = t.i * TT, z0 = t.j * TT, land = new Buf(), walk = new Buf(), road = new Buf(), grass = new Buf(), paint = new Buf(), L = W.land[t.k], sand = [1.32, 1.12, .9], S = .037;
    if (L === 1) land.quad([x0, 0, z0 + TT], [x0 + TT, 0, z0 + TT], [x0 + TT, 0, z0], [x0, 0, z0], [x0 * S, -(z0 + TT) * S, (x0 + TT) * S, -z0 * S], sand); else for (let i = 0; i < L.length; i += 6) for (let k = 0; k < 6; k += 2) { const x = L[i + k] / 10, z = L[i + k + 1] / 10; land.i.push(land.k); land.v(x, 0, z, 0, 1, 0, x * S, -z * S, sand); }
    for (const g of this.g.get(t.k) || []) for (let i = 0; i < g.t.length; i += 2) { grass.i.push(grass.k); grass.v(g.t[i], 0, g.t[i + 1], 0, 1, 0, g.t[i] * .16, -g.t[i + 1] * .16, W1); }
    const strip = (B, e, k, w, s, c) => { const i = B.k; for (const q of [k - 1, k]) for (const o of [-w, w]) { const x = e.p[q * 2] + e.nx[q] * o, z = e.p[q * 2 + 1] + e.nz[q] * o; B.v(x, 0, z, 0, 1, 0, x * s, -z * s, c); } B.i.push(i, i + 1, i + 3, i, i + 3, i + 2); }, disc = (B, n, r, s, c) => { const i = B.k; B.v(n.x, 0, n.z, 0, 1, 0, n.x * s, -n.z * s, c); for (let a = 0; a <= 12; a++) { const x = n.x + Math.sin(a * .5236) * r, z = n.z + Math.cos(a * .5236) * r; B.v(x, 0, z, 0, 1, 0, x * s, -z * s, c); if (a) B.i.push(i, i + a, i + a + 1); } }, grey = [.86, .84, .8];
    for (const [e, k] of this.r.get(t.k) || []) { strip(walk, e, k, e.w / 2 + 2.6, .4, grey); strip(road, e, k, e.w / 2, 1 / 7, W1); } for (const n of this.n.get(t.k) || []) { disc(walk, n, n.r + 2.6, .4, grey); disc(road, n, n.r, 1 / 7, W1); }
    yield;
    // paint
    const Y = [1, .62, .14], line = (e, s0, s1, o, w, c) => { if (s1 - s0 < .2) return; const a = W.at(e, s0, o - w / 2), b = W.at(e, s0, o + w / 2), d = W.at(e, s1, o + w / 2), f = W.at(e, s1, o - w / 2); paint.quad([a.x, .008, a.z], [b.x, .008, b.z], [d.x, .008, d.z], [f.x, .008, f.z], [a.x * .3, a.z * .3, d.x * .3, d.z * .3], c); };
    for (const [e, k] of this.r.get(t.k) || []) { const s0 = Math.max(e.c[k - 1], e.t0 + 1.5), s1 = Math.min(e.c[k], e.len - e.t1 - 1.5); if (s1 <= s0) continue; const h = e.w / 2; if (e.r >= 2) { line(e, s0, s1, h - .35, .13, W1); line(e, s0, s1, -h + .35, .13, e.one ? Y : W1); if (!e.one) { line(e, s0, s1, -.17, .12, Y); line(e, s0, s1, .17, .12, Y); } for (let l = 1; l < e.n; l++) for (const sd of e.one ? [1] : [1, -1]) for (let s = Math.ceil(s0 / 9) * 9; s < s1 - 3; s += 9) line(e, s, s + 3.2, sd * (h - e.lw * l - .1), .13, W1); } else if (!e.one && e.r >= 1) for (let s = Math.ceil(s0 / 12) * 12; s < s1 - 3; s += 12) line(e, s, s + 3, 0, .11, W1); yield; }
    for (const [e, k] of this.r.get(t.k) || []) for (const end of [0, 1]) { if (end ? k !== e.c.length - 1 : k !== 1) continue; const n = W.nodes[end ? e.b : e.a]; if (!n.sig || e.len < 26) continue; const tr = end ? e.t1 : e.t0, at = d => end ? e.len - d : d; for (let o = -e.w / 2 + .6; o < e.w / 2 - .5; o += 1.1) line(e, Math.min(at(tr - .4), at(tr - 3.4)), Math.max(at(tr - .4), at(tr - 3.4)), o + .28, .55, W1); if (e.one && !end) continue; line(e, Math.min(at(tr + .5), at(tr + 1)), Math.max(at(tr + .5), at(tr + 1)), e.one ? 0 : (end ? 1 : -1) * e.w / 4, e.one ? e.w - 1 : e.w / 2 - .6, W1); }
    const wall = new Buf(), cc = rgb('#cfc6b4'); for (const [ax, az, bx, bz] of this.c.get(t.k) || []) { wall.wall(ax, az, bx, bz, -2, .75, 0, 0, 1, 1, cc); wall.wall(bx, bz, ax, az, -2, .75, 0, 0, 1, 1, cc); }
    this.add(t, t.far, land, this.m.land, { order: -10 }); yield; this.add(t, t.far, grass, this.m.grass, { order: -9 }); yield; this.add(t, t.far, walk, this.m.walk, { order: -8, far: 520 }); yield; this.add(t, t.far, road, this.m.road, { order: -7 }); yield; this.add(t, t.far, paint, this.m.paint, { order: 1, far: 260 }); yield; this.add(t, t.far, wall, this.m.weld, {});
  }
  *shell(t) {
    const W = this.world, R = this.rand(t, 1), a = ['plaster', 'modern', 'plaster', 'stone'][Math.floor(R() * 4)], b = R() < .5 ? 'office' : 'glass', wall = {}, shops = new Buf(true), roof = new Buf(), solid = new Buf(); t.faces = [];
    for (const q of this.b.get(t.k) || []) {
      const p = q.p, n = p.length / 2, id = Math.floor(R() * 900), old = q.kind === 2, tall = q.kind === 3 && q.fl >= 7, st = old ? (id % 3 ? 'stone' : 'plaster') : tall ? b : q.kind === 1 ? 'stone' : a, B = wall[st] ??= new Buf(true), tint = TINT[st][Math.floor(R() * TINT[st].length)], top = GF + q.fl * FH, su = Math.floor(R() * 4), sv = Math.floor(R() * 4), uw = st === 'glass' ? .5 : 1, dark = mulc(tint, .62), lite = mulc(tint, 1.03), mid = mulc(tint, .9);
      for (let i = 0; i < n; i++) {
        const j = (i + 1) % n, bx = p[i * 2], bz = p[i * 2 + 1], ax = p[j * 2], az = p[j * 2 + 1], L = Math.hypot(bx - ax, bz - az); if (L < .3) continue; const nx = -(bz - az) / L, nz = (bx - ax) / L, bays = Math.max(1, Math.round(L / 3.5)); let face = 0; if (L > 5) { const o = W.off((ax + bx) / 2 + nx * 7, (az + bz) / 2 + nz * 7); if (o < 5) { const e = W.nearest((ax + bx) / 2 + nx * 6, (az + bz) / 2 + nz * 6, 34); face = e ? 1 + e.e.r : 1; } }
        const shop = q.kind !== 1 && (face >= 3 || (face && (old || id % 5 === 0)));
        if (shop) { const m = Math.max(1, Math.round(L / 5)), o = Math.floor(R() * 4); shops.wall(ax, az, bx, bz, 0, GF, o / 4, 0, (o + m) / 4, 1, [.8, .8, .8], W1, id); } else B.wall(ax, az, bx, bz, 0, GF, su / 4, sv / 4, (su + bays) / 4, (sv + 1) / 4, dark, mid, id);
        B.wall(ax, az, bx, bz, GF, top, su / 4, sv / 4, (su + bays * uw) / 4, sv / 4 + q.fl / 4 * uw, mid, lite, id); roof.wall(ax, az, bx, bz, top, top + .9, 0, 0, L * .12, .11, lite); if (face) t.faces.push([q, ax, az, bx, bz, nx, nz, L, bays, shop, st, id + i, su]);
      }
      const c = []; for (let i = 0; i < n; i++) c.push(new T.Vector2(p[i * 2], p[i * 2 + 1])); const k = roof.k, rc = mulc(tint, .82); for (const v of c) roof.v(v.x, top, v.y, 0, 1, 0, v.x * .12, v.y * .12, rc); for (const f of T.ShapeUtils.triangulateShape(c, [])) roof.i.push(k + f[0], k + f[2], k + f[1]);
      if (q.kind === 1) this.mosque(solid, q, top); yield;
    }
    for (const s in wall) { this.add(t, t.far, wall[s], this.m[s], { cast: true }); yield; } this.add(t, t.far, shops, this.m.shops, { cast: true }); yield; this.add(t, t.far, roof, this.m.roof, { cast: true }); yield; this.add(t, t.far, solid, this.m.weld, { cast: true });
  }
  mosque(B, q, top) { const x = (q.x0 + q.x1) / 2, z = (q.z0 + q.z1) / 2, w = Math.min(q.x1 - q.x0, q.z1 - q.z0), r = clamp(w * .27, 2.2, 8), wh = rgb('#f1e8d6'), dome = rgb('#3f8f83'), gold = rgb('#d9a93a'); if (this.solids.inside(x, z)) { B.tube(x, top, z, r * 1.05, r * 1.05, r * .5, 24, wh); B.lathe(x, top + r * .5, z, [[1, 0], [1.06, .22], [1.02, .5], [.86, .8], [.6, 1.05], [.3, 1.24], [.06, 1.4], [0, 1.46]].map(([a, b]) => [a * r, b * r]), 28, dome); B.tube(x, top + r * 1.9, z, .1, .05, r * .5, 6, gold); }
    let m = 0, k = 0; for (let i = 0; i < q.p.length; i += 2) { const d = Math.hypot(q.p[i] - x, q.p[i + 1] - z); if (d > m) m = d, k = i; } const f = Math.max(0, 1 - 2.4 / m), mx = x + (q.p[k] - x) * f, mz = z + (q.p[k + 1] - z) * f, h = 17 + r * 1.6; B.box(mx, top, mz, 3, h * .35, 3, 0, wh); B.tube(mx, top + h * .35, mz, 1.15, 1.05, h * .4, 8, wh); B.tube(mx, top + h * .75, mz, 1.1, 1.7, .8, 12, wh); B.tube(mx, top + h * .75 + .8, mz, 1.65, 1.65, .8, 12, wh); B.tube(mx, top + h * .75, mz, .8, .7, h * .28, 10, wh); B.lathe(mx, top + h * 1.02, mz, [[.95, 0], [1, .3], [.8, .9], [.4, 1.5], [0, 1.9]], 12, dome); B.tube(mx, top + h * 1.02 + 1.8, mz, .07, .03, 1.6, 6, gold); }
  rand(t, k) { return mulberry((t.i + 64) * 7919 + (t.j + 64) * 104729 + k * 31); }
  /** kerbs, lamps, trees, lights, parked cars */
  *street(t) {
    const W = this.world, R = this.rand(t, 2), kerb = new Buf(), solid = new Buf(), post = !this.posted.has(t.k), trees = { palm: [], ash: [] }, lamps = [], heads = [], cars = [], mt = rgb('#4a5054'), dk = rgb('#17191a'), free = (x, z, e, m = .4) => W.off(x, z, e) > m && !this.solids.inside(x, z), plant = (k, x, z, s) => { trees[k].push([x, z, s, R() * 6.3]); if (post) this.solids.post(x, z, .3, 8); }; this.posted.add(t.k);
    for (const [e, k] of this.r.get(t.k) || []) {
      yield; const s0 = Math.max(e.c[k - 1], e.t0 - 1), s1 = Math.min(e.c[k], e.len - e.t1 + 1); if (s1 - s0 < 1) continue; const h = e.w / 2, big = e.r >= 2;
      for (const sd of [1, -1]) {
        const n = Math.max(1, Math.round((s1 - s0) / 5)); for (let i = 0; i < n; i++) { const a = s0 + (s1 - s0) * i / n, b = s0 + (s1 - s0) * (i + 1) / n, m = W.at(e, (a + b) / 2, sd * (h + .3)); if (W.off(m.x, m.z, e) < .25) continue; const p = W.at(e, a, sd * h), q = W.at(e, b, sd * h), p2 = W.at(e, a, sd * (h + .28)), q2 = W.at(e, b, sd * (h + .28)), u0 = a / 2.4, u1 = b / 2.4; kerb.quad([p.x, 0, p.z], [q.x, 0, q.z], [q.x, .14, q.z], [p.x, .14, p.z], [u0, 0, u1, 1], W1); kerb.quad(sd > 0 ? [p.x, .14, p.z] : [q.x, .14, q.z], sd > 0 ? [q.x, .14, q.z] : [p.x, .14, p.z], sd > 0 ? [q2.x, .14, q2.z] : [p2.x, .14, p2.z], sd > 0 ? [p2.x, .14, p2.z] : [q2.x, .14, q2.z], [u0, 0, u1, 1], W1); }
        const gap = big ? 34 : 46; for (let s = Math.ceil(s0 / gap) * gap; s < s1; s += gap) { if (!big && sd < 0) continue; const p = W.at(e, s, sd * (h + .7)); if (!free(p.x, p.z, e)) continue; const hh = p.h - sd * Math.PI / 2 + Math.PI, H = big ? 9 : 7, ox = Math.sin(hh), oz = Math.cos(hh); solid.tube(p.x, 0, p.z, .12, .07, H, 6, mt, false); solid.box(p.x + ox * 1.2, H - .05, p.z + oz * 1.2, .09, .09, 2.5, hh, mt); solid.box(p.x + ox * 2.5, H - .04, p.z + oz * 2.5, .34, .1, .8, hh, mt); lamps.push([p.x + ox * 2.5, H - .08, p.z + oz * 2.5, hh]); if (post) this.solids.post(p.x, p.z, .16, H); }
        if (big) for (let s = Math.ceil(s0 / 11) * 11 + 5; s < s1; s += 11) { if (R() < .22) continue; const p = W.at(e, s, sd * (h + 1.3)); if (free(p.x, p.z, e, 1)) plant(R() < .85 ? 'palm' : 'ash', p.x, p.z, 0); }
        if (!big && e.ok && e.w > 7.5 && !e.one) for (let s = Math.ceil(s0 / 6.4) * 6.4; s < s1 - 3; s += 6.4) { if (R() < (this.cheap ? .84 : .7)) continue; const p = W.at(e, s, sd * (h + .35)); if (free(p.x, p.z, e, 1.6)) cars.push([p.x, p.z, p.h + (sd > 0 ? 0 : Math.PI) + (R() - .5) * .06, R]); }
      }
      for (const end of [0, 1]) { // lights over the approach
        if (end ? k !== e.c.length - 1 : k !== 1) continue; const n = W.nodes[end ? e.b : e.a]; if (!n.sig || e.len < 26 || (e.one && !end)) continue; const tr = end ? e.t1 : e.t0, p = W.at(e, end ? e.len - tr + 1 : tr - 1, (end ? 1 : -1) * (h + .7)), hh = p.h + (end ? 0 : Math.PI), rx = -Math.cos(hh), rz = Math.sin(hh), arm = Math.min(e.one ? e.w * .6 : e.w * .33, 6); if (this.solids.inside(p.x, p.z)) continue; solid.tube(p.x, 0, p.z, .13, .09, 5.7, 7, mt); solid.box(p.x - rx * arm / 2, 5.45, p.z - rz * arm / 2, arm, .1, .1, hh, mt); if (post) this.solids.post(p.x, p.z, .18, 6);
        for (const [o, y] of [[arm, 5.1], [0, 2.7]]) { const x = p.x - rx * o, z = p.z - rz * o; solid.box(x, y - .6, z, .42, 1.2, .28, hh, dk); for (let c = 0; c < 3; c++) heads.push([n.sig.k, e.ax[end], c, new M4().makeRotationY(hh + Math.PI).setPosition(x - Math.sin(hh) * .15, y + .37 - c * .37, z - Math.cos(hh) * .15)]); }
      }
    }
    for (const g of this.g.get(t.k) || []) { let x0 = 1e9, x1 = -1e9, z0 = 1e9, z1 = -1e9; for (let i = 0; i < g.p.length; i += 2) { x0 = Math.min(x0, g.p[i]); x1 = Math.max(x1, g.p[i]); z0 = Math.min(z0, g.p[i + 1]); z1 = Math.max(z1, g.p[i + 1]); } const m = Math.min(this.cheap ? 16 : 40, (x1 - x0) * (z1 - z0) / 110); for (let i = 0; i < m; i++) { const x = x0 + R() * (x1 - x0), z = z0 + R() * (z1 - z0); if (this.inPoly(g.p, x, z) && free(x, z, null, 1.5)) plant(R() < .6 ? 'ash' : 'palm', x, z, 0); } }
    for (const [ax, az, bx, bz] of this.c.get(t.k) || []) { const L = Math.hypot(bx - ax, bz - az), nx = (bz - az) / L, nz = -(bx - ax) / L; for (let s = 5; s < L; s += 10) for (const sg of [1, -1]) { const x = ax + (bx - ax) * s / L + nx * 4 * sg, z = az + (bz - az) * s / L + nz * 4 * sg, w = W.nearest(x, z, 60); if (w && w.d - w.e.w / 2 > 3 && W.dry(x, z)) plant('palm', x, z, 0); } } // the corniche
    this.add(t, t.near, kerb, this.m.kerb); yield; this.add(t, t.near, solid, this.m.weld, { cast: true });
    const inst = (g, m, l, f, o = {}) => { if (!l.length) return; const x = new T.InstancedMesh(g, m, l.length); l.forEach((v, i) => x.setMatrixAt(i, f(v))); x.castShadow = !!o.cast; x.receiveShadow = true; x.computeBoundingSphere(); x.matrixAutoUpdate = false; Object.assign(x.userData, { sh: !!o.cast, lit: o.lit, far: o.far }); x.renderOrder = o.order || 0; this.root.add(x); t.near.push(x); return x; }, q = new T.Quaternion(), up = new V3(0, 1, 0), v = new V3(), s3 = new V3();
    for (const k in trees) for (const [g, m] of this.kinds[k]) inst(g, m, trees[k], ([x, z, , r]) => { const s = (k === 'palm' ? .8 : .1) * (.9 + (r * 7 % 1) * .4); return new M4().compose(v.set(x, 0, z), q.setFromAxisAngle(up, r), s3.set(s, s, s)); }, { cast: true });
    inst(new T.BoxGeometry(.26, .05, .66), this.m.lamp, lamps, ([x, y, z, h]) => new M4().makeRotationY(h).setPosition(x, y, z), { far: 150 }); inst(this.poolG, this.m.pool, lamps, ([x, , z]) => new M4().makeTranslation(x, .05, z), { lit: true, order: 2 }); for (const l of lamps) this.lamps.push([l[0], l[2], t.k]);
    const b = inst(this.bulbG, this.m.bulb, heads, h => h[3]); if (b) { b.userData.heads = heads; b.setColorAt(0, new T.Color()); this.bulbs(b); }
    t.cars = this.traffic?.park(cars) || null;
  }
  inPoly(p, x, z) { let c = false; for (let i = 0, j = p.length - 2; i < p.length; j = i, i += 2) if ((p[j + 1] > z) !== (p[i + 1] > z) && x < (p[i] - p[j]) * (z - p[j + 1]) / (p[i + 1] - p[j + 1]) + p[j]) c = !c; return c; }
  /** what sticks out of the walls, and what stands on the roofs */
  *dress(t) {
    const R = this.rand(t, 3), solid = new Buf(), signs = new Buf(), few = this.cheap ? .5 : 1;
    for (const [q, ax, az, bx, bz, nx, nz, L, bays, shop, st, id, su] of t.faces) {
      yield; const dx = (bx - ax) / L, dz = (bz - az) / L, h = Math.atan2(nx, nz);
      if (shop) { const n = Math.max(1, Math.round(L / 5)), w = L / n * .47; for (let k = 0; k < n; k++) { const c = (k + .5) * L / n, x = ax + dx * c + nx * .1, z = az + dz * c + nz * .1, i = Math.floor(R() * SHOPS.length), ux = (i % 4) / 4, uy = 1 - (Math.floor(i / 4) * 2 + 1) / 12; signs.wall(x - dx * w, z - dz * w, x + dx * w, z + dz * w, 3.45, 4.25, ux + .002, uy + .003, ux + .248, uy + 1 / 12 - .002, W1); if (R() < .35) { const j = Math.floor(R() * 8), u = (j % 4) / 4, v = 1 - (Math.floor(j / 4) * 2 + 2) / 12, a = [x - dx * w + nx * 1.4, 2.65, z - dz * w + nz * 1.4], b = [x + dx * w + nx * 1.4, 2.65, z + dz * w + nz * 1.4], c1 = [x + dx * w, 3.4, z + dz * w], d = [x - dx * w, 3.4, z - dz * w]; signs.quad(a, b, c1, d, [u, v, u + .25, v + .08], W1); signs.quad(d, c1, b, a, [u, v + .08, u + .25, v], [.5, .5, .5]); } } }
      if (q.kind === 1 || st === 'glass' || st === 'office') continue; const wood = WOOD[id % 4], rail = RAIL[id % 3];
      for (let i = 0; i < bays; i++) for (let f = 0; f < Math.min(q.fl, 6); f++) { const c = (i + .5) * L / bays, x = ax + dx * c, z = az + dz * c, y = GF + f * FH, door = (i + su) % 2 === 1; if (q.kind === 2) { if ((i + id) % 2 && R() < .8) { solid.box(x + nx * .35, y + .35, z + nz * .35, 1.9, 2.5, .8, h, wood); solid.box(x + nx * .4, y + 2.85, z + nz * .4, 2.15, .12, 1, h, mulc(wood, .7)); solid.box(x + nx * .77, y + .95, z + nz * .77, 1.5, 1.2, .03, h, mulc(wood, .45)); } } else if (door && (id + i) % 3 && R() < few) { solid.box(x + nx * .6, y - .08, z + nz * .6, 2.6, .14, 1.2, h, rail); solid.box(x + nx * 1.15, y + .06, z + nz * 1.15, 2.6, .9, .08, h, rail); for (const e of [-1, 1]) solid.box(x + nx * .6 + dx * 1.26 * e, y + .06, z + nz * .6 + dz * 1.26 * e, .08, .9, 1.05, h, rail); } else if (R() < .3 * few) { solid.box(x + dx * 1.3 + nx * .18, y + .5, z + dz * 1.3 + nz * .18, .85, .58, .34, h, [.72, .69, .6]); solid.box(x + dx * 1.2 + nx * .36, y + .58, z + dz * 1.2 + nz * .36, .42, .42, .02, h, [.06, .06, .07]); } }
    }
    for (const q of this.b.get(t.k) || []) { const x = (q.x0 + q.x1) / 2, z = (q.z0 + q.z1) / 2, w = q.x1 - q.x0, d = q.z1 - q.z0, top = GF + q.fl * FH; if (q.kind === 1 || w < 8 || d < 8) continue; const spot = () => { for (let k = 0; k < 5; k++) { const a = x + (R() - .5) * w * .6, b = z + (R() - .5) * d * .6; if (this.inPoly(q.p, a, b)) return [a, b]; } return null; }; let s = spot(); if (s && q.fl > 2) solid.box(s[0], top, s[1], 3.4, 2.6, 3.4, id0(q), [.66, .6, .5]); for (let k = 0; k < 1 + R() * 2; k++) if ((s = spot())) { const c = R() < .5 ? [.85, .84, .8] : [.75, .66, .5]; solid.tube(s[0], top + .4, s[1], .75, .75, 1.6, 8, c); } if ((s = spot())) { solid.tube(s[0], top, s[1], .04, .04, 1.2, 5, [.3, .3, .3], false); solid.lathe(s[0], top + 1.1, s[1], [[0, 0], [.4, .1], [.6, .3]], 8, [.7, .7, .68]); } }
    this.add(t, t.near, solid, this.m.weld, { cast: true }); yield; this.add(t, t.near, signs, this.m.sign);
  }
  bulbs(b) { b.userData.heads.forEach(([k, ax, c], i) => b.setColorAt(i, this.world.phase(k, ax, this.t).s === c ? ON[c] : OFF[c])); b.instanceColor.needsUpdate = true; }
  update(t) { this.t = t; uniforms.uTime.value = t; this.fall.value = -t * .7; this.wn.offset.set(t * .012, t * .02); const q = Math.floor(t * 3); if (q !== this.phase) { this.phase = q; for (const x of this.tiles.values()) if (x.near && x.d < 260) for (const m of x.near) if (m.userData.heads) this.bulbs(m); } }
  night(k) { uniforms.uNight.value = k; this.m.lamp.emissiveIntensity = k * 5; this.m.sign.emissiveIntensity = k * .95; this.lit = k > .3; this.m.pool.opacity = k * .5; this.jet.uniforms.k.value = 3 - k * 2.2; }
}
const id0 = q => (q.x0 * 13.7 % 1) * 1.5;
const ON = [new T.Color(6, .25, .12), new T.Color(5, 2.6, .2), new T.Color(.25, 4.5, 1.2)], OFF = [new T.Color('#3a0c0a'), new T.Color('#3a2a08'), new T.Color('#08301a')];

function palmCrown(count = 22, seg = 6) { // arched fronds, folded along the rib
  const p = [], uv = [], ix = [], nn = [], R = mulberry(4);
  for (let k = 0; k < count; k++) {
    const a = k * 2.399, tier = k / count, L = 2.9 + R() * .7, up = 1.15 - tier * 1.5, b = p.length / 3;
    for (let s = 0; s <= seg; s++) { const t = s / seg, r = Math.cos(up - t * 1.35) * L * t, y = 8 + Math.sin(up) * L * t - t * t * (1.5 + tier), w = .55 * Math.min(1, t * 3 + .25), dx = Math.cos(a), dz = Math.sin(a), rr = Math.max(r, L * t * .55);
      for (const e of [-1, 0, 1]) { p.push(.48 + dx * rr - dz * e * w, y + (e ? -.16 : .06), dz * rr + dx * e * w); uv.push(.5 + e * .5, t); nn.push(dx * .35 - dz * e * .4, .85, dz * .35 + dx * e * .4); }
      if (s < seg) for (const e of [0, 1]) { const i = b + s * 3 + e; ix.push(i, i + 3, i + 1, i + 1, i + 3, i + 4); } }
  }
  const g = new T.BufferGeometry(); g.setAttribute('position', new T.Float32BufferAttribute(p, 3)); g.setAttribute('normal', new T.Float32BufferAttribute(nn, 3)); g.setAttribute('uv', new T.Float32BufferAttribute(uv, 2)); g.setIndex(ix); return g;
}
