import * as T from '../vendor/three.bundle.js';
import A, { FACADES } from './assets.js';
import { N, P, HALF, SW, SIZE, EDGE, CROSS, STOP, CURB, PARK, nodeX, mulberry, SPECIAL, PLACES, signal, DIRS } from './config.js';

const V3 = T.Vector3, M4 = T.Matrix4;
export const uniforms = { uNight: { value: 0 }, uTime: { value: 0 } };
/** solid things: boxes {x0,x1,z0,z1} and posts {x,z,r}, hashed in 25 m cells */
export class Solids {
  constructor() { this.m = new Map(); }
  key(x, z) { return Math.floor(x / 25) * 4096 + Math.floor(z / 25); }
  box(x0, x1, z0, z1) { const b = { x0, x1, z0, z1 }; for (let x = Math.floor(x0 / 25); x <= Math.floor(x1 / 25); x++) for (let z = Math.floor(z0 / 25); z <= Math.floor(z1 / 25); z++) { const k = x * 4096 + z; (this.m.get(k) || this.m.set(k, []).get(k)).push(b); } }
  post(x, z, r) { this.box(x - r, x + r, z - r, z + r); }
  near(x, z) { return this.m.get(this.key(x, z)) || []; }
}

/** quad soup with uv / colour / seed, one per material */
class Soup {
  constructor() { this.p = []; this.n = []; this.u = []; this.c = []; this.s = []; this.i = []; }
  quad(a, b, c, d, uv, col = [1, 1, 1], colTop = col, seed = 0) { // a b bottom, c d top, counter-clockwise
    const k = this.p.length / 3, e1 = new V3().subVectors(b, a), n = e1.cross(new V3().subVectors(d, a)).normalize();
    for (const v of [a, b, c, d]) { this.p.push(v.x, v.y, v.z); this.n.push(n.x, n.y, n.z); this.s.push(seed); }
    this.u.push(uv[0], uv[1], uv[2], uv[1], uv[2], uv[3], uv[0], uv[3]); this.c.push(...col, ...col, ...colTop, ...colTop); this.i.push(k, k + 1, k + 2, k, k + 2, k + 3);
  }
  flat(x0, x1, z0, z1, y, s = 1, col, uv) { this.quad(new V3(x0, y, z1), new V3(x1, y, z1), new V3(x1, y, z0), new V3(x0, y, z0), uv || [x0 * s, -z1 * s, x1 * s, -z0 * s], col); }
  mesh(mat, shadow = [false, true]) {
    const g = new T.BufferGeometry(); g.setAttribute('position', new T.Float32BufferAttribute(this.p, 3)); g.setAttribute('normal', new T.Float32BufferAttribute(this.n, 3)); g.setAttribute('uv', new T.Float32BufferAttribute(this.u, 2)); g.setAttribute('color', new T.Float32BufferAttribute(this.c, 3)); g.setAttribute('seed', new T.Float32BufferAttribute(this.s, 1)); g.setIndex(this.i);
    const m = new T.Mesh(g, mat); m.castShadow = shadow[0]; m.receiveShadow = shadow[1]; return m;
  }
}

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
  m.customProgramCacheKey = () => 'facade' + name; return m;
}

const box = (w, h, d, x = 0, y = 0, z = 0, c) => paint(new T.BoxGeometry(w, h, d).translate(x, y, z), c);
const cyl = (r0, r1, h, x = 0, y = 0, z = 0, c, n = 10, open = false) => paint(new T.CylinderGeometry(r0, r1, h, n, 1, open).translate(x, y, z), c);
function paint(g, c = '#ffffff') { const k = new T.Color(c), n = g.attributes.position.count, a = new Float32Array(n * 3); for (let i = 0; i < n; i++) a.set([k.r, k.g, k.b], i * 3); g.setAttribute('color', new T.BufferAttribute(a, 3)); return g; }
const join = a => T.mergeGeometries(a.map(g => g.index ? g.toNonIndexed() : g));

/** collects placements of small props per block, so far blocks can be skipped */
class Props {
  constructor(scene) { this.scene = scene; this.kinds = {}; this.cells = new Map(); this.meshes = []; }
  kind(name, parts, o = {}) { this.kinds[name] = { parts, far: 230, shadow: true, ...o }; }
  put(name, x, y, z, ry = 0, s = 1, col) {
    const c = Math.floor((x + EDGE + P) / P) * 100 + Math.floor((z + EDGE + P) / P), k = name + '|' + c; let l = this.cells.get(k); if (!l) this.cells.set(k, l = []);
    const sc = Array.isArray(s) ? new V3(...s) : new V3(s, s, s); l.push([new M4().compose(new V3(x, y, z), new T.Quaternion().setFromAxisAngle(new V3(0, 1, 0), ry), sc), col]);
  }
  /** flat: weld the small opaque things of a block into two meshes (seen near, seen far) instead of one per kind */
  build(flat = []) {
    const weld = new Map();
    for (const [k, l] of this.cells) {
      const [name, cell] = k.split('|'), kind = this.kinds[name];
      for (const [g, m, sh] of kind.parts) {
        if (flat.includes(m) && g.attributes.color) { const w = cell + (kind.far > 180 ? 'f' : 'n'); (weld.get(w) || weld.set(w, []).get(w)).push([g, l]); continue; }
        const im = new T.InstancedMesh(g, m, l.length); l.forEach(([mat, col], i) => { im.setMatrixAt(i, mat); if (col) im.setColorAt(i, new T.Color(col)); });
        im.castShadow = kind.shadow && sh !== false; im.receiveShadow = sh !== false; im.computeBoundingSphere(); im.userData.far = kind.far; im.userData.sh = im.castShadow; this.scene.add(im); this.meshes.push(im);
      }
    }
    if (weld.size) { const mat = new T.MeshStandardMaterial({ vertexColors: true, roughness: .8 }); mat.onBeforeCompile = s => { s.vertexShader = s.vertexShader.replace('#include <color_vertex>', '#include <color_vertex>\n vColor.rgb*=vColor.rgb;'); }; mat.customProgramCacheKey = () => 'weld'; this.weld(weld, mat); }
  }
  weld(weld, mat) {
    const v = new V3(), nm = new T.Matrix3(), c = new T.Color();
    for (const [key, list] of weld) {
      let n = 0, ni = 0; for (const [g, l] of list) { n += g.attributes.position.count * l.length; ni += (g.index ? g.index.count : g.attributes.position.count) * l.length; } const P = new Float32Array(n * 3), Nn = new Int8Array(n * 4), C = new Uint8Array(n * 4), I = n > 65535 ? new Uint32Array(ni) : new Uint16Array(ni); let o = 0, q = 0;
      for (const [g, l] of list) { const a = g.attributes, k = a.position.count; for (const [M, col] of l) { nm.getNormalMatrix(M); c.set(col || '#ffffff'); if (g.index) for (let i = 0; i < g.index.count; i++) I[q++] = o + g.index.getX(i); else for (let i = 0; i < k; i++) I[q++] = o + i; for (let i = 0; i < k; i++, o++) { v.fromBufferAttribute(a.position, i).applyMatrix4(M); P[o * 3] = v.x; P[o * 3 + 1] = v.y; P[o * 3 + 2] = v.z; v.fromBufferAttribute(a.normal, i).applyMatrix3(nm).normalize(); Nn[o * 4] = v.x * 127; Nn[o * 4 + 1] = v.y * 127; Nn[o * 4 + 2] = v.z * 127; C[o * 4] = Math.min(255, Math.sqrt(a.color.getX(i) * c.r) * 255); C[o * 4 + 1] = Math.min(255, Math.sqrt(a.color.getY(i) * c.g) * 255); C[o * 4 + 2] = Math.min(255, Math.sqrt(a.color.getZ(i) * c.b) * 255); } } }
      const g = new T.BufferGeometry(); g.setAttribute('position', new T.BufferAttribute(P, 3)); g.setAttribute('normal', new T.BufferAttribute(Nn, 4, true)); g.setAttribute('color', new T.BufferAttribute(C, 4, true)); g.setIndex(new T.BufferAttribute(I, 1)); g.computeBoundingSphere(); const m = new T.Mesh(g, mat), far = key.endsWith('f'); m.boundingSphere = g.boundingSphere; m.receiveShadow = true; m.castShadow = far; m.userData.far = far ? 330 : 150; m.userData.sh = far; this.scene.add(m); this.meshes.push(m);
    }
  }
  cull(p, scale) { for (const m of this.meshes) { const s = m.boundingSphere; const d = Math.hypot(s.center.x - p.x, s.center.z - p.z) - s.radius; m.visible = d < m.userData.far * scale; m.castShadow = m.userData.sh && d < 70 * scale; } }
}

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

export function buildCity(scene, quality) {
  const R = mulberry(20), solids = new Solids(), props = new Props(scene), rr = (a, b) => a + (b - a) * R(), pick = a => a[Math.floor(R() * a.length)];
  const facades = Object.fromEntries(FACADES.map(n => [n, new Soup()])), shops = new Soup(), roofs = new Soup(), signs = new Soup(), slab = new Soup(), curb = new Soup(), grass = new Soup(), marks = new Soup(), yellow = new Soup();
  const lamps = [], parked = [], benches = [], buildings = [];

  // ---------- materials ----------
  const vc = (o = {}) => new T.MeshStandardMaterial({ vertexColors: true, roughness: .8, ...o });
  const matte = vc(), metal = vc({ roughness: .45, metalness: .6 }), signMat = new T.MeshStandardMaterial({ map: signAtlas(), vertexColors: true, roughness: .5, emissive: '#ffffff', emissiveIntensity: 0 }); signMat.emissiveMap = signMat.map;
  const lampMat = new T.MeshStandardMaterial({ color: '#e9e4d6', emissive: '#ffcf8a', emissiveIntensity: 0, roughness: .4 });
  const leaf = (map, tint) => { const m = new T.MeshStandardMaterial({ map, alphaTest: .42, side: T.DoubleSide, roughness: .75, color: tint, envMapIntensity: .7 }); m.onBeforeCompile = s => { s.uniforms.uTime = uniforms.uTime; s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\nuniform float uTime;').replace('#include <begin_vertex>', '#include <begin_vertex>\n{ vec3 w0=(modelMatrix*instanceMatrix*vec4(position,1.)).xyz; transformed.xz+=vec2(sin(uTime*1.7+w0.x*.7+w0.y),cos(uTime*1.3+w0.z*.6))*.012*position.y; }'); s.fragmentShader = s.fragmentShader.replace('#include <normal_fragment_begin>', 'float faceDirection=1.0; vec3 normal=normalize(vNormal); vec3 nonPerturbedNormal=normal;'); }; return m; };
  const bark = new T.MeshStandardMaterial({ map: A.tex.bark, roughness: .95 });

  // ---------- small props ----------
  const rail = [box(2.5, .14, 1.15, 0, 0, .57, '#b9ad98'), box(2.5, .05, .05, 0, 1.0, 1.12, '#2e2b28'), box(.05, .05, 1.1, -1.22, 1.0, .57, '#2e2b28'), box(.05, .05, 1.1, 1.22, 1.0, .57, '#2e2b28')];
  for (let i = 0; i < 17; i++) rail.push(box(.025, .95, .025, -1.2 + i * .15, .53, 1.12, '#2e2b28'));
  for (let i = 1; i < 7; i++) for (const e of [-1.22, 1.22]) rail.push(box(.025, .95, .025, e, .53, i * .16, '#2e2b28'));
  props.kind('railBalcony', [[join(rail), matte]], { far: 170 });
  props.kind('wallBalcony', [[join([box(2.6, .14, 1.2, 0, 0, .6), box(2.6, .95, .1, 0, .5, 1.15), box(.1, .95, 1.1, -1.25, .5, .6), box(.1, .95, 1.1, 1.25, .5, .6), box(2.7, .06, .18, 0, 1.0, 1.15)]), matte]], { far: 200 });
  const glassRail = join([box(2.7, .16, 1.2, 0, 0, .6, '#d9d6cf'), box(2.7, .04, .05, 0, 1.02, 1.16, '#c9ccd0')]);
  props.kind('glassBalcony', [[glassRail, matte], [join([box(2.66, .9, .02, 0, .54, 1.16), box(.02, .9, 1.1, -1.32, .54, .6), box(.02, .9, 1.1, 1.32, .54, .6)]), new T.MeshStandardMaterial({ color: '#8fb0b3', transparent: true, opacity: .35, roughness: .05, metalness: .3 }), false]], { far: 170 });
  props.kind('ac', [[join([box(.85, .58, .34, 0, 0, .2, '#dcd8cd'), paint(new T.CircleGeometry(.23, 14).translate(-.12, 0, .375), '#3a3c3e'), box(.9, .04, .4, 0, -.31, .2, '#6b6a66')]), matte]], { far: 110, shadow: false });
  props.kind('tank', [[join([cyl(.75, .75, 1.6, 0, 1.4, 0, '#e4e1d8', 14), cyl(.3, .75, .2, 0, 2.3, 0, '#d2cfc6', 14), ...[[-.5, -.5], [.5, -.5], [-.5, .5], [.5, .5]].map(([x, z]) => box(.08, .6, .08, x, .3, z, '#7a6a58'))]), matte]], { far: 320 });
  const dish = new T.SphereGeometry(.6, 12, 5, 0, Math.PI * 2, 0, .85).scale(1, .55, 1).rotateX(2.2).translate(0, 1.2, 0);
  props.kind('dish', [[join([paint(dish, '#d6d5d0'), cyl(.03, .03, 1.1, 0, .55, .05, '#77736c', 5)]), new T.MeshStandardMaterial({ vertexColors: true, side: T.DoubleSide, roughness: .6 })]], { far: 160, shadow: false });
  props.kind('pent', [[join([box(4, 2.6, 4, 0, 1.3, 0, '#b9ab93'), box(4.4, .16, 4.4, 0, 2.66, 0, '#a19582'), box(.95, 2, .06, 0, 1, 2.02, '#574838')]), matte]], { far: 420 });
  const lampG = join([cyl(.07, .12, 8.2, 0, 4.1, 0, '#3d4245', 8), box(.08, .08, 2.6, 0, 8.15, 1.2, '#3d4245'), box(.34, .12, .8, 0, 8.12, 2.6, '#54595c'), cyl(.2, .22, .5, 0, .25, 0, '#33373a', 8)]);
  props.kind('lamp', [[lampG, metal], [box(.26, .04, .66, 0, 8.05, 2.6), lampMat, false]], { far: 260 });
  const poleG = join([cyl(.08, .11, 5.6, 0, 2.8, 0, '#33383b', 8), box(.09, .09, 5.0, 0, 5.4, 2.5, '#33383b'), box(.42, 1.2, .3, .05, 5.2, 4.6, '#17191a'), box(.42, 1.2, .3, .05, 2.9, 0, '#17191a')]);
  props.kind('signal', [[poleG, metal]], { far: 260 });
  props.kind('bench', [[join([box(1.8, .07, .5, 0, .46, 0, '#7a5230'), box(1.8, .42, .06, 0, .78, -.26, '#7a5230'), box(.07, .46, .46, -.75, .23, 0, '#2b2d2f'), box(.07, .46, .46, .75, .23, 0, '#2b2d2f')]), matte]], { far: 130 });
  props.kind('bin', [[join([cyl(.28, .24, .85, 0, .45, 0, '#2f5a3e', 12), cyl(.3, .3, .06, 0, .9, 0, '#22402d', 12)]), matte]], { far: 100 });
  props.kind('palm', [[(() => { const g = new T.CylinderGeometry(.17, .27, 8, 9, 10); const p = g.attributes.position; for (let i = 0; i < p.count; i++) { const y = p.getY(i) + 4; p.setX(i, p.getX(i) + Math.sin(y * .16) * .5); const k = 1 + .1 * Math.sin(y * 8); p.setZ(i, p.getZ(i) * k); } g.translate(0, 4, 0); const u = g.attributes.uv; for (let i = 0; i < u.count; i++) u.setXY(i, u.getX(i) * 2, u.getY(i) * 12); return g; })(), new T.MeshStandardMaterial({ map: A.tex.bark, color: '#c9b295', roughness: 1 })], [palmCrown(), leaf(A.tex.palm, '#dfe3bd')]], { far: 420 });
  for (const n of ['ash', 'oak']) props.kind(n, [[A.trees[n].bark, bark], [A.trees[n].leaves, leaf(A.tex['leaf_' + n], n === 'oak' ? '#b9c79a' : '#c6d3a2')]], { far: 420 });
  props.kind('hedge', [[box(1, 1, 1, 0, .5, 0, '#ffffff'), new T.MeshStandardMaterial({ map: A.tex.grass, color: '#7d9a5c', roughness: 1 })]], { far: 220 });
  props.kind('board', [[join([box(.25, 4, .25, -3, 2, 0, '#3c3f41'), box(.25, 4, .25, 3, 2, 0, '#3c3f41'), box(9.4, 2.9, .3, 0, 5.2, -.2, '#2b2e30')]), metal]], { far: 400 });
  props.kind('bollard', [[join([cyl(.09, .09, .8, 0, .4, 0, '#2d3032', 8), cyl(.1, .1, .08, 0, .7, 0, '#e8b52a', 8)]), metal]], { far: 90 });

  // ---------- buildings ----------
  const TINT = { plaster: ['#ffffff', '#f2dcc0', '#e6e2da', '#f5cdb0', '#dfe3da'], brick: ['#ffffff', '#e8d3c6'], stone: ['#ffffff', '#efe2cc', '#e2e2e0'], glass: ['#ffffff', '#c7e0d5', '#e6d9c6'], office: ['#ffffff', '#e4dccb', '#cfd6da'], modern: ['#ffffff', '#e9dfd0', '#cfd2d4'] };
  const FH = 3.25, GF = 4.3;
  let seed = 1;
  /** street = which sides face a street, bit per N E S W */
  function building(x0, x1, z0, z1, floors, style, street, shop = true) {
    const y0 = CURB, id = seed++, tint = new T.Color(pick(TINT[style])), top = y0 + GF + floors * FH, S = facades[style]; solids.box(x0, x1, z0, z1); buildings.push({ x0, x1, z0, z1, top });
    const col = f => [tint.r * f, tint.g * f, tint.b * f], su = Math.floor(R() * 4), sv = Math.floor(R() * 4);
    const sides = [[new V3(x1, 0, z0), new V3(x0, 0, z0), Math.PI], [new V3(x1, 0, z1), new V3(x1, 0, z0), Math.PI / 2], [new V3(x0, 0, z1), new V3(x1, 0, z1), 0], [new V3(x0, 0, z0), new V3(x0, 0, z1), -Math.PI / 2]];
    sides.forEach(([a, b, ry], k) => {
      const L = a.distanceTo(b), bays = Math.max(1, Math.round(L / 3.5)), face = street >> k & 1, up = (v, y) => new V3(v.x, y, v.z), o = [Math.sin(ry), Math.cos(ry)];
      const g0 = up(a, y0), g1 = up(b, y0), m0 = up(a, y0 + GF), m1 = up(b, y0 + GF);
      if (shop && face) { const n = Math.max(1, Math.round(L / 5)), off = Math.floor(R() * 4); shops.quad(g0, g1, m1, m0, [off / 4, 0, (off + n) / 4, 1], [.8, .8, .8], [1, 1, 1], id);
        for (let q = 0; q < n; q++) { const w = L / n, t = (q + .5) / n, cx = a.x + (b.x - a.x) * t + o[0] * .1, cz = a.z + (b.z - a.z) * t + o[1] * .1, i = Math.floor(R() * SHOPS.length), ux = (i % 4) / 4, uy = 1 - (Math.floor(i / 4) * 2 + 1) / 12;
          const hx = Math.cos(ry) * w * .47, hz = -Math.sin(ry) * w * .47; signs.quad(new V3(cx - hx, y0 + 3.45, cz - hz), new V3(cx + hx, y0 + 3.45, cz + hz), new V3(cx + hx, y0 + 4.25, cz + hz), new V3(cx - hx, y0 + 4.25, cz - hz), [ux + .002, uy + .003, ux + .248, uy + 1 / 12 - .002]);
          if (R() < .42) { const j = Math.floor(R() * 8), ax = (j % 4) / 4, ay = 1 - (Math.floor(j / 4) * 2 + 2) / 12, d = 1.5; const A0 = new V3(cx - hx + o[0] * d, y0 + 2.65, cz - hz + o[1] * d), A1 = new V3(cx + hx + o[0] * d, y0 + 2.65, cz + hz + o[1] * d), B1 = new V3(cx + hx, y0 + 3.4, cz + hz), B0 = new V3(cx - hx, y0 + 3.4, cz - hz); signs.quad(A0, A1, B1, B0, [ax, ay, ax + .25, ay + .08]); signs.quad(B0, B1, A1, A0, [ax, ay, ax + .25, ay + .08], [.5, .5, .5]); } } }
      else S.quad(g0, g1, m1, m0, [su / 4, sv / 4, (su + bays) / 4, (sv + 1) / 4], col(.6), col(.95), id);
      const v0 = sv / 4, uw = style === 'glass' ? .5 : 1; S.quad(m0, m1, up(b, top), up(a, top), [su / 4, v0, (su + bays * uw) / 4, v0 + floors / 4 * uw], col(face ? .92 : .7), col(1.04), id);
      // things sticking out of the wall
      if (face) for (let i = 0; i < bays; i++) for (let f = 0; f < floors; f++) {
        const door = (i + su) % 2 === 1, t = (i + .5) / bays, x = a.x + (b.x - a.x) * t, z = a.z + (b.z - a.z) * t, y = y0 + GF + f * FH;
        if (door && style === 'plaster' && (id + i) % 3) props.put('railBalcony', x, y, z, ry);
        else if (door && style === 'brick') props.put('wallBalcony', x, y, z, ry, 1, pick(['#b8a88f', '#a99b87', '#c4b7a0']));
        else if (door && style === 'modern') props.put('glassBalcony', x + Math.cos(ry) * .12, y, z - Math.sin(ry) * .12, ry);
        else if (style === 'stone' && f === 0 && i % 2) props.put('wallBalcony', x, y, z, ry, .85, '#ded2b9');
        if (!door && (style === 'plaster' || style === 'brick') && R() < .34) props.put('ac', x + Math.cos(ry) * 1.35, y + .75, z - Math.sin(ry) * 1.35, ry);
      }
    });
    // parapet, roof and what stands on it
    const e = style === 'glass' ? .05 : .28, h = .95, pc = col(style === 'glass' ? .35 : .9), rc = col(.8); roofs.flat(x0, x1, z0, z1, top, .12, rc);
    const rim = (a, b, c, d) => { const y1 = top - .18, y2 = top + h, q = [new V3(a, 0, d), new V3(b, 0, d), new V3(b, 0, c), new V3(a, 0, c)]; for (let i = 0; i < 4; i++) { const p = q[i], r = q[(i + 1) % 4]; roofs.quad(new V3(p.x, y1, p.z), new V3(r.x, y1, r.z), new V3(r.x, y2, r.z), new V3(p.x, y2, p.z), [0, 0, p.distanceTo(r) * .12, .14], pc); } roofs.flat(a, b, c, d, y2, .12, pc); };
    rim(x0 - e, x1 + e, z0 - e, z0 + .22); rim(x0 - e, x1 + e, z1 - .22, z1 + e); rim(x0 - e, x0 + .22, z0, z1); rim(x1 - .22, x1 + e, z0, z1);
    const cx = (x0 + x1) / 2, cz = (z0 + z1) / 2, w = (x1 - x0) / 2 - 2, d = (z1 - z0) / 2 - 2; props.put('pent', cx + rr(-.3, .3) * w, top, cz + rr(-.3, .3) * d, Math.floor(R() * 4) * Math.PI / 2, style === 'glass' ? 1.5 : 1);
    if (style !== 'glass') { for (let i = 0; i < 2 + R() * 3; i++) props.put('tank', cx + rr(-1, 1) * w, top, cz + rr(-1, 1) * d, 0, rr(.8, 1.15), pick(['#ffffff', '#e8dcc3', '#cfd8dc'])); for (let i = 0; i < R() * 5; i++) props.put('dish', cx + rr(-1, 1) * w, top + .6, cz + rr(-1, 1) * d, rr(-.4, .4) + 2.4); }
    return top;
  }
  function split(L, a, b) { const out = []; while (L > b + a) { const w = Math.round(rr(a, b) / 3.5) * 3.5; out.push(w); L -= w; } if (L > b) out.push(L / 2, L / 2); else out.push(L); return out; }
  function perimeter(bx, bz, half, mix, hi) {
    const D = 15.5, x0 = bx - half, x1 = bx + half, z0 = bz - half, z1 = bz + half, fl = () => Math.max(2, Math.round(rr(3, hi) + (R() < .15 ? 3 : 0)));
    for (const [za, zb, bit] of [[z0, z0 + D, 1], [z1 - D, z1, 4]]) { let x = x0; const w = split(2 * half, 13, 21); w.forEach((l, i) => { building(x, x + l, za, zb, fl(), pick(mix), bit | (i === 0 ? 8 : 0) | (i === w.length - 1 ? 2 : 0)); x += l; }); }
    for (const [xa, xb, bit] of [[x0, x0 + D, 8], [x1 - D, x1, 2]]) { let z = z0 + D; for (const l of split(2 * half - 2 * D, 13, 21)) { building(xa, xb, z, z + l, fl(), pick(mix), bit); z += l; } }
  }

  // ---------- blocks ----------
  const ped = []; // sidewalk rings
  const MIX = [['plaster', 'brick', 'plaster', 'modern'], ['stone', 'stone', 'plaster', 'office'], ['glass', 'office', 'modern', 'stone'], ['brick', 'plaster', 'brick', 'stone'], ['modern', 'modern', 'office', 'glass']];
  const H = P / 2 - HALF, inner = H - SW; // half block, half building zone
  for (let i = 0; i < N; i++) for (let j = 0; j < N; j++) {
    const cx = nodeX(i) + P / 2, cz = nodeX(j) + P / 2, kind = SPECIAL[i + ',' + j]; ped.push([cx, cz]);
    slab.flat(cx - H, cx + H, cz - H, cz + H, CURB, .4); const q = [[cx - H, cz + H], [cx + H, cz + H], [cx + H, cz - H], [cx - H, cz - H]];
    for (let k = 0; k < 4; k++) { const [ax, az] = q[k], [bx, bz] = q[(k + 1) % 4]; curb.quad(new V3(ax, 0, az), new V3(bx, 0, bz), new V3(bx, CURB, bz), new V3(ax, CURB, az), [0, 0, 2 * H / 2.4, 1]); const k0 = .0045, ix = v => v + (cx - v) * k0, iz = v => v + (cz - v) * k0; curb.quad(new V3(ax, CURB + .004, az), new V3(bx, CURB + .004, bz), new V3(ix(bx), CURB + .004, iz(bz)), new V3(ix(ax), CURB + .004, iz(az)), [0, 0, 2 * H / 2.4, 1]); }
    if (!kind) { const mid = 1 - Math.hypot(i - 2.6, j - 2.2) / 4; perimeter(cx, cz, inner, MIX[(i * 7 + j * 3) % 5], 4 + mid * 7); }
    else if (kind === 'tower') {
      for (const [dx, dz] of [[-1, -1], [1, -1], [-1, 1], [1, 1]]) building(cx + dx * 26 - 9, cx + dx * 26 + 9, cz + dz * 26 - 9, cz + dz * 26 + 9, 8, 'stone', 15);
      building(cx - 13, cx + 13, cz - 13, cz + 13, 14, 'glass', 15, false); building(cx - 10.5, cx + 10.5, cz - 10.5, cz + 10.5, 27, 'glass', 0, false); building(cx - 7, cx + 7, cz - 7, cz + 7, 37, 'glass', 0, false);
      const mast = new T.Mesh(new T.CylinderGeometry(.12, .5, 26, 8).translate(cx, CURB + GF + 37 * FH + 13, cz), new T.MeshStandardMaterial({ color: '#b9bec2', metalness: .7, roughness: .4 })); scene.add(mast);
      for (let a = 0; a < 8; a++) props.put('palm', cx + Math.cos(a * .785 + .39) * 21, CURB, cz + Math.sin(a * .785 + .39) * 21, a, rr(.9, 1.1));
    } else if (kind === 'mosque') mosque(cx, cz);
    else if (kind === 'park') {
      grass.flat(cx - inner, cx + inner, cz - inner, cz + inner, CURB + .02, .16); slab.flat(cx - 2, cx + 2, cz - inner, cz + inner, CURB + .035, .4); slab.flat(cx - inner, cx + inner, cz - 2, cz + 2, CURB + .036, .4);
      fountain(cx, cz, 5);
      for (let k = 0; k < 46; k++) { const x = rr(-inner + 3, inner - 3), z = rr(-inner + 3, inner - 3); if (Math.abs(x) < 4.5 || Math.abs(z) < 4.5 || Math.hypot(x, z) < 11) continue; const t = pick(['ash', 'oak', 'ash', 'palm']); props.put(t, cx + x, CURB, cz + z, rr(0, 6.3), t === 'palm' ? rr(.8, 1.15) : rr(.13, .2)); solids.post(cx + x, cz + z, .35); }
      for (const [x, z, r] of [[-3, -14, 1.57], [-3, 14, 1.57], [3, -14, -1.57], [3, 14, -1.57], [14, -3, 0], [-14, -3, 0], [14, 3, 3.14], [-14, 3, 3.14]]) { props.put('bench', cx + x, CURB, cz + z, r); benches.push([cx + x, cz + z, r]); }
      for (const s of [-1, 1]) for (const [a, b] of [[-inner, -3], [3, inner]]) { props.put('hedge', cx + (a + b) / 2, CURB, cz + s * (inner - .5), 0, [b - a, .8, .8]); props.put('hedge', cx + s * (inner - .5), CURB, cz + (a + b) / 2, 0, [.8, .8, b - a]); solids.box(cx + a, cx + b, cz + s * (inner - .5) - .4, cz + s * (inner - .5) + .4); solids.box(cx + s * (inner - .5) - .4, cx + s * (inner - .5) + .4, cz + a, cz + b); }
    } else if (kind === 'square') {
      slab.flat(cx - inner, cx + inner, cz - inner, cz + inner, CURB + .02, .2, [1.12, 1.02, .9]);
      clockTower(cx, cz); for (const [x, z] of [[-20, -20], [20, -20], [-20, 20], [20, 20]]) { grass.flat(cx + x - 8, cx + x + 8, cz + z - 8, cz + z + 8, CURB + .04, .16); for (const e of [-1, 1]) { props.put('hedge', cx + x, CURB, cz + z + e * 8, 0, [16.6, .5, .6]); props.put('hedge', cx + x + e * 8, CURB, cz + z, 0, [.6, .5, 16.6]); } for (const [a, b] of [[-4, -4], [4, 4], [4, -4], [-4, 4]]) { props.put('palm', cx + x + a, CURB, cz + z + b, rr(0, 6), rr(.85, 1.1)); solids.post(cx + x + a, cz + z + b, .35); } }
      for (let a = 0; a < 8; a++) { const t = a * Math.PI / 4 + .39, x = cx + Math.cos(t) * 11, z = cz + Math.sin(t) * 11, r = Math.PI / 2 - t; props.put('bench', x, CURB, z, r); benches.push([x, z, r]); }
    }
    // street furniture along the kerb
    for (let k = 0; k < 4; k++) {
      const [dx, dz] = DIRS[k], tx = -dz, tz = dx, ry = Math.atan2(dx, dz);
      for (const s of [-28, 0, 28]) { const x = cx + dx * (H - .5) + tx * s, z = cz + dz * (H - .5) + tz * s; props.put('lamp', x, CURB, z, ry); solids.post(x, z, .16); lamps.push([x + dx * 2.6, z + dz * 2.6]); }
      const T0 = (i + j + k) % 3; for (const s of [-21, -14, -7, 7, 14, 21]) { if (R() < .25) continue; const x = cx + dx * (H - .9) + tx * s, z = cz + dz * (H - .9) + tz * s; props.put(T0 ? 'palm' : pick(['ash', 'oak']), x, CURB, z, rr(0, 6.3), T0 ? rr(.75, 1) : rr(.095, .12)); solids.post(x, z, .3); }
      if (R() < .7) props.put('bin', cx + dx * (H - .7) + tx * 25, CURB, cz + dz * (H - .7) + tz * 25);
      if (R() < .6) { const x = cx + dx * (H - 1.0) + tx * -24.5, z = cz + dz * (H - 1.0) + tz * -24.5; props.put('bench', x, CURB, z, ry); benches.push([x, z, ry]); }
      for (const s of [-1, 1]) for (const o of [1.2, 2.4]) props.put('bollard', cx + dx * (H - .35) + tx * s * (H - o - 3.4), CURB, cz + dz * (H - .35) + tz * s * (H - o - 3.4));
      // parked cars, leaving gaps where people get picked up
      const named = PLACES.some(q => q[1] === i && q[2] === j && q[3] === k);
      for (let s = -27; s <= 27; s += 6.2) { if (R() < .5 || Math.abs(s) < (named ? 10 : 7)) continue; parked.push([cx + dx * (P / 2 - PARK) + tx * s, cz + dz * (P / 2 - PARK) + tz * s, Math.atan2(tx, tz) + rr(-.025, .025)]); }
    }
  }

  function fountain(x, z, r) {
    const st = new T.MeshStandardMaterial({ map: A.tex.roof_c, color: '#e9dcc4', roughness: .8 }), g = join([new T.LatheGeometry([[r, 0], [r, .7], [r - .4, .75], [r - .45, .3], [0, .3]].map(p => new T.Vector2(...p)), 40), new T.LatheGeometry([[.5, .3], [.35, 1.6], [1.5, 2], [1.6, 2.1], [1.4, 2.12], [.2, 1.9], [.16, 2.8], [.5, 3], [0, 3.1]].map(p => new T.Vector2(...p)), 28)]);
    const m = new T.Mesh(g, st); m.material.side = T.DoubleSide; m.position.set(x, CURB, z); m.castShadow = m.receiveShadow = true; scene.add(m);
    const w = new T.Mesh(new T.CircleGeometry(r - .42, 40).rotateX(-Math.PI / 2), water.material); w.position.set(x, CURB + .55, z); scene.add(w); solids.post(x, z, r * .85);
    const jet = new T.Points(new T.BufferGeometry(), new T.PointsMaterial({ color: '#dff0f5', size: .09, transparent: true, opacity: .75, depthWrite: false })), n = 420, a = new Float32Array(n * 3); jet.geometry.setAttribute('position', new T.BufferAttribute(a, 3)); jet.position.set(x, CURB, z); jet.frustumCulled = false; scene.add(jet);
    fountains.push(t => { for (let i = 0; i < n; i++) { const u = (t * .7 + i / n * 7.13) % 1, an = i * 2.399, sp = 1.2 + (i % 5) * .14; a[i * 3] = Math.cos(an) * u * sp * 1.5; a[i * 3 + 1] = 3.05 + u * 3.6 - u * u * 6.1; a[i * 3 + 2] = Math.sin(an) * u * sp * 1.5; } jet.geometry.attributes.position.needsUpdate = true; });
  }
  function clockTower(x, z) {
    const st = new T.MeshStandardMaterial({ map: A.tex.stone_c, normalMap: A.tex.stone_n, roughness: .9 }), parts = [];
    const b = (w, h, y, u) => { const g = new T.BoxGeometry(w, h, w).translate(0, y + h / 2, 0), uv = g.attributes.uv; for (let i = 0; i < uv.count; i++) uv.setXY(i, uv.getX(i) * u[0] + .25, uv.getY(i) * u[1]); parts.push(g.toNonIndexed()); };
    b(6, 4, 0, [.5, .25]); b(4.4, 16, 4, [.25, 1.25]); b(5.2, .5, 20, [.1, .01]); b(4.8, 4.6, 20.5, [.03, .03]); b(5.6, .5, 25.1, [.1, .01]);
    const m = new T.Mesh(T.mergeGeometries(parts), st); m.position.set(x, CURB, z); m.castShadow = m.receiveShadow = true; scene.add(m); solids.box(x - 3, x + 3, z - 3, z + 3);
    const roof = new T.Mesh(new T.ConeGeometry(3.7, 5, 4).rotateY(Math.PI / 4), new T.MeshStandardMaterial({ color: '#2f5a52', roughness: .5, metalness: .4 })); roof.position.set(x, CURB + 28.1, z); roof.castShadow = true; scene.add(roof);
    const c = document.createElement('canvas'); c.width = c.height = 256; const g = c.getContext('2d'); g.fillStyle = '#f4ead2'; g.beginPath(); g.arc(128, 128, 124, 0, 7); g.fill(); g.lineWidth = 9; g.strokeStyle = '#2d2620'; g.stroke(); g.fillStyle = '#2d2620'; g.font = '700 34px Tahoma,sans-serif'; g.textAlign = 'center'; g.textBaseline = 'middle'; '١٢ ١ ٢ ٣ ٤ ٥ ٦ ٧ ٨ ٩ ١٠ ١١'.split(' ').forEach((s, i) => g.fillText(s, 128 + Math.sin(i * Math.PI / 6) * 96, 128 - Math.cos(i * Math.PI / 6) * 96)); g.lineCap = 'round'; for (const [an, l, w] of [[-.95, 52, 11], [1.05, 78, 7]]) { g.lineWidth = w; g.beginPath(); g.moveTo(128, 128); g.lineTo(128 + Math.sin(an) * l, 128 - Math.cos(an) * l); g.stroke(); }
    const t = new T.CanvasTexture(c); t.colorSpace = T.SRGBColorSpace; clockMat.map = clockMat.emissiveMap = t; for (let k = 0; k < 4; k++) { const f = new T.Mesh(new T.CircleGeometry(1.9, 40), clockMat); f.position.set(x + Math.sin(k * Math.PI / 2) * 2.43, CURB + 22.8, z + Math.cos(k * Math.PI / 2) * 2.43); f.rotation.y = k * Math.PI / 2; scene.add(f); }
  }
  function mosque(x, z) {
    slab.flat(x - inner, x + inner, z - inner, z + inner, CURB + .02, .25, [1.2, 1.14, 1.04]);
    const st = new T.MeshStandardMaterial({ map: A.tex.stone_c, normalMap: A.tex.stone_n, roughnessMap: A.tex.stone_o, metalnessMap: A.tex.stone_o, metalness: 1, color: '#fff6e4' }), white = new T.MeshStandardMaterial({ color: "#e6d9bf", roughness: .8 }), dome = new T.MeshStandardMaterial({ color: '#2f7f74', roughness: .32, metalness: .35 }), gold = new T.MeshStandardMaterial({ color: '#d9a93a', roughness: .25, metalness: 1 });
    const add = (g, m, px, py, pz) => { const o = new T.Mesh(g, m); o.position.set(x + px, CURB + py, z + pz); o.castShadow = o.receiveShadow = true; scene.add(o); return o; };
    const hall = new T.BoxGeometry(38, 11, 30), uv = hall.attributes.uv; for (let i = 0; i < uv.count; i++) { const f = Math.floor(i / 4), side = f < 2; uv.setXY(i, uv.getX(i) * (f === 2 || f === 3 ? .02 : side ? 1.5 : 2), uv.getY(i) * (f === 2 || f === 3 ? .01 : .5)); } add(hall, st, 0, 5.5, 0); solids.box(x - 19, x + 19, z - 15, z + 15);
    add(new T.BoxGeometry(39.4, .8, 31.4), white, 0, 11.2, 0); for (let i = 0; i < 26; i++) for (const e of [-1, 1]) add(new T.BoxGeometry(.8, 1, .4), white, -18.75 + i * 1.5, 12, e * 15.3);
    const D = (r, px, pz, y) => { add(new T.CylinderGeometry(r * 1.02, r * 1.06, r * .55, 32), white, px, y + r * .27, pz); add(new T.LatheGeometry([[1, 0], [1.06, .22], [1.02, .5], [.86, .8], [.6, 1.05], [.3, 1.24], [.06, 1.4], [0, 1.46]].map(([a, b]) => new T.Vector2(a * r, b * r)), 40), dome, px, y + r * .55, pz); add(new T.CylinderGeometry(.05, .09, r * .5, 8), gold, px, y + r * 2.2, pz); add(new T.TorusGeometry(r * .11, r * .025, 8, 24, 5.2).rotateZ(2.1), gold, px, y + r * 2.52, pz); };
    D(8, 0, 0, 11.4); for (const a of [-1, 1]) for (const b of [-1, 1]) D(2.6, a * 14.5, b * 10.5, 11.4);
    for (const [a, b] of [[-1, 1], [-1, -1]]) { const px = a * 24, pz = b * 19; solids.box(x + px - 2.3, x + px + 2.3, z + pz - 2.3, z + pz + 2.3); add(new T.BoxGeometry(4.4, 12, 4.4), white, px, 6, pz); add(new T.CylinderGeometry(1.6, 1.8, 14, 8), white, px, 19, pz); add(new T.CylinderGeometry(2.6, 1.7, 1.2, 16), white, px, 26.4, pz); add(new T.CylinderGeometry(2.55, 2.55, .9, 16, 1, true), new T.MeshStandardMaterial({ color: '#e2d3b4', side: T.DoubleSide }), px, 27.4, pz); add(new T.CylinderGeometry(1.1, 1.25, 8, 12), white, px, 31, pz); add(new T.CylinderGeometry(1.8, 1.1, .8, 16), white, px, 35.3, pz); for (let k = 0; k < 6; k++) add(new T.CylinderGeometry(.11, .11, 2.2, 6), white, px + Math.cos(k * 1.047) * 1.1, 36.7, pz + Math.sin(k * 1.047) * 1.1); D(1.25, px, pz, 37.7); }
    const door = add(new T.BoxGeometry(5, 7, 1.6), white, -19.5, 3.5, 0); door.rotation.y = Math.PI / 2; const leafD = add(new T.BoxGeometry(2.6, 4.6, .2), new T.MeshStandardMaterial({ color: '#4a2d18', roughness: .5 }), -20.4, 2.3, 0); leafD.rotation.y = Math.PI / 2;
    for (let k = 0; k < 14; k++) for (const e of [-1, 1]) if (k % 2) { props.put('palm', x - 32 + k * 5, CURB, z + e * 30, k, rr(.8, 1.1)); solids.post(x - 32 + k * 5, z + e * 30, .35); }
  }

  // ---------- outskirts: a ring of buildings on three sides, the sea on the fourth ----------
  const O = EDGE + HALF, far = O + SW, long = EDGE + HALF + SW + 24;
  const strip = (x0, x1, z0, z1) => slab.flat(x0, x1, z0, z1, CURB, .4);
  strip(-long, EDGE + HALF, -long, -O); strip(-long, EDGE + HALF, O, long); strip(-long, -O, -O, O); strip(O, O + 13, -long, long);
  curb.quad(new V3(O, 0, -O), new V3(-O, 0, -O), new V3(-O, CURB, -O), new V3(O, CURB, -O), [0, 0, SIZE / 2.4, 1]); curb.quad(new V3(-O, 0, O), new V3(O, 0, O), new V3(O, CURB, O), new V3(-O, CURB, O), [0, 0, SIZE / 2.4, 1]); curb.quad(new V3(-O, 0, -O), new V3(-O, 0, O), new V3(-O, CURB, O), new V3(-O, CURB, -O), [0, 0, SIZE / 2.4, 1]); curb.quad(new V3(O, 0, O), new V3(O, 0, -O), new V3(O, CURB, -O), new V3(O, CURB, O), [0, 0, SIZE / 2.4, 1]);
  for (const s of [-1, 1]) { let x = -far - 18; for (const l of split(far + 18 + EDGE + HALF, 15, 24)) { building(x, x + l, s < 0 ? -far - 18 : far, s < 0 ? -far : far + 18, Math.round(rr(4, 10)), pick(['plaster', 'brick', 'office', 'modern', 'stone']), s < 0 ? 4 : 1); x += l; } }
  { let z = -far; for (const l of split(2 * far, 15, 24)) { building(-far - 18, -far, z, z + l, Math.round(rr(4, 10)), pick(['plaster', 'brick', 'office', 'modern', 'stone']), 2); z += l; } }
  for (let s = -EDGE + 14; s < EDGE; s += 28) { for (const [x, z, r] of [[-O - .5, s, Math.PI / 2], [s, -O - .5, 0], [s, O + .5, Math.PI], [O + .5, s, -Math.PI / 2]]) { props.put('lamp', x, CURB, z, r); solids.post(x, z, .16); lamps.push([x + Math.sin(r) * 2.6, z + Math.cos(r) * 2.6]); } }
  for (let s = -EDGE + 5; s < EDGE; s += 9) { props.put('palm', O + 4 + rr(-.4, .4), CURB, s, rr(0, 6), rr(.9, 1.25)); solids.post(O + 4, s, .35); if (R() < .45) { props.put('bench', O + 9.5, CURB, s + 4, Math.PI / 2); benches.push([O + 9.5, s + 4, Math.PI / 2]); } }
  const wallG = new T.Mesh(new T.BoxGeometry(.5, 1, 2 * long).translate(O + 12.8, CURB + .5, 0), new T.MeshStandardMaterial({ map: A.tex.roof_c, color: '#efe6d3' })); wallG.castShadow = wallG.receiveShadow = true; scene.add(wallG); solids.box(O + 12.4, O + 40, -long, long); solids.box(EDGE + HALF + 2, O + 13, -long, -O - 6); solids.box(EDGE + HALF + 2, O + 13, O + 6, long); solids.box(-O - 40, O + 40, -long - 5, -far); solids.box(-O - 40, O + 40, far, long + 5);
  for (let z = -EDGE; z <= EDGE; z += 60) { const b = new T.Mesh(new T.DodecahedronGeometry(2.4, 0), matteRock); b.position.set(O + 15 + rr(0, 2), -.6, z + rr(-20, 20)); b.scale.set(1.4, .7, 1 + R()); scene.add(b); }

  // ---------- road paint ----------
  const mk = (x0, x1, z0, z1, S = marks) => S.flat(Math.min(x0, x1), Math.max(x0, x1), Math.min(z0, z1), Math.max(z0, z1), .012, .3);
  for (let i = 0; i <= N; i++) for (let j = 0; j < N; j++) for (const ax of [0, 1]) {
    const c = nodeX(i), a = nodeX(j) + STOP, b = nodeX(j + 1) - STOP, L = (o0, o1, s0, s1, S) => ax ? mk(s0, s1, c + o0, c + o1, S) : mk(c + o0, c + o1, s0, s1, S);
    L(-.22, -.1, a, b, yellow); L(.1, .22, a, b, yellow); for (let s = a + 1; s < b - 2; s += 7) { L(3.58, 3.72, s, s + 3); L(-3.72, -3.58, s, s + 3); } L(7.25, 7.37, a, b); L(-7.37, -7.25, a, b);
    // stop lines on the approach side, crosswalks at both ends. Travelling +axis keeps to the side given by the right-hand rule
    const plus = ax ? 1 : -1; L(plus > 0 ? .3 : -7.2, plus > 0 ? 7.2 : -.3, b + .1, b + .6); L(plus > 0 ? -7.2 : .3, plus > 0 ? -.3 : 7.2, a - .6, a - .1);
    for (let o = -HALF + .7; o < HALF - .5; o += 1.15) { L(o, o + .6, nodeX(j) + CROSS[0], nodeX(j) + CROSS[1]); L(o, o + .6, nodeX(j + 1) - CROSS[1], nodeX(j + 1) - CROSS[0]); }
  }

  // ---------- traffic lights ----------
  const heads = [];
  for (let i = 0; i <= N; i++) for (let j = 0; j <= N; j++) for (let d = 0; d < 4; d++) {
    const [dx, dz] = DIRS[d], pi = i - dx, pj = j - dz; if (pi < 0 || pj < 0 || pi > N || pj > N) continue; // no road from there
    const ni = i + dx, nj = j + dz, out0 = ni < 0 || nj < 0 || ni > N || nj > N ? 10.9 : 15.8; // far side of the junction
    const rx = -dz, rz = dx, x = nodeX(i) + dx * out0 + rx * (HALF + .6), z = nodeX(j) + dz * out0 + rz * (HALF + .6), ry = Math.atan2(-rx, -rz); // arm reaches over the lanes
    props.put('signal', x, CURB, z, ry); solids.post(x, z, .18);
    for (const [out, y] of [[4.6, 5.2], [0, 2.9]]) for (let c = 0; c < 3; c++) heads.push({ i, j, ax: dx ? 1 : 0, c, m: new M4().makeRotationY(Math.atan2(-dx, -dz)).setPosition(x - rx * out - dx * .17, CURB + y + .37 - c * .37, z - rz * out - dz * .17) });
  }
  const bulbs = new T.InstancedMesh(new T.SphereGeometry(.14, 7, 3, 0, 6.3, 0, 1.6).rotateX(Math.PI / 2), new T.MeshBasicMaterial({ toneMapped: true }), heads.length); bulbs.frustumCulled = false; heads.forEach((h, k) => bulbs.setMatrixAt(k, h.m)); scene.add(bulbs);
  const ON = [new T.Color(6, .25, .12), new T.Color(5, 2.6, .2), new T.Color(.25, 4.5, 1.2)], OFF = [new T.Color('#3a0c0a'), new T.Color('#3a2a08'), new T.Color('#08301a')]; let sigKey = '';
  function updateSignals(t) { const k = [0, 1].flatMap(o => [0, 1].map(a => signal(o, 0, a, t).s)).join(''); if (k === sigKey) return; sigKey = k; heads.forEach((h, q) => bulbs.setColorAt(q, signal(h.i, h.j, h.ax, t).s === h.c ? ON[h.c] : OFF[h.c])); bulbs.instanceColor.needsUpdate = true; }

  // ---------- roof hoardings ----------
  const tall = buildings.filter(b => b.top > 18 && b.top < 40 && b.x1 - b.x0 > 12 && Math.abs(b.x0) < EDGE); for (let k = 0; k < 16; k++) { const b = tall[Math.floor(k * tall.length / 16)], f = k % 4, ry = [Math.PI, Math.PI / 2, 0, -Math.PI / 2][f], s = [Math.sin(ry), Math.cos(ry)], x = (b.x0 + b.x1) / 2 + s[0] * ((b.x1 - b.x0) / 2 - .8), z = (b.z0 + b.z1) / 2 + s[1] * ((b.z1 - b.z0) / 2 - .8), i = k % 4; props.put('board', x, b.top, z, ry); const hx = Math.cos(ry) * 4.5, hz = -Math.sin(ry) * 4.5, fx = x + s[0] * .02, fz = z + s[1] * .02, v = 1 - (896 + 128) / 1536; signs.quad(new V3(fx - hx, b.top + 3.9, fz - hz), new V3(fx + hx, b.top + 3.9, fz + hz), new V3(fx + hx, b.top + 6.5, fz + hz), new V3(fx - hx, b.top + 6.5, fz - hz), [i / 4, v, i / 4 + .25, v + 128 / 1536]); }

  // ---------- meshes ----------
  const tiled = (n, o = {}) => new T.MeshStandardMaterial({ map: A.tex[n + '_c'], normalMap: A.tex[n + '_n'], roughnessMap: A.tex[n + '_o'], roughness: 1, metalness: 0, ...o });
  const asphalt = tiled('asphalt', { color: '#dcdcdc' }); asphalt.color.multiplyScalar(2.1); // big soft patches hide the tiling
  asphalt.onBeforeCompile = s => { s.fragmentShader = s.fragmentShader.replace('#include <map_fragment>', `#include <map_fragment>\n vec3 mac=texture2D(map,vMapUv*.073).rgb; diffuseColor.rgb*=.78+mac.r*5.0; `); };
  const g = new T.PlaneGeometry(2 * O, 2 * O).rotateX(-Math.PI / 2), u = g.attributes.uv; for (let i = 0; i < u.count; i++) u.setXY(i, u.getX(i) * 2 * O / 7, u.getY(i) * 2 * O / 7); const road = new T.Mesh(g, asphalt); road.receiveShadow = true; scene.add(road);
  scene.add(slab.mesh(tiled('paver', { vertexColors: true })));
  const cc = document.createElement('canvas'); cc.width = 64; cc.height = 8; const cg = cc.getContext('2d'); cg.fillStyle = '#d9d4c8'; cg.fillRect(0, 0, 32, 8); cg.fillStyle = '#26282a'; cg.fillRect(32, 0, 32, 8); const ct = new T.CanvasTexture(cc); ct.wrapS = T.RepeatWrapping; ct.colorSpace = T.SRGBColorSpace; ct.anisotropy = 8; scene.add(curb.mesh(new T.MeshStandardMaterial({ map: ct, roughness: .85, side: T.DoubleSide })));
  scene.add(grass.mesh(new T.MeshStandardMaterial({ map: A.tex.grass, roughness: 1, color: '#cfd8b4' })));
  for (const [S, c] of [[marks, '#ffffff'], [yellow, '#f0b72a']]) { const m = S.mesh(new T.MeshStandardMaterial({ map: A.tex.worn, color: c, transparent: true, roughness: .7, polygonOffset: true, polygonOffsetFactor: -2, polygonOffsetUnits: -2, depthWrite: false })); m.renderOrder = 1; scene.add(m); }
  const cells = { plaster: [4, 4], brick: [4, 4], stone: [4, 4], glass: [8, 8], office: [8, 4], modern: [4, 4] };
  for (const n of FACADES) scene.add(facades[n].mesh(facadeMat(n, cells[n]), [true, true]));
  scene.add(shops.mesh(facadeMat('shops', [4, 1], [1, .84, .6], 1.5), [true, true])); scene.add(roofs.mesh(new T.MeshStandardMaterial({ map: A.tex.roof_c, vertexColors: true, roughness: .95 }), [true, true])); scene.add(signs.mesh(signMat, [true, true]));

  // light pools under the lamps at night
  const pc = document.createElement('canvas'); pc.width = pc.height = 128; const pg = pc.getContext('2d'), gr = pg.createRadialGradient(64, 64, 0, 64, 64, 64); gr.addColorStop(0, 'rgba(255,205,140,.75)'); gr.addColorStop(.35, 'rgba(255,190,120,.32)'); gr.addColorStop(1, 'rgba(255,180,100,0)'); pg.fillStyle = gr; pg.fillRect(0, 0, 128, 128);
  const poolMat = new T.MeshBasicMaterial({ map: new T.CanvasTexture(pc), transparent: true, blending: T.AdditiveBlending, depthWrite: false, opacity: .5, fog: false }), pools = new T.InstancedMesh(new T.PlaneGeometry(19, 19).rotateX(-Math.PI / 2), poolMat, lamps.length); lamps.forEach(([x, z], i) => pools.setMatrixAt(i, new M4().makeTranslation(x, CURB + .06, z))); pools.renderOrder = 2; pools.visible = false; pools.frustumCulled = false; scene.add(pools);
  props.build(quality.cheap ? [matte, metal] : []);
  scene.traverse(o => { if (o !== scene) { o.updateMatrix(); o.matrixAutoUpdate = false; } }); // nothing here moves

  return {
    solids, props, lamps, parked, benches, ped, road, asphalt,
    update(t) { uniforms.uTime.value = t; updateSignals(t); water.normal.offset.set(t * .012, t * .02); for (const f of fountains) f(t); },
    night(k) { uniforms.uNight.value = k; lampMat.emissiveIntensity = k * 5; signMat.emissiveIntensity = k * .95; clockMat.emissiveIntensity = .1 + k; pools.visible = k > .3; poolMat.opacity = k * .5; }
  };
}

const clockMat = new T.MeshStandardMaterial({ emissive: '#ffe2a8', emissiveIntensity: .1, roughness: .5 });
const matteRock = new T.MeshStandardMaterial({ color: '#8d8375', roughness: 1, flatShading: true });
const fountains = [], water = { material: null, normal: null };
export function buildSea(scene) {
  water.normal = A.tex.water_n; water.normal.repeat.set(1, 1);
  water.material = new T.MeshStandardMaterial({ color: '#1f5963', roughness: .12, metalness: .1, normalMap: water.normal, normalScale: new T.Vector2(.55, .55), envMapIntensity: 1.3 });
  const g = new T.PlaneGeometry(1800, 2600).rotateX(-Math.PI / 2), u = g.attributes.uv; for (let i = 0; i < u.count; i++) u.setXY(i, u.getX(i) * 150, u.getY(i) * 216);
  const m = new T.Mesh(g, water.material); m.position.set(EDGE + HALF + 12 + 900, -1.3, 0); scene.add(m); return m;
}

function palmCrown() { // arched fronds, folded along the rib
  const p = [], uv = [], ix = [], nn = [], R = mulberry(4);
  for (let k = 0; k < 22; k++) {
    const a = k * 2.399, tier = k / 22, L = 2.9 + R() * .7, up = 1.15 - tier * 1.5, seg = 6, b = p.length / 3;
    for (let s = 0; s <= seg; s++) { const t = s / seg, r = Math.cos(up - t * 1.35) * L * t, y = 8 + Math.sin(up) * L * t - t * t * (1.5 + tier), w = .55 * Math.min(1, t * 3 + .25), dx = Math.cos(a), dz = Math.sin(a), rr = Math.max(r, L * t * .55);
      for (const e of [-1, 0, 1]) { p.push(.48 + dx * rr - dz * e * w, y + (e ? -.16 : .06), dz * rr + dx * e * w); uv.push(.5 + e * .5, t); nn.push(dx * .35 - dz * e * .4, .85, dz * .35 + dx * e * .4); }
      if (s < seg) for (const e of [0, 1]) { const i = b + s * 3 + e; ix.push(i, i + 3, i + 1, i + 1, i + 3, i + 4); } }
  }
  const g = new T.BufferGeometry(); g.setAttribute('position', new T.Float32BufferAttribute(p, 3)); g.setAttribute('normal', new T.Float32BufferAttribute(nn, 3)); g.setAttribute('uv', new T.Float32BufferAttribute(uv, 2)); g.setIndex(ix); return g;
}
