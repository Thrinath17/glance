// Request handling shared by the cloud functions and the dev server. `db` is a tiny store
// interface: get(key) / set(key, value) / merge(key, partial). Pure apart from the store.
import { normalizeReminders } from './todos.js';

export class HttpError extends Error { constructor(status, msg) { super(msg); this.status = status; } }

export function checkKey(req, key) {
  const got = req.headers['x-glance-key'] || (req.query && req.query.key);
  if (!key || got !== key) throw new HttpError(401, 'bad key');
}

// From the frame: tick a to-do, control Spotify, pick a playlist.
export async function handleCommand(body, { db, spotify }) {
  const t = body && body.type;
  if (t === 'todoDone') {
    const id = String(body.id || '').slice(0, 200);
    if (!id) throw new HttpError(400, 'id required');
    const s = (await db.get('store')) || {};
    const done = Array.from(new Set([...(s.todoDone || []), id])).slice(-200);
    await db.merge('store', { todoDone: done });
    return { ok: true };
  }
  if (t === 'spotify') {
    if (!spotify) throw new HttpError(409, 'spotify not connected');
    await spotify(body.cmd || {});
    return { ok: true };
  }
  throw new HttpError(400, 'unknown command');
}

// Reminder changes made on the frame while the Mac sleeps wait here for the iPhone Shortcut.
// Each carries the title (Shortcuts can't see Reminders' internal ids). The stored list is updated
// right away so the frame stays consistent.
export async function queueTodo(body, { db }) {
  const op = { todoDone: 'complete', todoAdd: 'add', todoDelete: 'delete' }[body && body.type];
  if (!op) throw new HttpError(400, 'unknown command');
  const title = String(body.title || '').trim().slice(0, 300);
  if (!title) throw new HttpError(400, 'title required');
  const list = String(body.list || '').slice(0, 60);
  const s = (await db.get('store')) || {};
  const queue = [...(s.todoQueue || []), { op, title, list, at: new Date().toISOString() }].slice(-100);
  let todos = s.todos || [];
  if (op === 'add') todos = [...todos, { id: `${title}|${list || 'Reminders'}`, title, list: list || 'Reminders', due: null, priority: 0, flagged: false, overdue: false, dueToday: false }];
  else todos = todos.filter(t => t.title !== title);
  await db.merge('store', { todoQueue: queue, todos });
  return { ok: true, queued: queue.length };
}

// From the iPhone Shortcuts.
//  reminders: { items: [...] } -> stores them, answers the titles ticked on the frame so the Shortcut completes them.
//  arrived:   {} -> stops today's gym nudges.
export async function handleIngest(body, { db, today }) {
  const t = body && body.type;
  const s = (await db.get('store')) || {};
  if (t === 'reminders') {
    let items = body.items;
    if (typeof items === 'string') { try { items = JSON.parse(items); } catch { items = []; } }
    // The phone sends its list, gets back the frame's queued changes, applies them, and the queue clears.
    const q = s.todoQueue || [];
    const pick = op => q.filter(x => x.op === op);
    let todos = normalizeReminders(items);
    for (const x of q) {   // show the result of the queued changes now; the next sync confirms them
      if (x.op === 'add' && !todos.some(t => t.title === x.title)) todos.push({ id: `${x.title}|${x.list || 'Reminders'}`, title: x.title, list: x.list || 'Reminders', due: null, priority: 0, flagged: false, overdue: false, dueToday: false });
      if (x.op !== 'add') todos = todos.filter(t => t.title !== x.title);
    }
    await db.merge('store', { todos, todoQueue: [], todoDone: [], todosSyncedAt: new Date().toISOString() });
    const lines = op => pick(op).map(x => x.title).join('\n');
    return { ok: true, completeText: lines('complete'), deleteText: lines('delete'), addText: lines('add'),
      addList: (pick('add')[0] && pick('add')[0].list) || '' };
  }
  if (t === 'events') {   // iCloud Calendar, next ~2 days, from the Calendar Shortcut
    let items = body.items;
    if (typeof items === 'string') { try { items = JSON.parse(items); } catch { items = []; } }
    const events = (Array.isArray(items) ? items : []).slice(0, 60).map((e, i) => ({
      id: String(e.id || `${e.title}|${e.start}`).slice(0, 200) || `e${i}`, title: String(e.title || '(No title)').slice(0, 140),
      allDay: e.allDay === true || e.allDay === 'true' || e.allDay === 'Yes', start: new Date(e.start).toISOString(), end: new Date(e.end || e.start).toISOString(),
      location: e.location ? String(e.location).slice(0, 140) : null, meetUrl: null, calendar: String(e.calendar || '').slice(0, 60),
    })).filter(e => !isNaN(new Date(e.start)));
    await db.merge('store', { events, eventsSyncedAt: new Date().toISOString() });
    return { ok: true, count: events.length };
  }
  if (t === 'arrived') {
    await db.merge('store', { arrivedDate: today });
    return { ok: true };
  }
  throw new HttpError(400, 'unknown ingest');
}

// Album art proxy: Android 4.4 can't validate Spotify's CDN certificates, so the frame fetches art
// through the feed. Only Spotify image hosts are allowed (no open proxy).
const ART_HOSTS = ['i.scdn.co', 'mosaic.scdn.co', 'image-cdn-ak.spotifycdn.com', 'image-cdn-fa.spotifycdn.com', 'thisis-images.spotifycdn.com'];
export function artUrlAllowed(u) {
  try { const x = new URL(String(u)); return x.protocol === 'https:' && ART_HOSTS.includes(x.hostname); } catch { return false; }
}
export async function fetchArt(u, fetchImpl = fetch) {
  if (!artUrlAllowed(u)) throw new HttpError(400, 'host not allowed');
  const r = await fetchImpl(u, { signal: AbortSignal.timeout(8000) });
  if (!r.ok) throw new HttpError(502, 'art fetch failed');
  return { type: r.headers.get('content-type') || 'image/jpeg', body: Buffer.from(await r.arrayBuffer()) };
}
