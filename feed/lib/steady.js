// The steady. page: today's session, this week at a glance, streak, adherence and recent sessions.
// Rules mirror the steady. app (steady-rules.js). Pure, tested.
import { planOn, streak, addDays } from './steady-rules.js';

const KEYS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
const dow = date => new Date(`${date}T12:00:00Z`).getUTCDay();

export function steadyPage({ settings, logs = [], today }) {
  if (!settings) return null;
  const byDate = {};
  for (const l of logs) (byDate[l.date] = byDate[l.date] || []).push(l);
  const weekStart = KEYS.indexOf(settings.weekStart || 'Mon');
  const offset = (dow(today) - (weekStart < 0 ? 1 : weekStart) + 7) % 7;
  const start = addDays(today, -offset);
  const done = new Set(logs.filter(l => l.status === 'complete').map(l => l.date));
  const week = Array.from({ length: 7 }, (_, i) => {
    const date = addDays(start, i), p = planOn(settings, date), ls = byDate[date] || [];
    const complete = ls.some(l => l.status === 'complete'), partial = !complete && ls.length > 0;
    const training = p && p.kind === 'Training';
    const state = complete ? 'done' : partial ? 'partial' : date === today ? 'today' : date > today ? (training ? 'planned' : 'rest')
      : (training ? 'missed' : 'rest');
    return { date, day: KEYS[dow(date)], name: ls[0] ? ls[0].type : p ? p.name : 'Unplanned', kind: p ? p.kind : 'Off', state };
  });
  const elapsedTraining = week.filter(d => d.date <= today && d.kind === 'Training').length;
  const completed = week.filter(d => d.date <= today && d.state === 'done').length;
  const tp = planOn(settings, today), tl = byDate[today] || [];
  return {
    today: { date: today, name: tp ? tp.name : 'No workout planned', kind: tp ? tp.kind : 'Off',
      status: tl.some(l => l.status === 'complete') ? 'done' : tl.length ? 'partial' : 'todo',
      exercises: tl[0] ? tl[0].exercises : null },
    week, streak: streak(settings, [...done], today),
    adherence: { completed, planned: elapsedTraining },
    recent: logs.filter(l => l.date <= today).slice(0, 5),
    total: done.size,
  };
}
