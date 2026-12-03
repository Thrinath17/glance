// Loads dev/.env (git-ignored) into process.env. Imported first by server.js.
// Keys: GLANCE_CITY, GLANCE_LAT, GLANCE_LON, GLANCE_TZ, STEADY_PROJECT, GLANCE_KEY, PORT, GYM.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
const f = path.join(path.dirname(fileURLToPath(import.meta.url)), '.env');
if (fs.existsSync(f)) for (const line of fs.readFileSync(f, 'utf8').split('\n')) {
  const m = line.match(/^\s*([A-Z_][A-Z0-9_]*)\s*=\s*(.*?)\s*$/);
  if (m && !(m[1] in process.env)) process.env[m[1]] = m[2];
}
