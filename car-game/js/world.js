// Jeddah as data: the street graph, what is solid, the way from here to there. No drawing in here.
import { clamp, wrapAngle } from './config.js';

const CELL = 32, ck = (a, b) => (a + 4096) * 8192 + b + 4096;
export const FH = 3.25, GF = 4.3; // storey heights: upper floors, ground floor

/** solid things hashed in 32 m cells: footprints {p}, posts {x,z,r}, walls {l} */
export class Solids {
  constructor() { this.m = new Map(); }
  add(b) { const m = 3; for (let x = Math.floor((b.x0 - m) / CELL); x <= Math.floor((b.x1 + m) / CELL); x++) for (let z = Math.floor((b.z0 - m) / CELL); z <= Math.floor((b.z1 + m) / CELL); z++) { const k = ck(x, z); (this.m.get(k) || this.m.set(k, []).get(k)).push(b); } return b; }
  poly(p, top) { let x0 = 1e9, x1 = -1e9, z0 = 1e9, z1 = -1e9; for (let i = 0; i < p.length; i += 2) { x0 = Math.min(x0, p[i]); x1 = Math.max(x1, p[i]); z0 = Math.min(z0, p[i + 1]); z1 = Math.max(z1, p[i + 1]); } return this.add({ p, x0, x1, z0, z1, top }); }
  post(x, z, r, top = 7) { return this.add({ x, z, r, x0: x - r, x1: x + r, z0: z - r, z1: z + r, top }); }
  wall(ax, az, bx, bz, top = 1) { return this.add({ l: [ax, az, bx, bz], x0: Math.min(ax, bx), x1: Math.max(ax, bx), z0: Math.min(az, bz), z1: Math.max(az, bz), top }); }
  near(x, z) { return this.m.get(ck(Math.floor(x / CELL), Math.floor(z / CELL))) || []; }
  /** contacts of a circle: {nx,nz} pushes out by d, touching at px,pz */
  hits(x, z, r, y = 0) {
    let out = none; for (const b of this.near(x, z)) {
      if (y > b.top || x < b.x0 - r || x > b.x1 + r || z < b.z0 - r || z > b.z1 + r) continue; let px, pz, D, inside = false, nx, nz;
      if (b.p) { const p = b.p; D = 1e9; for (let i = 0, j = p.length - 2; i < p.length; j = i, i += 2) { const ax = p[j], az = p[j + 1], ex = p[i] - ax, ez = p[i + 1] - az, t = clamp(((x - ax) * ex + (z - az) * ez) / (ex * ex + ez * ez || 1), 0, 1), qx = ax + ex * t, qz = az + ez * t, d = Math.hypot(x - qx, z - qz); if (d < D) { D = d; px = qx; pz = qz; const L = Math.hypot(ex, ez) || 1; nx = ez / L; nz = -ex / L; } if ((az > z) !== (p[i + 1] > z) && x < ex * (z - az) / ez + ax) inside = !inside; } }
      else if (b.l) { const [ax, az, bx, bz] = b.l, ex = bx - ax, ez = bz - az, t = clamp(((x - ax) * ex + (z - az) * ez) / (ex * ex + ez * ez || 1), 0, 1); px = ax + ex * t; pz = az + ez * t; D = Math.hypot(x - px, z - pz); }
      else { const d = Math.hypot(x - b.x, z - b.z) || 1e-3; nx = (x - b.x) / d; nz = (z - b.z) / d; if (d < r + b.r) { px = b.x + nx * b.r; pz = b.z + nz * b.r; if (out === none) out = []; out.push({ nx, nz, d: r + b.r - d, px, pz, b }); } continue; }
      if (inside) { if (out === none) out = []; out.push({ nx, nz, d: D + r, px, pz, b }); } else if (D < r) { const k = D || 1; if (out === none) out = []; out.push({ nx: D ? (x - px) / k : nx || 1, nz: D ? (z - pz) / k : nz || 0, d: r - D, px, pz, b }); }
    } return out;
  }
  /** the building over a point, or null */
  inside(x, z, y = 0) { for (const b of this.near(x, z)) { if (!b.p || y > b.top || x < b.x0 || x > b.x1 || z < b.z0 || z > b.z1) continue; const p = b.p; let c = false; for (let i = 0, j = p.length - 2; i < p.length; j = i, i += 2) if ((p[j + 1] > z) !== (p[i + 1] > z) && x < (p[i] - p[j]) * (z - p[j + 1]) / (p[i + 1] - p[j + 1]) + p[j]) c = !c; if (c) return b; } return null; }
  /** nothing but air on the straight line between two points at their heights */
  sees(ax, ay, az, bx, by, bz, step = 5) { const d = Math.hypot(bx - ax, bz - az), n = Math.ceil(d / step); for (let k = 1; k < n; k++) { const t = k / n; if (this.inside(ax + (bx - ax) * t, az + (bz - az) * t, ay + (by - ay) * t)) return false; } return true; }
}
const none = [];
const ring = a => { const o = new Float32Array(a.length); let x = 0, z = 0; for (let i = 0; i < a.length; i += 2) { x += a[i]; z += a[i + 1]; o[i] = x / 10; o[i + 1] = z / 10; } return o; };

const CYCLE = 34;
export class World {
  constructor(d) {
    this.half = d.half; this.T = d.tile; this.names = d.names; this.land = d.land; this.solids = new Solids(); this.marks = {}; for (const k in d.marks) this.marks[k] = d.marks[k].map(v => v / 10);
    const N = this.nodes = []; for (let i = 0; i < d.nodes.length; i += 2) N.push({ i: i / 2, x: d.nodes[i] / 10, z: d.nodes[i + 1] / 10, e: [], sig: null, r: 0 }); for (const [n, k, ref] of d.sig) N[n].sig = { k, ref };
    this.segs = new Map(); this.edges = d.edges.map((q, i) => {
      const [a, b, w, r, f, n, mid] = q, m = ring(mid), src = [N[a].x, N[a].z, ...m, N[b].x, N[b].z], p = [src[0], src[1]]; // cut into pieces of 40 m at most
      for (let k = 2; k < src.length; k += 2) { const L = Math.hypot(src[k] - src[k - 2], src[k + 1] - src[k - 1]), c = Math.ceil(L / 40) || 1; for (let j = 1; j <= c; j++) p.push(src[k - 2] + (src[k] - src[k - 2]) * j / c, src[k - 1] + (src[k + 1] - src[k - 1]) * j / c); }
      const c = [0], nx = [], nz = [], cnt = p.length / 2; for (let k = 1; k < cnt; k++) c.push(c[k - 1] + Math.hypot(p[k * 2] - p[k * 2 - 2], p[k * 2 + 1] - p[k * 2 - 1]));
      for (let k = 0; k < cnt; k++) { const a0 = Math.max(0, k - 1), b0 = Math.min(cnt - 1, k + 1), d1 = Math.atan2(p[k * 2] - p[a0 * 2], p[k * 2 + 1] - p[a0 * 2 + 1]), d2 = Math.atan2(p[b0 * 2] - p[k * 2], p[b0 * 2 + 1] - p[k * 2 + 1]), h1 = k ? d1 : d2, h2 = k < cnt - 1 ? d2 : d1, half = wrapAngle(h2 - h1) / 2, h = h1 + half, s = 1 / Math.max(.6, Math.cos(half)); nx.push(-Math.cos(h) * s); nz.push(Math.sin(h) * s); } // right-hand mitres
      const e = { i, a, b, w: w / 10, r: r / 2, one: !!(f & 1), ok: !!(f & 2), ax: [f >> 2 & 1, f >> 3 & 1], name: d.names[n], p, c, nx, nz, len: c[cnt - 1] }; const lw = 3.2; e.n = Math.max(1, Math.floor((e.one ? e.w : e.w / 2) / lw)); e.lw = Math.min(3.6, (e.one ? e.w : e.w / 2) / e.n);
      N[a].e.push(e); if (b !== a) N[b].e.push(e); for (let k = 1; k < cnt; k++) { const x0 = Math.min(p[k * 2], p[k * 2 - 2]), x1 = Math.max(p[k * 2], p[k * 2 - 2]), z0 = Math.min(p[k * 2 + 1], p[k * 2 - 1]), z1 = Math.max(p[k * 2 + 1], p[k * 2 - 1]); for (let x = Math.floor(x0 / CELL); x <= Math.floor(x1 / CELL); x++) for (let z = Math.floor(z0 / CELL); z <= Math.floor(z1 / CELL); z++) { const g = ck(x, z); (this.segs.get(g) || this.segs.set(g, []).get(g)).push(e, k); } } return e;
    });
    for (const n of N) for (const e of n.e) n.r = Math.max(n.r, e.w / 2);
    for (const e of this.edges) { const t = n => { const o = n.e.filter(q => q !== e); return o.length < 2 && !n.sig ? 1 : Math.max(...o.map(q => q.w / 2)) + 2.5; }; e.t0 = Math.min(t(N[e.a]), e.len * .42); e.t1 = Math.min(t(N[e.b]), e.len * .42); }
    this.buildings = d.b.map(q => { const p = ring(q.slice(2)), b = this.solids.poly(p, GF + q[0] * FH + .9); b.fl = q[0]; b.kind = q[1]; return b; });
    this.coast = d.coast.map(ring); this.beaches = []; // two stretches of the corniche are opened up as beaches: my own addition, the map has none there
    for (const [mx, mz, rock, name] of [[-1725, -1665, 0, 'شاطئ الحمراء'], [-1886, -896, 1, 'شاطئ الصخور']]) { let best = null, m = 160; for (const c of this.coast) for (let i = 2; i < c.length; i += 2) { const L = Math.hypot(c[i] - c[i - 2], c[i + 1] - c[i - 1]), d = Math.hypot((c[i] + c[i - 2]) / 2 - mx, (c[i + 1] + c[i - 1]) / 2 - mz); if (L > 90 && d < m) { m = d; best = [c[i - 2], c[i - 1], c[i], c[i + 1], L]; } } if (!best) continue; const [ax, az, bx, bz, L] = best; let nx = (bz - az) / L, nz = -(bx - ax) / L; if (this.dry((ax + bx) / 2 + nx * 15, (az + bz) / 2 + nz * 15)) { nx = -nx; nz = -nz; } this.beaches.push({ ax, az, bx, bz, L, nx, nz, rock, name, x: (ax + bx) / 2, z: (az + bz) / 2 }); }
    for (const c of this.coast) for (let i = 2; i < c.length; i += 2) { const b = this.beaches.find(b => b.ax === c[i - 2] && b.az === c[i - 1]); if (b) this.solids.wall(b.ax + b.nx * 9, b.az + b.nz * 9, b.bx + b.nx * 9, b.bz + b.nz * 9, 1.2).car = true; else this.solids.wall(c[i - 2], c[i - 1], c[i], c[i + 1], 1.2); }
    this.parks = d.parks.map(([r, t]) => ({ p: ring(r), t: t.map(v => v / 10) }));
    this.places = d.places.map(([name, e, s], k) => { e = this.edges[e]; s /= 10; const m = this.at(e, s, e.w / 2 - 1.5), o = this.at(e, s, e.w / 2 + 1.3); return { k, name, x: m.x, z: m.z, h: m.h, px: o.x, pz: o.z, out: m.h - Math.PI / 2 + Math.PI, e, s }; });
    this.fuel = (d.fuel || []).map(([x, z]) => this.station(x / 10, z / 10)).filter(Boolean); this.G = new Float64Array(N.length); this.S = new Int32Array(N.length); this.P = new Int32Array(N.length); this.stamp = 0;
  }
  /** point on a street, `s` metres along it in direction `dir`, `off` metres to the right of the middle */
  at(e, s, off = 0, dir = 1, o = {}) { if (dir < 0) { s = e.len - s; off = -off; } const c = e.c, p = e.p; s = clamp(s, 0, e.len); let k = 1; while (k < c.length - 1 && c[k] < s) k++; const t = (s - c[k - 1]) / (c[k] - c[k - 1] || 1), i = k * 2; const nx = e.nx[k - 1] + (e.nx[k] - e.nx[k - 1]) * t, nz = e.nz[k - 1] + (e.nz[k] - e.nz[k - 1]) * t; o.x = p[i - 2] + (p[i] - p[i - 2]) * t + nx * off; o.z = p[i - 1] + (p[i + 1] - p[i - 1]) * t + nz * off; o.h = Math.atan2(p[i] - p[i - 2], p[i + 1] - p[i - 1]) + (dir < 0 ? Math.PI : 0); return o; }
  /** on land, not over the sea */
  dry(x, z) { const TT = this.T, L = this.land[Math.floor(x / TT) + ',' + Math.floor(z / TT)]; if (!L) return false; if (L === 1) return true; x *= 10; z *= 10; for (let i = 0; i < L.length; i += 6) { const s = (a, b) => (L[i + b] - L[i + a]) * (z - L[i + a + 1]) - (L[i + b + 1] - L[i + a + 1]) * (x - L[i + a]), a = s(0, 2), b = s(2, 4), c = s(4, 0); if ((a >= 0 && b >= 0 && c >= 0) || (a <= 0 && b <= 0 && c <= 0)) return true; } return false; }
  /** height of the sand d metres out from the edge of the land */
  slope(d) { return d < 1 ? 0 : d < 14 ? -(d - 1) * .115 : -1.5 - (d - 14) * .11; }
  beachAt(x, z) { for (const b of this.beaches) { const d = (x - b.ax) * b.nx + (z - b.az) * b.nz, s = ((x - b.ax) * (b.bx - b.ax) + (z - b.az) * (b.bz - b.az)) / b.L; if (d > -.5 && d < 30 && s > 0 && s < b.L) { b.d = d; return b; } } return null; }
  /** the ground under the sea; 0 on land */
  depth(x, z) { const b = this.beachAt(x, z); if (b) return this.slope(b.d); if (this.dry(x, z)) return 0; const S = this.shore; if (!S) return -4; const i = Math.floor(x / S.s + S.w / 2), j = Math.floor(z / S.s + S.h / 2), g = i < 0 || j < 0 || i >= S.w || j >= S.h ? 0 : S.d[(j * S.w + i) * 2 + 1] / 255; return -3.1 - (1 - g) * 8.5; }
  /** what is underfoot: the ground, a roof no higher than y, the sand or the sea floor */
  floor(x, z, y) { const b = this.solids.inside(x, z); return b && b.top <= y + .9 ? b.top : this.depth(x, z); }
  /** room for a petrol station by the nearest street to a real one; with none, pumps at the kerb */
  station(x, z) {
    let back = null; for (const R of [60, 170]) { const q = this.nearest(x, z, R, e => e.ok && e.r >= 1 && e.r < 5 && e.len > 30); if (!q) continue; const e = q.e; for (let k = 0; k < 22; k++) for (const sd of [1, -1]) { const s = q.s + (k % 2 ? 1 : -1) * Math.ceil(k / 2) * 7; if (s < e.t0 + 8 || s > e.len - e.t1 - 8) continue; const p = this.at(e, s, sd * (e.w / 2 + 11)), h = p.h; const ok = [[0, 0], [7, 0], [-7, 0], [0, 5], [0, -5], [7, 5], [-7, 5], [7, -5], [-7, -5]].every(([a, b]) => { const u = p.x + Math.sin(h) * a + Math.cos(h) * b, v = p.z + Math.cos(h) * a - Math.sin(h) * b; return this.dry(u, v) && this.off(u, v) > 2.6 && !this.solids.inside(u, v); }); const at = this.at(e, s, sd * (e.w / 2 + 11)); if (ok) return { x: at.x, z: at.z, h, full: true, name: 'محطة وقود' }; if (!back) { const c = this.at(e, s, sd * (e.w / 2 + 2.2)); if (this.off(c.x, c.z) > .8 && !this.solids.inside(c.x, c.z)) back = { x: c.x, z: c.z, h, full: false, name: 'محطة وقود' }; } } } return back;
  }
  /** an open spot near a point, r metres clear all round */
  open(x, z, r) { for (let d = 12; d < 260; d += 9) for (let a = 0; a < 6.28; a += 9 / d) { const u = x + Math.cos(a) * d, v = z + Math.sin(a) * d; if (this.dry(u, v) && this.off(u, v) > r && !this.solids.hits(u, v, r).length && this.dry(u + r, v) && this.dry(u - r, v)) return [u, v]; } return null; }
  /** nearest street within R: {e, s from its start, d, lat to the right, h, x, z} */
  nearest(x, z, R = 40, want) { let best = null, m = R, tx, tz, bk = 0, bt = 0; const x0 = Math.floor((x - R) / CELL), x1 = Math.floor((x + R) / CELL), z0 = Math.floor((z - R) / CELL), z1 = Math.floor((z + R) / CELL); for (let a = x0; a <= x1; a++) for (let b = z0; b <= z1; b++) { const l = this.segs.get(ck(a, b)); if (!l) continue; for (let q = 0; q < l.length; q += 2) { const e = l[q], k = l[q + 1]; if (want && !want(e)) continue; const p = e.p, i = k * 2, ax = p[i - 2], az = p[i - 1], ex = p[i] - ax, ez = p[i + 1] - az, t = clamp(((x - ax) * ex + (z - az) * ez) / (ex * ex + ez * ez || 1), 0, 1), qx = ax + ex * t, qz = az + ez * t, d = Math.hypot(x - qx, z - qz); if (d < m) { m = d; best = e; bk = k; bt = t; tx = qx; tz = qz; } } } if (!best) return null; const p = best.p, i = bk * 2, h = Math.atan2(p[i] - p[i - 2], p[i + 1] - p[i - 1]); return { e: best, s: best.c[bk - 1] + (best.c[bk] - best.c[bk - 1]) * bt, d: m, lat: (x - tx) * -Math.cos(h) + (z - tz) * Math.sin(h), h, x: tx, z: tz }; }
  /** how far outside the tarmac a point is; negative on the road. `not`: ignore this street */
  off(x, z, not) { let m = 60; const a0 = Math.floor((x - 12) / CELL), a1 = Math.floor((x + 12) / CELL), b0 = Math.floor((z - 12) / CELL), b1 = Math.floor((z + 12) / CELL); for (let a = a0; a <= a1; a++) for (let b = b0; b <= b1; b++) { const l = this.segs.get(ck(a, b)); if (!l) continue; for (let q = 0; q < l.length; q += 2) { const e = l[q]; if (e === not) continue; const p = e.p, i = l[q + 1] * 2, ax = p[i - 2], az = p[i - 1], ex = p[i] - ax, ez = p[i + 1] - az, t = clamp(((x - ax) * ex + (z - az) * ez) / (ex * ex + ez * ez || 1), 0, 1); m = Math.min(m, Math.hypot(x - ax - ex * t, z - az - ez * t) - e.w / 2); } } return m; }
  /** traffic light for the street e arriving at node n. s: 2 go, 1 amber, 0 stop */
  light(n, e, t) { if (!n.sig) return null; const ax = e.ax[this.nodes[e.a] === n ? 0 : 1]; return this.phase(n.sig.k, ax, t); }
  phase(k, ax, t) { const p = (t + k * 7.3 + (ax ? CYCLE / 2 : 0)) % CYCLE; return { s: p < 14 ? 2 : p < 16 ? 1 : 0, p }; }
  /** streets out of a node for a car: [edge, dir] */
  exits(n, from) { const o = []; for (const e of n.e) { if (!e.ok) continue; if (this.nodes[e.a] === n && (e !== from || e.a === e.b)) o.push([e, 1]); if (!e.one && this.nodes[e.b] === n && e !== from) o.push([e, -1]); } if (!o.length && from && !from.one) o.push([from, this.nodes[from.a] === n ? 1 : -1]); return o; }
  /** shortest way over the streets, one-way streets respected where possible: list of [x,z] */
  route(x, z, h, tx, tz) {
    const A = this.nearest(x, z, 160), B = this.nearest(tx, tz, 160); if (!A || !B) return [[x, z], [tx, tz]]; const N = this.nodes, wrong = 3.2; if (A.e === B.e && (!A.e.one || B.s >= A.s)) return [[A.x, A.z], ...this.cut(A.e, A.s, B.s), [B.x, B.z]];
    const st = ++this.stamp, G = this.G, S = this.S, P = this.P, heap = [], push = (f, n) => { let i = heap.length; heap.push([f, n]); while (i) { const p = i - 1 >> 1; if (heap[p][0] <= heap[i][0]) break; [heap[p], heap[i]] = [heap[i], heap[p]]; i = p; } }, pop = () => { const t = heap[0], l = heap.pop(); if (heap.length) { heap[0] = l; let i = 0; for (;;) { let c = i * 2 + 1; if (c >= heap.length) break; if (c + 1 < heap.length && heap[c + 1][0] < heap[c][0]) c++; if (heap[i][0] <= heap[c][0]) break; [heap[c], heap[i]] = [heap[i], heap[c]]; i = c; } } return t; };
    const hu = n => Math.hypot(N[n].x - tx, N[n].z - tz), seed = (n, g, tag) => { if (S[n] !== st || g < G[n]) { S[n] = st; G[n] = g; P[n] = tag; push(g + hu(n), n); } }, fw = Math.cos(wrapAngle(A.h - h)) >= 0; seed(A.e.b, (A.e.len - A.s) + (fw ? 0 : 70), -1); seed(A.e.a, A.s * (A.e.one ? wrong : 1) + (fw ? 70 : 0), -2);
    const endA = B.s, endB = (B.e.len - B.s) * (B.e.one ? wrong : 1); let best = 1e9, via = -1; const done = this.D ??= new Int32Array(N.length); while (heap.length) { const [f, n] = pop(); if (f >= best) break; if (done[n] === st) continue; done[n] = st; const g = G[n]; if (n === B.e.a && g + endA < best) { best = g + endA; via = n; } if (n === B.e.b && g + endB < best) { best = g + endB; via = n; } for (const e of N[n].e) { const f2 = e.a === n, m = f2 ? e.b : e.a; if (m === n) continue; const c = g + e.len * (e.one && !f2 ? wrong : 1) * (e.r >= 2 ? .85 : 1) + 4; if (S[m] !== st || c < G[m]) { S[m] = st; G[m] = c; P[m] = e.i * 2 + (f2 ? 0 : 1); push(c + hu(m) * .85, m); } } }
    if (via < 0) return [[x, z], [tx, tz]]; const back = [[[B.x, B.z]], via === B.e.a ? this.cut(B.e, 0, B.s) : this.cut(B.e, B.e.len, B.s)]; let n = via; for (let k = 0; k < 2000; k++) { back.push([[N[n].x, N[n].z]]); const t = P[n]; if (t < 0) { back.push(t === -1 ? this.cut(A.e, A.s, A.e.len) : this.cut(A.e, A.s, 0)); break; } const e = this.edges[t >> 1]; if (t & 1) { back.push(this.cut(e, e.len, 0)); n = e.b; } else { back.push(this.cut(e, 0, e.len)); n = e.a; } } back.push([[A.x, A.z]]); return back.reverse().flat();
  }
  /** the bends of a street strictly between two points on it */
  cut(e, s0, s1) { const o = []; if (s1 >= s0) { for (let k = 0; k < e.c.length; k++) if (e.c[k] > s0 + .5 && e.c[k] < s1 - .5) o.push([e.p[k * 2], e.p[k * 2 + 1]]); } else for (let k = e.c.length - 1; k >= 0; k--) if (e.c[k] < s0 - .5 && e.c[k] > s1 + .5) o.push([e.p[k * 2], e.p[k * 2 + 1]]); return o; }
  /** a free place on a street about r metres from p: [x, z, h], facing p */
  spot(p, r, busy = [], min = 1) { for (let k = 0; k < 90; k++) { const a = Math.random() * 6.283, q = this.nearest(p.x + Math.cos(a) * r, p.z + Math.sin(a) * r, 60, e => e.ok && e.r >= min && e.len > 24); if (!q) continue; const e = q.e, s = clamp(q.s, 9, e.len - 9), to = Math.cos(wrapAngle(Math.atan2(p.x - q.x, p.z - q.z) - q.h)) > 0 || e.one ? 1 : -1, m = this.at(e, to > 0 ? s : e.len - s, e.one ? 0 : e.w / 4, to), d = Math.hypot(m.x - p.x, m.z - p.z); if (d < r * .55 || d > r * 1.8 || busy.some(o => Math.hypot(o.x - m.x, o.z - m.z) < 9)) continue; return [m.x, m.z, m.h]; } const q = this.places[0]; return [q.x, q.z, q.h]; }
}
export const pathLen = w => { let d = 0; for (let i = 1; i < w.length; i++) d += Math.hypot(w[i][0] - w[i - 1][0], w[i][1] - w[i - 1][1]); return d; };
