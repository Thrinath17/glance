// Gym nudge: today's workout from steady., the time to leave and the streak. Pure, tested.
import { planOn, streak, addDays } from './steady-rules.js';
import { minutesOf } from './time.js';

// settings: steady. users/{uid} doc. doneDates: dates with a completed session. cfg: { gymTime, leadMinutes }.
// arrivedDate: date the iPhone last said "arrived at gym".
export function gymBlock({ settings, doneDates = [], today, minutes, cfg = {}, arrivedDate = null }) {
  const plan = settings ? planOn(settings, today) : null;
  const training = plan && plan.kind === 'Training';
  const gymMinutes = minutesOf(cfg.gymTime, 18 * 60);
  const lead = Number.isFinite(cfg.leadMinutes) ? cfg.leadMinutes : 30;
  const doneToday = doneDates.includes(today);
  const arrived = arrivedDate === today;
  const days = settings ? streak(settings, doneDates, today) : 0;
  let next = null;
  if (settings) for (let i = 1; i <= 7; i++) { const d = addDays(today, i), p = planOn(settings, d); if (p && p.kind === 'Training') { next = { date: d, name: p.name }; break; } }
  // stage: rest | upcoming | leave | late | arrived | done
  let stage = 'rest';
  if (training) {
    if (doneToday) stage = 'done';
    else if (arrived) stage = 'arrived';
    else if (minutes < gymMinutes - lead) stage = 'upcoming';
    else if (minutes < gymMinutes + 20) stage = 'leave';
    else stage = 'late';
  }
  return {
    workout: plan ? { name: plan.name, kind: plan.kind } : null,
    gymTime: cfg.gymTime || '18:00', leadMinutes: lead,
    minutesUntil: training ? gymMinutes - minutes : null,
    stage, streak: days, next,
  };
}
