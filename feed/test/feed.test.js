import { test } from 'node:test';
import assert from 'node:assert/strict';
import { phase, local } from '../lib/time.js';
import { gymBlock } from '../lib/gym.js';
import { normalizeReminders, forGlance } from '../lib/todos.js';
import { shape, icon } from '../lib/weather.js';
import { controlRequest, shapePlayer } from '../lib/spotify.js';
import { shapeEvent } from '../lib/calendar.js';
import { buildFeed } from '../lib/build.js';

const settings = { plan: [{ day: 'Wed', name: 'Push day', kind: 'Training' }, { day: 'Thu', name: 'Rest', kind: 'Off' }, { day: 'Fri', name: 'Legs', kind: 'Training' }] };

test('phase follows quiet hours and gym window', () => {
  assert.equal(phase(23 * 60), 'night');
  assert.equal(phase(5 * 60), 'night');
  assert.equal(phase(7 * 60), 'morning');
  assert.equal(phase(12 * 60), 'day');
  assert.equal(phase(19 * 60), 'evening');
  assert.equal(phase(17 * 60 + 30, { gymMinutes: 18 * 60, gymLead: 45 }), 'gym');
});

test('local time uses the frame time zone', () => {
  const L = local(new Date('2026-12-02T23:30:00Z'), 'America/Chicago');
  assert.equal(L.date, '2026-12-02');
  assert.equal(L.minutes, 17 * 60 + 30);
});

test('gym stages: upcoming, leave, late, arrived, done, rest', () => {
  const base = { settings, today: '2026-12-02', cfg: { gymTime: '18:00', leadMinutes: 30 } }; // a Wednesday
  assert.equal(gymBlock({ ...base, minutes: 16 * 60 }).stage, 'upcoming');
  assert.equal(gymBlock({ ...base, minutes: 17 * 60 + 40 }).stage, 'leave');
  assert.equal(gymBlock({ ...base, minutes: 19 * 60 }).stage, 'late');
  assert.equal(gymBlock({ ...base, minutes: 19 * 60, arrivedDate: '2026-12-02' }).stage, 'arrived');
  assert.equal(gymBlock({ ...base, minutes: 19 * 60, doneDates: ['2026-12-02'] }).stage, 'done');
  assert.equal(gymBlock({ ...base, today: '2026-12-03', minutes: 17 * 60 }).stage, 'rest');
  const g = gymBlock({ ...base, minutes: 16 * 60 });
  assert.equal(g.workout.name, 'Push day');
  assert.equal(g.minutesUntil, 120);
  assert.deepEqual(g.next, { date: '2026-12-04', name: 'Legs' });
});

test('reminders: overdue first, ticked ones hidden', () => {
  const now = new Date('2026-12-02T12:00:00Z');
  const t = normalizeReminders([
    { title: 'Later thing', list: 'Home' },
    { title: 'Pay rent', due: '2026-12-01T09:00:00', list: 'Home' },
    { title: 'Call mom', due: '2026-12-02T18:00:00' },
    { title: '' },
  ], now);
  assert.equal(t.length, 3);
  const g = forGlance(t, [t[2].id]);
  assert.deepEqual(g.map(x => x.title), ['Pay rent', 'Later thing']);
  assert.equal(g[0].overdue, true);
});

test('weather shape and icons', () => {
  assert.equal(icon(0, 1), 'sun');
  assert.equal(icon(0, 0), 'moon');
  assert.equal(icon(63, 1), 'rain');
  const w = shape({ current: { time: '2026-12-02T10:00', temperature_2m: 41.4, apparent_temperature: 36, weather_code: 2, is_day: 1 },
    daily: { temperature_2m_max: [45.2], temperature_2m_min: [30.1], sunrise: ['2026-12-02T07:02'], sunset: ['2026-12-02T16:21'], precipitation_probability_max: [20] },
    hourly: { time: ['2026-12-02T09:00', '2026-12-02T11:00'], temperature_2m: [40, 43], weather_code: [2, 3], is_day: [1, 1] } });
  assert.equal(w.temp, 41);
  assert.equal(w.label, 'Partly cloudy');
  assert.equal(w.hourly.length, 1);
});

test('spotify controls map to the Web API', () => {
  assert.deepEqual(controlRequest({ type: 'pause' }, 'd1'), { method: 'PUT', path: '/me/player/pause?device_id=d1' });
  assert.equal(controlRequest({ type: 'volume', value: 140 }).path, '/me/player/volume?volume_percent=100');
  assert.throws(() => controlRequest({ type: 'rm -rf' }));
  assert.equal(shapePlayer(null).isPlaying, false);
});

test('calendar events find meeting links', () => {
  const e = shapeEvent({ id: 'a', summary: 'Standup', start: { dateTime: '2026-12-02T15:00:00Z' }, end: { dateTime: '2026-12-02T15:15:00Z' }, description: 'Join https://meet.google.com/abc-defg-hij now' });
  assert.equal(e.meetUrl, 'https://meet.google.com/abc-defg-hij');
});

test('feed survives a failing source', async () => {
  const f = await buildFeed({
    now: new Date('2026-12-02T23:30:00Z'),
    sources: { weather: async () => { throw new Error('down'); }, steady: async () => ({ settings, doneDates: [] }) },
  });
  assert.equal(f.weather, null);
  assert.deepEqual(f.stale, ['weather']);
  assert.equal(f.gym.workout.name, 'Push day');
  assert.equal(f.phase, 'gym');
});

import { handleCommand, handleIngest } from '../lib/handlers.js';
function memDb() { const m = {}; return { m, get: async k => m[k] || null, set: async (k, v) => { m[k] = v; }, merge: async (k, v) => { m[k] = { ...(m[k] || {}), ...v }; } }; }

test('gym arrival and bad commands', async () => {
  const db = memDb();
  await handleIngest({ type: 'arrived' }, { db, today: '2026-12-02' });
  assert.equal(db.m.store.arrivedDate, '2026-12-02');
  await assert.rejects(handleCommand({ type: 'nope' }, { db }), /unknown/);
  await assert.rejects(handleCommand({ type: 'spotify', cmd: { type: 'play' } }, { db }), /not connected/);
});

test('events come out in time order', async () => {
  const f = await buildFeed({ now: new Date('2026-12-02T12:00:00Z'), sources: { events: async () => [
    { id: 'b', title: 'Later', allDay: false, start: '2026-12-02T20:30:00Z', end: '2026-12-02T21:00:00Z' },
    { id: 'a', title: 'Sooner', allDay: false, start: '2026-12-02T20:00:00Z', end: '2026-12-02T21:30:00Z' },
  ] } });
  assert.deepEqual(f.events.map(e => e.id), ['a', 'b']);
  assert.equal(f.next.id, 'a');
});

import { artUrlAllowed } from '../lib/handlers.js';
test('art proxy only allows Spotify image hosts', () => {
  assert.equal(artUrlAllowed('https://i.scdn.co/image/ab67616d0000b273abc'), true);
  assert.equal(artUrlAllowed('https://evil.example.com/x.jpg'), false);
  assert.equal(artUrlAllowed('http://i.scdn.co/image/x'), false);
  assert.equal(artUrlAllowed('file:///etc/passwd'), false);
});

import { uvBlock, uvLevel, sunTimes } from '../lib/weather.js';
test('UV: current while the sun is up, next peak otherwise', () => {
  const d = { sunrise: ['2026-12-02T07:02', '2026-12-03T07:03'], sunset: ['2026-12-02T16:21', '2026-12-03T16:21'], uv_index_max: [2.4, 3.6] };
  const h = { time: ['2026-12-02T11:00', '2026-12-02T12:00', '2026-12-02T13:00'], uv_index: [1.6, 2.2, 2.0] };
  const at = s => new Date(s).getTime();
  assert.deepEqual(uvBlock(at('2026-12-02T12:30'), d, h), { value: 2, level: 'Low', when: 'now', peakToday: 2 });
  assert.equal(uvBlock(at('2026-12-02T06:00'), d, h).when, 'today');
  const eve = uvBlock(at('2026-12-02T19:00'), d, h);
  assert.equal(eve.when, 'tomorrow'); assert.equal(eve.value, 4); assert.equal(eve.level, 'Moderate');
  assert.equal(uvLevel(7), 'High'); assert.equal(uvLevel(11), 'Extreme');
});

test('sun times are the next sunrise and sunset', () => {
  const d = { sunrise: ['2026-12-02T07:02', '2026-12-03T07:03'], sunset: ['2026-12-02T16:21', '2026-12-03T16:22'] };
  const at = s => new Date(s).getTime();
  const iso = s => new Date(s).toISOString();
  assert.deepEqual(sunTimes(at('2026-12-02T12:00'), d), { sunrise: iso('2026-12-03T07:03'), sunset: iso('2026-12-02T16:21'), next: 'sunset' });
  assert.deepEqual(sunTimes(at('2026-12-02T19:00'), d), { sunrise: iso('2026-12-03T07:03'), sunset: iso('2026-12-03T16:22'), next: 'sunrise' });
  // unix seconds (what the API sends) give the same answer
  const u = { sunrise: d.sunrise.map(x => at(x) / 1000), sunset: d.sunset.map(x => at(x) / 1000) };
  assert.deepEqual(sunTimes(at('2026-12-02T19:00'), u), sunTimes(at('2026-12-02T19:00'), d));
});

import { HOME } from '../lib/build.js';
test('location comes from the environment, not the stored config', async () => {
  let asked;
  const f = await buildFeed({ config: { lat: 41.88, lon: -87.63, timeZone: 'Europe/London' },
    sources: { weather: async cfg => { asked = cfg; return null; } } });
  assert.equal(asked.lat, HOME.lat); assert.equal(asked.lon, HOME.lon); assert.equal(asked.timeZone, HOME.timeZone);
  assert.equal(f.config.city, HOME.city); assert.equal(f.timeZone, HOME.timeZone);
});

import { steadyPage } from '../lib/steady.js';
test('steady page: week states, streak, adherence', () => {
  const settings = { weekStart: 'Mon', plan: [
    { day: 'Mon', name: 'Full shoulder rehab', kind: 'Training' }, { day: 'Tue', name: 'Legs', kind: 'Training' },
    { day: 'Wed', name: 'Full shoulder rehab', kind: 'Training' }, { day: 'Thu', name: 'Legs', kind: 'Training' },
    { day: 'Fri', name: 'Rehab', kind: 'Training' }, { day: 'Sat', name: 'Upper', kind: 'Training' }, { day: 'Sun', name: 'Rest', kind: 'Off' }] };
  const logs = [{ date: '2026-11-30', type: 'Full shoulder rehab', status: 'complete' }, { date: '2026-12-01', type: 'Legs', status: 'partial' }];
  const p = steadyPage({ settings, logs, today: '2026-12-02' });   // a Wednesday
  assert.deepEqual(p.week.map(d => d.state), ['done', 'partial', 'today', 'planned', 'planned', 'planned', 'rest']);
  assert.equal(p.today.name, 'Full shoulder rehab'); assert.equal(p.today.status, 'todo');
  assert.deepEqual(p.adherence, { completed: 1, planned: 3 });
  assert.equal(p.week[0].day, 'Mon');
});

import { queueTodo } from '../lib/handlers.js';
test('frame changes queue for the phone, which applies them on its next sync', async () => {
  const mem = { store: { todos: [{ id: 'a', title: 'Milk', list: 'Groceries' }, { id: 'b', title: 'Call mom', list: 'Reminders' }] } };
  const db = { get: async k => mem[k], merge: async (k, v) => { mem[k] = { ...(mem[k] || {}), ...v }; } };
  await queueTodo({ type: 'todoDone', id: 'a', title: 'Milk', list: 'Groceries' }, { db });
  await queueTodo({ type: 'todoAdd', title: 'Book flights', list: 'Reminders' }, { db });
  assert.deepEqual(mem.store.todos.map(t => t.title), ['Call mom', 'Book flights']);   // frame sees it at once
  const r = await handleIngest({ type: 'reminders', items: [{ title: 'Milk', list: 'Groceries' }, { title: 'Call mom', list: 'Reminders' }] }, { db, today: '2026-12-03' });
  assert.equal(r.completeText, 'Milk'); assert.equal(r.addText, 'Book flights'); assert.equal(r.deleteText, '');
  assert.deepEqual(mem.store.todos.map(t => t.title).sort(), ['Book flights', 'Call mom']);
  assert.deepEqual(mem.store.todoQueue, []);
});
test('calendar events from the phone are stored', async () => {
  const mem = {}; const db = { get: async k => mem[k], merge: async (k, v) => { mem[k] = { ...(mem[k] || {}), ...v }; } };
  const r = await handleIngest({ type: 'events', items: JSON.stringify([{ title: 'Toastmasters', start: '2026-12-03T18:30:00-06:00', end: '2026-12-03T20:00:00-06:00', calendar: 'Home' }]) }, { db });
  assert.equal(r.count, 1); assert.equal(mem.store.events[0].start, '2026-12-04T00:30:00.000Z');
});

import { sp as spotifyRequest } from '../lib/spotify-pkce.js';
test('Spotify player replies that are plain text count as success', async () => {
  const real = globalThis.fetch;
  globalThis.fetch = async () => new Response('fxo5G6nW2gJ', { status: 200 });
  try { assert.deepEqual(await spotifyRequest('t', '/me/player/play', { method: 'PUT' }), { text: 'fxo5G6nW2gJ' }); }
  finally { globalThis.fetch = real; }
});
