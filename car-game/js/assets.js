import * as T from '../vendor/three.bundle.js';
export const CAR_IDS = ['compact_hatch', 'taxi', 'midsize_sedan', 'police_sedan', 'family_hatch', 'fastback_sedan', 'turbo_hatch', 'v8_coupe', 'compact_suv', 'large_suv', 'midsize_pickup', 'cargo_van', 'city_bus', 'classic_six_sedan', 'sport_bike', 'cruiser', 'delivery_bike'];
export const FACADES = ['plaster', 'brick', 'stone', 'glass', 'office', 'modern'];
export const AIR_IDS = ['turbine_helicopter', 'attack_helicopter', 'light_attack_turboprop', 'light_jet'];
const HI = new Set(['taxi', 'midsize_sedan', 'police_sedan', 'fastback_sedan', 'turbo_hatch', 'v8_coupe', 'large_suv', 'midsize_pickup', 'classic_six_sedan', 'sport_bike', 'cruiser', 'delivery_bike']);
const A = { tex: {}, air: {}, cars: {}, people: {}, trees: {}, env: {} };
export default A;

export async function load(renderer, onProgress, half = false) {
  const gltf = new T.GLTFLoader().setMeshoptDecoder(T.MeshoptDecoder), tl = new T.TextureLoader(), exr = new T.EXRLoader();
  const aniso = Math.min(half ? 2 : 8, renderer.capabilities.getMaxAnisotropy());
  const jobs = [], add = (u, f) => jobs.push([u, f]);
  const tex = (key, url, srgb, wrap = true) => add(url, async () => {
    const t = await tl.loadAsync('assets/tex/' + url); if (half && t.image.width > 512) { const c = document.createElement('canvas'), k = 512 / t.image.width; c.width = 512; c.height = Math.round(t.image.height * k); c.getContext('2d').drawImage(t.image, 0, 0, 512, c.height); t.image = c; } if (srgb) t.colorSpace = T.SRGBColorSpace;
    if (wrap) t.wrapS = t.wrapT = T.RepeatWrapping; t.anisotropy = aniso; A.tex[key] = t;
  });
  for (const n of [...FACADES, 'shops', 'asphalt', 'paver']) { tex(n + '_c', n + '_c.webp', true); tex(n + '_n', n + '_n.webp'); tex(n + '_o', n + '_o.webp'); }
  tex('roof_c', 'roof_c.webp', true); tex('grass', 'grass.webp', true); tex('bark', 'bark.webp', true); tex('water_n', 'water_n.webp'); tex('worn', 'worn.webp', true); tex('wear', 'wear.webp'); tex('wear_n', 'wear_n.webp'); tex('rust_c', 'rust_c.webp', true);
  for (const n of ['palm', 'leaf_ash']) tex(n, n + '.webp', true, false);
  for (const id of CAR_IDS) add(id, async () => { A.cars[id] = { lo: parts(await gltf.loadAsync(`assets/cars/${id}_lo.glb`)) }; });
  for (const n of ['male', 'female']) add(n, async () => { A.people[n] = await gltf.loadAsync(`assets/people/${n}.glb`); });
  for (const n of ['ash']) add(n, async () => { A.trees[n] = parts(await gltf.loadAsync(`assets/trees/${n}.glb`)); });
  for (const n of ['city', 'sunset', 'night']) add(n, async () => { const t = await exr.loadAsync(`assets/tex/env_${n}.exr`); t.mapping = T.EquirectangularReflectionMapping; A.env[n] = t; });
  for (const id of AIR_IDS) add(id, async () => { A.air[id] = parts(await gltf.loadAsync(`assets/air/${id}.glb`)); });
  add('airmeta', async () => { A.airmeta = await (await fetch('assets/air/air.json')).json(); }); add('map', async () => { A.map = await (await fetch('assets/jeddah.json')).json(); });
  add('meta', async () => { A.meta = await (await fetch('assets/cars/cars.json')).json(); });
  // strict hosts block fetch() of blob: URLs, which the ImageBitmap path needs; plain <img> decoding is always allowed
  const bitmap = self.createImageBitmap; self.createImageBitmap = undefined;
  let done = 0;
  await Promise.all(jobs.map(async ([u, f]) => { try { await f(); } catch (e) { throw new Error('تعذر تحميل ' + u + ': ' + e.message); } onProgress(++done / jobs.length); }));
  self.createImageBitmap = bitmap;
  const pm = new T.PMREMGenerator(renderer); for (const n in A.env) { const t = pm.fromEquirectangular(A.env[n]).texture; A.env[n].dispose(); A.env[n] = t; } pm.dispose();
  A.gltf = gltf; return A;
}
/** full-detail body of the player's car, loaded when it is first picked */
export async function loadHi(id) { const c = A.cars[id]; if (!HI.has(id)) return c.lo; return c.hi ??= parts(await A.gltf.loadAsync(`assets/cars/${id}_hi.glb`)); }

/** name -> geometry in plain float attributes, node transforms applied */
function parts(g) {
  const out = {}; g.scene.updateMatrixWorld(true);
  g.scene.traverse(o => {
    if (!o.isMesh) return; const s = o.geometry, d = new T.BufferGeometry();
    for (const n of ['position', 'normal', 'color', 'uv']) {
      const a = s.attributes[n]; if (!a) continue; const k = n === 'uv' ? 2 : 3, f = new Float32Array(a.count * k);
      for (let i = 0; i < a.count; i++) for (let c = 0; c < k; c++) f[i * k + c] = a.getComponent(i, c);
      d.setAttribute(n, new T.BufferAttribute(f, k));
    }
    if (s.index) d.setIndex(s.index); d.applyMatrix4(o.matrixWorld);
    let key = o.name && !/^mesh/i.test(o.name) ? o.name : o.material.name; if (out[key]) key = o.parent.name || key + '_2'; out[key] = d;
  });
  return out;
}
