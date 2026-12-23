const assert = require('assert'), fs = require('fs'), os = require('os'), path = require('path');
const { build } = require('./build.js');
const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'screens-')), src = path.join(tmp, 'src'), out = path.join(tmp, 'out');
fs.mkdirSync(path.join(src, '1'), { recursive: true });
fs.copyFileSync(path.join(__dirname, 'index.html'), path.join(src, 'index.html'));
fs.writeFileSync(path.join(src, 'settings.json'), JSON.stringify({ captions: { '1/2.jpg': { name: 'فول', price: '5' } } }));
for (const f of ['10.jpg', '2.jpg', 'عرض 1.mp4', 'x.heic', '.gitkeep']) fs.writeFileSync(path.join(src, '1', f), f);
const p = build(src, out);
assert.deepStrictEqual(p.screens['1'].map(i => decodeURIComponent(i.src.split('?')[0])), ['1/2.jpg', '1/10.jpg', '1/عرض 1.mp4']);
assert.strictEqual(p.screens['1'][2].type, 'video');
assert.strictEqual(p.screens['1'][0].caption.price, '5');
assert.deepStrictEqual(p.screens['2'], []);
assert.ok(fs.existsSync(path.join(out, '1', 'عرض 1.mp4')));
build(__dirname, path.join(tmp, 'real')); // المحتوى الحقيقي والإعدادات سليمة
fs.rmSync(tmp, { recursive: true });
console.log('web-screens: ok');
