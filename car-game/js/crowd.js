// Real scanned-style people (Microsoft Rocketbox). Every pose is sampled once into a bone texture, then the whole
// crowd is drawn with instancing: one draw call per body part, however many people there are.
import * as T from '../vendor/three.bundle.js';
import A from './assets.js';
import { clamp, wrapAngle } from './config.js';
import { robe, umbrella } from './cloth.js';
import { air } from './weather.js';

const V3 = T.Vector3, Q = T.Quaternion, X = new V3(1, 0, 0), Y = new V3(0, 1, 0), Z = new V3(0, 0, 1), rad = Math.PI / 180;
const rot = (ax, deg) => new Q().setFromAxisAngle(ax, deg * rad), mul = (...q) => q.reduce((a, b) => a.multiply(b), new Q());
/** smooth loop through [phase, value] keys */
function loop(keys) { return p => { p = ((p % 1) + 1) % 1; const n = keys.length; let i = 0; while (i < n && keys[i][0] <= p) i++; const at = k => { const w = Math.floor(k / n), e = keys[((k % n) + n) % n]; return [e[0] + w, e[1]]; }, a = at(i - 2), b = at(i - 1), c = at(i), d = at(i + 1), t = (p - b[0]) / (c[0] - b[0]), m1 = (c[1] - a[1]) / (c[0] - a[0]) * (c[0] - b[0]), m2 = (d[1] - b[1]) / (d[0] - b[0]) * (c[0] - b[0]), t2 = t * t, t3 = t2 * t; return (2 * t3 - 3 * t2 + 1) * b[1] + (t3 - 2 * t2 + t) * m1 + (3 * t2 - 2 * t3) * c[1] + (t3 - t2) * m2; }; }
const HIP = loop([[0, 27], [.12, 22], [.3, 6], [.5, -11], [.62, -4], [.75, 18], [.87, 29]]), KNEE = loop([[0, 4], [.13, 17], [.3, 9], [.42, 5], [.55, 24], [.72, 61], [.86, 26], [.96, 3]]), ANK = loop([[0, 0], [.08, -7], [.3, 8], [.46, 13], [.62, -17], [.78, 0]]);
const RHIP = loop([[0, 38], [.18, 12], [.36, -16], [.5, -6], [.72, 48], [.86, 52]]), RKNEE = loop([[0, 22], [.14, 38], [.34, 18], [.55, 88], [.7, 102], [.88, 42]]), RANK = loop([[0, 5], [.15, 18], [.36, -22], [.6, -8]]);
const LOWER = 39;

/** returns { bone: rotation in the character's rest axes }, plus hips offset */
function pose(clip, p) {
  const o = {}, s = Math.sin(p * 2 * Math.PI), c2 = Math.cos(p * 4 * Math.PI), leg = (S, hip, knee, ank, out = 0) => { const e = S === 'L' ? 1 : -1; o[S + '_Thigh'] = mul(rot(Z, e * (out - 1.5)), rot(X, -hip)); o[S + '_Calf'] = rot(X, knee); o[S + '_Foot'] = rot(X, -ank + 0); };
  const arm = (S, swing, elbow, side = 0, twist = 0) => { const e = S === 'L' ? 1 : -1, low = rot(Z, -e * (LOWER - side)); o[S + '_UpperArm'] = mul(rot(X, -swing), low); o[S + '_Forearm'] = mul(low.clone().invert(), rot(Y, -e * twist), rot(X, -elbow), low); };
  if (clip === 'stroll' || clip === 'umbr') { const g = (S, q) => leg(S, HIP(q) * .62, KNEE(q) * .66, ANK(q) * .7); g('L', p); g('R', p + .5); const a = Math.cos(p * 2 * Math.PI); arm('L', -a * 15 - 1, 14 - a * 6, 2, 10); arm('R', a * 15 - 1, 14 + a * 6, 2, 10); o.Pelvis = mul(rot(Y, -a * 3), rot(Z, s * 1.8)); o.Spine1 = rot(Y, a * 3); o.Head = rot(Y, -a * 2); if (clip === 'umbr') arm('R', 30, 98, 3, 10); }
  if (clip === 'swim') { const a = p * 360, L = Math.sin(p * 12 * Math.PI) * 13; leg('L', L, 8 + L * .4, -38); leg('R', -L, 8 - L * .4, -38); const A = (S, q) => { q = ((q % 360) + 360) % 360; arm(S, 178 - q, q > 185 && q < 330 ? 62 : 14, 4, 0); }; A('L', a); A('R', a + 180); o.root = mul(rot(X, 78), rot(Y, Math.sin(p * 2 * Math.PI) * 16)); o.Head = rot(X, -34); o.y = .3; }
  if (clip === 'tread') { leg('L', 26 + 16 * s, 46 - 14 * s, -14, 10); leg('R', 26 - 16 * s, 46 + 14 * s, -14, 10); arm('L', 34 + 10 * s, 30, 38 + 14 * s, 20); arm('R', 34 - 10 * s, 30, 38 + 14 * s, 20); o.Head = rot(X, -6); o.y = .01; }
  if (clip === 'jump') { leg('L', 46, 62, -16, 3); leg('R', 8, 48, -24, 3); arm('L', -24, 52, 16, 20); arm('R', 40, 62, 12, 20); o.y = .02; }
  if (clip === 'talk') { leg('L', 2, 3, 1, 3); leg('R', -1, 6, 5, 4); arm('L', 16 + 9 * s, 62 + 16 * s, 4, 26); arm('R', 24 - 12 * s, 78 - 18 * c2, 6, 30); o.Pelvis = rot(Z, 1.6); o.Spine = rot(Z, -1.6); o.Head = mul(rot(Y, 7 * s), rot(X, 3 * c2)); }
  if (clip === 'eat') { leg('L', 84, 80, 0, 7); leg('R', 82, 76, 0, 8); const k = Math.max(0, s); arm('L', 34, 58, 2, 24); arm('R', 36 + 22 * k, 62 + 58 * k, 3, 24 + 10 * k); o.Spine = rot(X, 5 + 6 * (1 - k)); o.Head = rot(X, 8 - 6 * k); o.y = -.44; }
  if (clip === 'walk') { leg('L', HIP(p), KNEE(p), ANK(p)); leg('R', HIP(p + .5), KNEE(p + .5), ANK(p + .5)); const a = Math.cos(p * 2 * Math.PI); arm('L', -a * 21 - 1, 14 - a * 9, 0, 10); arm('R', a * 21 - 1, 14 + a * 9, 0, 10); o.Pelvis = mul(rot(Y, -a * 5), rot(Z, s * 2.2)); o.Spine1 = rot(Y, a * 5); o.Spine2 = mul(rot(Y, a * 4), rot(X, 2)); o.Head = rot(Y, -a * 4); }
  if (clip === 'run') { leg('L', RHIP(p), RKNEE(p), RANK(p)); leg('R', RHIP(p + .5), RKNEE(p + .5), RANK(p + .5)); const a = Math.cos(p * 2 * Math.PI); arm('L', -a * 38, 82, 3, 22); arm('R', a * 38, 82, 3, 22); o.Pelvis = mul(rot(X, 7), rot(Y, -a * 8)); o.Spine1 = mul(rot(Y, a * 9), rot(X, 4)); o.Spine2 = rot(Y, a * 7); }
  if (clip === 'idle' || clip === 'phone' || clip === 'wave') { leg('L', 2, 3, 1, 3); leg('R', -1, 6, 5, 4); arm('L', 1 + s, 13 + s, 1, 8); arm('R', 1 - s, 15 - s, 1, 8); o.Pelvis = rot(Z, 1.6); o.Spine = rot(Z, -1.6); o.Spine2 = rot(X, .8 * s); o.Head = mul(rot(Y, 9 * Math.sin(p * 2 * Math.PI)), rot(X, 2)); }
  if (clip === 'phone') { arm('R', 34, 138, 8, 38); o.Head = mul(rot(Z, 7), rot(X, 6), rot(Y, 6 * s)); }
  if (clip === 'wave') { o.R_UpperArm = rot(Z, -78 + 5 * s); o.R_Forearm = rot(Z, -38 + 26 * s); o.Head = rot(X, -4); }
  if (clip === 'sit') { leg('L', 84, 80, 0, 7); leg('R', 82, 76, 0, 8); arm('L', 26, 46, 2, 18); arm('R', 26, 46, 2, 18); o.Head = rot(Y, 12 * s); o.y = -.44; }
  if (clip === 'drive') { leg('L', 72, 62, 0, 6); leg('R', 70, 55, 0, 6); arm('L', 58, 38, 6, 12); arm('R', 56, 40, 6, 12); o.Spine = rot(X, -12); o.Head = rot(X, 8); o.y = -.44; }
  if (clip === 'ride') { leg('L', 66, 88, 12, 17); leg('R', 66, 88, 12, 17); arm('L', 62, 26, 9, 16); arm('R', 62, 26, 9, 16); o.Spine = rot(X, 14); o.Spine1 = rot(X, 10); o.Head = rot(X, -20); o.y = -.2; }
  if (clip === 'aim' || clip === 'aimrun') { if (clip === 'aim') { leg('L', 14, 8, -4, 5); leg('R', -14, 10, 8, 6); o.Pelvis = rot(Y, -14); o.Spine = rot(Y, 14); } else { leg('L', RHIP(p) * .72, RKNEE(p) * .75, RANK(p) * .8); leg('R', RHIP(p + .5) * .72, RKNEE(p + .5) * .75, RANK(p + .5) * .8); o.Spine = rot(X, 5); } arm('R', 72, 20, 4, 6); arm('L', 76, 14, 2, 34); o.Head = rot(X, 3); }
  if (clip === 'fall') { const k = p * p * (3 - 2 * p); leg('L', 26 * k, 40 * k, 0, 14 * k); leg('R', -8 * k, 22 * k, 0, 16 * k); arm('L', 20 * k, 20 + 20 * k, 62 * k); arm('R', -10 * k, 20 + 50 * k, 48 * k); o.root = rot(X, -86 * k); o.Head = rot(Y, 24 * k); }
  return o;
}
export const CLIPS = { walk: [32], idle: [24], run: [20], phone: [12], wave: [16], sit: [8], drive: [1], ride: [1], aim: [1], aimrun: [20], fall: [14], stroll: [24], umbr: [20], swim: [28], tread: [16], jump: [1], talk: [16], eat: [16] };
{ let r = 0; for (const k in CLIPS) { CLIPS[k].push(r); r += CLIPS[k][0]; } }
const ROWS = Object.values(CLIPS).reduce((a, c) => a + c[0], 0), STRIDE = { stroll: .95, umbr: .95, walk: 1.42, run: 2.5, aimrun: 2 };

/** where the head sits in the riding pose, for the helmet */
export const RIDER = { y: 1.4, z: .2 };
function bake(gltf) {
  const root = gltf.scene; root.updateMatrixWorld(true); const skins = []; root.traverse(o => o.isSkinnedMesh && skins.push(o)); const bones = skins[0].skeleton.bones, bi = new Map(bones.map((b, i) => [b, i]));
  const all = []; root.traverse(o => { if (!o.isSkinnedMesh && o !== root) all.push(o); }); const rest = new Map(); for (const b of [root, ...all]) { const q = new Q(), p = new V3(), s = new V3(); b.matrixWorld.decompose(p, q, s); rest.set(b, { q, p, local: b.position.clone(), world: b.matrixWorld.clone() }); }
  const w = bones.length * 3, data = new Float32Array(w * ROWS * 4), short = n => n.replace(/^Bip01[_ ]?/, '').replace(/ /g, '_'), hips = all.find(b => short(b.name) === 'Pelvis'), feet = all.filter(b => /[LR]_(Foot|Toe0)$/.test(b.name)), acc = new Map(), m = new T.Matrix4();
  for (const clip in CLIPS) { const [n, r0] = CLIPS[clip]; for (let f = 0; f < n; f++) {
    const loopy = clip !== 'fall', ps = pose(clip, loopy ? f / n : f / (n - 1)); acc.set(root, new Q());
    const pass = dy => { for (const b of all) { const par = acc.get(b.parent) || new Q(); let a = par.clone(); const nm = short(b.name); if (b === hips && ps.root) a.multiply(ps.root); if (ps[nm]) a.multiply(ps[nm]); acc.set(b, a); const wq = a.clone().multiply(rest.get(b).q), pr = rest.get(b.parent), pq = (acc.get(b.parent) || new Q()).clone().multiply(pr ? pr.q : new Q()); b.quaternion.copy(pq.invert().multiply(wq)); } hips.position.copy(rest.get(hips).local); root.updateMatrixWorld(true); if (dy) { const p = hips.getWorldPosition(new V3()); p.y += dy; hips.parent.worldToLocal(p); hips.position.copy(p); root.updateMatrixWorld(true); } };
    pass(0); let dy = 0; const low = b => b.getWorldPosition(new V3()).y - rest.get(b).p.y;
    if (clip === 'fall') { const t = f / (n - 1); dy = -(rest.get(hips).p.y - .13) * t * t * (3 - 2 * t); } else if (ps.y) dy = ps.y; else { dy = -Math.min(...feet.map(low)); if (clip === 'run' || clip === 'aimrun') dy += .035; }
    pass(dy); if (clip === 'ride') { const hb = all.find(b => short(b.name) === 'Head'); if (hb) Object.assign(RIDER, { y: hb.getWorldPosition(new V3()).y, z: hb.getWorldPosition(new V3()).z }); } for (let i = 0; i < bones.length; i++) { m.multiplyMatrices(bones[i].matrixWorld, skins[0].skeleton.boneInverses[i]); const e = m.elements, o = ((r0 + f) * w + i * 3) * 4; for (let r = 0; r < 3; r++) for (let c = 0; c < 4; c++) data[o + r * 4 + c] = e[c * 4 + r]; }
  } }
  for (const b of all) { b.position.copy(rest.get(b).local); } // back to rest for the height attribute
  const tex = new T.DataTexture(data, w, ROWS, T.RGBAFormat, T.FloatType); tex.needsUpdate = true;
  const restMats = bones.map((b, i) => rest.get(b).world.clone().multiply(skins[0].skeleton.boneInverses[i])), t1 = new V3(), t2 = new V3();
  const parts = skins.map(s => { const g = new T.BufferGeometry(), src = s.geometry, n = src.attributes.position.count, pos = new Float32Array(n * 3), nor = new Float32Array(n * 3), uv = new Float32Array(n * 2), si = new Float32Array(n * 4), sw = new Float32Array(n * 4), hy = new Float32Array(n), nm = new T.Matrix3().getNormalMatrix(s.bindMatrix), at = (a, i, k, d) => a ? a.getComponent(i, k) : d;
    for (let i = 0; i < n; i++) { t1.fromBufferAttribute(src.attributes.position, i).applyMatrix4(s.bindMatrix); pos.set([t1.x, t1.y, t1.z], i * 3); let sum = 0; for (let k = 0; k < 4; k++) { si[i * 4 + k] = at(src.attributes.skinIndex, i, k, 0); sum += sw[i * 4 + k] = at(src.attributes.skinWeight, i, k, 0); } let y = 0; for (let k = 0; k < 4; k++) { sw[i * 4 + k] /= sum || 1; if (sw[i * 4 + k]) y += t2.copy(t1).applyMatrix4(restMats[si[i * 4 + k]]).y * sw[i * 4 + k]; } hy[i] = y; for (const [u, w] of [[0, 1], [2, 3], [0, 2], [1, 3], [1, 2]]) if (sw[i * 4 + w] > sw[i * 4 + u]) { const o1 = i * 4 + u, o2 = i * 4 + w; [sw[o1], sw[o2]] = [sw[o2], sw[o1]]; [si[o1], si[o2]] = [si[o2], si[o1]]; } t2.fromBufferAttribute(src.attributes.normal, i).applyMatrix3(nm).normalize(); nor.set([t2.x, t2.y, t2.z], i * 3); uv[i * 2] = at(src.attributes.uv, i, 0, 0); uv[i * 2 + 1] = at(src.attributes.uv, i, 1, 0); }
    // quantised uvs carry their scale in the texture transform
    const mp = s.material.map; if (mp && (mp.repeat.x !== 1 || mp.offset.x || mp.offset.y)) { mp.updateMatrix(); const v2 = new T.Vector2(); for (let i = 0; i < n; i++) { v2.set(uv[i * 2], uv[i * 2 + 1]).applyMatrix3(mp.matrix); uv[i * 2] = v2.x; uv[i * 2 + 1] = v2.y; } }
    for (const [k, a, c] of [['position', pos, 3], ['normal', nor, 3], ['uv', uv, 2], ['aSkinI', si, 4], ['aSkinW', sw, 4], ['aRestY', hy, 1]]) g.setAttribute(k, new T.BufferAttribute(a, c)); g.setIndex(src.index); return { g, mat: s.material }; });
  const pick = k => parts.find(q => k.test(q.mat.name)), names = {}; bones.forEach((b, i) => names[short(b.name)] = i); return { tex, parts, robe: robe(pick(/body/).g, pick(/head/).g, restMats[0], names, /female|f0/.test(pick(/body/).mat.name)) };
}

const VERT = `attribute vec4 aSkinI,aSkinW; attribute float aRestY; attribute vec3 aAnim; attribute vec3 aTop,aBot; attribute vec4 aSkinHair; uniform highp sampler2D uBones; uniform vec3 uPiv; varying vec3 vTop,vBot; varying vec4 vSH; varying float vRY,vCov;
#ifdef BODY
attribute float aCover;
#endif
#ifdef CLOTH
attribute float aPart; varying vec2 vCU;
#endif
mat4 bAt(float row,float i){ int x=int(i+.5)*3,y=int(row+.5); vec4 a=texelFetch(uBones,ivec2(x,y),0),b=texelFetch(uBones,ivec2(x+1,y),0),c=texelFetch(uBones,ivec2(x+2,y),0); return transpose(mat4(a,b,c,vec4(0.,0.,0.,1.))); }
mat4 skinAt(float r){ return aSkinW.x*bAt(r,aSkinI.x)+aSkinW.y*bAt(r,aSkinI.y)+aSkinW.z*bAt(r,aSkinI.z)+aSkinW.w*bAt(r,aSkinI.w); }`;
// LOWSKIN: nearest key pose, two strongest bones. Eight fetches a vertex instead of twenty-four each way
const HOOK = `
#ifdef LOWSKIN
 float wk=aSkinW.x+aSkinW.y; mat4 bm=(aSkinW.x*bAt(aAnim.x,aSkinI.x)+aSkinW.y*bAt(aAnim.x,aSkinI.y))/max(wk,.001);
#else
 mat4 bm=skinAt(aAnim.x)*(1.-aAnim.z)+skinAt(aAnim.y)*aAnim.z;
#endif
`;
function patch(m, tex, kind, hem, piv) {
  m.onBeforeCompile = s => {
    s.uniforms.uBones = { value: tex }; s.uniforms.uPiv = { value: piv }; s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\n' + VERT);
    if (kind === 'depth') { s.vertexShader = s.vertexShader.replace('#include <begin_vertex>', HOOK + ' vec3 transformed=(bm*vec4(position,1.)).xyz;'); return; }
    s.vertexShader = s.vertexShader.replace('#include <beginnormal_vertex>', HOOK + ' vec3 objectNormal=normalize(mat3(bm)*normal);').replace('#include <begin_vertex>', `vec3 rp=position; ${kind === 'cloth' ? 'if(aPart>.5)' : kind === 'body' ? 'if(false)' : ''} rp+=(position-uPiv)*aSkinHair.w*.34; vec3 transformed=(bm*vec4(rp,1.)).xyz; vTop=aTop;vBot=aBot;vSH=aSkinHair;vRY=aRestY; ${kind === 'body' ? 'vCov=aCover;' : kind === 'cloth' ? 'vCov=aPart;vCU=uv;' : 'vCov=0.;'}`);
    // clothes in the scans are near-black: recolour them, leave skin, shirts and shoes alone
    s.fragmentShader = s.fragmentShader.replace('#include <common>', '#include <common>\nvarying vec3 vTop,vBot; varying vec4 vSH; varying float vRY,vCov;' + (kind === 'cloth' ? 'varying vec2 vCU;' : '')).replace('#include <map_fragment>', kind === 'cloth' ? `if(vCov>.5&&vSH.x<-.5) discard; if(vCov>1.5&&vSH.x<-.05) discard; vec3 kc=vCov>1.5?vec3(.012):vCov>.5?vBot:vTop; if(vCov>.5&&vCov<1.5&&vSH.x>.5){ vec2 q=abs(fract(vCU*1.6)-.5); kc=mix(vec3(.82,.79,.76),vec3(.5,.02,.02),step(.2,max(q.x,q.y))*step(.12,min(q.x,q.y))+.35*step(.42,max(q.x,q.y))); } diffuseColor.rgb*=kc;` : `#include <map_fragment>
 ${kind === 'body' ? 'if(vSH.z>.5&&vCov>.6) discard;' : ''}

    { vec3 c=diffuseColor.rgb; float L=dot(c,vec3(.3,.59,.11)),mx=max(c.r,max(c.g,c.b)),sat=(mx-min(c.r,min(c.g,c.b)))/(mx+.002);
      ${kind === 'body' ? `float skin=smoothstep(.18,.34,sat)*step(c.b,c.r)*smoothstep(.08,.2,L), tie=smoothstep(.75,.9,sat)*step(c.g*3.,c.r); skin*=1.-tie;
      float cloth=(1.-smoothstep(.05,.16,L))*(1.-skin)*smoothstep(.1,.13,vRY); vec3 dye=mix(vBot,vTop,smoothstep(${hem - .008},${hem + .008},vRY)); float k=clamp(L/.021,.25,2.4);
      c=mix(c,dye*(.35+.65*k),cloth); c=mix(c,vTop.gbr*(.3+L*2.),tie*.8); c*=mix(vec3(1.),mix(vec3(1.),vec3(.60,.47,.38),vSH.x),skin);`
      : `float hair=1.-smoothstep(.06,.16,L); c*=mix(mix(vec3(1.),vec3(.60,.47,.38),vSH.x),vec3(1.+vSH.y*2.2,1.+vSH.y*1.5,1.+vSH.y),hair);`}
      diffuseColor.rgb=c; }`);
  };
  (m.defines ??= {})[kind === 'cloth' ? 'CLOTH' : kind === 'body' ? 'BODY' : 'OTHER'] = 1; m.customProgramCacheKey = () => 'crowd' + kind + hem;
}

const TOPS = ['#1c2736', '#5a2a27', '#2d4a3a', '#8a7a5c', '#c9c4b8', '#34507a', '#6b6f73', '#7a4a2a', '#222222', '#a8553a', '#3f6f78', '#b59a5a', '#4a2f55', '#d8d2c4'], BOTS = ['#1a1d22', '#2b3446', '#4a4335', '#6e6552', '#27303f', '#111111', '#3a3a3c'];
const pick = a => a[Math.floor(Math.random() * a.length)], O = {};

export class Crowd {
  constructor(scene, world, max = 150) {
    this.world = world; this.max = max; this.people = []; this.sets = {}; this.sphere = new T.Sphere(new V3(), 1.2);
    for (const n of ['male', 'female']) {
      const { tex, parts, robe: R } = bake(A.people[n]), attr = (k) => new T.InstancedBufferAttribute(new Float32Array(max * k), k).setUsage(T.DynamicDrawUsage), at = { aAnim: attr(3), aTop: attr(3), aBot: attr(3), aSkinHair: attr(4) }; let shared = null;
      const meshes = parts.map(({ g, mat }) => { for (const k in at) g.setAttribute(k, at[k]); const kind = /body/.test(mat.name) ? 'body' : 'head', op = /opacity/.test(mat.name), m = new T.MeshStandardMaterial({ map: mat.map, normalMap: mat.normalMap, roughness: kind === 'body' ? .85 : .6, metalness: 0, envMapIntensity: .8 }); if (m.map) { m.map.repeat.set(1, 1); m.map.offset.set(0, 0); } if (m.normalMap) { m.normalMap.repeat.set(1, 1); m.normalMap.offset.set(0, 0); } if (op) { m.alphaTest = .35; m.side = T.DoubleSide; } patch(m, tex, kind, n === 'male' ? .765 : .925, R.pivot); const im = new T.InstancedMesh(g, m, max); if (shared) im.instanceMatrix = shared; else shared = im.instanceMatrix; im.frustumCulled = false; im.castShadow = !op; im.userData.op = op; im.receiveShadow = true; const d = new T.MeshDepthMaterial({ depthPacking: T.RGBADepthPacking }); patch(d, tex, 'depth', 0, R.pivot); im.customDepthMaterial = d; scene.add(im); return im; });
      const ca = { aAnim: attr(3), aTop: attr(3), aBot: attr(3), aSkinHair: attr(4) }, cm = new T.MeshStandardMaterial({ roughness: .9, metalness: 0, side: T.DoubleSide, envMapIntensity: .8 }); for (const k in ca) R.g.setAttribute(k, ca[k]); patch(cm, tex, 'cloth', 0, R.pivot); const cl = new T.InstancedMesh(R.g, cm, max); cl.frustumCulled = false; cl.castShadow = cl.receiveShadow = true; const cd = new T.MeshDepthMaterial({ depthPacking: T.RGBADepthPacking }); patch(cd, tex, 'depth', 0, R.pivot); cl.customDepthMaterial = cd; scene.add(cl);
      this.sets[n] = { meshes, at, n: 0, shared, robes: { mesh: cl, at: ca, n: 0 } };
    }
    this.dens = 1; this.umb = new T.InstancedMesh(umbrella(), new T.MeshStandardMaterial({ side: T.DoubleSide, roughness: .7 }), 40); this.umb.setColorAt(0, new T.Color()); this.umb.frustumCulled = false; this.umb.visible = false; this.umb.count = 0; scene.add(this.umb);
  }
  cheap(on) { for (const k in this.sets) { const c = this.sets[k].robes.mesh; c.castShadow = !on; if (on) c.material.defines.LOWSKIN = 1; else delete c.material.defines.LOWSKIN; c.material.needsUpdate = true; } for (const k in this.sets) for (const x of this.sets[k].meshes) { x.castShadow = !on && !x.userData.op; x.userData.skip = on && x.userData.op; const d = x.material.defines ??= {}; if (on) d.LOWSKIN = 1; else delete d.LOWSKIN; x.material.needsUpdate = true; } }
  make(o = {}) { const t = new T.Color(pick(TOPS)), b = new T.Color(Math.random() < .35 ? '#' + t.getHexString() : pick(BOTS)); const p = { sex: Math.random() < .62 ? 'male' : 'female', top: t, bot: b, skin: Math.random() ** 1.8, hair: Math.random() < .3 ? Math.random() : 0, s: .97 + Math.random() * .11, clip: 'walk', ph: Math.random(), x: 0, y: 0, z: 0, h: 0, speed: 1.15 + Math.random() * .45, ...o }; return o.plain ? p : this.dress(p, o); }
  /** robe: colour of a thobe or abaya; head: colour of the cloth on it; mode: 1 red shemagh, 0 plain with iqal, -.2 without, -1 bare */
  dress(p, o = {}) { const r = Math.random(), male = p.sex === 'male'; if (o.robe !== undefined || o.top) { p.robe ??= null; p.mode2 ??= -1; return p; } if (male) { if (r < .56) { const q = Math.random(); p.robe = new T.Color(pick(['#f2f0ea', '#f2f0ea', '#f2f0ea', '#ebe5d6', '#d9d3c4', '#b9c0c6'])); p.mode2 = q < .42 ? 0 : q < .74 ? 1 : -1; p.veil = new T.Color('#f4f2ed'); } else { p.robe = null; if (r > .86) { p.top.set(pick(['#e07b1a', '#d9c51e', '#2a62a8'])); p.bot.set('#27303f'); } } } else if (r < .93) { p.robe = new T.Color(pick(['#0c0c0e', '#0c0c0e', '#0c0c0e', '#141a28', '#2e2622', '#4c4a48', '#6b5a4a', '#5c3a46'])); p.mode2 = -.2; p.veil = Math.random() < .6 ? p.robe.clone() : new T.Color(pick(['#0c0c0e', '#8c7a68', '#c4b6a2', '#54616e', '#a98a8e'])); } else p.robe = null; if (p.robe) { p.speed *= .84; p.top = p.robe.clone(); } p.umb = Math.random() < .5 ? new T.Color(pick(['#16181b', '#7a1f24', '#1f3f6b', '#2f5a45', '#c9a24a'])) : null; return p; }
  spawn(n, pl) { for (let i = 0; i < n; i++) { const p = this.make(); this.place(p, pl, 8, 120); this.people.push(p); if (i < n - 3 && !p.away && Math.random() < .2) { // a family or friends walking together
      const kids = Math.random() < .6, k = 1 + Math.floor(Math.random() * 2); for (let j = 0; j < k; j++, i++) { const c = kids && j < 2 && (j || Math.random() < .6), q = this.make(c ? { sex: Math.random() < .5 ? 'male' : 'female', kid: 1, s: .58 + Math.random() * .17 } : j ? {} : { sex: p.sex === 'male' ? 'female' : 'male' }); if (c && q.sex === 'female') { q.robe = null; q.mode2 = -1; } if (c && q.robe) q.mode2 = -1; q.lead = p; q.rank = j; q.x = p.x; q.z = p.z; q.h = p.h; q.mode = 'walk'; q.clip = 'walk'; this.people.push(q); } } } }
  /** the pavement line of a street */
  line(p, s) { return this.world.at(p.e, s, p.sd * (p.e.w / 2 + 1.35 + p.side), 1, O); }
  clear(x, z, e) { return this.world.off(x, z, e) > .3 && !this.world.solids.inside(x, z); }
  /** drop onto a pavement, near the player but not in plain sight */
  place(p, near, r0 = 70, r1 = 145) {
    p.mode = 'walk'; p.clip = 'walk'; p.y = 0; p.chat = null; p.hidden = false; if (p.seat) { p.seat.by = null; p.seat = null; } if (Math.random() > this.dens) { p.away = true; p.hidden = true; p.t = 8 + Math.random() * 14; p.x = near.x + 1e4; p.z = near.z; return false; }
    if (Math.random() < .16 && this.dens > .5 && this.free) { const s = this.free(near, r0, r1); if (s) { s.by = p; p.seat = s; p.x = s.x; p.z = s.z; p.h = s.h; p.mode = 'stand'; p.clip = 'sit'; p.wait = 50 + Math.random() * 90; return true; } }
    for (let k = 0; k < 14; k++) {
      const a = Math.random() * 6.283, d = r0 + Math.random() * (r1 - r0), q = this.world.nearest(near.x + Math.cos(a) * d, near.z + Math.sin(a) * d, 30, e => e.r < 5 && e.len > 14); if (!q) continue; p.e = q.e; p.sd = Math.random() < .5 ? 1 : -1; p.dir = Math.random() < .5 ? 1 : -1; p.side = (Math.random() - .5) * 1.5; p.u = clamp(q.s, q.e.t0, q.e.len - q.e.t1); const m = this.line(p, p.u); if (!this.clear(m.x, m.z, q.e)) continue; p.x = m.x; p.z = m.z; p.h = m.h + (p.dir > 0 ? 0 : Math.PI); this.next(p);
      if (Math.random() < .12) { p.mode = 'stand'; p.clip = Math.random() < .6 ? 'phone' : 'idle'; if (Math.random() < .5) { const o = this.people.find(q => q !== p && !q.job && !q.lead && !q.seat && !q.hidden && q.mode === 'stand' && Math.hypot(q.x - p.x, q.z - p.z) < 40 && !q.chat && !q.kid); if (o) { const a = Math.random() * 6.3; p.x = o.x + Math.sin(a) * .95; p.z = o.z + Math.cos(a) * .95; if (this.clear(p.x, p.z, null)) { p.e = o.e; p.sd = o.sd; p.u = o.u; p.chat = o; o.chat = p; p.h = Math.atan2(o.x - p.x, o.z - p.z); o.h = p.h + Math.PI; p.clip = o.clip = 'talk'; p.wait = o.wait = 25 + Math.random() * 40; return true; } } } p.wait = 12 + Math.random() * 30; p.h = m.h + p.sd * (Math.random() < .5 ? 1.57 : -1.57); } return true;
    } p.x = near.x + 400; p.z = near.z; p.target = [p.x, p.z]; p.mode = 'stand'; p.clip = 'idle'; p.wait = 3; return false;
  }
  /** the next few steps along the street, or what to do at its end */
  next(p) {
    if (!p.lead && this.doors && Math.random() < .13) { const s = this.doors(p); if (s && !this.people.some(q => q.lead === p)) { p.mode = 'enter'; p.target = [s.x + s.nx * .1, s.z + s.nz * .1]; p.shop = [s.nx, s.nz]; return; } }
    const e = p.e, a = e.t0, b = e.len - e.t1; if ((p.dir > 0 ? b - p.u : p.u - a) < .5) return this.corner(p); const s = clamp(p.u + p.dir * 7, a, b), m = this.line(p, s); if (!this.clear(m.x, m.z, e)) { p.dir = -p.dir; p.turned = (p.turned || 0) + 1; if (p.turned > 1) { p.mode = 'stand'; p.clip = 'idle'; p.wait = 40; p.turned = 0; } else p.target = [p.x, p.z]; return; } p.turned = 0; p.u = s; p.target = [m.x, m.z]; p.mode = 'walk';
  }
  corner(p) { // round the corner into the next street, or over the road when the cars have stopped
    const W = this.world, e = p.e, n = W.nodes[p.dir > 0 ? e.b : e.a];
    if (Math.random() < .4 && e.w < 26) { p.sd = -p.sd; const m = this.line(p, p.u), t = [m.x, m.z]; if (this.clear(t[0], t[1], e)) { p.mode = 'wait'; p.clip = 'idle'; p.node = n; p.target = t; p.wait = n.sig ? 40 : .5 + Math.random() * 2; p.h = Math.atan2(t[0] - p.x, t[1] - p.z); return; } p.sd = -p.sd; }
    const out = q => { const d = q.a === n.i ? 1 : -1, m = W.at(q, Math.min(9, q.len), 0, d, O); return m.h; }, h0 = out(e), right = p.sd * p.dir; let best = null, bw = 9; for (const q of n.e) { if (q === e || q.r >= 5) continue; let w = wrapAngle(out(q) - h0) * right; if (w < 0) w += 6.283; if (w < bw) { bw = w; best = q; } } // the first street round on this side
    if (!best) { p.dir = -p.dir; p.target = [p.x, p.z]; return; } const d = best.a === n.i ? 1 : -1, was = [p.e, p.sd, p.dir, p.u]; p.e = best; p.sd = right * d; p.dir = d; p.u = d > 0 ? best.t0 : best.len - best.t1; const m = this.line(p, p.u); if (Math.hypot(m.x - p.x, m.z - p.z) > 34 || !this.clear(m.x, m.z, best)) { [p.e, p.sd, p.dir, p.u] = was; p.dir = -p.dir; p.target = [p.x, p.z]; return; } p.target = [m.x, m.z]; p.mode = 'walk';
  }
  /** back to the pavement and on with the walk */
  stroll(p) { this.nearestWalk(p); p.mode = 'walk'; p.clip = 'walk'; p.dir = Math.random() < .5 ? 1 : -1; this.next(p); }
  /** a bang: everyone near runs */
  scare(x, z, r) { for (const p of this.people) { if (p.job || p.hidden || p.mode === 'down') continue; const dx = p.x - x, dz = p.z - z; if (Math.hypot(dx, dz) < r) { p.mode = 'flee'; p.clip = 'run'; p.t = 5 + Math.random() * 5; p.h = Math.atan2(dx, dz) + (Math.random() - .5) * .8; } } }
  knock(p, vx, vz, player) { if (p.mode === 'down') return false; const v = Math.hypot(vx, vz); p.mode = 'down'; p.clip = 'fall'; p.t = 0; p.vx = vx * .75; p.vz = vz * .75; p.vy = Math.min(3.5, v * .22); p.h = Math.atan2(-vx, -vz); return true; }
  update(dt, t, pl, traffic, agents = []) {
    const high = pl.y > 45; for (const p of this.people) {
      const dx = p.x - pl.x, dz = p.z - pl.z, d = Math.hypot(dx, dz); p.d = d; if (high && !p.job && p.mode !== 'down') continue;
      if (p.mode === 'down') { p.t += dt; const k = Math.exp(-dt * 2.2); p.x += p.vx * dt; p.z += p.vz * dt; p.vx *= k; p.vz *= k; p.vy -= 9.8 * dt; p.y = Math.max(0, p.y + p.vy * dt); p.f = p.t < 5 ? Math.min(1, p.t * 2.6) : Math.max(0, 1 - (p.t - 5) / 1.6); if (p.t > 6.7) { p.mode = 'recover'; p.clip = 'run'; p.target = this.nearestWalk(p); } if (p.t < .6 && this.world.solids.inside(p.x, p.z)) { p.x -= p.vx * dt * 1.2; p.z -= p.vz * dt * 1.2; p.vx = p.vz = 0; } continue; }
      if (p.job) { this.jobStep(p, dt); continue; }
      if (p.away) { if ((p.t -= dt) < 0) { p.away = p.hidden = false; this.place(p, pl); } continue; }
      if (p.lead && (p.mode === 'walk' || p.mode === 'stand')) { const L = p.lead; if (L.away || L.mode === 'down') { p.hidden = L.away; p.x = L.x; p.z = L.z; if (!L.away) p.lead = null; continue; } p.hidden = false; const s = Math.sin(L.h), c = Math.cos(L.h), a = p.kid ? .15 - p.rank * .25 : -.05, b = (p.rank ? -1 : 1) * (p.kid ? .62 : .72), tx = L.x + s * a + c * b, tz = L.z + c * a - s * b, d = Math.hypot(tx - p.x, tz - p.z); if (d > 14) { p.x = tx; p.z = tz; } if (d > .3) this.go(p, [tx, tz], Math.min(4, d * 1.6 + (L.mode === 'stand' || L.mode === 'wait' ? 0 : .5)), dt); else { p.h += wrapAngle(L.h - p.h) * Math.min(1, dt * 4); p.clip = 'idle'; p.ph += dt * .25; } continue; }
      if (d > 190) { this.place(p, pl); continue; } if (p.mode === 'inside') { if ((p.t -= dt) < 0) { p.hidden = false; p.h = Math.atan2(p.shop[0], p.shop[1]); this.stroll(p); } continue; } if (p.mode === 'enter') { if (this.go(p, p.target, p.speed, dt)) { p.mode = 'inside'; p.hidden = true; p.t = 9 + Math.random() * 26; } if (d > 10 || pl.foot) continue; }
      if (pl.foot && !pl.swim && d < .62 && d > .01) { p.x += dx / d * (.62 - d); p.z += dz / d * (.62 - d); } if (pl.foot && d < 2.3 && p.mode === 'stand' && !p.seat && !p.chat) p.h += wrapAngle(Math.atan2(-dx, -dz) - p.h) * Math.min(1, dt * 3);
      // jump clear of the player's car
      if (d < 16 && pl.speed > 4 && pl.y < 2 && !pl.foot && p.mode !== 'dodge') { const along = (dx * pl.vx + dz * pl.vz) / pl.speed, lat = (dx * -pl.vz + dz * pl.vx) / pl.speed; if (along > -1 && along < pl.speed * 1.15 + 2 && Math.abs(lat) < 2.1) { const s = lat < 0 ? -1 : 1; p.mode = 'dodge'; p.clip = 'run'; p.t = 0; p.h = Math.atan2(-pl.vz * s, pl.vx * s); this.onDodge?.(p); } }
      if (p.mode !== 'dodge') for (const a of agents) { const ax = p.x - a.x, az = p.z - a.z, v = Math.hypot(a.vx, a.vz); if (v < 4 || Math.abs(ax) > 14 || Math.abs(az) > 14) continue; const al = (ax * a.vx + az * a.vz) / v, la = (ax * -a.vz + az * a.vx) / v; if (al > -1 && al < v + 2 && Math.abs(la) < 2.2) { const s = la < 0 ? -1 : 1; p.mode = 'dodge'; p.clip = 'run'; p.t = 0; p.h = Math.atan2(-a.vz * s, a.vx * s); break; } }
      if (p.mode === 'dodge' || p.mode === 'flee') { p.t += p.mode === 'flee' ? -dt : dt; const sp = 4.4, nx = p.x + Math.sin(p.h) * sp * dt, nz = p.z + Math.cos(p.h) * sp * dt; if (!this.world.solids.inside(nx + Math.sin(p.h) * .4, nz + Math.cos(p.h) * .4)) { p.x = nx; p.z = nz; } else if (p.mode === 'flee') p.h += 1.1; p.ph += sp * dt / STRIDE.run; if (p.mode === 'flee' ? p.t < 0 : p.t > .75) { p.mode = 'recover'; p.target = this.nearestWalk(p); } continue; }
      if (p.mode === 'recover') { if (this.go(p, p.target, 2.6, dt)) this.stroll(p); continue; }
      if (p.mode === 'stand') { p.ph += dt * .25; if ((p.wait -= dt) < 0) { p.chat = null; if (p.seat) { p.seat.by = null; p.seat = null; this.stroll(p); continue; } p.mode = 'walk'; p.clip = 'walk'; p.target ??= [p.x, p.z]; } continue; }
      if (p.mode === 'wait') { p.ph += dt * .25; p.wait -= dt; const s = this.world.light(p.node, p.e, t); if (s ? s.s === 0 && this.world.phase(p.node.sig.k, p.e.ax[this.world.nodes[p.e.a] === p.node ? 0 : 1], t + 5).s === 0 : p.wait < 0) { p.mode = 'cross'; p.clip = 'walk'; } else if (p.wait < 0) { p.dir = -p.dir; p.sd = -p.sd; p.mode = 'walk'; p.target = [p.x, p.z]; } continue; }
      if (!p.e) { this.stroll(p); continue; } if (this.go(p, p.target, p.mode === 'cross' ? 1.95 : this.wet > .5 && !p.umb ? 2.9 : p.speed, dt)) { if (p.mode === 'cross') { p.dir = -p.dir; } this.next(p); }
    }
  }
  go(p, [tx, tz], v, dt) { const dx = tx - p.x, dz = tz - p.z, d = Math.hypot(dx, dz); if (d < .25) return true; const a = Math.atan2(dx, dz); p.h += wrapAngle(a - p.h) * Math.min(1, dt * 7); const s = Math.min(d, v * dt); p.x += dx / d * s; p.z += dz / d * s; p.clip = v > 2.2 ? 'run' : p.umb && this.wet > .25 ? 'umbr' : p.robe ? 'stroll' : 'walk'; p.ph += s / STRIDE[p.clip] / p.s; return false; }
  jobStep(p, dt) { if (p.go) { if (this.go(p, p.go, p.v || 1.9, dt)) { const f = p.then; p.go = null; p.clip = 'idle'; f?.(); } } else p.ph += dt * (p.clip === 'wave' ? .9 : .25); }
  /** the nearest pavement: sets the street the walker is on, returns the point */
  nearestWalk(p) { const q = this.world.nearest(p.x, p.z, 70, e => e.r < 5) || this.world.nearest(p.x, p.z, 200); p.side ??= 0; if (!q) { p.e = this.world.edges[0]; p.sd = 1; p.u = 1; return [p.x, p.z]; } p.e = q.e; p.sd = Math.sign(q.lat) || 1; p.u = clamp(q.s, q.e.t0, Math.max(q.e.t0, q.e.len - q.e.t1)); const m = this.line(p, p.u); return [m.x, m.z]; }
  draw(cam, frustum, far, extra) {
    const m = this.m ??= new T.Matrix4(), q = this.q ??= new Q(), v = this.v ??= new V3(), s = this.s ??= new V3(); for (const k in this.sets) this.sets[k].n = this.sets[k].robes.n = 0; let un = 0; const rain = this.wet > .25, now = performance.now() / 1000;
    const put = p => { const d = Math.hypot(p.x - cam.x, p.z - cam.z); if (d > far) return; this.sphere.center.set(p.x, p.y + 1, p.z); if (d > 12 && !frustum.intersectsSphere(this.sphere)) return; const S = this.sets[p.sex]; if (S.n >= this.max) return; const i = S.n++; q.setFromAxisAngle(Y, p.h); if (p.tilt) q.multiply(p.tilt); m.compose(v.set(p.x, p.y, p.z), q, s.setScalar(p.s)); m.toArray(S.shared.array, i * 16);
      const [n, r] = CLIPS[p.clip]; let f0, f1, fk; if (p.clip === 'fall') { const f = p.f * (n - 1), a = Math.floor(f); f0 = r + a; f1 = r + Math.min(n - 1, a + 1); fk = f - a; } else { const f = (((p.ph % 1) + 1) % 1) * n, a = Math.floor(f) % n; f0 = r + a; f1 = r + (a + 1) % n; fk = f - Math.floor(f); }
      if (p.was !== p.clip) { p.from = p.was && now - p.seen < .3 ? p.pose : -1; p.turn = now; p.was = p.clip; } p.seen = now; const mix = (now - p.turn) / .2; if (p.from >= 0 && mix < 1) { f1 = fk < .5 ? f0 : f1; f0 = p.from; fk = mix * mix * (3 - 2 * mix); } else p.pose = fk < .5 ? f0 : f1; S.at.aAnim.setXYZ(i, f0, f1, fk); // one movement flows into the next
      S.at.aTop.setXYZ(i, p.top.r, p.top.g, p.top.b); S.at.aBot.setXYZ(i, p.bot.r, p.bot.g, p.bot.b); S.at.aSkinHair.setXYZW(i, p.skin, p.hair, p.robe ? 1 : 0, p.kid || 0);
      if (p.robe || p.mode2 > -.5) { const G = S.robes, j = G.n++; m.toArray(G.mesh.instanceMatrix.array, j * 16); G.at.aAnim.setXYZ(j, S.at.aAnim.getX(i), S.at.aAnim.getY(i), S.at.aAnim.getZ(i)); const c = p.robe || p.top, w = p.veil || c; G.at.aTop.setXYZ(j, c.r, c.g, c.b); G.at.aBot.setXYZ(j, w.r, w.g, w.b); G.at.aSkinHair.setXYZW(j, p.mode2 ?? -1, 0, 1, p.kid || 0); }
      if (rain && p.umb && un < 40 && (p.clip === 'umbr' || p.clip === 'idle')) { const f = p.clip === 'umbr' ? .3 : .2, a = Math.sin(p.h), b = Math.cos(p.h); m.compose(v.set(p.x + a * f - b * .16, p.y + 1.22 * p.s, p.z + b * f + a * .16), q, s.setScalar(p.s)); this.umb.setMatrixAt(un, m); this.umb.setColorAt(un++, p.umb); } };
    for (const p of this.people) if (!p.hidden) put(p); for (const p of extra) put(p);
    this.umb.count = un; this.umb.visible = un > 0; if (un) this.umb.instanceMatrix.needsUpdate = this.umb.instanceColor.needsUpdate = true;
    for (const k in this.sets) { const G = this.sets[k].robes; if (G.n) for (const a of [G.mesh.instanceMatrix, ...Object.values(G.at)]) { a.clearUpdateRanges(); a.addUpdateRange(0, G.n * a.itemSize); a.needsUpdate = true; } G.mesh.count = G.n; G.mesh.visible = G.n > 0; const S = this.sets[k]; if (S.n) for (const a of [S.shared, ...Object.values(S.at)]) { a.clearUpdateRanges(); a.addUpdateRange(0, S.n * a.itemSize); a.needsUpdate = true; } for (const x of S.meshes) { x.count = S.n; x.visible = S.n > 0 && !x.userData.skip; } }
  }
}
