// Spotify Web API: read now playing and send controls. Playback happens on the iPhone (Spotify Connect).
const API = 'https://api.spotify.com/v1';

export async function spotifyAccessToken({ clientId, clientSecret, refreshToken }, fetchImpl = fetch) {
  const r = await fetchImpl('https://accounts.spotify.com/api/token', {
    method: 'POST',
    headers: { 'content-type': 'application/x-www-form-urlencoded', authorization: 'Basic ' + Buffer.from(`${clientId}:${clientSecret}`).toString('base64') },
    body: new URLSearchParams({ grant_type: 'refresh_token', refresh_token: refreshToken }), signal: AbortSignal.timeout(6000),
  });
  if (!r.ok) throw new Error(`spotify token ${r.status}`);
  return (await r.json()).access_token;
}

export function shapePlayer(p) {
  if (!p || !p.item) return { connected: true, isPlaying: false, track: null };
  const it = p.item, imgs = (it.album && it.album.images) || [];
  return {
    connected: true, isPlaying: !!p.is_playing,
    track: it.name, artist: (it.artists || []).map(a => a.name).join(', '), album: it.album ? it.album.name : '',
    art: (imgs.find(i => i.width && i.width <= 320) || imgs[0] || {}).url || null,
    artLarge: (imgs[0] || {}).url || null,
    progressMs: p.progress_ms || 0, durationMs: it.duration_ms || 0,
    device: p.device ? { id: p.device.id, name: p.device.name, type: p.device.type, volume: p.device.volume_percent } : null,
    shuffle: !!p.shuffle_state,
  };
}

export async function nowPlaying(token, fetchImpl = fetch) {
  const r = await fetchImpl(`${API}/me/player`, { headers: { authorization: `Bearer ${token}` }, signal: AbortSignal.timeout(6000) });
  if (r.status === 204) return { connected: true, isPlaying: false, track: null };
  if (!r.ok) throw new Error(`spotify player ${r.status}`);
  return shapePlayer(await r.json());
}

export async function playlists(token, fetchImpl = fetch) {
  const r = await fetchImpl(`${API}/me/playlists?limit=8`, { headers: { authorization: `Bearer ${token}` }, signal: AbortSignal.timeout(6000) });
  if (!r.ok) return [];
  return ((await r.json()).items || []).map(p => ({ id: p.id, uri: p.uri, name: p.name, image: ((p.images || []).slice(-1)[0] || {}).url || null }));
}

// cmd: play | pause | next | previous | volume {value} | playlist {uri}
export function controlRequest(cmd, deviceId) {
  const q = deviceId ? `?device_id=${encodeURIComponent(deviceId)}` : '';
  switch (cmd.type) {
    case 'play': return { method: 'PUT', path: `/me/player/play${q}` };
    case 'pause': return { method: 'PUT', path: `/me/player/pause${q}` };
    case 'next': return { method: 'POST', path: `/me/player/next${q}` };
    case 'previous': return { method: 'POST', path: `/me/player/previous${q}` };
    case 'volume': return { method: 'PUT', path: `/me/player/volume?volume_percent=${Math.max(0, Math.min(100, Math.round(Number(cmd.value) || 0)))}${deviceId ? '&device_id=' + encodeURIComponent(deviceId) : ''}` };
    case 'playlist': return { method: 'PUT', path: `/me/player/play${q}`, body: { context_uri: String(cmd.uri || '') } };
    default: throw new Error('unknown spotify command');
  }
}

export async function control(token, cmd, deviceId, fetchImpl = fetch) {
  const rq = controlRequest(cmd, deviceId);
  const r = await fetchImpl(API + rq.path, {
    method: rq.method, headers: { authorization: `Bearer ${token}`, 'content-type': 'application/json' },
    body: rq.body ? JSON.stringify(rq.body) : undefined, signal: AbortSignal.timeout(6000),
  });
  if (!r.ok && r.status !== 204) throw new Error(`spotify ${cmd.type} ${r.status}`);
}
