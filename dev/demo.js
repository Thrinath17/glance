// Demo feed with sample data (no personal data), for screenshots and trying Glance without accounts.
//   node dev/demo.js   → port 8790, key "demo". Point the frame at it with scripts/configure-frame.sh.
import './env.js';
import http from 'node:http';
import { buildFeed, HOME } from '../feed/lib/build.js';
import { fetchWeather } from '../feed/lib/weather.js';
import { steadyPage } from '../feed/lib/steady.js';
import { normalizeReminders } from '../feed/lib/todos.js';
import { local } from '../feed/lib/time.js';
import { addDays } from '../feed/lib/steady-rules.js';
import { buildNews, fetchImage } from '../feed/lib/news.js';

const at = (dayOffset, h, m = 0) => { const d = new Date(); d.setDate(d.getDate() + dayOffset); d.setHours(h, m, 0, 0); return d.toISOString(); };
const ev = (id, title, d, h, m, mins, extra = {}) => ({ id, title, allDay: false, start: at(d, h, m), end: new Date(new Date(at(d, h, m)).getTime() + mins * 60e3).toISOString(), location: null, meetUrl: null, calendar: 'Home', color: '#0A84FF', ...extra });
const todos = [
  { id: 't1', title: 'Renew passport', list: 'Reminders', color: '#FF9F0A', due: at(-2, 9) },
  { id: 't2', title: 'Pick up dry cleaning', list: 'Reminders', color: '#FF9F0A', due: at(0, 18) },
  { id: 't3', title: 'Book dentist appointment', list: 'Reminders', color: '#FF9F0A', due: null },
  { id: 't4', title: 'Oat milk', list: 'Groceries', color: '#30D158', due: null },
  { id: 't5', title: 'Avocados', list: 'Groceries', color: '#30D158', due: null },
];
const plan = [['Mon', 'Upper body', 'Training'], ['Tue', 'Legs + core', 'Training'], ['Wed', 'Mobility', 'Training'], ['Thu', 'Upper body', 'Training'],
  ['Fri', 'Legs + core', 'Training'], ['Sat', 'Long run', 'Training'], ['Sun', 'Rest', 'Off']].map(([day, name, kind]) => ({ day, name, kind }));
function steadyData(today) {
  const logs = [];
  for (let i = 1; i <= 9; i++) { const d = addDays(today, -i); const dow = new Date(d + 'T12:00:00Z').getUTCDay(); if (dow === 0) continue;
    logs.push({ date: d, type: plan[(dow + 6) % 7].name, status: i === 4 ? 'partial' : 'complete', exercises: 6 }); }
  return { settings: { weekStart: 'Mon', plan }, logs, doneDates: logs.filter(l => l.status === 'complete').map(l => l.date) };
}
let wx = null, news = null;
http.createServer(async (req, res) => {
  const u = new URL(req.url, 'http://x');
  const json = v => { res.writeHead(200, { 'content-type': 'application/json' }); res.end(JSON.stringify(v)); };
  if (u.pathname === '/glanceFeed') {
    const today = local(new Date(), HOME.timeZone).date, st = steadyData(today);
    if (!wx) wx = await fetchWeather(HOME).catch(() => null);
    const f = await buildFeed({ config: { units: 'F' }, store: { todos: normalizeReminders(todos), todosSyncedAt: new Date().toISOString() },
      sources: { weather: async () => wx, steady: async () => st, music: async () => ({ connected: true, isPlaying: false, queue: [], playlists: [] }),
        events: async () => [ev('e1', 'Design review', 0, new Date().getHours() + 1, 30, 45, { meetUrl: 'https://meet.google.com/abc', color: '#BF5AF2' }),
          ev('e2', 'Dinner with Alex', 0, 20, 0, 90, { location: 'Lucia' }), ev('e3', 'Morning run', 1, 6, 30, 45, { color: '#30D158' }), ev('e4', 'Team standup', 1, 9, 30, 15)] } });
    f.steady = steadyPage({ settings: st.settings, logs: st.logs, today });
    f.sources = { reminders: true, calendar: true, steady: true, spotify: true };
    return json(f);
  }
  if (u.pathname === '/glanceNews') { news ||= await buildNews({ key: 'demo' }); return json(news); }   // today's public headlines
  if (u.pathname === '/glanceNews/image') {
    try { const a = await fetchImage(u.searchParams.get('u'), u.searchParams.get('s'), 'demo'); res.writeHead(200, { 'content-type': a.type }); return res.end(a.body); }
    catch (e) { res.writeHead(502); return res.end(); }
  }
  if (u.pathname.startsWith('/glanceSpotify/library')) return json({ items: [] });
  if (req.method === 'POST') return json({ ok: true });
  res.writeHead(404); res.end();
}).listen(8790, '0.0.0.0', () => console.log('demo feed on :8790'));
