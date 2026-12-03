// Google Calendar via the REST API with a stored refresh token. Returns today's and tomorrow's events.
export async function googleAccessToken({ clientId, clientSecret, refreshToken }, fetchImpl = fetch) {
  const r = await fetchImpl('https://oauth2.googleapis.com/token', {
    method: 'POST', headers: { 'content-type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ client_id: clientId, client_secret: clientSecret, refresh_token: refreshToken, grant_type: 'refresh_token' }),
    signal: AbortSignal.timeout(6000),
  });
  if (!r.ok) throw new Error(`google token ${r.status}`);
  return (await r.json()).access_token;
}

const MEET = /(https:\/\/(meet\.google\.com|[\w.-]*zoom\.us|teams\.microsoft\.com)\/[^\s"<>]+)/;
export function shapeEvent(e) {
  const allDay = !!(e.start && e.start.date);
  const link = e.hangoutLink || ((e.description || '').match(MEET) || [])[1] || ((e.location || '').match(MEET) || [])[1] || null;
  return {
    id: e.id, title: e.summary || '(No title)', allDay,
    start: allDay ? e.start.date : e.start.dateTime, end: allDay ? e.end.date : e.end.dateTime,
    location: e.location && !MEET.test(e.location) ? e.location : null, meetUrl: link,
  };
}

export async function fetchEvents({ accessToken, timeMin, timeMax, calendarId = 'primary' }, fetchImpl = fetch) {
  const u = new URL(`https://www.googleapis.com/calendar/v3/calendars/${encodeURIComponent(calendarId)}/events`);
  u.search = new URLSearchParams({ timeMin, timeMax, singleEvents: 'true', orderBy: 'startTime', maxResults: '25' }).toString();
  const r = await fetchImpl(u, { headers: { authorization: `Bearer ${accessToken}` }, signal: AbortSignal.timeout(6000) });
  if (!r.ok) throw new Error(`calendar ${r.status}`);
  const j = await r.json();
  return (j.items || []).filter(e => e.status !== 'cancelled').map(shapeEvent);
}
