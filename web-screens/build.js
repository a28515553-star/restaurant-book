// يجهّز صفحة الشاشات: node build.js <مجلد الإخراج>
// ينسخ صور وفيديوهات مجلدي 1 و 2 ويكتب playlist.json مرتبة حسب اسم الملف.
const fs = require('fs'), path = require('path'), crypto = require('crypto');

const IMAGE = /\.(jpe?g|png|webp|gif)$/i, VIDEO = /\.(mp4|webm)$/i;

function build(src, out) {
  const settings = JSON.parse(fs.readFileSync(path.join(src, 'settings.json'), 'utf8'));
  const playlist = { seconds: settings.seconds || 8, fit: settings.fit === 'cover' ? 'cover' : 'contain', screens: {} };
  fs.mkdirSync(out, { recursive: true });
  fs.copyFileSync(path.join(src, 'index.html'), path.join(out, 'index.html'));
  for (const id of ['1', '2']) {
    const dir = path.join(src, id);
    const files = fs.existsSync(dir) ? fs.readdirSync(dir).filter(f => !f.startsWith('.')) : [];
    files.sort((a, b) => a.localeCompare(b, 'en', { numeric: true }));
    fs.mkdirSync(path.join(out, id), { recursive: true });
    playlist.screens[id] = [];
    for (const f of files) {
      if (!IMAGE.test(f) && !VIDEO.test(f)) { console.warn(`تجاهلت ${id}/${f}: صيغة ما تدعمها الشاشة`); continue; }
      const data = fs.readFileSync(path.join(dir, f));
      fs.writeFileSync(path.join(out, id, f), data);
      // البصمة في الرابط تخلي الشاشة تجيب الصورة الجديدة لو تغيّرت بنفس الاسم
      const v = crypto.createHash('sha1').update(data).digest('hex').slice(0, 10);
      const item = { type: VIDEO.test(f) ? 'video' : 'image', src: `${id}/${encodeURIComponent(f)}?v=${v}` };
      const caption = (settings.captions || {})[`${id}/${f}`];
      if (caption) item.caption = caption;
      playlist.screens[id].push(item);
    }
  }
  fs.writeFileSync(path.join(out, 'playlist.json'), JSON.stringify(playlist));
  return playlist;
}

module.exports = { build };
if (require.main === module) {
  const p = build(__dirname, process.argv[2] || path.join(__dirname, '_out'));
  console.log(`الشاشة 1: ${p.screens['1'].length} ملف، الشاشة 2: ${p.screens['2'].length} ملف`);
}
