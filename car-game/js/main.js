import * as T from '../vendor/three.bundle.js';
import A, { load } from './assets.js';
import { N, P, EDGE, CURB, LANES, nodeX, signal, clamp, lerp, wrapAngle, DIRS } from './config.js';
import { buildCity, buildSea } from './city.js';
import { Fleet, heroCar, lightGain } from './cars.js';
import { Crowd } from './crowd.js';
import { Traffic } from './traffic.js';
import { Player, GARAGE } from './player.js';
import { Jobs, route } from './jobs.js';
import { Sound } from './audio.js';
import { UI } from './ui.js';

const $ = i => document.getElementById(i), coarse = matchMedia('(pointer: coarse)').matches;
const save = { money: 0, trips: 0, stars: 0, owned: ['taxi'], car: 'taxi', time: 'day', quality: coarse ? 'low' : 'high', sound: true, store() { try { localStorage.setItem('city-driver', JSON.stringify(this)); } catch { /* private mode */ } } };
try { Object.assign(save, JSON.parse(localStorage.getItem('city-driver') || '{}')); } catch { /* start fresh */ }
const Q = { low: { px: 1, sh: 1024, cars: 18, ppl: 46, far: 130, crowdFar: 80, cull: .6, bloom: false }, med: { px: 1.35, sh: 2048, cars: 28, ppl: 80, far: 170, crowdFar: 110, cull: .85, bloom: false }, high: { px: 1.75, sh: 2048, cars: 38, ppl: 120, far: 220, crowdFar: 140, cull: 1, bloom: true } };
const TIMES = {
  day: { sun: [.55, .74, .38], col: '#fff0d8', i: 3.7, hemi: ['#b9d4f2', '#a8957a', .8], env: 'city', ei: .75, top: '#2a6cc0', hor: '#c9dcea', fog: '#c2d3e0', fd: .0015, exp: 1.0, night: 0, cloud: .42 },
  sunset: { sun: [-.86, .2, .3], col: '#ff9a55', i: 3.4, hemi: ['#8e93c4', '#7a5b48', .5], env: 'sunset', ei: .6, top: '#33508c', hor: '#f6b382', fog: '#dba583', fd: .0021, exp: 1.0, night: .55, cloud: .7 },
  night: { sun: [.4, .7, -.45], col: '#8fa8d8', i: .38, hemi: ['#26345a', '#2a2320', .55], env: 'night', ei: .35, top: '#050a1a', hor: '#1b2642', fog: '#141c30', fd: .0026, exp: 1.12, night: 1, cloud: .35 }
};

const renderer = new T.WebGLRenderer({ canvas: $('view'), antialias: true, powerPreference: 'high-performance' }); renderer.shadowMap.enabled = true; renderer.shadowMap.type = T.PCFShadowMap; renderer.toneMapping = T.ACESFilmicToneMapping;
const scene = new T.Scene(), camera = new T.PerspectiveCamera(58, 1, .25, 2200), sun = new T.DirectionalLight(), hemi = new T.HemisphereLight(); scene.add(sun, sun.target, hemi); sun.castShadow = true; sun.shadow.bias = -.0004; sun.shadow.normalBias = .05;
const skyU = { uTop: { value: new T.Color() }, uHor: { value: new T.Color() }, uSun: { value: new T.Vector3() }, uSunC: { value: new T.Color() }, uT: { value: 0 }, uCloud: { value: .5 }, uNight: { value: 0 } };
const sky = new T.Mesh(new T.SphereGeometry(1900, 32, 20), new T.ShaderMaterial({ side: T.BackSide, depthWrite: false, fog: false, uniforms: skyU, vertexShader: 'varying vec3 d; void main(){ d=position; gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.); gl_Position.z=gl_Position.w*.99999; }',
  fragmentShader: `varying vec3 d; uniform vec3 uTop,uHor,uSun,uSunC; uniform float uT,uCloud,uNight; float h(vec2 p){p=fract(p*vec2(123.34,345.45));p+=dot(p,p+34.345);return fract(p.x*p.y);} float n(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);return mix(mix(h(i),h(i+vec2(1,0)),f.x),mix(h(i+vec2(0,1)),h(i+vec2(1,1)),f.x),f.y);} float fbm(vec2 p){float s=0.,a=.5;for(int i=0;i<6;i++){s+=a*n(p);p=mat2(1.6,1.2,-1.2,1.6)*p;a*=.5;}return s;}
  void main(){ vec3 v=normalize(d); float y=max(v.y,0.),s=max(dot(v,uSun),0.); vec3 c=mix(uHor,uTop,pow(y,.48)); c+=uSunC*(pow(s,6.)*.16+pow(s,60.)*.3)*(1.-uNight*.7); float disc=smoothstep(.99955,.9998,s); 
  vec2 p=v.xz/(v.y+.16)*1.15+uT*.004; float q=fbm(p*1.3),m=smoothstep(1.02-uCloud,1.32-uCloud*.75,q+.35*fbm(p*3.1+4.)); float sh=fbm(p*1.3+uSun.xz*.16); vec3 lit=mix(uHor*.72,mix(vec3(1.),uSunC,.35)*1.12,clamp(.55+(q-sh)*3.2,0.,1.))*(1.-uNight*.86); float k=m*smoothstep(.0,.16,v.y); 
  float st=step(.9972,h(floor(v.xz/(v.y+.4)*260.)))*smoothstep(.85,1.,uNight)*smoothstep(.05,.3,v.y); c+=st*(1.-k)*.7; c+=disc*uSunC*mix(6.,.9,smoothstep(.8,1.,uNight))*(1.-k); c=mix(c,lit,k*.9); gl_FragColor=vec4(c,1.);
  #include <tonemapping_fragment>
  #include <colorspace_fragment>
  }` })); sky.frustumCulled = false; sky.renderOrder = -1; scene.add(sky);

const sound = new Sound(), ui = new UI(save), keys = {}, touch = { steer: 0, gas: 0, brake: 0, hand: 0, horn: 0 }; sound.on = save.sound;
let city, fleet, crowd, traffic, player, jobs, composer, bloom, state = 'load', time = 0, sel = Math.max(0, GARAGE.findIndex(g => g.id === save.car)), camMode = 0, lights = false, yaw = 0, orbit = 0, shake = 0, fps = 60, scale = 1, hero = null, lampL = [], redCool = 0;
const cam = { p: new T.Vector3(), t: new T.Vector3(), h: 0 }, fr = new T.Frustum(), pm = new T.Matrix4();

function setTime(k) {
  const t = TIMES[k]; save.time = k; const d = new T.Vector3(...t.sun).normalize(); sun.userData.d = d; sun.color.set(t.col); sun.intensity = t.i; hemi.color.set(t.hemi[0]); hemi.groundColor.set(t.hemi[1]); hemi.intensity = t.hemi[2]; scene.environment = A.env[t.env]; scene.environmentIntensity = t.ei; scene.fog = new T.FogExp2(t.fog, t.fd); renderer.toneMappingExposure = t.exp;
  skyU.uTop.value.set(t.top); skyU.uHor.value.set(t.hor); skyU.uSun.value.copy(d); skyU.uSunC.value.set(t.col); skyU.uCloud.value = t.cloud; skyU.uNight.value = t.night; city.night(t.night); lightGain.uHead.value = t.night; lights = t.night > .4; hero?.setLights(lights); if (bloom) bloom.strength = .03 + t.night * .34; for (const l of lampL) l.intensity = t.night > .4 ? 60 * t.night : 0; mark('time', k);
}
function setQuality(k) {
  const q = Q[k]; save.quality = k; scale = 1; if (sun.shadow.map) { sun.shadow.map.dispose(); sun.shadow.map = null; } sun.shadow.mapSize.set(q.sh, q.sh); const c = sun.shadow.camera, r = k === 'low' ? 48 : 68; Object.assign(c, { left: -r, right: r, top: r, bottom: -r, near: 1, far: 320 }); c.updateProjectionMatrix();
  composer?.dispose(); composer = bloom = null; if (q.bloom) { composer = new T.EffectComposer(renderer, new T.WebGLRenderTarget(4, 4, { type: T.HalfFloatType, samples: 4 })); composer.addPass(new T.RenderPass(scene, camera)); bloom = new T.UnrealBloomPass(new T.Vector2(4, 4), .03 + TIMES[save.time].night * .34, .5, 1.0); composer.addPass(bloom); composer.addPass(new T.OutputPass()); }
  mark('quality', k); resize();
}
function mark(g, v) { for (const b of document.querySelectorAll(`[data-${g}]`)) b.setAttribute('aria-pressed', b.dataset[g] === v); }
function resize() { const w = innerWidth, h = innerHeight, r = Math.min(devicePixelRatio, Q[save.quality].px) * scale; renderer.setPixelRatio(r); renderer.setSize(w, h, false); composer?.setPixelRatio(r); composer?.setSize(w, h); camera.aspect = w / h; camera.fov = w < h ? 72 : 56; camera.updateProjectionMatrix(); }

let picking = 0;
async function chooseCar(i) { sel = (i + GARAGE.length) % GARAGE.length; const g = GARAGE[sel], my = ++picking; ui.garage(sel); const h = await heroCar(g.id, g.color); if (my !== picking) return h.dispose(); if (hero) { scene.remove(hero.root); hero.dispose(); } hero = h; scene.add(h.root); player.setCar(g, h); h.setLights(lights); }

function menu() { state = 'menu'; document.body.dataset.state = 'menu'; player.put(nodeX(2) + 34, nodeX(5) - LANES[1], Math.PI / 2); orbit = 0; ui.garage(sel); ui.hint(''); }
function begin() { const g = GARAGE[sel]; if (!save.owned.includes(g.id)) { if (save.money < g.price) return; save.money -= g.price; save.owned.push(g.id); save.store(); ui.garage(sel); ui.toast('مبروك السيارة الجديدة'); return; } save.car = g.id; save.store(); sound.start().catch(() => { }); state = 'play'; document.body.dataset.state = 'play'; for (const o of traffic.cars) if (Math.hypot(o.x - player.x, o.z - player.z) < 16) traffic.place(o, player); jobs.reset(); cam.h = player.h; ui.money(); if (!save.trips) ui.toast('ركاب ينتظرونك: اتبع السهم وتوقف بجانبهم'); }
function pause(on) { if (state !== 'play' && state !== 'pause') return; state = on ? 'pause' : 'play'; document.body.dataset.state = state; if (on) for (const k in keys) keys[k] = 0; }
function rescue() { const p = player, E = N * P / 2, i = clamp(Math.round((p.x + E) / P), 0, N), j = clamp(Math.round((p.z + E) / P), 0, N), ox = Math.abs(p.x - nodeX(i)), oz = Math.abs(p.z - nodeX(j)); if (ox < oz) p.put(nodeX(i) - LANES[0], clamp(p.z, -E + 20, E - 20), 0); else p.put(clamp(p.x, -E + 20, E - 20), nodeX(j) + LANES[0], Math.PI / 2); for (const o of traffic.cars) if (Math.hypot(o.x - p.x, o.z - p.z) < 9) traffic.place(o, p); }

// ---------- input ----------
const MAP = { ArrowUp: 'gas', KeyW: 'gas', ArrowDown: 'brake', KeyS: 'brake', ArrowLeft: 'left', KeyA: 'left', ArrowRight: 'right', KeyD: 'right', Space: 'hand', KeyH: 'horn', KeyV: 'back' };
addEventListener('keydown', e => { if (e.repeat && !MAP[e.code]) return; if (state === 'menu') { if (e.code === 'ArrowRight') chooseCar(sel - 1); else if (e.code === 'ArrowLeft') chooseCar(sel + 1); else if (e.code === 'Enter' && document.activeElement.tagName !== 'BUTTON') begin(); return; } const m = MAP[e.code]; if (m && state === 'play') { keys[m] = 1; e.preventDefault(); } const f = { KeyC: () => camMode = (camMode + 1) % 3, KeyL: () => { lights = !lights; hero.setLights(lights); }, KeyR: rescue, KeyM: toggleSound, KeyX: () => jobs.cancel(), Escape: () => pause(state === 'play'), KeyP: () => pause(state === 'play') }[e.code]; if (f && (state === 'play' || e.code === 'Escape' || e.code === 'KeyP')) f(); });
addEventListener('keyup', e => { const m = MAP[e.code]; if (m) keys[m] = 0; }); addEventListener('blur', () => { for (const k in keys) keys[k] = 0; }); document.addEventListener('visibilitychange', () => { if (document.hidden) pause(true); });
function toggleSound() { save.sound = !save.sound; sound.mute(save.sound); mark('sound', save.sound ? 'on' : 'off'); save.store(); }
for (const b of document.querySelectorAll('[data-time]')) b.onclick = () => { setTime(b.dataset.time); save.store(); }; for (const b of document.querySelectorAll('[data-quality]')) b.onclick = () => { setQuality(b.dataset.quality); save.store(); }; for (const b of document.querySelectorAll('[data-sound]')) b.onclick = () => { if (save.sound !== (b.dataset.sound === 'on')) toggleSound(); };
$('prev').onclick = () => chooseCar(sel - 1); $('next').onclick = () => chooseCar(sel + 1); $('go').onclick = begin; $('resume').onclick = () => pause(false); $('home').onclick = menu; $('pause').onclick = () => pause(true); $('camb').onclick = () => camMode = (camMode + 1) % 3; $('rescue').onclick = () => { rescue(); pause(false); }; $('drop').onclick = () => { jobs.cancel(); pause(false); };
const hold = (id, k) => { const e = $(id), set = v => { touch[k] = v; e.classList.toggle('down', !!v); }; e.addEventListener('pointerdown', ev => { e.setPointerCapture(ev.pointerId); set(1); }); for (const n of ['pointerup', 'pointercancel', 'lostpointercapture']) e.addEventListener(n, () => set(0)); e.addEventListener('contextmenu', ev => ev.preventDefault()); }; hold('tgas', 'gas'); hold('tbrake', 'brake'); hold('thand', 'hand'); hold('thorn', 'horn');
{ const w = $('wheel'); let a0 = null, v0 = 0; const ang = e => { const r = w.getBoundingClientRect(); return Math.atan2(e.clientY - r.top - r.height / 2, e.clientX - r.left - r.width / 2); }, show = () => w.firstElementChild.style.transform = `rotate(${touch.steer * -110}deg)`; w.addEventListener('pointerdown', e => { w.setPointerCapture(e.pointerId); a0 = ang(e); v0 = touch.steer; }); w.addEventListener('pointermove', e => { if (a0 === null) return; const a = ang(e); v0 = clamp(v0 - wrapAngle(a - a0) / 1.5, -1, 1); a0 = a; touch.steer = v0; show(); }); const up = () => { a0 = null; }; w.addEventListener('pointerup', up); w.addEventListener('pointercancel', up); w.release = dt => { if (a0 === null && touch.steer) { touch.steer *= Math.exp(-dt * 9); if (Math.abs(touch.steer) < .01) touch.steer = 0; show(); } }; }
{ let last = null; const v = $('view'); v.addEventListener('pointerdown', e => { last = e.clientX; v.setPointerCapture(e.pointerId); }); v.addEventListener('pointermove', e => { if (last !== null) { yaw -= (e.clientX - last) * .006; last = e.clientX; } }); v.addEventListener('pointerup', () => last = null); v.addEventListener('pointercancel', () => last = null); v.dataset.free = 1; v.drag = () => last !== null; }
function input() { const g = [...(navigator.getGamepads?.() || [])].find(Boolean), ax = g ? -g.axes[0] : 0; const s = (keys.left ? 1 : 0) - (keys.right ? 1 : 0) + touch.steer + (Math.abs(ax) > .12 ? ax : 0); return { steer: clamp(s, -1, 1), gas: Math.max(keys.gas || 0, touch.gas, g?.buttons[7]?.value || 0), brake: Math.max(keys.brake || 0, touch.brake, g?.buttons[6]?.value || 0), hand: keys.hand || touch.hand || g?.buttons[0]?.pressed, horn: keys.horn || touch.horn || g?.buttons[2]?.pressed }; }

// ---------- camera ----------
function moveCamera(dt) {
  const p = player, drag = $('view').drag();
  if (state === 'menu') { orbit += dt * .16; const a = orbit + yaw + 2.45, r = innerWidth < innerHeight ? 8.6 : 6.6; cam.p.set(p.x + Math.sin(a) * r, 1.75, p.z + Math.cos(a) * r); camera.position.copy(cam.p); cam.t.set(p.x, .72, p.z); if (innerWidth > 900) { cam.t.x -= Math.cos(a) * 1.5; cam.t.z += Math.sin(a) * 1.5; } camera.lookAt(cam.t); return; }
  if (!drag) yaw *= Math.exp(-dt * 1.6); const back = keys.back ? Math.PI : 0;
  if (camMode === 2) { const h = p.h, s = Math.sin(h), c = Math.cos(h), z = p.size[2] / 2 - 1.15; camera.position.set(p.x + s * z, p.y + 1.18, p.z + c * z); cam.t.set(p.x + s * z + Math.sin(h + yaw + back) * 10, p.y + 1.0, p.z + c * z + Math.cos(h + yaw + back) * 10); camera.lookAt(cam.t); cam.h = h; return; }
  const move = p.speed > 3 ? Math.atan2(p.vx, p.vz) : p.h, aim = p.fwd < -1 ? p.h : p.h + clamp(wrapAngle(move - p.h), -.5, .5); cam.h += wrapAngle(aim - cam.h) * (1 - Math.exp(-dt * 4.2)); const far = camMode ? 9.5 : 5.9 + p.speed * .022 + (p.size[2] - 4.5), hi = camMode ? 3.6 : 2.05, a = cam.h + yaw + back; let dist = far;
  for (let d = 1.5; d <= far; d += .5) { const x = p.x - Math.sin(a) * d, z = p.z - Math.cos(a) * d; if (city.solids.near(x, z).some(b => b.x1 - b.x0 > 3 && x > b.x0 - .3 && x < b.x1 + .3 && z > b.z0 - .3 && z < b.z1 + .3)) { dist = d - .6; break; } } cam.d = lerp(cam.d ?? dist, dist, 1 - Math.exp(-dt * (dist < (cam.d ?? 0) ? 14 : 3)));
  const j = shake * .12; camera.position.set(p.x - Math.sin(a) * cam.d + (Math.random() - .5) * j, p.y + hi + (Math.random() - .5) * j, p.z - Math.cos(a) * cam.d + (Math.random() - .5) * j); cam.t.set(p.x + Math.sin(a) * 2.2, p.y + 1.05, p.z + Math.cos(a) * 2.2); camera.lookAt(cam.t); const f = (innerWidth < innerHeight ? 72 : 56) + Math.min(14, p.speed * .3); if (Math.abs(f - camera.fov) > .1) { camera.fov = lerp(camera.fov, f, Math.min(1, dt * 4)); camera.updateProjectionMatrix(); }
}

// ---------- world marker ----------
const beam = new T.Group(); { const g = document.createElement('canvas'); g.width = 4; g.height = 64; const c = g.getContext('2d'), l = c.createLinearGradient(0, 0, 0, 64); l.addColorStop(0, 'rgba(255,255,255,0)'); l.addColorStop(1, 'rgba(255,255,255,.75)'); c.fillStyle = l; c.fillRect(0, 0, 4, 64); const m = new T.MeshBasicMaterial({ map: new T.CanvasTexture(g), transparent: true, side: T.DoubleSide, depthWrite: false, fog: false }); beam.add(new T.Mesh(new T.CylinderGeometry(2.6, 2.6, 3.2, 40, 1, true).translate(0, 1.6, 0), m)); const r = new T.Mesh(new T.RingGeometry(2.3, 2.7, 48).rotateX(-Math.PI / 2).translate(0, .06, 0), new T.MeshBasicMaterial({ transparent: true, opacity: .95, depthWrite: false, fog: false })); beam.add(r); beam.visible = false; scene.add(beam); }
const smokeN = 60, smoke = new T.Points(new T.BufferGeometry(), new T.ShaderMaterial({ transparent: true, depthWrite: false, uniforms: { k: { value: 600 }, c: { value: new T.Color('#cfcac2') } }, vertexShader: 'attribute float life; varying float l; uniform float k; void main(){ l=life; vec4 p=modelViewMatrix*vec4(position,1.); gl_Position=projectionMatrix*p; gl_PointSize=life>0.?k*(.35+(1.-life)*1.3)/-p.z:0.; }', fragmentShader: 'varying float l; uniform vec3 c; void main(){ float r=length(gl_PointCoord-.5)*2.; gl_FragColor=vec4(c,smoothstep(1.,.1,r)*l*.2); }' })); { smoke.geometry.setAttribute('position', new T.BufferAttribute(new Float32Array(smokeN * 3), 3)); smoke.geometry.setAttribute('life', new T.BufferAttribute(new Float32Array(smokeN), 1)); smoke.frustumCulled = false; scene.add(smoke); } let sm = 0;
function smokeStep(dt) { const P0 = smoke.geometry.attributes.position, L = smoke.geometry.attributes.life; for (let i = 0; i < smokeN; i++) if (L.getX(i) > 0) { L.setX(i, L.getX(i) - dt * 1.1); P0.setY(i, P0.getY(i) + dt * .8); } if (player.slip > .3 && player.speed > 5) for (const s of [-1, 1]) { const h = player.h, x = player.x - Math.sin(h) * player.b + Math.cos(h) * s * .75, z = player.z - Math.cos(h) * player.b - Math.sin(h) * s * .75; P0.setXYZ(sm, x, .2, z); L.setX(sm, .9); sm = (sm + 1) % smokeN; } P0.needsUpdate = L.needsUpdate = true; }

function rules(dt) { // red lights
  redCool -= dt; const p = player, i = Math.round((p.x + EDGE) / P), j = Math.round((p.z + EDGE) / P); if (i < 0 || j < 0 || i > N || j > N) return; const ax = Math.abs(Math.sin(p.h)) > .7 ? 1 : 0, sgn = ax ? Math.sign(Math.sin(p.h)) : Math.sign(Math.cos(p.h)), a = (ax ? p.x - nodeX(i) : p.z - nodeX(j)) * sgn, o = Math.abs(ax ? p.z - nodeX(j) : p.x - nodeX(i)); if (rules.a !== undefined && rules.k === i * 10 + j && rules.a < -13 && a >= -13 && o < 9 && p.speed > 3 && redCool < 0 && signal(i, j, ax, time).s === 0) { fine(30, 'قطعت الإشارة الحمراء'); redCool = 4; } rules.a = a; rules.k = i * 10 + j;
}
function fine(n, t) { save.money = Math.max(0, save.money - n); ui.money(); ui.toast(`${t}: −${n.toLocaleString('ar-EG')} ريال`, 'bad'); save.store(); }

let last = performance.now(), hud = 0;
function frame(now) { requestAnimationFrame(frame); if (!(now > last)) return; const dt = Math.min(.05, (now - last) / 1000); fps = lerp(fps, 1000 / Math.max(1, now - last), .04); last = now; tick(dt); }
function tick(dt) {
  if (state === 'load') return; const live = state !== 'pause'; const inp = state === 'play' ? input() : { steer: state === 'menu' ? .25 : 0, gas: 0, brake: 0, hand: 1 };
  if (live) {
    time += dt; $('wheel').release(dt); player.update(dt, inp, traffic, crowd); crowd.update(dt, time, player, traffic); traffic.update(dt, time, player, crowd); if (state === 'play') { jobs.update(dt); rules(dt); } city.update(time); skyU.uT.value = time; shake *= Math.exp(-dt * 6); smokeStep(dt); if (hero) player.sync();
  }
  moveCamera(live ? dt : 0); sky.position.copy(camera.position); const q = Q[save.quality], c = state === 'menu' ? player : { x: player.x + Math.sin(cam.h) * 28, z: player.z + Math.cos(cam.h) * 28 }, tx = 2 * sun.shadow.camera.right / q.sh; sun.target.position.set(Math.round(c.x / tx) * tx, 0, Math.round(c.z / tx) * tx); sun.position.copy(sun.target.position).addScaledVector(sun.userData.d, 150);
  camera.updateMatrixWorld(); fr.setFromProjectionMatrix(pm.multiplyMatrices(camera.projectionMatrix, camera.matrixWorldInverse)); fleet.begin(camera.position, fr, q.far); traffic.draw(fleet, player, state === 'menu' ? 13 : 0); fleet.end(); const extra = drivers(); crowd.draw(camera.position, fr, q.crowdFar, extra); city.props.cull(camera.position, q.cull);
  if (lampL.length && TIMES[save.time].night > .4) { const near = city.lamps.map(l => [(l[0] - player.x - Math.sin(player.h) * 8) ** 2 + (l[1] - player.z - Math.cos(player.h) * 8) ** 2, l]).sort((a, b) => a[0] - b[0]); lampL.forEach((l, i) => l.position.set(near[i][1][0], 7.8, near[i][1][1])); }
  if (state === 'play' || state === 'pause') { const to = jobs.target(), ride = jobs.ride; beam.visible = !!to && ride?.state !== 'board'; if (to) { beam.position.set(to.x, .02, to.z); const col = ride ? '#ff6a3d' : '#39e09a'; beam.children.forEach(m => m.material.color.set(col)); beam.scale.setScalar(1 + .05 * Math.sin(time * 4)); }
    if ((hud -= dt) < 0) { hud = .05; const w = to && route(player.x, player.z, player.h, to); if (w) { let k = 1; while (k < w.length - 1 && Math.hypot(w[k][0] - player.x, w[k][1] - player.z) < 14) k++; const n = w[k]; let d = Math.hypot(n[0] - player.x, n[1] - player.z); for (let i = k + 1; i < w.length; i++) d += Math.hypot(w[i][0] - w[i - 1][0], w[i][1] - w[i - 1][1]); ui.guide(-wrapAngle(Math.atan2(n[0] - player.x, n[1] - player.z) - cam.h - yaw), d, to.name, !!ride); } ui.minimap(player, w, jobs.wait, ride?.state === 'go' ? ride : null); ui.timer(ride?.state === 'go' ? ride : null); ui.speed(player.speed, player.gear, player.fwd < -.5, player.rpm); } } else beam.visible = false;
  sound.update(player.rpm, inp.gas, player.speed, player.slip, inp.horn, state === 'play'); smoke.material.uniforms.k.value = innerHeight * renderer.getPixelRatio() * .8;
  if (composer) composer.render(dt); else renderer.render(scene, camera);
  if (!document.hidden && live && (tick.n = (tick.n || 0) + 1) % 90 === 0 && !window.__test) { if (fps < 34 && scale > .55) { scale -= .12; resize(); } else if (fps > 57 && scale < 1) { scale = Math.min(1, scale + .06); resize(); } }
}
const seat = new Map();
function drivers() { // someone at every wheel
  const out = []; for (const c of traffic.cars) { if (state === 'menu' && Math.hypot(c.x - player.x, c.z - player.z) < 13) continue; if (Math.hypot(c.x - camera.position.x, c.z - camera.position.z) > 45) continue; let p = seat.get(c); if (!p) seat.set(c, p = crowd.make({ clip: 'drive', ph: 0, s: .93 })); const tall = c.id === 'city_bus' ? 1.05 : c.id === 'cargo_van' ? .55 : /suv|pickup/.test(c.id) ? .27 : .02, f = c.id === 'city_bus' ? 5.2 : c.id === 'cargo_van' ? 1.6 : .12, s = Math.sin(c.h), k = Math.cos(c.h); p.x = c.x + s * f + k * .36; p.z = c.z + k * f - s * .36; p.y = tall - .13; p.h = c.h; out.push(p); }
  if (hero && camMode !== 2) { me ??= crowd.make({ sex: 'male', clip: 'drive', ph: 0, s: .93 }); const s = Math.sin(player.h), k = Math.cos(player.h), f = .1; me.x = player.x + s * f + k * .36; me.z = player.z + k * f - s * .36; me.y = player.y - .11 + (/suv|pickup/.test(hero.id) ? .27 : 0); me.h = player.h; out.push(me); } return out;
}
let me = null;

async function boot() {
  try { await Promise.race([document.fonts.load('700 40px Alexandria', 'مطعم'), new Promise(r => setTimeout(r, 2500))]); } catch { /* fall back to system fonts */ }
  await load(renderer, k => { $('bar').style.width = k * 88 + '%'; $('pct').textContent = Math.round(k * 88).toLocaleString('ar-EG') + '٪'; });
  $('loadtxt').textContent = 'نبني المدينة'; await new Promise(r => setTimeout(r, 30)); const q = Q[save.quality]; buildSea(scene); city = buildCity(scene, q); await new Promise(r => setTimeout(r, 10)); fleet = new Fleet(scene); crowd = new Crowd(scene, city); player = new Player(city); traffic = new Traffic(city, q.cars); jobs = new Jobs(crowd, player, ui, sound, save);
  player.onCrash = v => { sound.play(v > 7 ? 'car_crash-1' : 'car_crash-2', clamp(v / 11, .15, 1), .9 + Math.random() * .2); shake = Math.min(1.5, shake + v * .1); jobs.crashed(v); }; player.onKnock = () => { sound.play(Math.random() < .5 ? 'gasp-1' : 'gasp-2', .9); if (state === 'play') fine(100, 'صدمت أحد المشاة'); jobs.crashed(8); }; crowd.onDodge = () => { if (Math.random() < .5) sound.play('gasp-2', .4); }; traffic.onHorn = (c, d) => sound.play('car_horn-1', clamp(1 - d / 34, .05, .5), .85 + Math.random() * .3);
  for (let i = 0; i < 3; i++) { const l = new T.PointLight('#ffc88a', 0, 26, 1.6); lampL.push(l); scene.add(l); }
  player.put(nodeX(2) + 34, nodeX(5) - LANES[1], Math.PI / 2); crowd.spawn(q.ppl); setQuality(save.quality); setTime(save.time); mark('sound', save.sound ? 'on' : 'off'); await chooseCar(sel); traffic.reset(player); menu(); $('bar').style.width = '100%'; addEventListener('resize', resize); requestAnimationFrame(t => { last = t; frame(t); }); 
}
boot().catch(e => { console.error(e); document.body.dataset.state = 'error'; $('err').textContent = e.message; });
window.game = { tick, get s() { return { player, traffic, crowd, jobs, cam, city, camera, save, hero, renderer, scene, keys }; }, set cam(v) { camMode = v; }, begin, menu, setTime, setQuality, chooseCar };
