const pick = a => a[Math.floor(Math.random() * a.length)];
const SAY = { in: ['السلام عليكم، على {p} لو سمحت.', 'أهلاً، وصّلني {p} الله يعافيك.', 'مستعجل شوي، أبغى {p}.', 'صباح الخير، {p} لو تكرمت.'], fast: ['شوي شوي يا أخي!', 'هدّي السرعة، عندي عيال!', 'ما شاء الله... بس خفّف!'], crash: ['انتبه! كدنا نروح فيها!', 'يا ساتر!', 'انتبه للطريق الله يهديك!'], good: ['يعطيك العافية، سواقتك ممتازة!', 'وصلنا بالسلامة، شكراً لك!', 'ما قصّرت، الباقي لك.'], late: ['تأخرنا... الله يعين.', 'وصلنا أخيراً.'] };

export class Jobs {
  constructor(world, crowd, player, ui, sound, save) { Object.assign(this, { world, crowd, pl: player, ui, sound, save }); this.wait = []; this.ride = null; }
  clear() { for (const w of this.wait) this.drop(w.p); this.wait = []; if (this.ride) { this.drop(this.ride.p); this.ride = null; } }
  reset() { this.clear(); for (let i = 0; i < 4; i++) this.add(i === 0); }
  drop(p) { const a = this.crowd.people, i = a.indexOf(p); if (i >= 0) a.splice(i, 1); }
  add(close) { const used = new Set(this.wait.map(w => w.s.k)), c = this.world.places.filter(s => !used.has(s.k)).map(s => [Math.hypot(s.x - this.pl.x, s.z - this.pl.z), s]).filter(q => q[0] > 35).sort((a, b) => a[0] - b[0]), s = (close ? c[0] : pick(c.slice(0, 7)))[1]; const p = this.crowd.make({ job: true, clip: 'wave', x: s.px, z: s.pz, y: 0, h: s.h + Math.PI / 2, mode: 'job' }); this.crowd.people.push(p); this.wait.push({ s, p }); }
  target() { if (this.ride) return this.ride.to; let b = null, m = 1e9; for (const w of this.wait) { const d = Math.hypot(w.s.x - this.pl.x, w.s.z - this.pl.z); if (d < m) m = d, b = w.s; } return b; }
  say(t, who = 'الراكب') { this.ui.say(who, t); }
  cancel() { const r = this.ride; if (!r || r.state !== 'go') return; this.ride = null; this.exit(r, r.p); this.ui.toast('أُلغي المشوار', 'bad'); this.add(); }
  exit(r, p) { this.sound.play('door_open', .8); setTimeout(() => this.sound.play('door_shut', .9), 700); const a = this.pl, l = [Math.cos(a.h), -Math.sin(a.h)], to = this.crowd.nearestWalk({ x: a.x, z: a.z, side: 0 }), s = Math.sign((to[0] - a.x) * l[0] + (to[1] - a.z) * l[1]) || -1; p.hidden = false; p.x = a.x + l[0] * s * 1.5; p.z = a.z + l[1] * s * 1.5; p.clip = 'walk'; p.v = 1.6; p.side = 0; p.go = to; p.then = () => { p.job = false; this.crowd.stroll(p); }; }
  update(dt) {
    const a = this.pl, r = this.ride, by = !a.foot && !a.air && !a.boat;
    if (!r) {
      if (by && this.wait.length && (this.far = (this.far || 0) - dt) < 0) { this.far = 2; if (this.wait.every(w => Math.hypot(w.s.x - a.x, w.s.z - a.z) > 1500)) this.reset(); }
      if (!by) { this.ui.hint(''); return; } for (const w of this.wait) { const d = Math.hypot(a.x - w.s.px, a.z - w.s.pz); if (w.p.mode === 'down' || w.p.mode === 'recover') { if (w.p.mode === 'recover') { w.p.mode = 'job'; w.p.clip = 'wave'; } continue; } if (d < 13) { w.p.h += Math.atan2(Math.sin(Math.atan2(a.x - w.p.x, a.z - w.p.z) - w.p.h), Math.cos(Math.atan2(a.x - w.p.x, a.z - w.p.z) - w.p.h)) * Math.min(1, dt * 4); this.ui.hint(a.speed > 1 ? 'توقف بجانب الراكب' : ''); if (a.speed < 1) { this.board(w); return; } } }
      if (!this.wait.some(w => Math.hypot(a.x - w.s.px, a.z - w.s.pz) < 13)) this.ui.hint(''); return;
    }
    if (r.state === 'board') { this.ui.hint('الراكب يركب…'); if (a.speed > 2.5 || !by) { r.p.go = null; r.p.clip = 'wave'; this.ride = null; this.wait.push({ s: r.from, p: r.p }); this.ui.toast('تحركت قبل أن يركب', 'bad'); } return; }
    r.t -= dt; r.cool -= dt; if (a.speed > 30 && r.cool < 0) { this.say(pick(SAY.fast)); r.cool = 14; r.rate -= .25; }
    const d = Math.hypot(a.x - r.to.x, a.z - r.to.z); if (d < 13 && by) { this.ui.hint(a.speed > 1 ? 'توقف هنا لإنزال الراكب' : ''); if (a.speed < 1) this.finish(); } else this.ui.hint('');
  }
  board(w) { this.wait.splice(this.wait.indexOf(w), 1); const a = this.pl, p = w.p, l = [Math.cos(a.h), -Math.sin(a.h)], s = Math.sign((p.x - a.x) * l[0] + (p.z - a.z) * l[1]) || 1, D = q => Math.hypot(q.x - w.s.x, q.z - w.s.z); let far = this.world.places.filter(q => D(q) > 350 && D(q) < 1900); if (!far.length) far = this.world.places.filter(q => q !== w.s); const to = pick(far); this.ride = { state: 'board', from: w.s, to, p, rate: 5, cool: 8 }; p.clip = 'walk'; p.v = 2; this.sound.play('door_open', .8); p.go = [a.x + l[0] * s * 1.25, a.z + l[1] * s * 1.25];
    p.then = () => { if (!this.ride || this.ride.p !== p) return; const r = this.ride, d = Math.abs(to.x - a.x) + Math.abs(to.z - a.z); p.hidden = true; this.sound.play('door_shut', .9); r.state = 'go'; r.dist = d; r.max = r.t = 30 + d / 8; r.fare = Math.round((12 + d * .07) / 5) * 5; this.say(pick(SAY.in).replace('{p}', to.name)); this.ui.job(r); }; }
  crashed(v) { const r = this.ride; if (!r || r.state !== 'go') return; r.rate = Math.max(1, r.rate - Math.min(1.2, v * .09)); if (v > 4 && r.cool < 10) { this.say(pick(SAY.crash)); r.cool = 14; } }
  finish() { const r = this.ride; this.ride = null; const good = r.t > 0, stars = Math.max(1, Math.round(r.rate - (good ? 0 : 1))), tip = good ? Math.round(r.fare * (stars / 5) * .5 * Math.min(1, r.t / r.max * 1.6) * (this.save.scent > 0 ? 1.5 : 1)) : 0, sum = Math.round(r.fare * (good ? 1 : .6)) + tip; this.exit(r, r.p); this.say(pick(good && stars > 3 ? SAY.good : SAY.late)); this.save.money += sum; this.save.trips++; if (this.save.scent > 0) this.save.scent--; this.save.stars += stars; this.sound.play('cash-1', .6); this.ui.done({ sum, tip, stars, place: r.to.name }); this.save.store(); while (this.wait.length < 4) this.add(); }
}
