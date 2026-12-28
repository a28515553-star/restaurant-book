// Recorded engines, tyres, crashes, doors, horns and steps. Loops are cut so they repeat without a seam;
// an engine is two recordings (low and high revs) pitched to the crank and cross-faded. Only the siren is a tone, as real ones are.
import { clamp, lerp } from './config.js';
const LOOPS = { eng_idle: 3.3839, eng_high: 3.2079, eng_bike: 5.0065, eng_truck: 3.2899, skid: 5.5239, skid2: 6.0173, roll: 5.9895, city: 26.0291, night: 12.0171, fire: 5.6, hornl_a: 1.5, hornl_b: 1.7144 };
const SHOTS = ['car_start-1', 'cash-1', 'gasp-1', 'gasp-2', 'airbrake', 'crash1', 'crash2', 'door_open', 'door_shut', 'fall', 'gear', 'hit1', 'hit2', 'hit3', 'horn_a', 'horn_b', 'horn_bike', 'horn_bus', 'hurt_f', 'hurt_m', 'scream', 'step1', 'step2', 'step3', 'step4', 'wreck1', 'wreck2', 'pistol', 'rifle', 'rocket', 'reload', 'boom1', 'boom2', 'boomfar', 'rico'];
/** f0/f1: firing frequency at idle and at the red line; base pitch of each recording is in PITCH */
const PITCH = { eng_idle: 67, eng_high: 168, eng_bike: 78, eng_truck: 60 };
const ENGINES = {
  car: { lo: 'eng_idle', hi: 'eng_high', f0: 58, f1: 235, drive: 1.2, cut: [900, 5200], vol: .5 },
  suv: { lo: 'eng_idle', hi: 'eng_high', f0: 48, f1: 185, drive: 1.6, cut: [700, 3800], vol: .55 },
  turbo: { lo: 'eng_idle', hi: 'eng_high', f0: 62, f1: 285, drive: 2.2, cut: [900, 7000], vol: .52, turbo: 1, pop: 1 },
  v8: { lo: 'eng_truck', hi: 'eng_high', f0: 44, f1: 205, drive: 3.4, cut: [800, 5200], vol: .6, pop: 1 },
  scooter: { lo: 'eng_bike', hi: 'eng_bike', f0: 84, f1: 250, drive: 1.1, cut: [1600, 5200], vol: .5 },
  cruiser: { lo: 'eng_bike', hi: 'eng_bike', f0: 52, f1: 170, drive: 2.6, cut: [900, 4200], vol: .62, pop: 1 },
  plane: { lo: 'eng_high', hi: 'eng_high', f0: 96, f1: 176, drive: 2.8, cut: [900, 3200], vol: .5 }, heli: { lo: 'eng_truck', hi: 'eng_high', f0: 70, f1: 120, drive: 1.6, cut: [500, 1500], vol: .22 }, jet: { lo: 'eng_high', hi: 'eng_high', f0: 200, f1: 330, drive: 1.2, cut: [500, 1400], vol: .12 },
  bike: { lo: 'eng_bike', hi: 'eng_high', f0: 86, f1: 430, drive: 2, cut: [1500, 9000], vol: .5, pop: 1 }
};

export class Sound {
  constructor() { this.on = true; this.buf = {}; this.voices = []; this.kind = 'car'; this.stepT = 0; this.steps = new Map(); }
  gain(v, to) { const g = this.ctx.createGain(); g.gain.value = v; if (to) g.connect(to); return g; }
  /** decode everything while the menu is up, so the first metres are not spent on it */
  preload() { return this.pre ??= (async () => { const O = window.OfflineAudioContext || window.webkitOfflineAudioContext; if (!O) return; const x = new O(1, 1, 44100); for (const n of [...Object.keys(LOOPS), ...SHOTS]) try { this.buf[n] = await x.decodeAudioData(await (await fetch(`assets/sound/${n}.mp3`)).arrayBuffer()); } catch { /* a missing sound is not worth stopping for */ } })(); }
  async start() {
    if (this.ctx) { this.ctx.resume(); return; } const C = window.AudioContext || window.webkitAudioContext; if (!C) return; const x = this.ctx = new C({ latencyHint: 'interactive' });
    const cmp = x.createDynamicsCompressor(); cmp.threshold.value = -14; cmp.ratio.value = 5; cmp.connect(x.destination); this.out = this.gain(this.on ? .9 : 0, cmp);
    const nb = x.createBuffer(1, x.sampleRate * 2, x.sampleRate), d = nb.getChannelData(0); for (let i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1; this.noise = nb;
    const ns = x.createBufferSource(); ns.buffer = nb; ns.loop = true; this.wf = x.createBiquadFilter(); this.wf.type = 'bandpass'; this.wf.frequency.value = 500; this.wf.Q.value = .5; this.wind = this.gain(0, this.out); ns.connect(this.wf).connect(this.wind); ns.start();
    // rotor: noise chopped at blade speed; the jet leaves it unchopped
    const rs = x.createBufferSource(); rs.buffer = nb; rs.loop = true; this.rf = x.createBiquadFilter(); this.rf.type = 'lowpass'; this.rf.frequency.value = 340; this.chop = this.gain(.5); this.lfo = x.createOscillator(); this.lfo.type = 'sawtooth'; this.lfo.frequency.value = 12; this.lfoG = this.gain(.5, this.chop.gain); this.lfo.connect(this.lfoG); this.rot = this.gain(0, this.out); rs.connect(this.rf).connect(this.chop).connect(this.rot); rs.start(); this.lfo.start();
    await this.preload();
    this.shape = x.createWaveShaper(); this.lp = x.createBiquadFilter(); this.lp.type = 'lowpass'; this.lp.Q.value = .7; this.eng = this.gain(0, this.out); this.mix = this.gain(1); this.mix.connect(this.shape).connect(this.lp).connect(this.eng); this.ready = true; this.engine(this.kind);
    const quiet = n => { const l = this.loop(n, this.out); return l; }; this.skid = quiet('skid'); this.squeal = quiet('skid2'); this.roll = quiet('roll'); this.city = quiet('city'); this.nite = quiet('night'); this.fire = quiet('fire'); this.horns = { car: quiet('hornl_a'), bike: quiet('hornl_b') };
    this.voices = Array.from({ length: 4 }, () => this.voice()); this.sirens = [0, 1].map(() => this.siren()); this.play('car_start-1', .7);
  }
  loop(n, to) { const x = this.ctx, g = this.gain(0, to), b = this.buf[n]; if (!b) return { g, rate: null, stop() { } }; const s = x.createBufferSource(), L = LOOPS[n] || b.duration - .35; s.buffer = b; s.loop = true; s.loopStart = .15; s.loopEnd = .15 + L; s.connect(g); s.start(0, .15 + Math.random() * L * .8); return { g, rate: s.playbackRate, stop() { s.stop(); g.disconnect(); } }; }
  /** switch the player's engine recordings */
  engine(kind) {
    this.kind = kind; if (!this.ready) return; const E = ENGINES[kind] || ENGINES.car; this.E = E; this.lo?.stop(); this.hi?.stop(); this.lo = this.loop(E.lo, this.mix); this.hi = this.loop(E.hi, this.mix);
    const cv = new Float32Array(513); for (let i = 0; i < 513; i++) cv[i] = Math.tanh((i / 256 - 1) * E.drive) / Math.tanh(E.drive); this.shape.curve = cv;
  }
  /** a passing vehicle: engine loop with pan, distance and Doppler */
  voice() { const x = this.ctx, pan = x.createStereoPanner ? x.createStereoPanner() : null, f = x.createBiquadFilter(), g = this.gain(0); f.type = 'lowpass'; f.connect(g); if (pan) g.connect(pan).connect(this.out); else g.connect(this.out); const src = {}; for (const n of ['eng_idle', 'eng_truck', 'eng_bike']) src[n] = this.loop(n, f); return { pan, f, g, src }; }
  siren() { const x = this.ctx, o = x.createOscillator(), o2 = x.createOscillator(), f = x.createBiquadFilter(), g = this.gain(0), pan = x.createStereoPanner ? x.createStereoPanner() : null; o.type = 'square'; o2.type = 'sawtooth'; f.type = 'bandpass'; f.Q.value = .8; f.frequency.value = 1400; const m = this.gain(.35, f), m2 = this.gain(.5, f); o.connect(m); o2.connect(m2); f.connect(g); if (pan) g.connect(pan).connect(this.out); else g.connect(this.out); o.start(); o2.start(); return { o, o2, f, g, pan, p: Math.random() }; }
  play(n, v = 1, rate = 1, pan = 0) { const b = this.buf[n], x = this.ctx; if (!b || !x) return; const s = x.createBufferSource(), g = this.gain(v); s.buffer = b; s.playbackRate.value = rate; s.connect(g); if (pan && x.createStereoPanner) { const p = x.createStereoPanner(); p.pan.value = clamp(pan, -1, 1); g.connect(p).connect(this.out); } else g.connect(this.out); s.start(); }
  any(list, v, rate = .92 + Math.random() * .16, pan) { this.play(list[Math.floor(Math.random() * list.length)], v, rate, pan); }
  /** something at a distance d from the listener */
  bang(n, d, v = 1, rate) { this.play(n, v / (1 + d * d * .0009), rate ?? .92 + Math.random() * .16); }
  crash(v) { if (v > 11) this.any(['wreck1', 'wreck2'], clamp(v / 16, .5, 1)); else if (v > 5) this.any(['crash1', 'crash2'], clamp(v / 11, .4, 1)); else this.any(['hit1', 'hit2', 'hit3'], clamp(v / 5, .15, .9)); }
  /** exhaust pops when the throttle shuts at high revs */
  pops(n) { const x = this.ctx; for (let i = 0; i < n; i++) { const t = x.currentTime + .05 + i * (.05 + Math.random() * .08), s = x.createBufferSource(), f = x.createBiquadFilter(), g = this.gain(0, this.out); s.buffer = this.noise; f.type = 'bandpass'; f.frequency.value = 260 + Math.random() * 500; f.Q.value = 1.1; s.connect(f).connect(g); g.gain.setValueAtTime(.75 + Math.random() * .5, t); g.gain.exponentialRampToValueAtTime(.002, t + .07); s.start(t, Math.random()); s.stop(t + .1); } }
  blow() { const x = this.ctx, t = x.currentTime, s = x.createBufferSource(), f = x.createBiquadFilter(), g = this.gain(0, this.out); s.buffer = this.noise; f.type = 'highpass'; f.frequency.setValueAtTime(2400, t); f.frequency.exponentialRampToValueAtTime(5200, t + .22); s.connect(f).connect(g); g.gain.setValueAtTime(.22, t); g.gain.exponentialRampToValueAtTime(.001, t + .28); s.start(t, Math.random()); s.stop(t + .3); }
  /** st: {rpm, gas, speed, slip, brakeSlip, horn, active, night, gear, x, z, h, bike, off} */
  update(dt, st, others, cops, people) {
    const x = this.ctx; if (!x || !this.ready) return; const t = x.currentTime, S = (p, v, k = .05) => p && p.setTargetAtTime(v, t, k), E = this.E, on = st.active ? 1 : 0;
    // engine
    const rpm = clamp(st.rpm, 0, 1), f = lerp(E.f0, E.f1, rpm), hi = clamp((rpm - .22) / .4, 0, 1), load = .55 + st.gas * .45, same = E.lo === E.hi;
    S(this.lo.rate, f / PITCH[E.lo], .025); S(this.hi.rate, f / PITCH[E.hi] * (same ? 1.004 : 1), .025); S(this.lo.g.gain, Math.cos(hi * 1.4) * .8); S(this.hi.g.gain, Math.sin(hi * 1.5) * .8); S(this.lp.frequency, lerp(E.cut[0], E.cut[1], rpm) * (.6 + st.gas * .6)); { const heli = st.air === 'heli', jet = E === ENGINES.jet, k = st.rotor || 0; S(this.rot.gain, on * (heli ? .95 * k : jet ? .3 + st.gas * .35 : st.air ? .25 : 0), .1); S(this.lfo.frequency, 5 + k * 9, .1); S(this.lfoG.gain, heli ? .5 : 0); S(this.rf.frequency, heli ? 380 : jet ? 1500 : 500); } S(this.fire.g.gain, on * clamp(st.fire || 0, 0, 1) * .5, .2); S(this.eng.gain, on && !st.off && !st.foot ? E.vol * load * (.55 + rpm * .5) : 0);
    if (on) { if (st.gear !== this.gear && !st.air && !st.foot) { if (this.gear !== undefined && st.speed > 3) { this.play('gear', .35); if (E.turbo && st.gear > this.gear) this.blow(); } this.gear = st.gear; } if (this.gas > .5 && st.gas < .2 && rpm > .6) { if (E.pop) this.pops(2 + Math.floor(Math.random() * 4)); if (E.turbo) this.blow(); } this.gas = st.gas; }
    // road, tyres, wind
    const v = st.speed; S(this.roll.g.gain, st.air || st.foot ? 0 : on * Math.min(.5, v * .014)); S(this.roll.rate, .7 + v * .02); S(this.wind.gain, on * Math.min(st.bike ? .34 : .16, v * v * (st.bike ? .00026 : .00011))); S(this.wf.frequency, 350 + v * 22);
    S(this.skid.g.gain, on * clamp(st.slip, 0, 1) * .62, .05); S(this.skid.rate, .86 + v * .009 + st.slip * .06); S(this.squeal.g.gain, on * clamp(st.brakeSlip, 0, 1) * .5, .04); S(this.squeal.rate, .9 + v * .006);
    S(this.city.g.gain, st.night ? .1 : .32, .5); S(this.nite.g.gain, st.night ? .4 : 0, .5); S(this.horns.car.g.gain, on && st.horn && !st.bike ? .55 : 0, .012); S(this.horns.bike.g.gain, on && st.horn && st.bike ? .55 : 0, .012);
    if ((this.tick = (this.tick || 0) - dt) > 0) return; this.tick = .05; const rel = o => { const dx = o.x - st.x, dz = o.z - st.z, d = Math.hypot(dx, dz) || 1; return { o, d, pan: clamp(-(dx * Math.cos(st.h) - dz * Math.sin(st.h)) / d, -1, 1) * clamp(d / 8, 0, .85), vr: ((o.vx || 0) - st.vx) * dx / d + ((o.vz || 0) - st.vz) * dz / d }; };
    // nearest traffic; a voice keeps its car so the pitch never jumps
    const near = []; for (const o of others) { if (Math.abs(o.x - st.x) < 45 && Math.abs(o.z - st.z) < 45) near.push(rel(o)); } near.sort((a, b) => a.d - b.d); near.length = Math.min(near.length, this.voices.length); const free = [];
    for (const V of this.voices) { const k = near.findIndex(n => n.o === V.car); if (k >= 0) this.tune(V, near.splice(k, 1)[0], on, S); else free.push(V); } for (const V of free) { const n = near.shift(); V.car = n?.o; if (n) this.tune(V, n, on, S); else S(V.g.gain, 0, .1); }
    const C = cops.map(rel).sort((a, b) => a.d - b.d); this.sirens.forEach((s, i) => { const c = C[i]; if (!c) { S(s.g.gain, 0, .08); return; } const yelp = c.d < 26; s.p += .05 / (yelp ? .34 : 4.4); const w = yelp ? s.p % 1 : .5 - .5 * Math.cos(s.p * 6.283), fr = (620 + w * 860) * clamp(1 - c.vr / 340, .85, 1.15); S(s.o.frequency, fr, .02); S(s.o2.frequency, fr * 1.004, .02); S(s.g.gain, on * .2 / (1 + c.d * c.d * .0011) * (i ? .6 : 1), .06); S(s.f.frequency, 2100 - Math.min(1300, c.d * 11)); if (s.pan) S(s.pan.pan, c.pan, .08); });
    // people walking past
    if (v < 7) for (const p of people) { if (!(p.d < 11) || p.hidden || (p.clip !== 'walk' && p.clip !== 'run')) continue; const k = Math.floor(p.ph * 2); if (this.steps.get(p) !== k) { this.steps.set(p, k); const r = rel(p); this.any(['step1', 'step2', 'step3', 'step4'], .5 / (1 + r.d * .28), .9 + Math.random() * .2, r.pan); } }
    if (this.steps.size > 80) this.steps.clear();
  }
  tune(V, n, on, S) { const o = n.o, bike = /bike|cruiser/.test(o.id), big = o.id === 'city_bus' || o.id === 'cargo_van', use = bike ? 'eng_bike' : big ? 'eng_truck' : 'eng_idle', v = Math.hypot(o.vx || 0, o.vz || 0); for (const k in V.src) S(V.src[k].g.gain, k === use ? 1 : 0, .08); S(V.src[use].rate, clamp((bike ? 1 : .8) + ((v * .09) % (v > 9 ? .9 : 2)) * .8, .7, 2.2) * clamp(1 - n.vr / 340, .85, 1.15), .12); S(V.f.frequency, Math.max(350, 3200 - n.d * 70), .1); S(V.g.gain, on * (o.v < .2 ? .16 : .3) / (1 + n.d * n.d * .012), .1); if (V.pan) S(V.pan.pan, n.pan, .1); }
  mute(on) { this.on = on; if (this.out) this.out.gain.setTargetAtTime(on ? .9 : 0, this.ctx.currentTime, .05); }
}
