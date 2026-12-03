// Open-Meteo: no key. Returns a compact weather block or null.
const LABELS = { 0: 'Clear', 1: 'Mostly clear', 2: 'Partly cloudy', 3: 'Cloudy', 45: 'Fog', 48: 'Fog', 51: 'Drizzle', 53: 'Drizzle', 55: 'Drizzle',
  61: 'Light rain', 63: 'Rain', 65: 'Heavy rain', 66: 'Freezing rain', 67: 'Freezing rain', 71: 'Light snow', 73: 'Snow', 75: 'Heavy snow', 77: 'Snow',
  80: 'Showers', 81: 'Showers', 82: 'Heavy showers', 85: 'Snow showers', 86: 'Snow showers', 95: 'Thunderstorm', 96: 'Thunderstorm', 99: 'Thunderstorm' };
export const label = code => LABELS[code] || 'Weather';
// Icon family the frame draws: sun, moon, partly, cloud, fog, rain, snow, storm.
export function icon(code, isDay) {
  if (code === 0 || code === 1) return isDay ? 'sun' : 'moon';
  if (code === 2) return 'partly';
  if (code === 3) return 'cloud';
  if (code === 45 || code === 48) return 'fog';
  if ([71, 73, 75, 77, 85, 86].includes(code)) return 'snow';
  if (code >= 95) return 'storm';
  return 'rain';
}

// Times arrive as unix seconds (timeformat=unixtime) so they mean the same instant on any server;
// local strings are still accepted (tests). Output is ISO 8601 UTC.
const ms = x => (typeof x === 'number' ? x * 1000 : new Date(x).getTime());
const iso = x => (x == null ? null : new Date(ms(x)).toISOString());

// WHO UV index categories.
export function uvLevel(v) {
  if (v == null) return null;
  if (v < 3) return 'Low'; if (v < 6) return 'Moderate'; if (v < 8) return 'High'; if (v < 11) return 'Very high'; return 'Extreme';
}

// UV that matters right now: the current value while the sun is up, otherwise the coming peak
// (today's before sunrise, tomorrow's after sunset).
export function uvBlock(nowMs, d, h) {
  const t = k => (d[k] || []).map(ms);
  const rise = t('sunrise'), set = t('sunset'), peak = d.uv_index_max || [];
  let i = -1;
  (h.time || []).forEach((x, k) => { if (ms(x) <= nowMs) i = k; });
  const cur = i >= 0 && h.uv_index ? h.uv_index[i] : null;
  let value, when;
  if (rise[0] && set[0] && nowMs >= rise[0] && nowMs < set[0]) { value = cur; when = 'now'; }
  else if (rise[0] && nowMs < rise[0]) { value = peak[0]; when = 'today'; }
  else { value = peak[1]; when = 'tomorrow'; }
  if (value == null) return null;
  value = Math.round(value);
  return { value, level: uvLevel(value), when, peakToday: peak[0] != null ? Math.round(peak[0]) : null };
}

// Next sunrise and next sunset after now (tomorrow's once today's has passed).
export function sunTimes(nowMs, d) {
  const next = arr => (arr || []).find(x => ms(x) > nowMs);
  const r = next(d.sunrise), st = next(d.sunset);
  if (r == null && st == null) return null;
  return { sunrise: iso(r), sunset: iso(st), next: r != null && (st == null || ms(r) < ms(st)) ? 'sunrise' : 'sunset' };
}

export function shape(j, units = 'F') {
  if (!j || !j.current) return null;
  const c = j.current, d = j.daily || {}, h = j.hourly || {};
  const now = ms(c.time);
  const hourly = (h.time || []).map((t, i) => ({ t: iso(t), temp: Math.round(h.temperature_2m[i]), icon: icon(h.weather_code[i], h.is_day ? h.is_day[i] : 1), pop: h.precipitation_probability ? h.precipitation_probability[i] : 0 }))
    .filter(x => ms(x.t) > now).slice(0, 6);
  return {
    units, temp: Math.round(c.temperature_2m), feels: Math.round(c.apparent_temperature), code: c.weather_code,
    label: label(c.weather_code), icon: icon(c.weather_code, c.is_day),
    high: d.temperature_2m_max ? Math.round(d.temperature_2m_max[0]) : null,
    low: d.temperature_2m_min ? Math.round(d.temperature_2m_min[0]) : null,
    sunrise: d.sunrise ? iso(d.sunrise[0]) : null, sunset: d.sunset ? iso(d.sunset[0]) : null,
    uv: uvBlock(now, d, h),
    sun: sunTimes(now, d),
    rainChance: d.precipitation_probability_max ? d.precipitation_probability_max[0] : null,
    hourly,
  };
}

export async function fetchWeather({ lat, lon, units = 'F', timeZone = 'auto' }, fetchImpl = fetch) {
  const u = new URL('https://api.open-meteo.com/v1/forecast');
  u.search = new URLSearchParams({
    latitude: lat, longitude: lon, timezone: timeZone,
    current: 'temperature_2m,apparent_temperature,weather_code,is_day',
    hourly: 'temperature_2m,weather_code,is_day,precipitation_probability,uv_index',
    daily: 'temperature_2m_max,temperature_2m_min,sunrise,sunset,precipitation_probability_max,uv_index_max',
    forecast_days: '2', timeformat: 'unixtime', temperature_unit: units === 'C' ? 'celsius' : 'fahrenheit',
  }).toString();
  const r = await fetchImpl(u, { signal: AbortSignal.timeout(6000) });
  if (!r.ok) throw new Error(`weather ${r.status}`);
  return shape(await r.json(), units);
}
