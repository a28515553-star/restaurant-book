// Procedural instancing. Whatever repeats in the city — palms, lamp posts, benches, balconies, rooftop tanks, parked cars far off — is
// one shape on the card, and every copy is a matrix. Tiles hand over their lists once; each frame only the tiles in view are drawn.
import * as T from '../vendor/three.bundle.js';
const c0 = new T.Color();
/** a growing list of placements */
export class Spots {
  constructor() { this.m = []; this.c = []; }
  add(x, y, z, h, sx = 1, sy = 1, sz = 1, col) { const s = Math.sin(h), k = Math.cos(h); this.m.push(k * sx, 0, -s * sx, 0, 0, sy, 0, 0, s * sz, 0, k * sz, 0, x, y, z, 1); if (col) this.c.push(col[0], col[1], col[2]); }
}
export class Props {
  constructor(root) { this.root = root; this.kinds = {}; this.tiles = new Map(); this.sph = new T.Sphere(new T.Vector3(), 215); this.count = 0; }
  /** layers: [{ parts: [[geometry, material]], from, to, cast, lit, order }]; distances in metres from the player's tile */
  kind(name, cap, layers, colour) {
    this.kinds[name] = layers.map(o => ({ ...o, cap, sig: -1, n: 0, mesh: o.parts.map(([g, m]) => { const x = new T.InstancedMesh(g, m, cap); x.instanceMatrix.setUsage(T.DynamicDrawUsage); if (colour) { x.instanceColor = new T.InstancedBufferAttribute(new Float32Array(cap * 3), 3); x.instanceColor.setUsage(T.DynamicDrawUsage); } x.count = 0; x.visible = false; x.frustumCulled = false; x.castShadow = !!o.cast; x.userData.cast = !!o.cast; x.receiveShadow = o.recv !== false; x.renderOrder = o.order || 0; x.matrixAutoUpdate = false; if (o.mirror !== false) { x.layers.enable(1); if (/^(palm|lamp)$/.test(name)) x.layers.enable(2); } this.root.add(x); return x; }) }));
  }
  put(t, name, s) { if (!s.m.length) return; let e = this.tiles.get(t.k); if (!e) this.tiles.set(t.k, e = { t, k: {} , id: this.id = (this.id || 0) + 1 }); e.k[name] = { m: new Float32Array(s.m), c: s.c.length ? new Float32Array(s.c) : null, n: s.m.length / 16 }; }
  drop(k) { this.tiles.delete(k); }
  update(fr, TT, show, lit, scale = 1) {
    this.count = 0; const near = this.near ??= []; near.length = 0; if (show) for (const e of this.tiles.values()) { const S = this.sph; S.center.set((e.t.i + .5) * TT, 12, (e.t.j + .5) * TT); if (e.t.d < 90 || fr.intersectsSphere(S)) near.push(e); } near.sort((a, b) => a.t.d - b.t.d);
    for (const name in this.kinds) for (const L of this.kinds[name]) {
      let sig = 0, n = 0; const on = show && (!L.lit || lit), from = (L.from || 0) * scale, to = L.to * scale; if (on) for (const e of near) { const s = e.k[name]; if (s && e.t.d >= from && e.t.d < to) { sig = (sig * 31 + e.id * 7 + 1) % 2147483647; n += s.n; } }
      n = Math.min(n, L.cap); this.count += n; if (sig !== L.sig) { L.sig = sig; let k = 0; if (on) for (const e of near) { const s = e.k[name]; if (!s || e.t.d < from || e.t.d >= to || k >= L.cap) continue; const q = Math.min(s.n, L.cap - k); for (const x of L.mesh) { x.instanceMatrix.array.set(q < s.n ? s.m.subarray(0, q * 16) : s.m, k * 16); if (s.c && x.instanceColor) x.instanceColor.array.set(q < s.n ? s.c.subarray(0, q * 3) : s.c, k * 3); } k += q; } if (k) for (const x of L.mesh) for (const a of [x.instanceMatrix, x.instanceColor]) if (a) { a.clearUpdateRanges(); a.addUpdateRange(0, k * a.itemSize); a.needsUpdate = true; } L.n = k; }
      for (const x of L.mesh) { x.count = L.n; x.visible = L.n > 0; }
    }
  }
}
/** geometry with plain float colours out of a Buf */
export function shape(b) { const g = new T.BufferGeometry(); g.setAttribute('position', new T.Float32BufferAttribute(b.p, 3)); g.setAttribute('normal', new T.Float32BufferAttribute(b.n, 3)); g.setAttribute('uv', new T.Float32BufferAttribute(b.u, 2)); g.setAttribute('color', new T.Float32BufferAttribute(b.c, 3)); g.setIndex(b.i); return g; }
