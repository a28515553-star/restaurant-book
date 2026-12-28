import { PLACES, nodeX, EDGE, P, N, LANES, clamp } from './config.js';
import { spot } from './jobs.js';
import { Agent, streetSpot } from './agents.js';

const S = n => spot(PLACES.findIndex(p => p[0] === n));
/** kinds: race (checkpoints), drift (points), deliver (stops), escape, survive, chase */
export const MISSIONS = [
  { id: 'm1', kind: 'race', name: 'لفة الكورنيش', text: 'مر على كل النقاط قبل انتهاء الوقت', car: null, time: 100, at: ['محطة القطار', 'سوق الذهب', 'حديقة الياسمين', 'جامعة المدينة', 'فندق المرسى', 'الكورنيش'], pay: 250 },
  { id: 'm2', kind: 'deliver', name: 'طلبية سريعة', text: 'وصّل ٤ طلبات بالدراجة وهي ساخنة', car: 'delivery_bike', time: 125, at: ['شارع المطاعم', 'المركز التجاري', 'المكتبة العامة', 'حي النخيل', 'برج المدينة'], pay: 300 },
  { id: 'm3', kind: 'drift', name: 'أول درفت', text: 'اجمع ٢٠٠٠ نقطة درفت', car: 'classic_drift', time: 90, goal: 2000, pay: 350 },
  { id: 'm4', kind: 'escape', name: 'اهرب من الشرطة', text: 'دوريتان خلفك. ابتعد حتى يفقدوا أثرك', car: null, stars: 2, time: 180, pay: 500 },
  { id: 'm5', kind: 'race', name: 'سباق الشوارع', text: 'اسبق ٣ متسابقين إلى خط النهاية', car: 'turbo_hatch', rivals: 3, at: ['ميدان الساعة', 'المكتبة العامة', 'حديقة الياسمين', 'برج المدينة', 'مسجد النور', 'الكورنيش'], pay: 700 },
  { id: 'm6', kind: 'chase', name: 'اقبض على الحرامي', text: 'أنت الشرطي: اصدم سيارته حتى تتوقف', car: 'police', time: 150, pay: 800 },
  { id: 'm7', kind: 'drift', name: 'ملك التفحيط', text: 'اجمع ٦٠٠٠ نقطة درفت', car: 'drift_sedan', time: 120, goal: 6000, pay: 900 },
  { id: 'm8', kind: 'race', name: 'سباق الدراجات', text: 'اسبق ٣ دراجات سريعة', car: 'sport_bike', rivals: 3, bikes: true, at: ['حي الورود', 'ميدان الساعة', 'سوق الذهب', 'حي النخيل', 'جامعة المدينة', 'برج المدينة', 'مسجد النور'], pay: 1100 },
  { id: 'm9', kind: 'deliver', name: 'نقل الذهب', text: 'وصّل الذهب والشرطة تطاردك', car: null, stars: 3, time: 150, at: ['سوق الذهب', 'المركز التجاري', 'المستشفى العام', 'فندق المرسى'], pay: 1300 },
  { id: 'm10', kind: 'survive', name: 'المطلوب الأول', text: 'اصمد دقيقتين و٥ نجوم فوق رأسك', car: 'v8_drift', stars: 5, time: 120, pay: 2000 }
];

export class Missions {
  constructor(o) { Object.assign(this, o); this.m = null; this.agents = []; } // player, police, ui, city, save, traffic, sizes, end
  start(m) {
    this.m = m; this.t = m.time || 0; this.clock = 0; this.k = 0; this.agents = []; this.score = 0; this.hp = 100; this.held = 0; this.go = 3; this.police.reset(); this.police.quiet = m.kind === 'chase'; this.stops = (m.at || []).map(S);
    const pl = this.player; let first = this.stops[0]; if (m.kind === 'race' || m.kind === 'deliver') { this.k = 1; const x = first.out[0], z = first.out[1], h = this.face(first, this.stops[1]), r = 3.6; pl.put(x ? nodeX(first.i + (x > 0 ? 1 : 0)) - Math.cos(h) * r : first.x, z ? nodeX(first.j + (z > 0 ? 1 : 0)) + Math.sin(h) * r : first.z, h); } else pl.put(...streetSpot({ x: 0, z: 0 }, 110));
    if (m.stars) { this.police.set(m.stars); if (m.kind === 'survive') this.police.floor = m.stars; }
    if (m.rivals) for (let i = 0; i < m.rivals; i++) { const s = Math.sin(pl.h), c = Math.cos(pl.h), bk = 1 + i, a = new Agent({ id: m.bikes ? ['sport_bike', 'cruiser', 'sport_bike'][i] : ['turbo_hatch', 'fastback_sedan', 'classic_six_sedan'][i], color: ['#1746c8', '#e6e2d8', '#1f8a4c'][i], top: m.bikes ? 40 : 34, acc: 6.5 + i * .5, pace: (m.bikes ? 23 : 20.5) + i * 1.3, mass: m.bikes ? 260 : 1300, lane: 1 + i * 1.7, k: 1, bike: m.bikes }); a.size = this.sizes(a.id); a.put(pl.x - s * bk * 6.5, pl.z - c * bk * 6.5, pl.h); this.agents.push(a); }
    if (m.kind === 'chase') { const a = this.thief = new Agent({ id: 'fastback_sedan', color: '#15171a', size: this.sizes('fastback_sedan'), top: 30, acc: 6.5, mass: 1350, lane: 1.6 }); const s = Math.sin(pl.h), c = Math.cos(pl.h); a.put(pl.x + s * 24, pl.z + c * 24, pl.h); a.siren = false; this.agents.push(a); this.flee(); }
    this.ui.mission(m); this.ui.toast(`${m.name}: ${m.text}`);
  }
  /** heading along the street in front of `a`, towards b */
  face(a, b) { const alongZ = !!a.out[0]; return alongZ ? (b.z > a.z ? 0 : Math.PI) : (b.x > a.x ? Math.PI / 2 : -Math.PI / 2); }
  flee() { const a = this.thief, p = this.player; let best = null, m = -1e9; for (let k = 0; k < 14; k++) { const x = nodeX(Math.floor(Math.random() * (N + 1))), z = nodeX(Math.floor(Math.random() * (N + 1))), d = Math.hypot(x - a.x, z - a.z); if (d < 90) continue; const v = Math.hypot(x - p.x, z - p.z) + ((x - a.x) * Math.sin(a.h) + (z - a.z) * Math.cos(a.h)) / d * 120; if (v > m) m = v, best = [x, z]; } this.to = best || [0, 0]; }
  target() { const m = this.m; if (m.kind === 'race' || m.kind === 'deliver') return this.stops[this.k]; return null; }
  /** the thing to point the arrow at when it is not a kerb stop */
  mark() { return this.m.kind === 'chase' ? this.thief : null; }
  update(dt, others) {
    const m = this.m, pl = this.player; if (!m) return;
    if (this.go > 0) { const b = Math.ceil(this.go); this.go -= dt; const n = Math.ceil(this.go); if (n !== b || !this.shown) { this.shown = true; this.ui.count(n > 0 ? n : 0); } if (this.go <= 0) this.shown = false; return; }
    this.clock += dt; if (m.time) { this.t -= dt; if (this.t <= 0) { this.finish(m.kind === 'survive', 'انتهى الوقت'); return; } }
    const at = (s, r) => Math.hypot(pl.x - s.x, pl.z - s.z) < r;
    if (m.kind === 'race') { const s = this.stops[this.k]; if (at(s, 15)) { this.k++; this.sound.play('cash-1', .35, 1.5); if (this.k >= this.stops.length) { const ahead = this.agents.filter(a => a.done).length; this.finish(!ahead, ahead ? `وصلت بالمركز ${['', 'الثاني', 'الثالث', 'الرابع'][ahead]}` : ''); return; } } }
    if (m.kind === 'deliver') { const s = this.stops[this.k]; if (at(s, 12)) { this.ui.hint(pl.speed > 1.5 ? 'توقف هنا للتسليم' : ''); if (pl.speed < 1.5) { this.k++; this.sound.play('door_shut', .8); this.ui.hint(''); if (this.k >= this.stops.length) { this.finish(true); return; } this.ui.toast(`تم التسليم، بقي ${(this.stops.length - this.k).toLocaleString('ar-EG')}`); } } else this.ui.hint(''); }
    if (m.kind === 'drift' && this.score >= m.goal) { this.finish(true); return; }
    if (m.kind === 'escape' && !this.police.stars) { this.finish(true); return; }
    for (const a of this.agents) {
      if (a === this.thief) { const d = Math.hypot(a.x - pl.x, a.z - pl.z); if (Math.hypot(a.x - this.to[0], a.z - this.to[1]) < 26) this.flee(); a.go(dt, ...this.to, this.hp > 0 ? (d > 90 ? 13 : 16 + this.hp * .07) : 0, this.city, others.filter(o => o !== pl)); if (d < 9 && a.v < 2.5 && pl.speed < 6) this.held += dt; else this.held = Math.max(0, this.held - dt); if (this.hp <= 0 || this.held > 2.5) { this.finish(true); return; } if (d > 240) { this.finish(false, 'هرب الحرامي'); return; } }
      else if (!a.done) { const s = this.stops[a.k]; const lead = (this.k - a.k) * 100, sp = a.pace + clamp(lead * .03, -3, 5); a.go(dt, s.x - s.out[0] * 1.2, s.z - s.out[1] * 1.2, sp, this.city, others.filter(o => o !== a)); if (Math.hypot(a.x - s.x, a.z - s.z) < 15) { a.k++; if (a.k >= this.stops.length) a.done = this.clock; } if (a.tries > 2) { a.put(nodeX(clamp(Math.round((a.x + EDGE) / P), 0, N)) + 2, a.z, a.h); a.tries = 0; } }
      else a.go(dt, a.x + Math.sin(a.h) * 30, a.z + Math.cos(a.h) * 30, 0, this.city, others.filter(o => o !== a), true);
    }
  }
  /** the player ran into something */
  hit(o, v) { if (this.thief && o === this.thief && this.m?.kind === 'chase' && v > 1.5) { this.hp = Math.max(0, this.hp - v * 5.5); this.ui.toast(this.hp > 0 ? 'ضربة! استمر' : 'توقفت سيارته'); } }
  drift(points) { if (this.m?.kind === 'drift' && this.go <= 0) this.score += points; }
  busted() { this.finish(false, 'قبضت عليك الشرطة'); }
  status() { const m = this.m, ar = n => Math.round(n).toLocaleString('ar-EG'); if (m.kind === 'race') { const place = 1 + this.agents.filter(a => a.done || a.k > this.k || (a.k === this.k && Math.hypot(a.x - this.stops[this.k].x, a.z - this.stops[this.k].z) < Math.hypot(this.player.x - this.stops[this.k].x, this.player.z - this.stops[this.k].z))).length; return `نقطة ${ar(this.k)} من ${ar(this.stops.length - 1)}` + (m.rivals ? `، المركز ${ar(place)}` : ''); } if (m.kind === 'deliver') return `طلب ${ar(this.k)} من ${ar(this.stops.length - 1)}`; if (m.kind === 'drift') return `${ar(this.score)} من ${ar(m.goal)}`; if (m.kind === 'chase') return `قوة سيارته ${ar(this.hp)}٪`; if (m.kind === 'survive') return 'لا تتوقف!'; return 'ابتعد عن الدوريات'; }
  finish(win, why = '') { const m = this.m; if (!m) return; const left = m.time && m.kind !== 'survive' ? this.t / m.time : .5, stars = win ? (left > .3 ? 3 : left > .12 ? 2 : 1) : 0, s = this.save, had = s.missions[m.id] || 0, pay = win ? Math.round(m.pay * (had ? .4 : 1) / 10) * 10 : 0; if (win) { s.missions[m.id] = Math.max(had, stars); s.money += pay; s.store(); } this.clear(); this.end({ m, win, why, stars, pay }); }
  clear() { this.m = null; this.thief = null; this.agents = []; this.shown = false; this.police.quiet = false; this.police.reset(); this.ui.mission(null); this.ui.hint(''); this.ui.count(0); }
}
