// Spotify on the Mac hub with PKCE (no client secret). One-time: open http://127.0.0.1:8787/spotify/login
// on this Mac and approve. The refresh token is kept in dev/.state.json (git-ignored), never on the frame.
// Spotify with PKCE (no client secret). Shared by the cloud feed and the Mac hub.
import crypto from 'node:crypto';
export const REDIRECT = 'http://127.0.0.1:8787/spotify/callback';
const SCOPES = 'user-read-playback-state user-modify-playback-state user-read-currently-playing user-read-recently-played playlist-read-private user-library-read';
let CLIENT_ID = '';
export function setClientId(id) { CLIENT_ID = String(id || '').trim(); }
export function clientId() { return CLIENT_ID; }
const b64url = b => b.toString('base64').replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
export function loginUrl(db) {
  const verifier = b64url(crypto.randomBytes(48)), state = b64url(crypto.randomBytes(12));
  db.merge('spotifyAuth', { verifier, state });
  return 'https://accounts.spotify.com/authorize?' + new URLSearchParams({
    client_id: clientId(), response_type: 'code', redirect_uri: REDIRECT, scope: SCOPES, state,
    code_challenge_method: 'S256', code_challenge: b64url(crypto.createHash('sha256').update(verifier).digest()),
  });
}
export async function callback(db, q) {
  const a = (await db.get('spotifyAuth')) || {};
  if (!q.code || q.state !== a.state) throw new Error('state mismatch');
  const r = await fetch('https://accounts.spotify.com/api/token', { method: 'POST', headers: { 'content-type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ grant_type: 'authorization_code', code: q.code, redirect_uri: REDIRECT, client_id: clientId(), code_verifier: a.verifier }) });
  const j = await r.json();
  if (!j.refresh_token) throw new Error('no refresh token: ' + (j.error_description || j.error));
  await db.merge('spotifyAuth', { refresh: j.refresh_token, access: j.access_token, exp: Date.now() + j.expires_in * 1000 - 60e3, verifier: null, state: null });
}
export async function accessToken(db) {
  const a = (await db.get('spotifyAuth')) || {};
  if (!a.refresh) return null;
  if (a.access && Date.now() < a.exp) return a.access;
  const r = await fetch('https://accounts.spotify.com/api/token', { method: 'POST', headers: { 'content-type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ grant_type: 'refresh_token', refresh_token: a.refresh, client_id: clientId() }), signal: AbortSignal.timeout(8000) });
  const j = await r.json();
  if (!j.access_token) throw new Error('spotify refresh failed');
  await db.merge('spotifyAuth', { access: j.access_token, refresh: j.refresh_token || a.refresh, exp: Date.now() + j.expires_in * 1000 - 60e3 });
  return j.access_token;
}
const API = 'https://api.spotify.com/v1';
export async function sp(token, p, opts = {}) {
  const r = await fetch(API + p, { ...opts, headers: { authorization: `Bearer ${token}`, 'content-type': 'application/json' }, signal: AbortSignal.timeout(8000) });
  if (r.status === 204) return null;
  if (!r.ok) { const t = await r.text(); throw Object.assign(new Error(`spotify ${r.status}`), { status: r.status, body: t.slice(0, 200) }); }
  // Player endpoints (play, pause, next…) may answer 200 with a plain-text id rather than JSON: that's success.
  const t = await r.text(); if (!t) return null;
  try { return JSON.parse(t); } catch { return { text: t }; }
}
// Everything the music page shows: now playing, queue, playlists, recently played (real covers only).
export async function snapshot(token) {
  const img = (imgs, max = 640) => { const l = (imgs || []).slice().sort((a, b) => (b.width || 0) - (a.width || 0)); return (l.find(i => (i.width || 0) <= max) || l[0] || {}).url || null; };
  const [p, q, pl, rec] = await Promise.all([
    sp(token, '/me/player').catch(() => null),
    sp(token, '/me/player/queue').catch(() => null),
    sp(token, '/me/playlists?limit=12').catch(() => null),
    sp(token, '/me/player/recently-played?limit=12').catch(() => null),
  ]);
  const it = p && p.item;
  const track = t => t && { name: t.name, artist: (t.artists || []).map(a => a.name).join(', '), art: img(t.album && t.album.images, 300), uri: t.uri };
  return {
    connected: true,
    isPlaying: !!(p && p.is_playing),
    track: it ? it.name : null, artist: it ? (it.artists || []).map(a => a.name).join(', ') : null, album: it && it.album ? it.album.name : null,
    art: it ? img(it.album && it.album.images, 300) : null, artLarge: it ? img(it.album && it.album.images, 640) : null,
    progressMs: p ? p.progress_ms || 0 : 0, durationMs: it ? it.duration_ms : 0,
    shuffle: !!(p && p.shuffle_state), repeat: p ? p.repeat_state : 'off',
    device: p && p.device ? { id: p.device.id, name: p.device.name, type: p.device.type, volume: p.device.volume_percent } : null,
    queue: ((q && q.queue) || []).slice(0, 6).map(track),
    playlists: ((pl && pl.items) || []).filter(Boolean).map(x => ({ id: x.id, uri: x.uri, name: x.name, image: img(x.images, 300), owner: x.owner && x.owner.display_name })),
    recent: ((rec && rec.items) || []).map(x => track(x.track)).filter((t, i, a) => t && a.findIndex(y => y.uri === t.uri) === i).slice(0, 8),
  };
}
/** Run a command; if Spotify has no active device, hand playback to the iPhone (or any device it can see)
 *  and retry. Throws {notice} with a plain explanation when nothing can play. */
export async function controlSmart(token, cmd, deviceId) {
  try { return await control(token, cmd, deviceId); }
  catch (e) {
    if (e.status === 403) throw Object.assign(e, { notice: 'Spotify Premium is needed to control playback from Glance' });
    if (e.status !== 404) throw e;
    const d = ((await sp(token, '/me/player/devices').catch(() => null)) || {}).devices || [];
    const pick = d.find(x => x.type === 'Smartphone') || d.find(x => !x.is_restricted) || d[0];
    if (!pick) throw Object.assign(e, { notice: 'Open Spotify on your iPhone, then try again' });
    await sp(token, '/me/player', { method: 'PUT', body: JSON.stringify({ device_ids: [pick.id], play: cmd.type === 'play' }) });
    if (cmd.type === 'play') return null;
    await new Promise(r => setTimeout(r, 600));
    return control(token, cmd, pick.id);
  }
}
export async function control(token, cmd, deviceId) {
  const q = deviceId ? `?device_id=${encodeURIComponent(deviceId)}` : '';
  switch (cmd.type) {
    case 'play': return sp(token, `/me/player/play${q}`, { method: 'PUT' });
    case 'pause': return sp(token, `/me/player/pause${q}`, { method: 'PUT' });
    case 'next': return sp(token, `/me/player/next${q}`, { method: 'POST' });
    case 'previous': return sp(token, `/me/player/previous${q}`, { method: 'POST' });
    case 'shuffle': return sp(token, `/me/player/shuffle?state=${!!cmd.value}${deviceId ? '&device_id=' + deviceId : ''}`, { method: 'PUT' });
    case 'volume': return sp(token, `/me/player/volume?volume_percent=${Math.max(0, Math.min(100, Math.round(+cmd.value || 0)))}${deviceId ? '&device_id=' + deviceId : ''}`, { method: 'PUT' });
    case 'seek': return sp(token, `/me/player/seek?position_ms=${Math.max(0, Math.round(+cmd.value || 0))}`, { method: 'PUT' });
    case 'playlist': return sp(token, `/me/player/play${q}`, { method: 'PUT', body: JSON.stringify({ context_uri: String(cmd.uri) }) });
    case 'track': return sp(token, `/me/player/play${q}`, { method: 'PUT', body: JSON.stringify({ uris: [String(cmd.uri)] }) });
    // play a track inside its playlist/album/show (or a list of tracks for Liked Songs / Recently played)
    case 'context':
      if (cmd.uri === 'liked' || !String(cmd.uri || '').includes(':')) return sp(token, `/me/player/play${q}`, { method: 'PUT', body: JSON.stringify({ uris: (cmd.uris || []).slice(0, 100), offset: cmd.offset ? { uri: cmd.offset } : undefined }) });
      return sp(token, `/me/player/play${q}`, { method: 'PUT', body: JSON.stringify({ context_uri: String(cmd.uri), offset: cmd.offset ? { uri: String(cmd.offset) } : undefined }) });
    default: throw new Error('unknown spotify command');
  }
}

// ---------------------------------------------------------------- library browsing (Spotify app sections)
const pic = (imgs, max = 300) => { const l = (imgs || []).slice().sort((a, b) => (b.width || 0) - (a.width || 0)); return (l.find(i => (i.width || 0) <= max) || l[l.length - 1] || {}).url || null; };
const trackRow = (t, image) => t && t.uri && ({ type: t.type || 'track', name: t.name, sub: (t.artists || []).map(a => a.name).join(', ') || (t.show && t.show.name) || '', uri: t.uri,
  image: pic((t.album && t.album.images) || t.images, 120) || image || null, duration: t.duration_ms || 0 });
export async function library(token, kind) {
  switch (kind) {
    case 'playlists': { const j = await sp(token, '/me/playlists?limit=50');
      return [{ type: 'liked', name: 'Liked Songs', sub: 'Playlist', uri: 'liked', image: null }]
        .concat((j.items || []).filter(Boolean).map(p => ({ type: 'playlist', name: p.name, sub: 'Playlist · ' + ((p.owner && p.owner.display_name) || ''), uri: p.uri, image: pic(p.images) }))); }
    case 'albums': { const j = await sp(token, '/me/albums?limit=50'); return (j.items || []).map(x => x.album).filter(Boolean).map(a => ({ type: 'album', name: a.name, sub: (a.artists || []).map(r => r.name).join(', '), uri: a.uri, image: pic(a.images) })); }
    case 'podcasts': { const j = await sp(token, '/me/shows?limit=50'); return (j.items || []).map(x => x.show).filter(Boolean).map(s => ({ type: 'show', name: s.name, sub: s.publisher, uri: s.uri, image: pic(s.images) })); }
    case 'liked': { const j = await sp(token, '/me/tracks?limit=50'); return (j.items || []).map(x => trackRow(x.track)).filter(Boolean); }
    case 'recent': { const j = await sp(token, '/me/player/recently-played?limit=50'); return (j.items || []).map(x => trackRow(x.track)).filter((t, i, a) => t && a.findIndex(y => y.uri === t.uri) === i); }
    default: return [];
  }
}
export async function tracks(token, uri) {
  if (uri === 'liked') return { uri, tracks: await library(token, 'liked') };
  const [, type, id] = String(uri).split(':');
  // Spotify's 2026 API: playlist contents come from /items (each entry's track is in `item`); /tracks is 403 for new apps.
  if (type === 'playlist') { const j = await sp(token, `/playlists/${id}/items?limit=100&additional_types=track,episode`); return { uri, tracks: (j.items || []).map(x => trackRow(x.item || x.track)).filter(Boolean) }; }
  if (type === 'album') { const a = await sp(token, `/albums/${id}`); const im = pic(a.images, 120); return { uri, tracks: ((a.tracks && a.tracks.items) || []).map(t => trackRow(t, im)).filter(Boolean) }; }
  if (type === 'show') { const j = await sp(token, `/shows/${id}/episodes?limit=50`); return { uri, tracks: (j.items || []).filter(Boolean).map(e => ({ type: 'episode', name: e.name, sub: (e.release_date || '') + (e.duration_ms ? ' · ' + Math.round(e.duration_ms / 60000) + ' min' : ''), uri: e.uri, image: pic(e.images, 120), duration: e.duration_ms })) }; }
  return { uri, tracks: [] };
}
