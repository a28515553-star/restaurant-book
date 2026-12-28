// City grid: N x N blocks, streets on the lines between them. Metres everywhere, y up, driving on the right.
export const N = 6, P = 100, ROAD = 20, HALF = ROAD / 2, SW = 4.6;
export const SIZE = N * P, EDGE = SIZE / 2;
export const LANES = [2.0, 5.3], PARK = 8.75, STOP = 16.5, CROSS = [11, 15];
export const nodeX = i => i * P - EDGE;
export const DIRS = [[0, -1], [1, 0], [0, 1], [-1, 0]]; // N E S W; +1 is a right turn
export const CURB = .15;

export function mulberry(a) { return () => { a |= 0; a = a + 0x6D2B79F5 | 0; let t = Math.imul(a ^ a >>> 15, 1 | a); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; }; }
export const clamp = (v, a, b) => v < a ? a : v > b ? b : v;
export const lerp = (a, b, t) => a + (b - a) * t;
export const wrapAngle = a => Math.atan2(Math.sin(a), Math.cos(a));

// Traffic lights: two phases, neighbouring junctions are offset.
const CYCLE = 34;
export function signal(i, j, axis, t) { // axis 0: north-south traffic, 1: east-west
  const p = (t + ((i + j) % 2) * 8 + (axis ? CYCLE / 2 : 0)) % CYCLE;
  return { s: p < 14 ? 2 : p < 16 ? 1 : 0, p };
}

export const SPECIAL = { '1,1': 'park', '4,2': 'mosque', '2,4': 'square', '3,1': 'tower' };
export const PLACES = [ // places passengers ask for; block + side of the street (0 N, 1 E, 2 S, 3 W)
  ['حديقة الياسمين', 1, 1, 2], ['مسجد النور', 4, 2, 3], ['ميدان الساعة', 2, 4, 0], ['برج المدينة', 3, 1, 2], ['الكورنيش', 5, 3, 1],
  ['سوق الذهب', 0, 3, 1], ['حي النخيل', 0, 0, 2], ['المستشفى العام', 5, 5, 0], ['محطة القطار', 0, 5, 1], ['شارع المطاعم', 3, 3, 3],
  ['جامعة المدينة', 2, 0, 2], ['فندق المرسى', 5, 0, 1], ['حي الورود', 4, 5, 0], ['المركز التجاري', 2, 2, 2], ['المكتبة العامة', 1, 3, 1]
];
