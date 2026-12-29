"""Adds petrol stations (Overture places) to assets/jeddah.json. Run after bake_jeddah.py.
usage: python3 bake_places.py <folder with place.parquet> <jeddah.json>"""
import sys, math, json, pyarrow.parquet as pq, shapely
D, OUT = sys.argv[1:3]
W, S, E, N = 39.140, 21.478, 39.200, 21.546
KX = 111320 * math.cos(math.radians((S + N) / 2)); KZ = 110750
fuel = []
for r in sorted(pq.read_table(f'{D}/place.parquet').to_pylist(), key=lambda r: -(r['confidence'] or 0)):
    p = shapely.from_wkb(r['geometry'])
    if r.get('basic_category') not in ('gas_station', 'fueling_station') or not (W < p.x < E and S < p.y < N) or (r['confidence'] or 0) < .5: continue
    x, z = (p.x - (W + E) / 2) * KX, -(p.y - (S + N) / 2) * KZ
    if all(math.dist((x, z), q) > 160 for q in fuel): fuel.append((x, z))
d = json.load(open(OUT)); d['fuel'] = [[round(x * 10), round(z * 10)] for x, z in fuel]
json.dump(d, open(OUT, 'w'), ensure_ascii=False, separators=(',', ':')); print(len(fuel))
