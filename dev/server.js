// Glance hub on this Mac: the frame's feed, built from real data only.
//   Weather (Open-Meteo, Dallas) · Apple Reminders + Calendar (iCloud, via EventKit/Calendar.app)
//   steady. (Firestore, read-only) · Spotify (your account, PKCE) · Apple Maps snapshot of Dallas
// Run: node dev/server.js   (port 8787, key from GLANCE_KEY or "dev-key")
import './env.js';   // first: loads dev/.env before anything reads process.env
import http from 'node:http';
import { execFile } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { buildFeed, HOME } from '../feed/lib/build.js';
import { fetchWeather } from '../feed/lib/weather.js';
import { normalizeReminders } from '../feed/lib/todos.js';
import { steadyPage } from '../feed/lib/steady.js';
import { checkKey, HttpError, fetchArt } from '../feed/lib/handlers.js';
import { local } from '../feed/lib/time.js';
import * as mac from './mac-sources.js';
import * as spotify from '../feed/lib/spotify-pkce.js';
{ const f = path.join(path.dirname(fileURLToPath(import.meta.url)), '.spotify-client-id'); if (fs.existsSync(f)) spotify.setClientId(fs.readFileSync(f, 'utf8')); }

const DIR = path.dirname(fileURLToPath(import.meta.url));
const PORT = Number(process.env.PORT || 8787);
const KEY = process.env.GLANCE_KEY || 'dev-key';
const STATE = path.join(DIR, '.state.json');
const MAP = path.join(DIR, '.map.png'), MAP_PORT = path.join(DIR, '.map-port.png');
const CONFIG = { ...HOME, units: 'F', gym: { gymTime: process.env.GYM || '18:00', leadMinutes: 30 } };

const mem = fs.existsSync(STATE) ? JSON.parse(fs.readFileSync(STATE, 'utf8')) : {};
delete mem.store;   // sample data from earlier versions
const db = {
  get: async k => mem[k] || null,
  set: async (k, v) => { mem[k] = v; save(); },
  merge: async (k, v) => { mem[k] = { ...(mem[k] || {}), ...v }; save(); },
};
function save() { fs.writeFileSync(STATE, JSON.stringify(mem, null, 2)); }
const log = (...a) => console.log(new Date().toISOString().slice(11, 19), ...a);

// ---- cached sources: each refreshes on its own interval; a failure keeps the last good value ----
function cached(name, ttl, fn) {
  let v = null, at = 0, p = null;
  const get = async () => {
    if (v != null && Date.now() - at < ttl) return v;
    if (!p) p = fn().then(x => { v = x; at = Date.now(); return x; }).catch(e => { log(name, 'failed:', e.message); at = Date.now() - ttl + 15000; if (v == null) throw e; return v; }).finally(() => { p = null; });
    return v != null ? v : p;          // serve stale instantly while refreshing
  };
  get.reset = () => { at = 0; };
  get.peek = () => v;
  return get;
}
const weather = cached('weather', 10 * 60e3, () => fetchWeather(CONFIG));
const reminders = cached('reminders', 20e3, async () => normalizeReminders(await mac.reminders()));
const events = cached('calendar', 60e3, () => mac.events());
const steadyData = cached('steady', 2 * 60e3, () => mac.steady());
const music = cached('spotify', 3000, async () => {
  if (!spotify.clientId()) return { connected: false, reason: 'no-client' };
  const t = await spotify.accessToken(db);
  if (!t) return { connected: false, reason: 'not-signed-in' };
  const s = await spotify.snapshot(t);
  const n = mem.spotifyNotice; if (n && Date.now() - n.at < 25000) s.notice = n.text;
  return s;
});
let mapAt = 0;
async function refreshMap() {
  try { await mac.mapSnapshot(MAP, 1280, 800); await mac.mapSnapshot(MAP_PORT, 800, 1280); mapAt = Date.now(); log('map ok'); } catch (e) { log('map failed', e.message); }
}
refreshMap(); setInterval(refreshMap, 60 * 60e3);
// iCloud Photos favourites → dev/photos-icloud (25 at a time, every 10 min, until all are in)
const PHOTOS = path.join(DIR, 'photos-icloud'), RAW = path.join(DIR, '.photos-raw');
let photoNext = mem.photoNext || 1, photoBusy = false;
async function pullPhotos() {
  if (photoBusy) return; photoBusy = true;
  try { const total = await mac.exportFavorites(RAW, PHOTOS, photoNext); const done = !isFinite(total) || photoNext > total; photoNext = done ? 1 : photoNext + 15; clearTimeout(pullPhotos.t); pullPhotos.t = setTimeout(pullPhotos, done ? 6 * 3600e3 : 10 * 60e3); mem.photoNext = photoNext; save(); log('photos', fs.readdirSync(PHOTOS).length, 'of', total); }
  catch (e) { log('photos failed', e.message); clearTimeout(pullPhotos.t); pullPhotos.t = setTimeout(pullPhotos, 120e3); } finally { photoBusy = false; }
}
setTimeout(pullPhotos, 5000);
const photoList = () => { try { return fs.readdirSync(PHOTOS).filter(f => f.endsWith('.jpg')).map(f => ({ url: `/photo/${encodeURIComponent(f)}` })); } catch { return []; } };
// warm everything once
reminders().catch(() => {}); events().catch(() => {}); steadyData().catch(() => {}); weather().catch(() => {});

async function feed() {
  const today = local(new Date(), HOME.timeZone).date;
  const st = await steadyData().catch(() => null);
  const f = await buildFeed({
    config: CONFIG,
    store: { photos: photoList(), todos: (await reminders().catch(() => null)) || [], todoDone: mem.pendingDone || [], todosSyncedAt: new Date().toISOString(), arrivedDate: mem.arrivedDate || null },
    sources: { weather, events: () => events(), steady: async () => st, music: () => music() },
  });
  f.steady = st ? steadyPage({ settings: st.settings, logs: st.logs, today }) : null;
  f.map = mapAt ? { url: `/map.png?v=${mapAt}` } : null;
  f.sources = { reminders: reminders.peek() != null, calendar: events.peek() != null, steady: !!st, spotify: !!(f.music && f.music.connected) };
  return f;
}

function body(req) { return new Promise(r => { let s = ''; req.on('data', c => s += c); req.on('end', () => { try { r(JSON.parse(s || '{}')); } catch { r({}); } }); }); }
const page = (title, text) => `<meta name=viewport content="width=device-width"><body style="font:20px -apple-system;padding:48px;background:#000;color:#eee"><h2>${title}</h2><p>${text}</p>`;

http.createServer(async (req, res) => {
  const u = new URL(req.url, 'http://x');
  req.query = Object.fromEntries(u.searchParams);
  const json = (code, v) => { res.writeHead(code, { 'content-type': 'application/json', 'cache-control': 'no-store' }); res.end(JSON.stringify(v)); };
  try {
    // --- one-time Spotify sign-in (open on this Mac) ---
    if (u.pathname === '/spotify/login') {
      if (!spotify.clientId()) { res.writeHead(200, { 'content-type': 'text/html' }); return res.end(page('Spotify isn\'t set up yet', 'Add your Spotify app\'s Client ID to dev/.spotify-client-id, then reload.')); }
      res.writeHead(302, { location: spotify.loginUrl(db) }); return res.end();
    }
    if (u.pathname === '/spotify/callback') {
      await spotify.callback(db, req.query); music.reset();
      res.writeHead(200, { 'content-type': 'text/html' }); return res.end(page('Glance is connected to Spotify', 'You can close this tab. Play something on your iPhone and it shows on the frame.'));
    }
    if (u.pathname.startsWith('/photo/')) {
      let f = path.join(PHOTOS, path.basename(decodeURIComponent(u.pathname.slice(7))));
      if (!f.startsWith(PHOTOS) || !fs.existsSync(f)) return json(404, { error: 'no photo' });
      if (req.query.w) {   // grid thumbnail, made once with sips and cached
        const w = Math.max(64, Math.min(600, Number(req.query.w) || 240));
        const t = path.join(DIR, '.thumbs', w + '-' + path.basename(f));
        if (!fs.existsSync(t)) { fs.mkdirSync(path.dirname(t), { recursive: true }); await new Promise(r => execFile('sips', ['-s', 'format', 'jpeg', '-s', 'formatOptions', '75', '-Z', String(w * 2), f, '--out', t], () => r())); }
        if (fs.existsSync(t)) f = t;
      }
      res.writeHead(200, { 'content-type': 'image/jpeg', 'cache-control': 'max-age=86400' }); return fs.createReadStream(f).pipe(res);
    }
    if (u.pathname === '/map.png') {
      const f = req.query.o === 'port' ? MAP_PORT : MAP;
      if (!fs.existsSync(f)) return json(404, { error: 'no map yet' });
      res.writeHead(200, { 'content-type': 'image/png', 'cache-control': 'max-age=3600' }); return fs.createReadStream(f).pipe(res);
    }
    if (u.pathname === '/spotify/library' || u.pathname === '/spotify/tracks') {
      checkKey(req, KEY);
      const t = await spotify.accessToken(db); if (!t) throw new HttpError(409, 'spotify not connected');
      if (u.pathname === '/spotify/library') return json(200, { kind: req.query.kind, items: await spotify.library(t, req.query.kind) });
      try { return json(200, await spotify.tracks(t, req.query.uri)); }
      catch (e) { return json(200, { uri: req.query.uri, tracks: [], error: e.status === 404 || e.status === 403 ? "Spotify doesn't let apps read this one. Tap Play to play it." : 'Could not load' }); }
    }
    if (u.pathname === '/glanceArt') { checkKey(req, KEY); const a = await fetchArt(req.query.u); res.writeHead(200, { 'content-type': a.type, 'cache-control': 'max-age=604800' }); return res.end(a.body); }
    if (u.pathname === '/glanceFeed' || u.pathname === '/feed') { checkKey(req, KEY); return json(200, await feed()); }
    if (u.pathname === '/glanceCommand' && req.method === 'POST') {
      checkKey(req, KEY);
      const b = await body(req);
      if (b.type === 'todoDone') {
        const id = String(b.id || '');
        await mac.completeReminder(id);          // completes it in Apple Reminders (iCloud → iPhone)
        reminders.reset(); log('reminder done');
        return json(200, { ok: true });
      }
      if (b.type === 'todoAdd') {
        const title = String(b.title || '').trim(); if (!title) throw new HttpError(400, 'empty');
        const r = await mac.addReminder(title, b.list); reminders.reset(); log('reminder added'); return json(200, r);
      }
      if (b.type === 'todoDelete') { await mac.deleteReminder(String(b.id || '')); reminders.reset(); log('reminder deleted'); return json(200, { ok: true }); }
      if (b.type === 'spotify') {
        const t = await spotify.accessToken(db);
        if (!t) throw new HttpError(409, 'spotify not connected');
        const m = music.peek();
        try { await spotify.controlSmart(t, b.cmd || {}, (b.cmd && b.cmd.deviceId) || (m && m.device && m.device.id)); mem.spotifyNotice = null; }
        catch (e) { if (!e.notice) throw e; mem.spotifyNotice = { text: e.notice, at: Date.now() }; log('spotify:', e.notice); }
        setTimeout(() => music.reset(), 250);
        return json(200, { ok: true });
      }
      if (b.type === 'arrived') { await db.set('arrivedDate', local(new Date(), HOME.timeZone).date); return json(200, { ok: true }); }
      throw new HttpError(400, 'unknown command');
    }
    json(404, { error: 'not found' });
  } catch (e) {
    log('error', u.pathname, e.message);
    json(e instanceof HttpError ? e.status : e.status === 403 ? 403 : 500, { error: e.message });
  }
}).listen(PORT, '0.0.0.0', () => log(`glance hub on :${PORT}`));
