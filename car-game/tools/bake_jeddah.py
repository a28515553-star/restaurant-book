"""Turns Overture Maps extracts of Jeddah into assets/jeddah.json: streets as a graph, building footprints, coast, parks, places.
usage: python3 bake_jeddah.py <folder with segment/building/water/land_use .parquet> <out.json>"""
import sys, math, json, collections, heapq, hashlib
import pyarrow.parquet as pq, shapely, numpy as np
from shapely.geometry import LineString, Polygon, Point, box
from shapely.ops import unary_union, substring
from shapely import STRtree
D, OUT = sys.argv[1:3]
W, S, E, N = 39.140, 21.478, 39.200, 21.546
LON0, LAT0 = (W + E) / 2, (S + N) / 2; KX = 111320 * math.cos(math.radians(LAT0)); KZ = 110750
X = lambda p: ((p[0] - LON0) * KX, -(p[1] - LAT0) * KZ)   # x east, z south, metres
ll = lambda lon, lat: X((lon, lat))
HX, HZ = (E - W) / 2 * KX, (N - S) / 2 * KZ; AREA = box(-HX, -HZ, HX, HZ); BIG = box(-HX - 1500, -HZ - 1500, HX + 1500, HZ + 1500)
proj = lambda g: shapely.transform(g, lambda a: np.c_[(a[:, 0] - LON0) * KX, -(a[:, 1] - LAT0) * KZ])
inn = lambda b, m=0.0: b['xmin'] < E + m and b['xmax'] > W - m and b['ymin'] < N + m and b['ymax'] > S - m
rows = lambda f, m=0.0: [r for r in pq.read_table(f'{D}/{f}.parquet').to_pylist() if inn(r['bbox'], m)]
name = lambda r: ((r['names'] or {}).get('primary') or '').strip()
arab = lambda s: any('\u0600' <= c <= '\u06ff' for c in s)
FIX = {'طريق المدينة': 'طريق المدينة المنورة', 'طريق الملك عبد العزيز': 'طريق الملك عبدالعزيز', 'شارع فلسطين': 'طريق فلسطين', 'Al Hamra Street شارع الحمرا': 'شارع الحمرا', 'Amana st. شارع الامانة': 'شارع الأمانة', 'شارع حمد سليماني Hammad solimany street': 'شارع حمد سليماني', 'Dhahab Street': 'شارع الذهب', 'Zahab Street': 'شارع الذهب', 'حمزة شحاته': 'شارع حمزة شحاته', 'King Abdullah Roundabout': 'ميدان الملك عبدالله'}
# width by class: (one way, two way), rank
CL = {'motorway': (13, 22, 5), 'trunk': (13, 22, 5), 'primary': (11, 16.5, 4), 'secondary': (9, 14.5, 3), 'tertiary': (8, 12.5, 2), 'residential': (7, 8.6, 1), 'unclassified': (7, 8.6, 1), 'living_street': (6, 7.6, 1)}
# ---------- streets ----------
segs = []; cid = {}
for r in rows('segment'):
    if r['subtype'] != 'road' or r['class'] not in CL or not r['connectors']: continue
    if any('is_tunnel' in (f['values'] or []) for f in r['road_flags'] or []) and r['class'] == 'tertiary': pass
    L = proj(shapely.from_wkb(r['geometry'])); one = any(a['access_type'] == 'denied' and (a['when'] or {}).get('heading') == 'backward' for a in r['access_restrictions'] or [])
    wo, wt, rank = CL[r['class']]; link = r['subclass'] == 'link'; w = 6.6 if link else wo if one else wt; nm = name(r); nm = FIX.get(nm, nm); nm = nm if arab(nm) else ''
    segs.append((L, one, w, rank - (.5 if link else 0), nm))
# every crossing becomes a junction: the game's streets are all on one level
tree = STRtree([s[0] for s in segs]); lines = []
for i, (L, *a) in enumerate(segs):
    cut = {0.0, L.length}
    for j in tree.query(L):
        if j == i: continue
        q = L.intersection(segs[j][0])
        for g in getattr(q, 'geoms', [q]):
            if g.is_empty: continue
            for c in ([g.coords[0], g.coords[-1]] if g.geom_type == 'LineString' else [g.coords[0]]): cut.add(L.project(Point(c)))
    c = sorted(cut); k = [c[0]]
    for v in c[1:]:
        if v - k[-1] > .4: k.append(v)
    k[-1] = L.length
    for a0, a1 in zip(k, k[1:]):
        g = substring(L, a0, a1)
        if g.geom_type == 'LineString' and AREA.contains(g): lines.append((g, *a))
nodes = []; grid = collections.defaultdict(list)
def node(p):
    kx, kz = int(p[0] // 4), int(p[1] // 4)
    for a in range(-1, 2):
        for b in range(-1, 2):
            for n in grid[(kx + a, kz + b)]:
                if math.dist(nodes[n], p) < 1.2: return n
    nodes.append(tuple(p)); grid[(kx, kz)].append(len(nodes) - 1); return len(nodes) - 1
edges = []; seen = set()
for g, one, w, rank, nm in lines:
    p = list(g.coords); a, b = node(p[0]), node(p[-1])
    if a == b and g.length < 40: continue
    k = (min(a, b), max(a, b), round(g.length / 3))
    if k in seen: continue
    seen.add(k); p[0], p[-1] = nodes[a], nodes[b]; edges.append(dict(a=a, b=b, p=p, one=one, w=w, r=rank, n=nm))
def adj():
    A = collections.defaultdict(list)
    for i, e in enumerate(edges):
        if e: A[e['a']].append(i); A[e['b']].append(i)
    return A
# melt nodes that only join two like pieces, then drop the short stubs
for rnd in range(3):
    A = adj()
    for n in list(A):
        l = A[n]
        if len(l) != 2 or l[0] == l[1]: continue
        e, f = edges[l[0]], edges[l[1]]
        if not e or not f or e['one'] != f['one'] or e['w'] != f['w'] or e['n'] != f['n']: continue
        if e['b'] != n: 
            if e['one']: e, f, l = f, e, l[::-1]
            else: e = dict(e, a=e['b'], b=e['a'], p=e['p'][::-1])
        if f['a'] != n:
            if f['one']: continue
            f = dict(f, a=f['b'], b=f['a'], p=f['p'][::-1])
        if e['b'] != n or f['a'] != n or e['a'] == f['b']: continue
        m = dict(e, b=f['b'], p=e['p'] + f['p'][1:]); edges[l[0]] = m; edges[l[1]] = None
        for q in (f['b'],): A[q] = [l[0] if v == l[1] else v for v in A[q]]
        A[n] = []
    A = adj()
    for i, e in enumerate(edges):
        if e and e['r'] <= 1 and (len(A[e['a']]) == 1 or len(A[e['b']]) == 1) and LineString(e['p']).length < 22: edges[i] = None
edges = [e for e in edges if e]
for e in edges: e['g'] = LineString(e['p']).simplify(.5); e['p'] = list(e['g'].coords); e['len'] = e['g'].length
edges = [e for e in edges if e['len'] > 2]
# biggest part where every place can be reached from every other, obeying one-way streets
G = collections.defaultdict(list); R = collections.defaultdict(list)
for e in edges:
    G[e['a']].append(e['b']); R[e['b']].append(e['a'])
    if not e['one']: G[e['b']].append(e['a']); R[e['a']].append(e['b'])
def reach(g, s):
    o, st = {s}, [s]
    while st:
        for v in g[st.pop()]:
            if v not in o: o.add(v); st.append(v)
    return o
best = set()
for s in sorted(G, key=lambda n: -len(G[n]))[:12]:
    if s not in best: c = reach(G, s) & reach(R, s); best = max(best, c, key=len)
for e in edges: e['ok'] = e['a'] in best and e['b'] in best
und = collections.defaultdict(list)
for e in edges: und[e['a']].append(e['b']); und[e['b']].append(e['a'])
con = reach(und, next(iter(best))); edges = [e for e in edges if e['a'] in con]
used = sorted({n for e in edges for n in (e['a'], e['b'])}); ren = {n: i for i, n in enumerate(used)}; NP = [nodes[n] for n in used]
for e in edges: e['a'], e['b'] = ren[e['a']], ren[e['b']]
A = adj(); print('edges', len(edges), 'nodes', len(NP), 'drivable', sum(e['ok'] for e in edges), 'km', round(sum(e['len'] for e in edges) / 1000))
# signals: where two real streets cross. Close junctions (dual carriageways) share one clock
def ang(e, n): p = e['p'] if e['a'] == n else e['p'][::-1]; q = LineString(p).interpolate(min(14, e['len'])); return math.atan2(q.x - p[0][0], q.y - p[0][1])
sig = {}
for n in range(len(NP)):
    big = [i for i in A[n] if edges[i]['r'] >= 2]
    if len(A[n]) < 3 or len(big) < 3: continue
    an = [ang(edges[i], n) % math.pi for i in big]; d = max(abs(math.remainder(a - b, math.pi)) for a in an for b in an)
    if d > .9 and max(edges[i]['r'] for i in big) >= 3: sig[n] = None
cl = []; 
for n in sig:
    for c in cl:
        if any(math.dist(NP[n], NP[m]) < 48 for m in c): c.append(n); break
    else: cl.append([n])
for k, c in enumerate(cl):
    v = [(edges[i]['r'], ang(edges[i], n) % math.pi) for n in c for i in A[n] if edges[i]['len'] > 25] or [(1, 0)]; ref = max(v)[1]
    for n in c: sig[n] = (k, ref)
E2 = []
for e in edges:
    ax = [0, 0]
    for q, n in enumerate((e['a'], e['b'])):
        if n in sig: ax[q] = 1 if abs(math.remainder(ang(e, n) - sig[n][1], math.pi)) > .78 else 0
    e['ax'] = ax
# ---------- ground ----------
print('signals', len(sig), 'groups', len(cl)); corr = unary_union([e['g'].buffer(e['w'] / 2 + 5, 6) for e in edges]); hard = unary_union([e['g'].buffer(e['w'] / 2 + 2.6, 3) for e in edges])
sea = []
for r in rows('water', .02):
    g = shapely.from_wkb(r['geometry'])
    if g.geom_type in ('Polygon', 'MultiPolygon') and r['class'] in ('ocean', 'sea', 'water') : sea.append(proj(shapely.make_valid(g).intersection(box(W - .03, S - .03, E + .03, N + .03))))
sea = unary_union(sea).intersection(BIG); land = BIG.difference(sea).union(corr).buffer(0); land = unary_union([g for g in getattr(land, 'geoms', [land]) if g.area > 400]).simplify(1.2); print('land km2', land.intersection(AREA).area / 1e6)
R10 = lambda v: int(round(v * 10)); T = 256
def poly(g): # flat delta-coded ring
    out = []; px = pz = 0
    for x, z in list(g.coords)[:-1]: x, z = R10(x), R10(z); out += [x - px, z - pz]; px, pz = x, z
    return out
def tris(g):
    o = []
    for t in shapely.constrained_delaunay_triangles(g).geoms:
        c = list(t.exterior.coords)[:3]
        if t.area < .3: continue  # slivers
        if (c[1][0] - c[0][0]) * (c[2][1] - c[0][1]) - (c[1][1] - c[0][1]) * (c[2][0] - c[0][0]) > 0: c = c[::-1]
        for x, z in c: o += [R10(x), R10(z)]
    return o
tiles = {}
for i in range(math.floor((-HX - 1500) / T), math.ceil((HX + 1500) / T)):
    for j in range(math.floor((-HZ - 1500) / T), math.ceil((HZ + 1500) / T)):
        b = box(i * T, j * T, i * T + T, j * T + T); g = land.intersection(b)
        if g.area < 1: continue
        tiles[f'{i},{j}'] = 1 if g.area > T * T - 1 else tris(unary_union([q for q in getattr(g, 'geoms', [g]) if q.geom_type == 'Polygon']))
coast = []
for g in getattr(land, 'geoms', [land]):
    for r in [g.exterior, *g.interiors]:
        c = list(r.coords); run = []
        for p, q in zip(c, c[1:]):
            m = Point((p[0] + q[0]) / 2, (p[1] + q[1]) / 2)
            if BIG.boundary.distance(m) < 2:
                if len(run) > 1: coast.append(run)
                run = []; continue
            run = run or [p]; run.append(q)
        if len(run) > 1: coast.append(run)
line = lambda c: poly(LineString([*c, c[0]]))
# ---------- parks ----------
parks = []
for r in rows('land_use'):
    if r['subtype'] in ('park', 'managed', 'horticulture', 'recreation') and r['class'] in ('park', 'grass', 'garden', 'playground', 'pitch', 'meadow'):
        g = proj(shapely.from_wkb(r['geometry']))
        if g.geom_type not in ('Polygon', 'MultiPolygon'): continue
        g = shapely.make_valid(g).intersection(AREA).intersection(land).difference(hard.buffer(-1.4)).simplify(.8)
        for q in getattr(g, 'geoms', [g]):
            if q.geom_type == 'Polygon' and q.area > 150: parks.append(q)
parks = [q for g in [unary_union(parks)] for q in getattr(g, 'geoms', [g]) if q.geom_type == 'Polygon']
# ---------- buildings ----------
rt = STRtree([e['g'] for e in edges]); B = []; F = []
balad = Polygon([ll(*p) for p in [(39.1835, 21.4895), (39.1925, 21.4895), (39.1935, 21.4815), (39.1845, 21.4805)]])
raw = [(proj(shapely.from_wkb(r['geometry'])), r) for r in rows('building')]
raw = sorted([(q, r) for g, r in raw for q in [max(getattr(g, 'geoms', [g]), key=lambda a: a.area)]], key=lambda t: -t[0].area)
prev = STRtree([q for q, _ in raw]); dropped = 0
isM = lambda r: any('mosque' in str(v).lower() for v in [r.get('categories'), r.get('basic_category'), r.get('taxonomy')]) or name(r).startswith(('مسجد', 'جامع')); mosque = set()
for r in rows('place'):
    if not isM(r): continue
    p = proj(shapely.from_wkb(r['geometry'])); c = [(raw[j][0].distance(p), j) for j in prev.query(p.buffer(30)) if 120 < raw[j][0].area < 5000]
    if c and min(c)[0] < 22: mosque.add(min(c)[1])
print('mosque places', len(mosque))
for i, (g, r) in enumerate(raw):
    if g.area < 28 or not AREA.contains(g.centroid): continue
    if any(j < i and raw[j][0].intersection(g).area > .3 * g.area for j in prev.query(g)): continue
    q = g.difference(hard)
    if q.is_empty or q.area < .45 * g.area or q.area < 25: dropped += 1; continue
    q = max(getattr(q, 'geoms', [q]), key=lambda a: a.area); q = Polygon(shapely.orient_polygons(q).exterior).simplify(1.1)
    if q.area < 25 or not q.is_valid or len(q.exterior.coords) < 4: continue
    h = int(hashlib.md5(f'{g.centroid.x:.0f},{g.centroid.y:.0f}'.encode()).hexdigest()[:8], 16) / 2**32; a = q.area; near = [(edges[k]['g'].distance(q) - edges[k]['w'] / 2, edges[k]['r']) for k in rt.query(q.buffer(30))]; rank = max([k for d, k in near if d < 16] or [0]); cls = r['class'] or ''; nm = name(r)
    mos = cls == 'mosque' or 'مسجد' in nm or i in mosque
    if mos: fl = 2
    elif r['num_floors']: fl = r['num_floors']
    elif a < 70: fl = 1
    elif q.intersects(balad): fl = 2 + int(h * 4)
    elif a > 4500: fl = 2 + int(h * 3)
    elif a > 1500: fl = 3 + int(h * 4) + (3 if rank >= 3 and h > .6 else 0)
    elif rank >= 3: fl = 4 + int(h * h * 9)
    elif rank == 2: fl = 3 + int(h * 4)
    else: fl = 2 + int(h * 3.6)
    if (cls in ('hotel', 'office') or 'فندق' in nm or 'برج' in nm or 'Tower' in nm or 'Hyatt' in nm or 'Holiday' in nm or 'Ramada' in nm) and not r['num_floors']: fl = max(fl, 9 + int(h * 9))
    if r['height'] and r['height'] > 100: continue  # the flagpole: built by hand
    kind = 1 if mos else 2 if q.intersects(balad) else 3 if (fl >= 9 or a > 1500 or cls in ('office', 'commercial', 'hotel')) else 0
    B.append((q, fl, kind)); F.append(nm)
print('buildings', len(B), 'dropped', dropped, 'mosques', sum(b[2] == 1 for b in B)); bt = STRtree([b[0] for b in B])
# ---------- places passengers ask for ----------
PL = [('نافورة الملك فهد', 39.1535, 21.5185), ('كورنيش الحمراء', 39.1512, 21.5245), ('بارك حياة', 39.1546, 21.5137), ('سوق البلد', 39.1867, 21.4836), ('باب مكة', 39.1927, 21.4853), ('باب جديد', 39.1863, 21.4893), ('بيت الشربتلي', 39.1871, 21.4891), ('مسجد الجفالي', 39.1856, 21.4926), ('قشلة جدة', 39.1886, 21.4908), ('تيم لاب', 39.1832, 21.4948), ('ميدان الملك عبدالله', 39.1690, 21.5075), ('أمانة جدة', 39.1677, 21.5005), ('هوليداي إن الكورنيش', 39.1662, 21.5062), ('المركز الطبي الدولي', 39.1747, 21.5137), ('مستشفى الدكتور بخش', 39.1911, 21.5204), ('مسجد الملك سعود', 39.1825, 21.5219), ('هيفاء مول', 39.1774, 21.5274), ('الجمجوم سنتر', 39.1564, 21.5214), ('فندق موفنبيك', 39.1793, 21.5351), ('مستشفى الملك فهد', 39.1660, 21.5425), ('أويسس مول', 39.1945, 21.5120), ('برج حائل', 39.1756, 21.5096), ('كورنيش سنتر', 39.1824, 21.4855), ('بحيرة الأربعين', 39.1836, 21.4899), ('ميدان الأمير عبدالمجيد', 39.1587, 21.5293), ('مستشفى العبير', 39.1874, 21.5036)]
okE = [e for e in edges if e['ok'] and e['len'] > 34]; ot = STRtree([e['g'] for e in okE]); P = []; idx = {id(e): i for i, e in enumerate(edges)}
for nm, lon, lat in PL:
    if not lon: continue
    c = Point(ll(lon, lat)); cand = []
    for k in ot.query(c.buffer(320)):
        e = okE[k]; s = min(max(e['g'].project(c), 16), e['len'] - 16); d = e['g'].interpolate(s).distance(c); cand.append((d + (25 if e['r'] < 1 else 0), k, s))
    if not cand: print('no road for', nm); continue
    _, k, s = min(cand); e = okE[k]; P.append([nm, idx[id(e)], R10(s)]) ; print(nm, round(_), e['n'] or e['r'], end=' ; ')
print()
names = ['']; ni = {'': 0}
for e in edges:
    if e['n'] not in ni: ni[e['n']] = len(names); names.append(e['n'])
out = dict(half=[round(HX, 1), round(HZ, 1)], tile=T, names=names, nodes=[v for p in NP for v in (R10(p[0]), R10(p[1]))], sig=[[n, k, round(r, 3)] for n, (k, r) in sig.items()],
    edges=[[e['a'], e['b'], R10(e['w']), int(e['r'] * 2), (1 if e['one'] else 0) | (2 if e['ok'] else 0) | e['ax'][0] << 2 | e['ax'][1] << 3, ni[e['n']], line(e['p'][1:-1]) if len(e['p']) > 2 else []] for e in edges],
    land=tiles, coast=[line(c) for c in coast], parks=[[poly(q.exterior), tris(q)] for q in parks], b=[[fl, k, *poly(q.exterior)] for q, fl, k in B], places=P,
    marks={k: [R10(v) for v in ll(*p)] for k, p in {'fountain': (39.14505, 21.51575), 'flag': (39.1697, 21.50785)}.items()})
json.dump(out, open(OUT, 'w'), ensure_ascii=False, separators=(',', ':')); print({k: len(json.dumps(v)) // 1024 for k, v in out.items()})
