// Real data from this Mac (which syncs with the iPhone through iCloud) and from Google Cloud.
//   Apple Reminders  → dev/mac/eventkit (EventKit, instant)
//   Apple Calendar   → EventKit if allowed, else Calendar.app via JXA (slow, cached)
//   steady.          → Firestore REST with the gcloud owner token (read-only)
//   Map              → dev/mac/mapsnap (Apple Maps snapshot, dark)
import { execFile } from 'node:child_process';
import path from 'node:path';
import fs from 'node:fs';
import { fileURLToPath } from 'node:url';
const DIR = path.dirname(fileURLToPath(import.meta.url));
const run = (cmd, args, timeout = 30000) => new Promise((res, rej) =>
  execFile(cmd, args, { timeout, maxBuffer: 8 << 20 }, (e, out, err) => (e ? rej(new Error((err || e.message).toString().slice(0, 200))) : res(out.toString()))));

// ---------------------------------------------------------------- Reminders
export async function reminders() {
  const j = JSON.parse(await run(path.join(DIR, 'mac/eventkit'), ['reminders']));
  if (!Array.isArray(j)) throw new Error('reminders: no access');
  return j;
}
export async function addReminder(title, list) {
  return JSON.parse(await run(path.join(DIR, 'mac/eventkit'), ['add', String(title).slice(0, 300), String(list || '')]));
}
export async function deleteReminder(id) {
  return JSON.parse(await run(path.join(DIR, 'mac/eventkit'), ['delete', String(id)]));
}
export async function completeReminder(id) {
  return JSON.parse(await run(path.join(DIR, 'mac/eventkit'), ['complete', id]));
}

// ---------------------------------------------------------------- Calendar
const JXA_EVENTS = `
const C = Application("Calendar"); const now = new Date(); const s = new Date(now); s.setHours(0,0,0,0);
const e = new Date(s.getTime() + 2*864e5); const skip = ["Birthdays","Siri Suggestions","Scheduled Reminders"];
let out = [];
C.calendars().forEach(c => { const n = c.name(); if (skip.indexOf(n) >= 0) return;
  try { c.events.whose({_and:[{startDate:{_greaterThan:new Date(s.getTime()-864e5)}},{startDate:{_lessThan:e}}]})().forEach(ev => {
    const st = ev.startDate(), en = ev.endDate(); if (en < s) return;
    let loc = ""; try { loc = ev.location() || ""; } catch (x) {}
    let desc = ""; try { desc = ev.description() || ""; } catch (x) {}
    out.push({ id: ev.uid(), title: ev.summary() || "(No title)", allDay: ev.alldayEvent(), start: st.toISOString(), end: en.toISOString(), location: loc, notes: desc, calendar: n });
  }); } catch (x) {} });
JSON.stringify(out);`;
const MEET = /(https:\/\/(meet\.google\.com|[\w.-]*zoom\.us|teams\.microsoft\.com)\/[^\s"<>]+)/;
let calCache = { at: 0, events: null, running: false };
// The same event often sits in two calendars (e.g. iCloud + Google): keep one.
const dedupe = list => list.filter((e, i, a) => a.findIndex(x => x.title === e.title && x.start === e.start) === i);
export async function events() {
  try {
    const j = JSON.parse(await run(path.join(DIR, 'mac/eventkit'), ['events'], 10000));
    if (Array.isArray(j)) return dedupe(j);
  } catch {}
  // EventKit calendar access not granted: fall back to Calendar.app, refreshed in the background.
  if (!calCache.running && Date.now() - calCache.at > 5 * 60e3) {
    calCache.running = true;
    run('osascript', ['-l', 'JavaScript', '-e', JXA_EVENTS], 240000).then(out => {
      calCache.events = JSON.parse(out).map(e => {
        const link = ((e.notes + ' ' + e.location).match(MEET) || [])[1] || null;
        return { id: e.id, title: e.title, allDay: e.allDay, start: e.start, end: e.end, location: e.location && !link ? e.location : null, meetUrl: link, calendar: e.calendar };
      });
      calCache.at = Date.now();
    }).catch(() => { calCache.at = Date.now() - 4 * 60e3; }).finally(() => { calCache.running = false; });
  }
  if (!calCache.events) throw new Error('calendar loading');
  return dedupe(calCache.events);
}

// ---------------------------------------------------------------- steady. (Firestore, read-only)
let tok = { v: null, at: 0 }, uid = null;
async function token() {
  if (!tok.v || Date.now() - tok.at > 40 * 60e3) tok = { v: (await run('gcloud', ['auth', 'print-access-token'])).trim(), at: Date.now() };
  return tok.v;
}
async function api(url, body) {
  const r = await fetch(url, { method: body ? 'POST' : 'GET', headers: { authorization: `Bearer ${await token()}`, 'x-goog-user-project': STEADY, 'content-type': 'application/json' }, body: body ? JSON.stringify(body) : undefined, signal: AbortSignal.timeout(10000) });
  if (!r.ok) throw new Error(`steady ${r.status}`);
  return r.json();
}
// Firestore typed values → plain JS
const val = v => v == null ? null : 'stringValue' in v ? v.stringValue : 'integerValue' in v ? Number(v.integerValue) : 'doubleValue' in v ? v.doubleValue
  : 'booleanValue' in v ? v.booleanValue : 'nullValue' in v ? null : 'timestampValue' in v ? v.timestampValue
  : 'arrayValue' in v ? (v.arrayValue.values || []).map(val) : 'mapValue' in v ? obj(v.mapValue.fields) : null;
const obj = f => Object.fromEntries(Object.entries(f || {}).map(([k, v]) => [k, val(v)]));
// steady. is optional: set STEADY_PROJECT to the Firebase project that holds your steady. data.
const STEADY = process.env.STEADY_PROJECT || '';
const DB = `https://firestore.googleapis.com/v1/projects/${STEADY}/databases/(default)/documents`;
export async function steady() {
  if (!STEADY) return null;
  if (!uid) {
    const email = (await run('gcloud', ['config', 'get-value', 'account'])).trim();
    const j = await api(`https://identitytoolkit.googleapis.com/v1/projects/${STEADY}/accounts:lookup`, { email: [email] });
    uid = j.users && j.users[0] && j.users[0].localId;
    if (!uid) throw new Error('steady: no account');
  }
  const [s, logs] = await Promise.all([api(`${DB}/users/${uid}`), api(`${DB}/users/${uid}/logs?pageSize=300`)]);
  const settings = obj(s.fields);
  const all = (logs.documents || []).map(d => obj(d.fields));
  return {
    settings,
    doneDates: all.filter(l => l.status === 'complete').map(l => l.date),
    logs: all.map(l => ({ date: l.date, type: l.type, status: l.status, pain: l.pain ?? null, exercises: Array.isArray(l.exercises) ? l.exercises.length : 0 }))
      .sort((a, b) => String(b.date).localeCompare(String(a.date))),
  };
}

// ---------------------------------------------------------------- Map
export async function mapSnapshot(out, w = 1280, h = 800) {
  await run(path.join(DIR, 'mac/mapsnap'), [out, '32.7767', '-96.797', w > h ? '26' : '18', String(w), String(h)], 40000);
  return fs.statSync(out).size;
}

// ---------------------------------------------------------------- iCloud Photos (Favorites)
// Photos.app exports a batch of favourites (cloud-only ones download as it goes); sips makes 1600px JPEGs.
const EXPORT = `on run argv
with timeout of 1500 seconds
tell application "Photos"
set favs to (every media item whose favorite is true)
set n to count of favs
set s to (item 1 of argv) as integer
if s > n then return n
set e to s + 14
if e > n then set e to n
export (items s thru e of favs) to (POSIX file (item 2 of argv) as alias)
return n
end tell
end timeout
end run`;
export async function exportFavorites(rawDir, outDir, start) {
  fs.mkdirSync(rawDir, { recursive: true }); fs.mkdirSync(outDir, { recursive: true });
  // Preferred: PhotoKit (downloads iCloud-only originals). Needs Photos access, applied after the app restarts.
  // It runs as its own app (dev/mac/Glance Photos.app, which declares NSPhotoLibraryUsageDescription), so
  // macOS asks the user once. A bare command-line tool inherits Claude Code's identity and is denied silently.
  try {
    await run('open', ['-W', '-n', path.join(DIR, 'mac/Glance Photos.app'), '--args', outDir, '120'], 1800000);
    if (fs.readdirSync(outDir).some(f => f.endsWith('.jpg'))) return Infinity;
  } catch {}
  const total = Number((await run('osascript', ['-e', EXPORT, String(start), rawDir], 600000)).trim()) || 0;
  for (const f of fs.readdirSync(rawDir)) {
    if (!/\.(jpe?g|heic|png)$/i.test(f)) { fs.rmSync(path.join(rawDir, f), { force: true }); continue; }
    const out = path.join(outDir, f.replace(/\.[^.]+$/, '') + '.jpg');
    if (!fs.existsSync(out)) await run('sips', ['-s', 'format', 'jpeg', '-s', 'formatOptions', '80', '-Z', '1600', path.join(rawDir, f), '--out', out], 60000).catch(() => {});
    fs.rmSync(path.join(rawDir, f), { force: true });
  }
  return total;
}
