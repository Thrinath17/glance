// Glance cloud feed: Cloud Functions (codebase "glance"). Deploy it into the Firebase project that holds your
// steady. data (optional) so it can read it with admin access. It deploys only its own functions.
// Everything that doesn't need an Apple device lives here and works with the Mac off:
//   glanceFeed     GET   weather, steady., gym nudge, Spotify now playing (x-glance-key)
//   glanceCommand  POST  Spotify controls, gym arrival (x-glance-key)
//   glanceSpotify  GET   /library?kind=… and /tracks?uri=… (x-glance-key)
//   glanceArt      GET   Spotify artwork proxy (Android 4.4 can't validate Spotify's CDN)
//   glanceNews     GET   morning news: 5 sections × 5 stories with full text (x-glance-key); /image?u=…&s=… signed pictures
//   glanceIngest   POST  iPhone Shortcuts → Reminders, gym arrival (x-glance-key)
// Apple data (Reminders, iCloud Calendar, Photos) comes from the Mac hub when it's awake.
import { onRequest } from 'firebase-functions/v2/https';
import { defineSecret, defineString } from 'firebase-functions/params';
import { logger } from 'firebase-functions';
import { initializeApp, getApps } from 'firebase-admin/app';
import { getFirestore } from 'firebase-admin/firestore';
import { getAuth } from 'firebase-admin/auth';
import { buildFeed, HOME } from './lib/build.js';
import { fetchWeather } from './lib/weather.js';
import { steadyPage } from './lib/steady.js';
import * as spotify from './lib/spotify-pkce.js';
import { handleIngest, queueTodo, checkKey, HttpError, fetchArt } from './lib/handlers.js';
import { buildNews, fetchImage } from './lib/news.js';
import { local } from './lib/time.js';

if (!getApps().length) initializeApp();
const fs = () => getFirestore();

const GLANCE_KEY = defineSecret('GLANCE_KEY');
const SPOTIFY_CLIENT_ID = defineString('GLANCE_SPOTIFY_CLIENT_ID', { default: '' });
const OWNER_EMAIL = defineString('GLANCE_OWNER_EMAIL', { default: '' });
const OPTS = { region: 'us-central1', maxInstances: 2, memory: '256MiB', timeoutSeconds: 30, secrets: [GLANCE_KEY] };

// glance/{key} documents (config, store, spotifyAuth), admin-only.
const db = {
  get: async k => (await fs().doc(`glance/${k}`).get()).data() || null,
  set: (k, v) => fs().doc(`glance/${k}`).set(v),
  merge: (k, v) => fs().doc(`glance/${k}`).set(v, { merge: true }),
};
const sp = () => { spotify.setClientId(SPOTIFY_CLIENT_ID.value()); return spotify; };

let steadyUid = null;
async function steadySource() {
  if (!steadyUid) steadyUid = (await getAuth().getUserByEmail(OWNER_EMAIL.value())).uid;
  const u = fs().doc(`users/${steadyUid}`);
  const [settings, logs] = await Promise.all([u.get(), u.collection('logs').get()]);
  const all = logs.docs.map(d => d.data());
  return {
    settings: settings.data() || {},
    doneDates: all.filter(l => l.status === 'complete').map(l => l.date).filter(Boolean),
    logs: all.map(l => ({ date: l.date, type: l.type, status: l.status, pain: l.pain ?? null, exercises: Array.isArray(l.exercises) ? l.exercises.length : 0 }))
      .sort((a, b) => String(b.date).localeCompare(String(a.date))),
  };
}

async function music() {
  const s = sp();
  const t = await s.accessToken(db);
  if (!t) return { connected: false, reason: 'not-signed-in' };
  const m = await s.snapshot(t);
  const n = await db.get('spotifyNotice');
  if (n && n.text && Date.now() - n.at < 25000) m.notice = n.text;
  return m;
}

const send = (res, fn) => fn().then(v => res.json(v)).catch(e => {
  if (e instanceof HttpError) return res.status(e.status).json({ error: e.message });
  logger.error(e); res.status(500).json({ error: 'internal' });
});

// Per-instance caches: steady. and weather change slowly; Spotify is fetched fresh (a few seconds).
let slow = { at: 0, steady: null }, wx = { at: 0, v: null };
export const glanceFeed = onRequest(OPTS, (req, res) => send(res, async () => {
  checkKey(req, GLANCE_KEY.value());
  const [config, store] = await Promise.all([db.get('config'), db.get('store')]);
  if (Date.now() - slow.at > 120e3 && OWNER_EMAIL.value()) { try { slow = { at: Date.now(), steady: await steadySource() }; } catch (e) { logger.warn('steady', e.message); } }
  const today = local(new Date(), HOME.timeZone).date;
  const feed = await buildFeed({
    config: config || {}, store: store || {},
    sources: {
      weather: async cfg => { if (!wx.v || Date.now() - wx.at > 10 * 60e3) wx = { at: Date.now(), v: await fetchWeather({ lat: cfg.lat, lon: cfg.lon, units: cfg.units, timeZone: cfg.timeZone }) }; return wx.v; },
      events: null,                     // iCloud Calendar comes from the Mac hub
      steady: async () => slow.steady,
      music,
    },
  });
  feed.steady = slow.steady ? steadyPage({ settings: slow.steady.settings, logs: slow.steady.logs, today }) : null;
  feed.origin = 'cloud';
  return feed;
}));

export const glanceCommand = onRequest(OPTS, (req, res) => send(res, async () => {
  if (req.method !== 'POST') throw new HttpError(405, 'POST only');
  checkKey(req, GLANCE_KEY.value());
  const b = req.body || {};
  if (b.type === 'spotify') {
    const s = sp(); const t = await s.accessToken(db);
    if (!t) throw new HttpError(409, 'spotify not connected');
    try { await s.controlSmart(t, b.cmd || {}, b.cmd && b.cmd.deviceId); await db.set('spotifyNotice', {}); }
    catch (e) {
      logger.warn('spotify command failed', e.status, e.body || e.message);
      await db.set('spotifyNotice', { text: e.notice || (e.status === 401 ? 'Spotify sign-in expired' : "Spotify didn't respond. Try again"), at: Date.now() });
    }
    return { ok: true };
  }
  if (b.type === 'arrived') { await db.merge('store', { arrivedDate: local(new Date(), HOME.timeZone).date }); return { ok: true }; }
  if (String(b.type || '').startsWith('todo')) return queueTodo(b, { db });   // Mac asleep: the iPhone applies it
  throw new HttpError(400, 'unknown command');
}));

export const glanceSpotify = onRequest(OPTS, (req, res) => send(res, async () => {
  checkKey(req, GLANCE_KEY.value());
  const s = sp(); const t = await s.accessToken(db);
  if (!t) throw new HttpError(409, 'spotify not connected');
  if (req.path.endsWith('/library')) return { kind: req.query.kind, items: await s.library(t, String(req.query.kind || '')) };
  if (req.path.endsWith('/tracks')) {
    try { return await s.tracks(t, String(req.query.uri || '')); }
    catch (e) { return { uri: req.query.uri, tracks: [], error: e.status === 404 || e.status === 403 ? "Spotify doesn't let apps read this one. Tap Play to play it." : 'Could not load' }; }
  }
  throw new HttpError(404, 'not found');
}));

export const glanceArt = onRequest(OPTS, async (req, res) => {
  try {
    checkKey(req, GLANCE_KEY.value());
    const a = await fetchArt(req.query.u);
    res.set('cache-control', 'public, max-age=604800').type(a.type).send(a.body);
  } catch (e) { res.status(e.status || 500).send(''); }
});

// Parsing some thirty web pages needs more memory than the small functions. A build takes a few seconds and is
// kept for 10 minutes; a section whose sources all fail keeps its previous stories.
let news = { at: 0, v: null, job: null };
async function currentNews(key) {
  if (news.v && Date.now() - news.at < 10 * 60e3) return news.v;
  const t0 = Date.now(), skipped = [];
  if (!news.job) news.job = buildNews({ key, onError: (u, m) => skipped.push(`${u.slice(0, 90)} ${m}`) }).then(v => {
    logger.info(`news built in ${Date.now() - t0} ms, ${skipped.length} skipped`, { skipped });
    v.sections.forEach((s, i) => { if (!s.stories.length) { logger.warn('news section empty', s.id); if (news.v) v.sections[i] = news.v.sections[i]; } });
    news = { at: Date.now(), v, job: null }; return v;
  }, e => { news.job = null; throw e; });
  return news.job;
}
export const glanceNews = onRequest({ ...OPTS, memory: '1GiB', timeoutSeconds: 60 }, async (req, res) => {
  if (req.path.endsWith('/image')) {
    try {
      const a = await fetchImage(req.query.u, req.query.s, GLANCE_KEY.value());
      res.set('cache-control', 'public, max-age=604800').type(a.type).send(a.body);
    } catch (e) { res.status(e.status || 502).send(''); }
    return;
  }
  return send(res, async () => { checkKey(req, GLANCE_KEY.value()); return currentNews(GLANCE_KEY.value()); });
});

export const glanceIngest = onRequest(OPTS, (req, res) => send(res, async () => {
  if (req.method !== 'POST') throw new HttpError(405, 'POST only');
  checkKey(req, GLANCE_KEY.value());
  return handleIngest(req.body, { db, today: local(new Date(), HOME.timeZone).date });
}));
