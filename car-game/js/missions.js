import { clamp } from './config.js';
import { Agent } from './agents.js';
import { pathLen } from './world.js';

/** kinds: race (checkpoints), drift (points), deliver (stops), escape, survive, chase, rings (in the air), hunt (armed cars). pace: m/s the clock allows */
/** a run along the coast, all in open water */
const SEA = [['شاطئ الحمراء', -1795, -1700], ['كورنيش الحمراء', -2060, -1300], ['شاطئ الصخور', -2030, -870], ['نافورة الملك فهد', -2470, -520], ['رصيف بارك حياة', -1900, -330]].map(([name, x, z]) => ({ name, x, z }));
export const MISSIONS = [
  { id: 's1', kind: 'shift', name: 'أول راكب', text: 'اتبع السهم وخذ راكباً ووصّله إلى وجهته', car: 'taxi', trips: 1, time: 420, pay: 120 },
  { id: 'm2', kind: 'deliver', name: 'طلبية سريعة', text: 'وصّل ٤ طلبات بالدراجة وهي ساخنة', car: 'delivery_bike', pace: 12.5, at: ['باب مكة', 'سوق البلد', 'باب جديد', 'بيت الشربتلي', 'مسجد الجفالي'], pay: 300 },
  { id: 'm5', kind: 'race', name: 'سباق الشوارع', text: 'اسبق ٣ متسابقين إلى خط النهاية', car: 'turbo_hatch', rivals: 3, at: ['برج حائل', 'المركز الطبي الدولي', 'مسجد الملك سعود', 'هيفاء مول'], pay: 700 },
  { id: 'm3', kind: 'drift', name: 'أول درفت', text: 'اجمع ٢٠٠٠ نقطة درفت', car: 'classic_drift', time: 90, goal: 2000, pay: 350 },
  { id: 'm1', kind: 'race', name: 'لفة الكورنيش', text: 'مر على كل النقاط قبل انتهاء الوقت', car: null, pace: 15, at: ['هوليداي إن الكورنيش', 'بارك حياة', 'نافورة الملك فهد', 'كورنيش الحمراء'], pay: 250 },
  { id: 's2', kind: 'race', walk: 1, name: 'اكتشف جدة التاريخية', text: 'امشِ بين باب جديد وبيت الشربتلي والسوق وباب مكة', car: 'foot', pace: 4, at: ['باب جديد', 'بيت الشربتلي', 'سوق البلد', 'باب مكة'], pay: 300 },
  { id: 's3', kind: 'cash', name: 'اجمع المال', text: 'اجمع ١٠ رزم متناثرة في الشوارع قبل انتهاء الوقت', car: null, time: 200, notes: 10, pay: 250 },
  { id: 's4', kind: 'buy', name: 'سيارتك الجديدة', text: 'وصّل الركاب حتى تجمع ثمنها، ثم اشترِها من المعرض', car: 'taxi', time: 0, pay: 200 },
  { id: 's5', kind: 'deliver', name: 'تحدي المطر', text: 'مطر غزير وليل وطريق زلق: وصّل ٣ طلبات بلا تأخير', car: null, sky: 'storm', hour: 20.5, pace: 11, at: ['بارك حياة', 'نافورة الملك فهد', 'الجمجوم سنتر', 'كورنيش الحمراء'], pay: 500 },
  { id: 's6', kind: 'deliver', name: 'راكب المهبط', text: 'مسافر مستعجل: أوصله إلى مهبط الهليكوبتر عند مستشفى الملك فهد', car: 'taxi', pace: 13, at: ['هيفاء مول', 'مستشفى الملك فهد'], pay: 450 },
  { id: 'm4', kind: 'escape', name: 'اهرب من الشرطة', text: 'دوريتان خلفك. ابتعد حتى يفقدوا أثرك', car: null, stars: 2, time: 180, pay: 500 },
  { id: 's7', kind: 'shift', name: 'وردية تاكسي', text: 'أكمل ٣ مشاوير قبل نهاية الوردية', car: 'taxi', trips: 3, time: 900, pay: 600 },
  { id: 'm11', kind: 'rings', name: 'جولة فوق جدة', text: 'طِر بالهليكوبتر داخل كل الحلقات', car: 'heli', pace: 22, at: ['ميدان الملك عبدالله', ['ميدان الملك عبدالله', 90, 160, 60], ['هوليداي إن الكورنيش', 70], ['بارك حياة', 60], ['نافورة الملك فهد', 120, 130, 0], ['كورنيش الحمراء', 50]], pay: 400 },
  { id: 's8', kind: 'race', sea: 1, name: 'جدة من البحر', text: 'جولة بالقارب على طول الكورنيش حتى النافورة', car: 'boat', pace: 11, at: SEA, pay: 400 },
  { id: 'm13', kind: 'hunt', name: 'سيارات العصابة', text: 'فجّر ٣ سيارات مسلحة قبل أن تهرب', car: 'turbo_hatch', time: 200, foes: 3, pay: 700 },
  { id: 'm6', kind: 'chase', name: 'اقبض على الحرامي', text: 'أنت الشرطي: اصدم سيارته حتى تتوقف', car: 'police', time: 170, pay: 800 },
  { id: 'm12', kind: 'rings', name: 'طيران منخفض', text: 'اعبر الحلقات بالطائرة من الكورنيش إلى البلد', car: 'plane', pace: 45, at: ['كورنيش الحمراء', ['نافورة الملك فهد', 90, 170, 0], ['بارك حياة', 70], ['ميدان الملك عبدالله', 110, 180, 0], ['أمانة جدة', 80], ['بحيرة الأربعين', 70], ['سوق البلد', 60]], pay: 900 },
  { id: 'm7', kind: 'drift', name: 'ملك التفحيط', text: 'اجمع ٦٠٠٠ نقطة درفت', car: 'drift_sedan', time: 120, goal: 6000, pay: 900 },
  { id: 'm8', kind: 'race', name: 'سباق الدراجات', text: 'اسبق ٣ دراجات سريعة', car: 'sport_bike', rivals: 3, bikes: true, at: ['كورنيش الحمراء', 'نافورة الملك فهد', 'هوليداي إن الكورنيش', 'ميدان الملك عبدالله', 'أمانة جدة', 'بحيرة الأربعين'], pay: 1100 },
  { id: 'm9', kind: 'deliver', name: 'نقل الذهب', text: 'وصّل الذهب والشرطة تطاردك', car: null, stars: 2, pace: 13, at: ['سوق البلد', 'باب جديد', 'مسجد الجفالي', 'قشلة جدة'], pay: 1300 },
  { id: 'm14', kind: 'hunt', name: 'صيد من السماء', text: 'دمّر ٥ سيارات مسلحة بصواريخ الهليكوبتر', car: 'attack_heli', time: 240, foes: 5, pay: 1600 },
  { id: 'm10', kind: 'survive', name: 'المطلوب الأول', text: 'اصمد دقيقة و٥ نجوم فوق رأسك', car: 'v8_drift', stars: 5, time: 60, pay: 2000 }
];

export class Missions {
  constructor(o) { Object.assign(this, o); this.m = null; this.agents = []; } // player, police, ui, world, save, traffic, sizes, end
  place(n) { const W = this.world; if (n.name) return { h: 0, ...n }; if (typeof n === 'string') return W.places.find(p => p.name === n); const [name, y, dx = 0, dz = 0] = n, p = W.places.find(q => q.name === name), k = name === 'نافورة الملك فهد' && dx ? { x: W.marks.fountain[0], z: W.marks.fountain[1] } : name === 'ميدان الملك عبدالله' && dx ? { x: W.marks.flag[0], z: W.marks.flag[1] } : p; return { name, x: k.x + dx, z: k.z + dz, y }; }
  start(m) {
    const W = this.world, pl = this.player; this.m = m; this.clock = 0; this.k = 0; this.agents = []; this.score = 0; this.hp = 100; this.held = 0; this.go = 3; this.police.reset(); this.police.quiet = m.kind === 'chase' || m.kind === 'hunt'; this.stops = (m.at || []).map(n => this.place(n)); let len = 0;
    this.trips0 = this.save.trips; this.jobs2 = m.kind === 'shift' || m.kind === 'buy'; this.coins = null; if (m.sea) { const a = this.stops[0], b = this.stops[1]; this.k = 1; pl.put(a.x, a.z, Math.atan2(b.x - a.x, b.z - a.z)); pl.y = -1.4; for (let i = 1; i < this.stops.length; i++) len += Math.hypot(this.stops[i].x - this.stops[i - 1].x, this.stops[i].z - this.stops[i - 1].z); } else if (this.stops.length) { this.k = 1; const a = this.stops[0], b = this.stops[1], w = W.route(a.x, a.z, a.h, b.x, b.z), n = w.find(q => Math.hypot(q[0] - a.x, q[1] - a.z) > 6) || w[w.length - 1], q = W.nearest(a.x, a.z, 40), f = Math.cos(Math.atan2(n[0] - a.x, n[1] - a.z) - q.h) >= 0 ? 1 : -1, e = q.e, s = clamp(f > 0 ? q.s : e.len - q.s, 0, e.len), o = W.at(e, s, e.one ? 0 : e.w / 4, f); pl.put(o.x, o.z, o.h); for (let i = 1; i < this.stops.length; i++) { const p = this.stops[i - 1], c = this.stops[i]; len += m.kind === 'rings' ? Math.hypot(p.x - c.x, p.z - c.z) : pathLen(W.route(p.x, p.z, p.h || 0, c.x, c.z)); } }
    else { const h = W.places.find(p => p.name === (m.kind === 'drift' ? 'ميدان الملك عبدالله' : 'مسجد الملك سعود')); pl.put(...W.spot(h, 160, [], 2)); }
    if (m.kind === 'cash') { this.coins = []; for (let i = 0; i < m.notes; i++) { const s = W.spot(pl, 45 + i * 24, this.coins, 1); this.coins.push({ x: s[0], z: s[1], name: 'رزمة مال' }); } }
    this.max = this.t = this.jobs2 ? m.time :  m.time || (m.rivals ? 0 : Math.round((len / m.pace + 14 + (m.kind === 'deliver' ? 5 : 0) * this.stops.length) / 5) * 5);
    if (m.stars) { this.police.set(m.stars); if (m.kind === 'survive') this.police.floor = m.stars; }
    if (m.rivals) for (let i = 0; i < m.rivals; i++) { const s = Math.sin(pl.h), c = Math.cos(pl.h), bk = 1 + i, a = new Agent({ id: m.bikes ? ['sport_bike', 'cruiser', 'sport_bike'][i] : ['turbo_hatch', 'fastback_sedan', 'classic_six_sedan'][i], color: ['#1746c8', '#e6e2d8', '#1f8a4c'][i], top: m.bikes ? 40 : 34, acc: 6.5 + i * .5, pace: (m.bikes ? 23 : 20.5) + i * 1.3, mass: m.bikes ? 260 : 1300, lane: 1 + i * 1.7, at: 1, bike: m.bikes }); a.size = this.sizes(a.id); a.put(pl.x - s * bk * 6.5, pl.z - c * bk * 6.5, pl.h); this.agents.push(a); }
    if (m.kind === 'chase') { const a = this.thief = new Agent({ id: 'fastback_sedan', color: '#15171a', size: this.sizes('fastback_sedan'), top: 30, acc: 6.5, mass: 1350, lane: 1.6 }); const s = Math.sin(pl.h), c = Math.cos(pl.h); a.put(pl.x + s * 24, pl.z + c * 24, pl.h); this.agents.push(a); this.roam(a); }
    if (m.kind === 'hunt') { this.left = m.foes; for (let i = 0; i < m.foes; i++) { const id = ['large_suv', 'midsize_pickup', 'fastback_sedan'][i % 3], a = new Agent({ id, color: '#17181a', size: this.sizes(id), top: 26, acc: 6, mass: 1700, foe: true, hp: 100 }); a.put(...W.spot(pl, 130 + i * 70, this.agents)); this.agents.push(a); this.roam(a); } }
    this.ui.mission(m); this.ui.toast(`${m.name}: ${m.text}`);
  }
  /** pick somewhere to run to: far from the player, roughly ahead */
  roam(a) { const p = this.player, W = this.world; let best = null, m = -1e9; for (let k = 0; k < 12; k++) { const g = Math.random() * 6.283, r = 220 + Math.random() * 250, q = W.nearest(a.x + Math.cos(g) * r, a.z + Math.sin(g) * r, 60, e => e.ok && e.r >= 1); if (!q) continue; const d = Math.hypot(q.x - a.x, q.z - a.z), v = (a.foe ? -.4 : 1) * Math.hypot(q.x - p.x, q.z - p.z) + ((q.x - a.x) * Math.sin(a.h) + (q.z - a.z) * Math.cos(a.h)) / d * 120; if (v > m) m = v, best = [q.x, q.z]; } a.to = best || [p.x, p.z]; a.path = null; }
  target() { const m = this.m; if (m && this.jobs2) return m.kind === 'buy' && this.save.money >= this.price() ? this.life.showroom : this.jobs.target(); if (m?.kind === 'cash') { let b = null, d = 1e9; for (const c of this.coins) { const q = Math.hypot(c.x - this.player.x, c.z - this.player.z); if (q < d) d = q, b = c; } return b; } return m && this.stops.length ? this.stops[this.k] : null; }
  /** the thing to point the arrow at when it is not a kerb stop */
  mark() { if (this.m.kind === 'chase') return this.thief; if (this.m.kind !== 'hunt') return null; let b = null, d = 1e9; for (const a of this.agents) if (!a.dead) { const q = Math.hypot(a.x - this.player.x, a.z - this.player.z); if (q < d) d = q, b = a; } return b; }
  update(dt, others) {
    const m = this.m, pl = this.player, W = this.world; if (!m) return;
    if (this.go > 0) { const b = Math.ceil(this.go); this.go -= dt; const n = Math.ceil(this.go); if (n !== b || !this.shown) { this.shown = true; this.ui.count(n > 0 ? n : 0); } if (this.go <= 0) this.shown = false; return; }
    this.clock += dt; if (this.max) { this.t -= dt; if (this.t <= 0) { this.finish(m.kind === 'survive', 'انتهى الوقت'); return; } }
    const at = (s, r) => Math.hypot(pl.x - s.x, pl.z - s.z) < r;
    if (m.kind === 'race' || m.kind === 'rings') { const s = this.stops[this.k]; if (m.kind === 'race' ? at(s, 15) && pl.y < 4 : Math.hypot(pl.x - s.x, pl.y - s.y, pl.z - s.z) < (pl.plane ? 26 : 19)) { this.k++; this.sound.play('cash-1', .35, 1.5); if (this.k >= this.stops.length) { const ahead = this.agents.filter(a => a.done).length; this.finish(!ahead, ahead ? `وصلت بالمركز ${['', 'الثاني', 'الثالث', 'الرابع'][ahead]}` : ''); return; } } }
    if (m.kind === 'deliver') { const s = this.stops[this.k]; if (at(s, 12)) { this.ui.hint(pl.speed > 1.5 ? 'توقف هنا للتسليم' : ''); if (pl.speed < 1.5) { this.k++; this.sound.play('door_shut', .8); this.ui.hint(''); if (this.k >= this.stops.length) { this.finish(true); return; } this.ui.toast(`تم التسليم، بقي ${(this.stops.length - this.k).toLocaleString('ar-EG')}`); } } else this.ui.hint(''); }
    if (m.kind === 'shift' && this.save.trips - this.trips0 >= m.trips) { this.finish(true); return; }
    if (m.kind === 'cash') { const i = this.coins.findIndex(c => at(c, pl.foot ? 1.6 : 3.2)); if (i >= 0 && pl.y < 3) { this.coins.splice(i, 1); this.save.money += 10; this.ui.money(); this.sound.play('coins', .8); if (!this.coins.length) { this.finish(true); return; } } }
    if (m.kind === 'drift' && this.score >= m.goal) { this.finish(true); return; }
    if (m.kind === 'escape' && !this.police.stars) { this.finish(true); return; }
    for (const a of this.agents) {
      const O = others.filter(o => o !== pl); if (a.dead) { a.drive(dt, a.x, a.z, 0, W, []); continue; }
      if (a === this.thief) { const d = Math.hypot(a.x - pl.x, a.z - pl.z); if (Math.hypot(a.x - a.to[0], a.z - a.to[1]) < 26 || a.tries > 2) { a.tries = 0; this.roam(a); } a.go(dt, ...a.to, this.hp > 0 ? (d > 90 ? 13 : 16 + this.hp * .07) : 0, W, O); if (d < 9 && a.v < 2.5 && pl.speed < 6) this.held += dt; else this.held = Math.max(0, this.held - dt); if (this.hp <= 0 || this.held > 2.5) { this.finish(true); return; } if (d > 260) { this.finish(false, 'هرب الحرامي'); return; } }
      else if (a.foe) { const d = Math.hypot(a.x - pl.x, a.z - pl.z); if (d > 420) { a.put(...W.spot(pl, 170, O)); this.roam(a); } if (Math.hypot(a.x - a.to[0], a.z - a.to[1]) < 26 || a.tries > 2) { a.tries = 0; this.roam(a); } a.go(dt, ...a.to, d < 60 ? 17 : 12, W, O); if (d < 55 && (a.gun -= dt) < 0) { a.gun = 1.3 + Math.random() * 1.5; if (this.police.sees(a, pl)) this.police.onShoot?.(a, d); } }
      else if (!a.done) { const s = this.stops[a.at], lead = (this.k - a.at) * 100, sp = a.pace + clamp(lead * .03, -3, 5); a.go(dt, s.x, s.z, sp, W, others.filter(o => o !== a)); if (Math.hypot(a.x - s.x, a.z - s.z) < 15) { a.at++; a.path = null; if (a.at >= this.stops.length) a.done = this.clock; } if (a.tries > 2) { const q = W.nearest(a.x, a.z, 80, e => e.ok); if (q) a.put(q.x, q.z, a.h); a.tries = 0; } }
      else a.go(dt, a.x + Math.sin(a.h) * 30, a.z + Math.cos(a.h) * 30, 0, W, others.filter(o => o !== a), true);
    }
  }
  /** the player ran into something */
  hit(o, v) { if (this.thief && o === this.thief && this.m?.kind === 'chase' && v > 1.5) this.hurt(v * 5.5); }
  hurt(n) { this.hp = Math.max(0, this.hp - n); this.ui.toast(this.hp > 0 ? 'ضربة! استمر' : 'توقفت سيارته'); }
  /** a car of the mission blew up */
  killed(a) { if (a.foe && this.m) { this.left--; if (this.left <= 0) setTimeout(() => this.m && this.left <= 0 && this.finish(true), 900); else this.ui.toast(`أصبت! بقي ${this.left.toLocaleString('ar-EG')}`); } else if (a === this.thief) this.hp = 0; }
  drift(points) { if (this.m?.kind === 'drift' && this.go <= 0) this.score += points; }
  /** the cheapest car still for sale */
  price() { const l = this.garage.filter(g => g.price && !g.air && !this.save.owned.includes(g.id)).map(g => g.price); return l.length ? Math.min(...l) : 0; }
  bought() { if (this.m?.kind === 'buy') setTimeout(() => this.m?.kind === 'buy' && this.finish(true), 1200); }
  busted() { this.finish(false, 'قبضت عليك الشرطة'); }
  status() { const m = this.m, ar = n => Math.round(n).toLocaleString('ar-EG'), D = a => Math.hypot(a.x - this.stops[this.k].x, a.z - this.stops[this.k].z); if (m.kind === 'race') { const place = 1 + this.agents.filter(a => a.done || a.at > this.k || (a.at === this.k && D(a) < D(this.player))).length; return `نقطة ${ar(this.k)} من ${ar(this.stops.length - 1)}` + (m.rivals ? `، المركز ${ar(place)}` : ''); } if (m.kind === 'shift') return `مشوار ${ar(Math.min(m.trips, this.save.trips - this.trips0 + 1))} من ${ar(m.trips)}`; if (m.kind === 'buy') return this.save.money >= this.price() ? 'اذهب إلى معرض السيارات' : `معك ${ar(this.save.money)} من ${ar(this.price())} ريال`; if (m.kind === 'cash') return `بقي ${ar(this.coins.length)} رزم`; if (m.kind === 'rings') return `حلقة ${ar(this.k)} من ${ar(this.stops.length - 1)}`; if (m.kind === 'hunt') return `بقي ${ar(this.left)} من ${ar(m.foes)}`; if (m.kind === 'deliver') return `طلب ${ar(this.k)} من ${ar(this.stops.length - 1)}`; if (m.kind === 'drift') return `${ar(this.score)} من ${ar(m.goal)}`; if (m.kind === 'chase') return `قوة سيارته ${ar(this.hp)}٪`; if (m.kind === 'survive') return 'لا تتوقف!'; return 'ابتعد عن الدوريات'; }
  finish(win, why = '') { const m = this.m; if (!m) return; const left = this.max && m.kind !== 'survive' ? this.t / this.max : .5, stars = win ? (left > .3 ? 3 : left > .12 ? 2 : 1) : 0, s = this.save, had = s.missions[m.id] || 0, pay = win ? Math.round(m.pay * (had ? .4 : 1) / 10) * 10 : 0; if (win) { s.missions[m.id] = Math.max(had, stars); s.money += pay; s.store(); } this.clear(); this.end({ m, win, why, stars, pay }); }
  clear() { this.m = null; this.coins = null; this.jobs2 = false; this.thief = null; this.agents = []; this.stops = []; this.shown = false; this.police.quiet = false; this.police.reset(); this.ui.mission(null); this.ui.hint(''); this.ui.count(0); }
}
