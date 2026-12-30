// The clock and the sky: one game day lasts 24 minutes; light, sky, moon, clouds, wind and rain all move little by little.
import * as T from '../vendor/three.bundle.js';
import { clamp, lerp } from './config.js';

// what the light looks like at a few hours of the day; everything between is mixed. env: 0 day, 1 low sun, 2 night
const KEYS = [
  { h: 0, col: '#8fa8d8', i: .38, sky: '#26345a', gnd: '#2a2320', hi: .55, env: 2, ei: .35, top: '#050a1a', hor: '#1b2642', fog: '#141c30', fd: .0026, exp: 1.12, night: 1 },
  { h: 4.5, col: '#8fa8d8', i: .34, sky: '#26345a', gnd: '#2a2320', hi: .55, env: 2, ei: .35, top: '#070d22', hor: '#26304e', fog: '#19213a', fd: .0026, exp: 1.12, night: 1 },
  { h: 5.4, col: '#d9a59a', i: .05, sky: '#5c6a9c', gnd: '#3c3330', hi: .6, env: 2, ei: .5, top: '#1d3266', hor: '#d58f7c', fog: '#7d7485', fd: .0026, exp: 1.08, night: .8 },
  { h: 6.3, col: '#ffb273', i: 1.9, sky: '#8f9fcb', gnd: '#75604f', hi: .6, env: 1, ei: .6, top: '#3a66a8', hor: '#f3bd92', fog: '#d6b59f', fd: .0023, exp: 1.03, night: .25 },
  { h: 7.8, col: '#ffe0b4', i: 3.2, sky: '#abc8ec', gnd: '#9a8870', hi: .75, env: 0, ei: .7, top: '#2f70c0', hor: '#d9dfe2', fog: '#cad4da', fd: .0018, exp: 1, night: 0 },
  { h: 12, col: '#fff3e0', i: 3.9, sky: '#bcd7f5', gnd: '#b09f80', hi: .85, env: 0, ei: .78, top: '#2468bd', hor: '#c9deee', fog: '#c2d5e2', fd: .0015, exp: 1, night: 0 },
  { h: 15.6, col: '#ffecca', i: 3.6, sky: '#b5d0ee', gnd: '#a8957a', hi: .8, env: 0, ei: .74, top: '#2a69b8', hor: '#d2dce2', fog: '#c8d2d8', fd: .0016, exp: 1, night: 0 },
  { h: 17.3, col: '#ffbf7d', i: 3.5, sky: '#9aa5cf', gnd: '#806250', hi: .6, env: 1, ei: .62, top: '#38609e', hor: '#f4c791', fog: '#dcb794', fd: .002, exp: 1, night: .25 },
  { h: 18.1, col: '#ff8a48', i: 2.5, sky: '#7f82b8', gnd: '#6b4d41', hi: .5, env: 1, ei: .58, top: '#2d4680', hor: '#f49a6c', fog: '#c88f78', fd: .0022, exp: 1.02, night: .6 },
  { h: 18.7, col: '#c98a8a', i: .05, sky: '#4d5a8e', gnd: '#3a3032', hi: .52, env: 2, ei: .5, top: '#131f49', hor: '#a0657a', fog: '#574f68', fd: .0025, exp: 1.08, night: .85 },
  { h: 19.6, col: '#8fa8d8', i: .36, sky: '#28365e', gnd: '#2a2320', hi: .55, env: 2, ei: .37, top: '#060c1e', hor: '#202b4a', fog: '#171f35', fd: .0026, exp: 1.12, night: 1 }
];
const COLS = ['col', 'sky', 'gnd', 'top', 'hor', 'fog'], NUMS = ['i', 'hi', 'ei', 'fd', 'exp', 'night']; for (const k of KEYS) for (const c of COLS) k[c] = new T.Color(k[c]);
export const PARTS = [['fajr', 'الفجر', 5.3], ['morning', 'الصباح', 8.5], ['noon', 'الظهر', 12.3], ['asr', 'العصر', 15.8], ['sunset', 'المغرب', 17.9], ['night', 'الليل', 21.5]];
export const partOf = h => h < 4.6 ? 'الليل' : h < 6.2 ? 'الفجر' : h < 11.5 ? 'الصباح' : h < 15 ? 'الظهر' : h < 17.4 ? 'العصر' : h < 19 ? 'المغرب' : 'الليل';
const SKIES = { clear: { cloud: .36, rain: 0, wind: .35, name: 'صحو' }, cloudy: { cloud: .8, rain: 0, wind: .6, name: 'غائم' }, windy: { cloud: .5, rain: 0, wind: 1.6, name: 'رياح' }, drizzle: { cloud: 1.0, rain: .4, wind: .7, name: 'مطر خفيف' }, storm: { cloud: 1.15, rain: 1, wind: 1.7, name: 'مطر غزير' }, fog: { cloud: .7, rain: 0, wind: .12, mist: 1, name: 'ضباب' }, after: { cloud: .5, rain: 0, wind: .4, mist: .16, wet: 1, name: 'بعد المطر' }, dust: { cloud: .42, rain: 0, wind: 1.35, dust: 1, name: 'غبار' } };
export { SKIES };
/** things other materials read */
export const air = { uWet: { value: 0 }, uWind: { value: .35 }, uRain: { value: 0 }, uShadeT: { value: new T.Vector3() } };

export class Weather {
  constructor(scene, save) {
    this.save = save; this.hour = save.hour ?? 9; this.kind = 'clear'; this.next = 260; this.cloud = .36; this.rain = 0; this.wind = .35; this.wet = 0; this.mist = 0; this.dust = 0; this.tan = new T.Color('#c7a377'); this.flash = 0; this.bolt = 9; this.s = {}; for (const c of COLS) this.s[c] = new T.Color(); this.dir = new T.Vector3(0, 1, 0); this.sunDir = new T.Vector3(); this.moonDir = new T.Vector3(); this.grey = new T.Color(); this.now();
    const n = this.n = 1100, p = new Float32Array(n * 6), e = new Float32Array(n * 2); for (let i = 0; i < n; i++) { const a = [Math.random(), Math.random(), Math.random()]; p.set(a, i * 6); p.set(a, i * 6 + 3); e[i * 2 + 1] = 1; } const g = new T.BufferGeometry(); g.setAttribute('position', new T.BufferAttribute(p, 3)); g.setAttribute('end', new T.BufferAttribute(e, 1));
    this.u = { t: { value: 0 }, c: { value: new T.Vector3() }, w: air.uWind, k: { value: 0 }, tint: { value: new T.Color() } };
    this.drops = new T.LineSegments(g, new T.ShaderMaterial({ transparent: true, depthWrite: false, uniforms: this.u, vertexShader: 'attribute float end; uniform float t,w,k; uniform vec3 c; varying float a; void main(){ vec3 B=vec3(26.,16.,26.),v=vec3(w*2.6,-15.,w*1.2),q=position*B+v*t*(.85+.3*fract(position.x*91.)); vec3 o=c+vec3(0.,1.5,0.)-B*.5; q=mod(q-o,B)+o; q-=v*.045*end; a=(1.-end*.75)*smoothstep(13.,7.,distance(q.xz,c.xz))*k; gl_Position=projectionMatrix*viewMatrix*vec4(q,1.); }', fragmentShader: 'uniform vec3 tint; varying float a; void main(){ gl_FragColor=vec4(tint,a*.5); }' })); this.drops.frustumCulled = false; this.drops.renderOrder = 6; this.drops.visible = false; scene.add(this.drops);
    // rings where the drops land
    const m = this.m = 60; this.rings = new T.InstancedMesh(new T.RingGeometry(.8, 1, 14).rotateX(-Math.PI / 2), new T.MeshBasicMaterial({ color: '#dfe8ee', transparent: true, opacity: .32, depthWrite: false }), m); this.rings.frustumCulled = false; this.rings.renderOrder = 3; this.rings.visible = false; this.ring = Array.from({ length: m }, () => ({ x: 0, z: 0, t: Math.random() })); this.rings.count = m; scene.add(this.rings);
  }
  get night() { return this.s.night; }
  set(h) { this.hour = h; this.save.hour = h; this.now(); }
  sky(k, now) { this.kind = k; this.next = 200 + Math.random() * 260; if (now) { const s = SKIES[k]; this.cloud = s.cloud; this.rain = s.rain; this.wind = s.wind; this.wet = s.rain || s.wet ? 1 : 0; this.mist = s.mist || 0; this.dust = s.dust || 0; this.now(); } }
  update(dt, run = true) {
    if (run && this.save.clock !== false) { this.hour += dt / 60; if (this.hour >= 24) { this.hour -= 24; this.save.day = (this.save.day || 0) + 1; } this.save.hour = this.hour; }
    if (run && !this.hold && this.save.sky !== 'fixed' && (this.next -= dt) < 0) { const r = Math.random(), h = this.hour; if (h > 4 && h < 7.5 && r < .3) this.sky('fog'); else if (h > 11 && h < 17 && r > .95) this.sky('dust'); else this.sky(this.kind === 'storm' || this.kind === 'drizzle' ? (r < .7 ? 'after' : 'cloudy') : r < .42 ? 'clear' : r < .64 ? 'cloudy' : r < .78 ? 'windy' : r < .92 ? 'drizzle' : 'storm'); }
    const S = SKIES[this.kind], q = 1 - Math.exp(-dt * .09); this.cloud += (S.cloud - this.cloud) * q; this.rain += (S.rain * clamp((this.cloud - .7) * 4, 0, 1) - this.rain) * q; if (this.rain < .02 && !S.rain) this.rain = 0; this.wind += (S.wind - this.wind) * q; this.mist += ((S.mist || 0) - this.mist) * q; this.dust += ((S.dust || 0) - this.dust) * q; this.wet = clamp(this.wet + dt * (this.rain > .05 ? this.rain * .05 : S.wet ? .03 : -.012), 0, 1);
    this.flash = Math.max(0, this.flash - dt * 4); if (this.rain > .75 && (this.bolt -= dt) < 0) { this.bolt = 9 + Math.random() * 22; this.flash = 1; this.onThunder?.(Math.random()); }
    if ((this.tk = (this.tk || 0) - dt) < 0) { this.tk = .2; this.now(); } this.u.t.value = (this.u.t.value + dt) % 900; air.uWet.value = this.wet; air.uWind.value = this.wind; air.uRain.value = this.rain;
  }
  /** mix the light for this very moment */
  now() {
    const h = this.hour, K = KEYS; let i = K.length - 1; for (let k = 0; k < K.length; k++) if (h >= K[k].h) i = k; const a = K[i], b = K[(i + 1) % K.length], span = ((b.h - a.h) + 24) % 24, t = clamp(((h - a.h + 24) % 24) / span, 0, 1), s = this.s; for (const c of COLS) s[c].copy(a[c]).lerp(b[c], t); for (const n of NUMS) s[n] = lerp(a[n], b[n], t); s.env = t < .5 ? a.env : b.env;
    // the sun comes up in the east at 5:50 and goes down over the sea at 18:20
    const d = (h - 5.83) / 12.5, A = d * Math.PI; this.sunDir.set(Math.cos(A) * .95, Math.sin(A), .34 * Math.sin(A) + .1).normalize(); const age = this.phase = (Date.now() / 864e5 - 10962.76 + (this.save.day || 0)) / 29.5306 % 1, m = ((h - 18.2 - (age - .5) * 5 + 24) % 24) / 12, M = clamp(m, .16, .84) * Math.PI; this.moonDir.set(Math.cos(M) * .9, Math.sin(M) * .8, -.45).normalize(); this.isNight = h < 5.42 || h > 18.68;
    this.dir.copy(this.isNight ? this.moonDir : this.sunDir); if (!this.isNight && this.dir.y < .07) { this.dir.y = .07; this.dir.normalize(); }
    // clouds hide the sun, rain greys everything
    const o = clamp((this.cloud - .45) / .6, 0, 1), g = clamp(o * .55 + this.rain * .45, 0, .9), L = this.grey, v = lerp(.62, .035, s.night); s.i *= 1 - o * .72; s.hi *= 1 + o * .3 * (1 - s.night); L.setRGB(v * .93, v * .98, v * 1.04); s.top.lerp(L, g * .85); s.hor.lerp(L, g * .8); s.fog.lerp(L, g * .85); s.fd += this.rain * .0045 + o * .0006; s.cloud = this.cloud; { const m = this.mist, d = this.dust; if (m > .01) { L.setRGB(v * 1.02, v * 1.04, v * 1.06); s.fog.lerp(L, m * .55); s.hor.lerp(s.fog, m * .9); s.top.lerp(s.fog, m * .6); s.i *= 1 - m * .72; s.hi *= 1 + m * .35 * (1 - s.night); s.fd += m * .0135; } if (d > .01) { L.copy(this.tan).multiplyScalar(lerp(1, .1, s.night)); s.fog.lerp(L, d * .85); s.hor.lerp(s.fog, d * .9); s.top.lerp(s.fog, d * .62); s.i *= 1 - d * .5; s.col.lerp(this.tan, d * .5); s.fd += d * .0085; } }
    if (this.flash > .02) { s.hi += this.flash * 2.4; }
  }
  /** rain round the camera. indoors: none. cheap: fewer streaks */
  draw(cam, dry, cheap, player) {
    const on = this.rain > .03 && !dry; this.drops.visible = on; this.rings.visible = on && player.y < 6; if (!on) return; this.u.c.value.copy(cam.position); this.u.k.value = clamp(this.rain * 1.3, 0, 1); this.u.tint.value.copy(this.s.hor).multiplyScalar(1.25).addScalar(.12); this.drops.geometry.setDrawRange(0, Math.round((cheap ? 420 : this.n) * clamp(.35 + this.rain * .65, 0, 1)) * 2);
    if (this.rings.visible) { const M = this.mx ??= new T.Matrix4(), T0 = this.u.t.value; this.ring.forEach((r, i) => { const a = (T0 * 2.4 + i / this.m * 7.3) % 1; if (a < (r.a ?? 1)) { r.x = player.x + (Math.random() - .5) * 18; r.z = player.z + (Math.random() - .5) * 18; } r.a = a; const s = .02 + a * .16; M.makeScale(s, 1, s).setPosition(r.x, .035, r.z); this.rings.setMatrixAt(i, M); }); this.rings.instanceMatrix.needsUpdate = true; }
  }
}

/** how busy the city is: few people deep in the night and in the rain */
export const bustle = (h, rain) => (h < 1 ? .5 : h < 4.6 ? .22 : h < 6 ? .4 : h < 8 ? .7 : h < 13 ? .85 : h < 15.5 ? .65 : h < 17 ? .85 : h < 23 ? 1 : .75) * (1 - rain * .6);

/** clouds painted into a pair of cube maps, one face at a time, and faded from one to the next */
export class BakedSky {
  constructor(renderer, full, geo, size = 384) {
    this.r = renderer; const o = { type: T.HalfFloatType, generateMipmaps: false }; this.a = new T.WebGLCubeRenderTarget(size, o); this.b = new T.WebGLCubeRenderTarget(size, o); this.c = new T.WebGLCubeRenderTarget(size, o); this.cam = new T.CubeCamera(.1, 9000, this.a); this.cam.updateMatrixWorld?.(); this.live = full.uniforms; this.own = {}; for (const k in this.live) this.own[k] = { value: this.live[k].value?.clone ? this.live[k].value.clone() : this.live[k].value }; const m = full.clone(); m.uniforms = this.own; this.scene = new T.Scene(); const q = new T.Mesh(geo, m); q.frustumCulled = false; this.scene.add(q); this.face = 0; this.t = 0;
    this.mat = new T.ShaderMaterial({ side: T.BackSide, depthWrite: false, fog: false, uniforms: { p: { value: this.a.texture }, q: { value: this.b.texture }, k: { value: 0 }, f: { value: 0 } }, vertexShader: full.vertexShader, fragmentShader: `varying vec3 d; uniform samplerCube p,q; uniform float k,f; void main(){ vec3 v=vec3(-d.x,d.yz); gl_FragColor=vec4(mix(textureCube(p,v).rgb,textureCube(q,v).rgb,k)*(1.+f*3.),1.);
  #include <tonemapping_fragment>
  #include <colorspace_fragment>
  }` });
  }
  latch() { for (const k in this.own) { const v = this.live[k].value; if (v?.copy) this.own[k].value.copy(v); else this.own[k].value = v; } }
  paint(rt, i) { const r = this.r, was = r.getRenderTarget(), tm = r.toneMapping; if (this.cam.coordinateSystem !== r.coordinateSystem) { this.cam.coordinateSystem = r.coordinateSystem; this.cam.updateCoordinateSystem(); } this.cam.updateMatrixWorld(); r.toneMapping = T.NoToneMapping; r.setRenderTarget(rt, i); r.render(this.scene, this.cam.children[i]); r.setRenderTarget(was); r.toneMapping = tm; }
  /** everything at once, after a jump in time */
  all() { this.latch(); for (let i = 0; i < 6; i++) this.paint(this.a, i); for (let i = 0; i < 6; i++) this.paint(this.b, i); this.face = 0; this.t = 0; this.latch(); this.set(); this.mat.uniforms.k.value = 0; }
  set() { this.mat.uniforms.p.value = this.a.texture; this.mat.uniforms.q.value = this.b.texture; }
  /** six seconds a round: c is painted while a fades into b */
  step(dt) { this.t += dt; if (this.face < 6 && this.t > this.face * .9) { if (!this.face) this.latch(); this.paint(this.c, this.face++); } if (this.t >= 6) { this.t = 0; this.face = 0; [this.a, this.b, this.c] = [this.b, this.c, this.a]; this.set(); } this.mat.uniforms.k.value = this.t / 6; }
}
