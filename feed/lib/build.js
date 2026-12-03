// Builds the one feed document the frame renders. Sources are injected so the cloud function and
// the local dev server share this code. A failing source never breaks the feed: it becomes null
// and is listed in `stale` so the frame can show a quiet hint.
import { local, phase, minutesOf } from './time.js';
import { gymBlock } from './gym.js';
import { forGlance } from './todos.js';

// Your location: set GLANCE_CITY / GLANCE_LAT / GLANCE_LON / GLANCE_TZ (feed/.env for the cloud, dev/.env for the
// Mac hub). Weather, sunrise/sunset and the Earth view use it; the stored config can't override it.
const env = typeof process !== 'undefined' ? process.env : {};
export const HOME = {
  city: env.GLANCE_CITY || 'Dallas',
  lat: Number(env.GLANCE_LAT || 32.7767), lon: Number(env.GLANCE_LON || -96.797),
  timeZone: env.GLANCE_TZ || 'America/Chicago',
};

export const DEFAULT_CONFIG = {
  name: 'Glance',
  ...HOME,
  units: 'F',
  quietStart: '22:30', quietEnd: '06:30',
  wake: '07:00',
  gym: { gymTime: '18:00', leadMinutes: 30 },
  tvs: { samsung: null, firetv: null },
};

async function safe(name, fn, stale) {
  try { return await fn(); } catch (e) { stale.push(name); return null; }
}

export async function buildFeed({ now = new Date(), config = {}, store = {}, sources = {} }) {
  const cfg = { ...DEFAULT_CONFIG, ...config, ...HOME, gym: { ...DEFAULT_CONFIG.gym, ...(config.gym || {}) } };
  const L = local(now, cfg.timeZone);
  const stale = [];

  const [weather, events, steady, music] = await Promise.all([
    sources.weather ? safe('weather', () => sources.weather(cfg), stale) : null,
    sources.events ? safe('calendar', () => sources.events(cfg, now), stale) : (store.events || null),   // phone-sent events when no live source
    sources.steady ? safe('steady', () => sources.steady(cfg), stale) : null,
    sources.music ? safe('music', () => sources.music(cfg), stale) : null,
  ]);

  const gym = gymBlock({
    settings: steady && steady.settings, doneDates: (steady && steady.doneDates) || [],
    today: L.date, minutes: L.minutes, cfg: cfg.gym, arrivedDate: store.arrivedDate || null,
  });
  const gymActive = gym.stage === 'upcoming' || gym.stage === 'leave' || gym.stage === 'late';

  const nowMs = now.getTime();
  const upcoming = (events || []).filter(e => e.allDay || new Date(e.end).getTime() > nowMs)
    .sort((a, b) => (a.allDay === b.allDay ? 0 : a.allDay ? -1 : 1) || new Date(a.start) - new Date(b.start));
  const next = upcoming.find(e => !e.allDay) || null;

  return {
    v: 1,
    generatedAt: now.toISOString(),
    timeZone: L.tz,
    date: L.date,
    phase: phase(L.minutes, { quietStart: cfg.quietStart, quietEnd: cfg.quietEnd, gymMinutes: gymActive ? minutesOf(cfg.gym.gymTime, 1080) : null, gymLead: cfg.gym.leadMinutes + 15 }),
    config: { name: cfg.name, city: cfg.city, units: cfg.units, lat: cfg.lat, lon: cfg.lon, quietStart: cfg.quietStart, quietEnd: cfg.quietEnd, wake: cfg.wake, tvs: cfg.tvs },
    weather,
    events: upcoming.slice(0, 8),
    next,
    todos: forGlance(store.todos || [], store.todoDone || []).slice(0, 12),
    todosSyncedAt: store.todosSyncedAt || null,
    eventsSyncedAt: store.eventsSyncedAt || null,
    gym,
    music: music || { connected: false },
    photos: (store.photos || []).slice(-150),
    stale,
  };
}
