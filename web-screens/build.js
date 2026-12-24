// يجهّز صفحة الشاشات: node build.js <مجلد الإخراج> [رابط الموقع المنشور]
// ينسخ صور وفيديوهات مجلدي 1 و 2 ويكتب playlist.json بترتيب settings.order، والباقي حسب اسم الملف.
const fs = require('fs'), path = require('path'), crypto = require('crypto');

const IMAGE = /\.(jpe?g|png|webp|gif)$/i, VIDEO = /\.(mp4|webm)$/i;

function build(src, out) {
  const settings = JSON.parse(fs.readFileSync(path.join(src, 'settings.json'), 'utf8'));
  const playlist = { seconds: settings.seconds || 8, fit: settings.fit === 'cover' ? 'cover' : 'contain', screens: {} };
  fs.mkdirSync(out, { recursive: true });
  fs.copyFileSync(path.join(src, 'index.html'), path.join(out, 'index.html'));
  fs.cpSync(path.join(src, 'control'), path.join(out, 'control'), { recursive: true });
  // صفحة التحكم تعرف منه أن نشرتها وصلت
  fs.writeFileSync(path.join(out, 'version.json'), JSON.stringify({ published: settings.published || 0 }));
  for (const id of ['1', '2']) {
    const dir = path.join(src, id);
    const files = fs.existsSync(dir) ? fs.readdirSync(dir).filter(f => !f.startsWith('.')) : [];
    const order = (settings.order || {})[id] || [], rank = f => order.includes(f) ? order.indexOf(f) : order.length;
    files.sort((a, b) => rank(a) - rank(b) || a.localeCompare(b, 'en', { numeric: true }));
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
  save(playlist, out);
  return playlist;
}

function save(playlist, out) { fs.writeFileSync(path.join(out, 'playlist.json'), JSON.stringify(playlist)); }

module.exports = { build, save };
if (require.main === module) (async () => {
  const out = process.argv[2] || path.join(__dirname, '_out'), p = build(__dirname, out);
  await require('./video.js').addVideos(p, out, process.argv[3]);
  save(p, out);
  console.log(`الشاشة 1: ${p.screens['1'].length} ملف، الشاشة 2: ${p.screens['2'].length} ملف`);
})();
