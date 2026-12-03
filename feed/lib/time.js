// Time helpers in the frame's own time zone. Pure, tested.
export function local(now, timeZone) {
  let tz = timeZone;
  try { new Intl.DateTimeFormat('en-US', { timeZone: tz }); } catch { tz = 'UTC'; }
  const p = Object.fromEntries(new Intl.DateTimeFormat('en-US', {
    timeZone: tz, year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
  }).formatToParts(now).map(x => [x.type, x.value]));
  const date = `${p.year}-${p.month}-${p.day}`;
  return { tz, date, minutes: Number(p.hour) * 60 + Number(p.minute) };
}

export function minutesOf(hhmm, fallback = 0) {
  const m = /^(\d{1,2}):(\d{2})$/.exec(String(hhmm || ''));
  if (!m || Number(m[1]) > 23 || Number(m[2]) > 59) return fallback;
  return Number(m[1]) * 60 + Number(m[2]);
}

// Which part of the day it is. Drives the frame's main view and the ambient palette.
// quiet: inside quiet hours (bedroom night). The frame also goes dark on its light sensor.
export function phase(minutes, { quietStart = '22:30', quietEnd = '06:30', gymMinutes = null, gymLead = 45 } = {}) {
  const qs = minutesOf(quietStart, 22 * 60 + 30), qe = minutesOf(quietEnd, 6 * 60 + 30);
  const inQuiet = qs > qe ? (minutes >= qs || minutes < qe) : (minutes >= qs && minutes < qe);
  if (inQuiet) return 'night';
  if (gymMinutes != null && minutes >= gymMinutes - gymLead && minutes < gymMinutes + 60) return 'gym';
  if (minutes < qe + 150) return 'morning';
  if (minutes < 17 * 60) return 'day';
  return 'evening';
}
