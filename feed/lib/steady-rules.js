// Streak reminders: pure logic, no Firebase here (tested in test/reminders.test.js).
// The scheduled function in index.js runs every 15 minutes, asks dueKinds() what is due for each person
// in their own time zone, and sends at most one reminder and one "last call" a day, never on rest days,
// and never once a session is completed that day. The streak rule matches the app (workout-dashboard.js):
// a completed session of any type counts; a missed training day breaks it; rest days never do.

export const LAST_CALL_MINUTES = 21 * 60; // 9 pm local
export const WINDOW = 15;                 // minutes between scheduler runs
const KEYS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];

// Local date, minutes after midnight and weekday key for a time zone.
export function localParts(now, timeZone) {
  let tz = timeZone;
  try { new Intl.DateTimeFormat('en-US', { timeZone: tz }); } catch { tz = 'UTC'; }
  const p = Object.fromEntries(new Intl.DateTimeFormat('en-US', {
    timeZone: tz, year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
  }).formatToParts(now).map(x => [x.type, x.value]));
  const date = `${p.year}-${p.month}-${p.day}`;
  return { date, minutes: Number(p.hour) * 60 + Number(p.minute), day: KEYS[new Date(`${date}T12:00:00Z`).getUTCDay()] };
}

export function addDays(date, n) {
  const d = new Date(`${date}T12:00:00Z`);
  d.setUTCDate(d.getUTCDate() + n);
  return d.toISOString().slice(0, 10);
}

// A day's plan from the settings document: a "this week only" change, else the weekly plan.
// Remote plan rows are { day, name, kind } with kind Training | Recovery | Off.
export function planOn(settings, date) {
  const o = (settings.planOverrides || {})[date];
  if (o && o.name) return { name: o.name, kind: o.kind || 'Training' };
  const key = KEYS[new Date(`${date}T12:00:00Z`).getUTCDay()];
  const row = (settings.plan || []).find(p => p && p.day === key);
  return row ? { name: row.name, kind: row.kind || 'Training' } : null;
}
export const isTrainingDay = (settings, date) => planOn(settings, date)?.kind === 'Training';

// Current streak, counted like the app: start today if it's done, else yesterday.
export function streak(settings, doneDates, today) {
  const done = new Set(doneDates);
  let d = done.has(today) ? today : addDays(today, -1), n = 0;
  for (let i = 0; i < 500; i++) {
    if (done.has(d)) n++;
    else if (isTrainingDay(settings, d)) break;
    d = addDays(d, -1);
  }
  return n;
}

// "18:00" -> 1080; invalid -> 18:00.
export function minutesOf(time) {
  const m = /^(\d{1,2}):(\d{2})$/.exec(String(time || ''));
  if (!m || Number(m[1]) > 23 || Number(m[2]) > 59) return 18 * 60;
  return Number(m[1]) * 60 + Number(m[2]);
}

// What to send now: [] or ['reminder'] or ['lastCall']. sent = kinds already sent today.
export function dueKinds({ settings, local, doneToday, streakDays, sent = [] }) {
  const r = settings.reminders || {};
  if (!r.on || doneToday || !isTrainingDay(settings, local.date)) return [];
  const inWindow = at => local.minutes >= at && local.minutes < at + WINDOW;
  if (r.lastCall !== false && streakDays > 0 && inWindow(LAST_CALL_MINUTES) && !sent.includes('lastCall')) return ['lastCall'];
  if (inWindow(minutesOf(r.time)) && !sent.includes('reminder') && !sent.includes('lastCall')) return ['reminder'];
  return [];
}

// Playful, short, never guilt or body talk. seed picks a variant so it doesn't repeat every day.
const pick = (list, seed) => list[Math.abs(seed) % list.length];
export function message(kind, { streakDays = 0, session = 'your session', seed = 0 } = {}) {
  const n = streakDays, s = session;
  if (kind === 'lastCall') return pick([
    { title: `🔥 Last call for your ${n}-day streak`, body: `Finish ${s} before midnight to keep it alive.` },
    { title: `${n} days. Don't stop at ${n}.`, body: `There's still time for ${s} today.` },
    { title: '🔥 Your streak is getting nervous', body: `Log ${s} before midnight and make it ${n + 1}.` },
  ], seed);
  if (n > 0) return pick([
    { title: `🔥 ${n}-day streak`, body: `${s} is on today. Keep it going.` },
    { title: `${n} days strong`, body: `Don't let ${s} slip today.` },
    { title: `Day ${n + 1} is waiting`, body: `${s} today keeps your streak growing.` },
  ], seed);
  return pick([
    { title: `${s} is on today`, body: 'Start a streak today. Day 1 is the best one.' },
    { title: 'Ready when you are', body: `${s} is planned. One session starts a streak.` },
    { title: `Today: ${s}`, body: 'Show up once and the streak begins.' },
  ], seed);
}
