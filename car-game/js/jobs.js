import { N, P, HALF, DIRS, PLACES, CURB, nodeX } from './config.js';

const H = P / 2 - HALF, pick = a => a[Math.floor(Math.random() * a.length)];
const SAY = { in: ['السلام عليكم، على {p} لو سمحت.', 'أهلاً، وصّلني {p} الله يعافيك.', 'مستعجل شوي، أبغى {p}.', 'صباح الخير، {p} لو تكرمت.'], fast: ['شوي شوي يا أخي!', 'هدّي السرعة، عندي عيال!', 'ما شاء الله... بس خفّف!'], crash: ['انتبه! كدنا نروح فيها!', 'يا ساتر!', 'انتبه للطريق الله يهديك!'], good: ['يعطيك العافية، سواقتك ممتازة!', 'وصلنا بالسلامة، شكراً لك!', 'ما قصّرت، الباقي لك.'], late: ['تأخرنا... الله يعين.', 'وصلنا أخيراً.'] };
export function spot(k) { const [name, i, j, s] = PLACES[k], [dx, dz] = DIRS[s], cx = nodeX(i) + P / 2, cz = nodeX(j) + P / 2; return { k, name, x: cx + dx * (P / 2 - 6.2), z: cz + dz * (P / 2 - 6.2), px: cx + dx * (H - 1.4), pz: cz + dz * (H - 1.4), out: [dx, dz], i, j, s }; }

export class Jobs {
  constructor(crowd, player, ui, sound, save) { Object.assign(this, { crowd, pl: player, ui, sound, save }); this.wait = []; this.ride = null; }
  clear() { for (const w of this.wait) this.drop(w.p); this.wait = []; if (this.ride) { this.drop(this.ride.p); this.ride = null; } }
  reset() { for (const w of this.wait) this.drop(w.p); this.wait = []; if (this.ride) { this.drop(this.ride.p); this.ride = null; } for (let i = 0; i < 4; i++) this.add(i === 0); }
  drop(p) { const a = this.crowd.people, i = a.indexOf(p); if (i >= 0) a.splice(i, 1); }
  add(close) { const used = new Set(this.wait.map(w => w.s.k)); const c = PLACES.map((_, k) => spot(k)).filter(s => !used.has(s.k)).map(s => [Math.hypot(s.x - this.pl.x, s.z - this.pl.z), s]).filter(q => q[0] > 35).sort((a, b) => a[0] - b[0]), s = (close ? c[0] : pick(c.slice(0, 8)))[1]; const p = this.crowd.make({ job: true, clip: 'wave', x: s.px, z: s.pz, y: CURB, h: Math.atan2(s.out[0], s.out[1]), mode: 'job' }); this.crowd.people.push(p); this.wait.push({ s, p }); }
  target() { if (this.ride) return this.ride.to; let b = null, m = 1e9; for (const w of this.wait) { const d = Math.hypot(w.s.x - this.pl.x, w.s.z - this.pl.z); if (d < m) m = d, b = w.s; } return b; }
  say(t, who = 'الراكب') { this.ui.say(who, t); }
  cancel() { const r = this.ride; if (!r || r.state !== 'go') return; this.ride = null; this.exit(r, r.p); this.ui.toast('أُلغي المشوار', 'bad'); this.add(); }
  exit(r, p) { this.sound.play('door_open', .8); setTimeout(() => this.sound.play('door_shut', .9), 700); const a = this.pl, l = [Math.cos(a.h), -Math.sin(a.h)], to = this.crowd.nearestWalk({ x: a.x, z: a.z, side: 0 }), s = Math.sign((to[0] - a.x) * l[0] + (to[1] - a.z) * l[1]) || -1; p.hidden = false; p.x = a.x + l[0] * s * 1.5; p.z = a.z + l[1] * s * 1.5; p.clip = 'walk'; p.v = 1.6; p.side = 0; p.go = this.crowd.nearestWalk(p); p.then = () => { p.job = false; p.mode = 'walk'; p.clip = 'walk'; p.c = this.crowd.closestCorner(p); p.target = this.crowd.corner(p, p.c); }; }
  update(dt) {
    const a = this.pl, r = this.ride;
    if (!r) {
      for (const w of this.wait) { const d = Math.hypot(a.x - w.s.px, a.z - w.s.pz); if (w.p.mode === 'down' || w.p.mode === 'recover') { if (w.p.mode === 'recover') { w.p.mode = 'job'; w.p.clip = 'wave'; } continue; } if (d < 13) { w.p.h += Math.atan2(Math.sin(Math.atan2(a.x - w.p.x, a.z - w.p.z) - w.p.h), Math.cos(Math.atan2(a.x - w.p.x, a.z - w.p.z) - w.p.h)) * Math.min(1, dt * 4); this.ui.hint(a.speed > 1 ? 'توقف بجانب الراكب' : ''); if (a.speed < 1) { this.board(w); return; } } }
      if (!this.wait.some(w => Math.hypot(a.x - w.s.px, a.z - w.s.pz) < 13)) this.ui.hint(''); return;
    }
    if (r.state === 'board') { this.ui.hint('الراكب يركب…'); if (a.speed > 2.5) { r.p.go = null; r.p.clip = 'wave'; this.ride = null; this.wait.push({ s: r.from, p: r.p }); this.ui.toast('تحركت قبل أن يركب', 'bad'); } return; }
    r.t -= dt; r.cool -= dt; if (a.speed > 27 && r.cool < 0) { this.say(pick(SAY.fast)); r.cool = 14; r.rate -= .25; }
    const d = Math.hypot(a.x - r.to.x, a.z - r.to.z); if (d < 13) { this.ui.hint(a.speed > 1 ? 'توقف هنا لإنزال الراكب' : ''); if (a.speed < 1) this.finish(); } else this.ui.hint('');
  }
  board(w) { this.wait.splice(this.wait.indexOf(w), 1); const a = this.pl, p = w.p, l = [Math.cos(a.h), -Math.sin(a.h)], s = Math.sign((p.x - a.x) * l[0] + (p.z - a.z) * l[1]) || 1, far = PLACES.map((_, k) => spot(k)).filter(q => Math.hypot(q.x - w.s.x, q.z - w.s.z) > 130); const to = pick(far); this.ride = { state: 'board', from: w.s, to, p, rate: 5, cool: 8 }; p.clip = 'walk'; p.v = 2; this.sound.play('door_open', .8); p.go = [a.x + l[0] * s * 1.25, a.z + l[1] * s * 1.25];
    p.then = () => { if (!this.ride || this.ride.p !== p) return; const r = this.ride, d = Math.abs(to.x - a.x) + Math.abs(to.z - a.z); p.hidden = true; this.sound.play('door_shut', .9); r.state = 'go'; r.dist = d; r.max = r.t = 25 + d / 8; r.fare = Math.round((12 + d * .11) / 5) * 5; this.say(pick(SAY.in).replace('{p}', to.name)); this.ui.job(r); }; }
  crashed(v) { const r = this.ride; if (!r || r.state !== 'go') return; r.rate = Math.max(1, r.rate - Math.min(1.2, v * .09)); if (v > 4 && r.cool < 10) { this.say(pick(SAY.crash)); r.cool = 14; } }
  finish() { const r = this.ride; this.ride = null; const good = r.t > 0, stars = Math.max(1, Math.round(r.rate - (good ? 0 : 1))), tip = good ? Math.round(r.fare * (stars / 5) * .5 * Math.min(1, r.t / r.max * 1.6)) : 0, sum = Math.round(r.fare * (good ? 1 : .6)) + tip; this.exit(r, r.p); this.say(pick(good && stars > 3 ? SAY.good : SAY.late)); this.save.money += sum; this.save.trips++; this.save.stars += stars; this.sound.play('cash-1', .6); this.ui.done({ sum, tip, stars, place: r.to.name }); this.save.store(); while (this.wait.length < 4) this.add(); }
}

/** shortest way over the street grid: list of points from the car to a kerb spot */
export function route(x, z, h, to) {
  const E = N * P / 2, near = v => Math.max(0, Math.min(N, Math.round((v + E) / P))), key = (i, j) => i * 10 + j;
  // both ends of the street the target stands on
  const [dx, dz] = to.out, ti = to.i + (dx > 0 ? 1 : 0), tj = to.j + (dz > 0 ? 1 : 0), ends = dx ? [[ti, to.j], [ti, to.j + 1]] : [[to.i, tj], [to.i + 1, tj]];
  const onX = Math.abs(z - nodeX(near(z))) < 12, onZ = Math.abs(x - nodeX(near(x))) < 12; if (dx ? onZ && near(x) === ti && Math.abs(z - to.z) < P / 2 - 5 : onX && near(z) === tj && Math.abs(x - to.x) < P / 2 - 5) return [[x, z], dx ? [nodeX(ti), to.z] : [to.x, nodeX(tj)], [to.x, to.z]];
  let starts; if (onX && !onZ) { const i = Math.floor((x + E) / P); starts = [[i, near(z)], [i + 1, near(z)]]; } else if (onZ && !onX) { const j = Math.floor((z + E) / P); starts = [[near(x), j], [near(x), j + 1]]; } else starts = [[near(x), near(z)]];
  const fx = Math.sin(h), fz = Math.cos(h), D = new Map(), prev = new Map(), open = []; for (const [i, j] of starts) { if (i < 0 || j < 0 || i > N || j > N) continue; const ax = nodeX(i) - x, az = nodeX(j) - z, d = Math.hypot(ax, az), back = d > 8 && (ax * fx + az * fz) / d < -.3 ? 45 : 0; D.set(key(i, j), d + back); open.push([i, j]); }
  while (open.length) { open.sort((a, b) => D.get(key(...a)) - D.get(key(...b))); const [i, j] = open.shift(), d = D.get(key(i, j)); for (const [ax, az] of DIRS) { const u = i + ax, v = j + az; if (u < 0 || v < 0 || u > N || v > N) continue; if (d + P < (D.get(key(u, v)) ?? 1e9) - 1e-6) { D.set(key(u, v), d + P); prev.set(key(u, v), [i, j]); if (!open.some(o => o[0] === u && o[1] === v)) open.push([u, v]); } } }
  let best = null, m = 1e9; for (const e of ends) { const d = (D.get(key(...e)) ?? 1e9) + Math.abs(nodeX(e[0]) - to.x) + Math.abs(nodeX(e[1]) - to.z); if (d < m) m = d, best = e; } const path = [[to.x, to.z], dx ? [nodeX(ti), to.z] : [to.x, nodeX(tj)]]; for (let e = best; e; e = prev.get(key(...e))) path.push([nodeX(e[0]), nodeX(e[1])]); path.push([x, z]); return path.reverse();
}
