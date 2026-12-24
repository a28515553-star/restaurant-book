// يحوّل محتوى كل شاشة إلى فيديو واحد متكرر.
// السبب: شاشات webOS تشغّل شاشة التوقف بعد دقيقة على الصور، وما تشغّلها وقت فيديو ملء الشاشة.
const fs = require('fs'), path = require('path'), os = require('os'), crypto = require('crypto');
const { execFile } = require('child_process');
const run = (cmd, args) => new Promise((ok, no) => execFile(cmd, args, { timeout: 300000, maxBuffer: 1 << 26 },
  (e, out, err) => e ? no(new Error(`${path.basename(cmd)}: ${String(err).slice(-600) || e.message}`)) : ok(out)));

const FORMAT = 1;              // زيده إذا تغيّر شكل الفيديو، عشان ما يستخدم النسخة القديمة
const FADE = 0.8, FPS = 25;
const MIN_SECONDS = 300, MAX_BYTES = 40 * 1024 * 1024; // نكرر المحتوى القصير عشان ما يقطع كل ثواني
const FFMPEG = process.env.FFMPEG || 'ffmpeg', CHROME = process.env.CHROME || 'google-chrome';

const esc = s => String(s).replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));

function key(items, seconds, fit) {
  const data = items.map(i => [i.src, i.caption || null]);
  return crypto.createHash('sha1').update(JSON.stringify([FORMAT, seconds, fit, data])).digest('hex').slice(0, 12);
}

// الاسم والسعر كصورة شفافة: المتصفح يرسم العربي صح
async function captionImage(caption, file) {
  const font = f => 'file://' + path.join(__dirname, 'font', f);
  const html = `<!DOCTYPE html><html lang="ar" dir="rtl"><meta charset="utf-8"><style>
    @font-face { font-family: C; src: url("${font('cairo-arabic-900-normal.woff2')}"); unicode-range: U+0600-06FF; }
    @font-face { font-family: C; src: url("${font('cairo-latin-900-normal.woff2')}"); unicode-range: U+0000-00FF; }
    * { margin: 0; } html, body { background: transparent; }
    .cap { position: absolute; top: 0; left: 0; width: 1920px; height: 1080px; box-sizing: border-box; padding: 0 115px 70px; color: #fff; font-family: C;
      display: flex; flex-direction: column; justify-content: flex-end; align-items: flex-start;
      background: linear-gradient(to top, rgba(0,0,0,.85), rgba(0,0,0,0) 48%); }
    .name { font-size: 100px; line-height: 1.5; } .desc { font-size: 44px; line-height: 1.6; }
    .price { font-size: 76px; line-height: 1.6; padding: 0 44px; border-radius: 70px; background: #E39B2D; color: #0F2523; margin-top: 12px; }
  </style><div class="cap">${['name', 'desc', 'price'].filter(k => caption[k]).map(k => `<div class="${k}">${esc(caption[k])}</div>`).join('')}</div></html>`;
  fs.writeFileSync(file + '.html', html);
  await run(CHROME, ['--headless', '--no-sandbox', '--disable-gpu', '--hide-scrollbars', '--force-device-scale-factor=1', '--allow-file-access-from-files',
    '--default-background-color=00000000', '--user-data-dir=' + file + '.profile', '--window-size=1920,1300', '--virtual-time-budget=2000', '--screenshot=' + file, 'file://' + file + '.html']);
}

async function makeVideo(all, dir, out, seconds, fit) {
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'screen-')), at = (n, i) => path.join(tmp, `${n}${i}`);
  // الجوانب الفاضية تتعبى بلون الصورة نفسها مموّه، بدل الأسود
  const place = fit === 'cover' ? 'scale=1920:1080:force_original_aspect_ratio=increase,crop=1920:1080'
    : 'format=gbrp,split[x][y];[x]scale=64:36,boxblur=6:3,scale=1920:1080[bg];[y]scale=1920:1080:force_original_aspect_ratio=decrease[fg];[bg][fg]overlay=(W-w)/2:(H-h)/2:format=gbrp';
  let items = all;
  const source = i => path.join(dir, decodeURIComponent(items[i].src.split('?')[0]));
  const isVideo = i => items[i].type === 'video';
  try {
    // المتصفح ثقيل: واحد واحد
    // ملف خربان واحد ما يوقف الشاشة: نشيله ونكمل
    const good = await Promise.all(items.map((it, i) => run(FFMPEG, ['-v', 'error', '-y', '-i', source(i), '-frames:v', '1', at('check', i) + '.png']).then(() => true,
      () => { console.error(`::warning::تجاهلت ${it.src}: الملف خربان`); return false; })));
    items = all.filter((_, i) => good[i]);
    if (!items.length) throw new Error('كل الملفات خربانة');
    for (let i = 0; i < items.length; i++) if (items[i].caption) await captionImage(items[i].caption, at('cap', i) + '.png');
    const looks = i => {
      const cap = items[i].caption;
      return { inputs: cap ? ['-i', at('cap', i) + '.png'] : [], chain: `[0:v]${isVideo(i) ? `fps=${FPS},` : ''}${place},setsar=1[a];` + (cap ? '[1:v]crop=1920:1080:0:0[c];[a][c]overlay=0:0:format=gbrp' : '[a]null') };
    };
    // آخر لقطة من كل ملف، عشان يذوب في اللي بعده
    for (let i = 0; i < items.length; i++) {
      const { inputs, chain } = looks(i);
      await run(FFMPEG, ['-v', 'error', '-y', ...(isVideo(i) ? ['-sseof', '-1'] : []), '-i', source(i), ...inputs,
        '-filter_complex', chain + '[v]', '-map', '[v]', ...(isVideo(i) ? ['-update', '1'] : ['-frames:v', '1']), at('last', i) + '.png']);
    }
    for (let i = 0; i < items.length; i++) {
      // الصورة جاهزة من الخطوة السابقة مع نصها
      const { inputs, chain } = isVideo(i) ? looks(i) : { inputs: [], chain: '[0:v]null' }, prev = (i + items.length - 1) % items.length, n = inputs.length ? 2 : 1, fade = items.length > 1;
      await run(FFMPEG, ['-v', 'error', '-y', ...(isVideo(i) ? [] : ['-loop', '1', '-framerate', String(FPS), '-t', String(seconds)]), '-i', isVideo(i) ? source(i) : at('last', i) + '.png', ...inputs,
        ...(fade ? ['-loop', '1', '-framerate', String(FPS), '-t', String(FADE), '-i', at('last', prev) + '.png'] : []),
        '-filter_complex', chain + (fade ? `[b];[${n}:v]format=rgba,fade=t=out:st=0:d=${FADE}:alpha=1[p];[b][p]overlay=0:0:eof_action=pass:format=gbrp` : '') + ',scale=out_color_matrix=bt709:out_range=tv,format=yuv420p[v]',
        '-map', '[v]', '-an', '-c:v', 'libx264', '-preset', 'veryfast', '-crf', '22', '-maxrate', '8M', '-bufsize', '16M', '-colorspace', 'bt709', '-color_primaries', 'bt709', '-color_trc', 'bt709', '-color_range', 'tv', '-profile:v', 'high', '-level', '4.0',
        '-g', String(FPS * 10), '-video_track_timescale', '12800', at('part', i) + '.mp4']);
    }
    const list = names => { const f = at('list', '.txt'); fs.writeFileSync(f, names.map(p => `file '${p}'\n`).join('')); return f; };
    const once = at('once', '.mp4');
    await run(FFMPEG, ['-v', 'error', '-y', '-f', 'concat', '-safe', '0', '-i', list(items.map((_, i) => at('part', i) + '.mp4')), '-c', 'copy', once]);
    const frames = Number(/frame=\s*(\d+)\s*(?:fps|$)/.exec(await new Promise((ok, no) => execFile(FFMPEG, ['-i', once, '-map', '0:v', '-c', 'copy', '-f', 'null', '-'],
      (e, _, err) => e ? no(e) : ok(String(err).split('\r').pop()))))[1]);
    const times = Math.max(1, Math.min(Math.ceil(MIN_SECONDS * FPS / frames), Math.floor(MAX_BYTES / fs.statSync(once).size)));
    // مسار صوت صامت: بعض الشاشات ما تحسب الفيديو بدون صوت أنه شغّال
    await run(FFMPEG, ['-v', 'error', '-y', '-f', 'concat', '-safe', '0', '-i', list(Array(times).fill(once)), '-f', 'lavfi', '-i', 'anullsrc=r=48000:cl=stereo',
      '-map', '0:v', '-map', '1:a', '-c:v', 'copy', '-c:a', 'aac', '-b:a', '32k', '-t', String(times * frames / FPS), '-movflags', '+faststart', out]);
  } finally { fs.rmSync(tmp, { recursive: true, force: true }); }
}

// يضيف videos للقائمة. إذا فشل فيديو شاشة تظل تعرض الصور بدل ما يوقف النشر.
async function addVideos(playlist, out, live) {
  playlist.videos = {};
  fs.mkdirSync(path.join(out, 'v'), { recursive: true });
  await Promise.all(Object.entries(playlist.screens).map(async ([id, items]) => {
    if (!items.length) return;
    const name = `v/${id}-${key(items, playlist.seconds, playlist.fit)}.mp4`, file = path.join(out, name);
    try {
      const old = live && await fetch(live + name).catch(() => null);
      if (old && old.ok) fs.writeFileSync(file, Buffer.from(await old.arrayBuffer())); // ما تغيّر شي: نستخدم المنشور
      else await makeVideo(items, out, file, playlist.seconds, playlist.fit);
      playlist.videos[id] = name;
      console.log(`الشاشة ${id}: ${old && old.ok ? 'نفس الفيديو المنشور' : 'فيديو جديد'} ${(fs.statSync(file).size / 1e6).toFixed(1)} ميجا`);
    } catch (e) { console.error(`::error::فيديو الشاشة ${id} فشل، بتعرض الصور بدونه: ${e.message}`); }
  }));
}
module.exports = { addVideos };
