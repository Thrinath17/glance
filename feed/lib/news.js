// Morning news: five sections, at most five stories each, every story with its full article text so the
// frame can open it at once (Android 4.4's browser can't load today's news sites). Sources are public
// RSS feeds; a story is kept only when its article can be read in full at the original site.
//   ranking = how many outlets carry the story + how high the editors placed it + how fresh it is
import crypto from 'node:crypto';
import { parseHTML, DOMParser } from 'linkedom';
import { Readability } from '@mozilla/readability';

const env = typeof process !== 'undefined' ? process.env : {};
// Local outlets: set GLANCE_LOCAL_FEEDS="Name|https://feed, Name|https://feed" for another city.
const localFeeds = () => (env.GLANCE_LOCAL_FEEDS || '').split(',').map(s => s.trim().split('|')).filter(p => p.length === 2);
// These two sites mix in politics; keep only what is about films.
function FILM() { return /\b(films?|movies?|actors?|actress|heroine|director|trailer|teaser|song|box office|shoot(ing)?|cinema|poster|look|sequel|OTT)\b/i; }
export const SECTIONS = [
  { id: 'local', name: 'Local', feeds: [['NBC 5', 'https://www.nbcdfw.com/news/local/feed/'], ['CBS Texas', 'https://www.cbsnews.com/texas/latest/rss/main'],
    ['FOX 4', 'https://www.fox4news.com/rss/category/local-news'], ['WFAA', 'https://www.wfaa.com/feeds/syndication/rss/news/local']] },
  { id: 'tech', name: 'Tech', feeds: [['BBC', 'https://feeds.bbci.co.uk/news/technology/rss.xml'], ['TechCrunch', 'https://techcrunch.com/feed/'],
    ['Ars Technica', 'https://feeds.arstechnica.com/arstechnica/index'], ['Engadget', 'https://www.engadget.com/rss.xml'], ['The Verge', 'https://www.theverge.com/rss/index.xml']] },
  { id: 'politics', name: 'Global politics', feeds: [['BBC', 'https://feeds.bbci.co.uk/news/world/rss.xml'], ['Al Jazeera', 'https://www.aljazeera.com/xml/rss/all.xml'],
    ['NPR', 'https://feeds.npr.org/1014/rss.xml'], ['NPR', 'https://feeds.npr.org/1004/rss.xml'], ['France 24', 'https://www.france24.com/en/rss']],
    boost: /\b(president|prime minister|minister|government|elections?|vote[sd]?|parliament|congress|senate|sanctions?|treaty|summit|nato|un|eu|war|ceasefire|military|troops|missiles?|strikes?|diplomats?|talks|veto(es|ed)?|coup|protests?|court|tariffs?|trump|putin|zelensky|xi|modi|netanyahu)\b/i },
  // Interests: each topic keeps its own place(s) in the section; `star` lifts the people and teams that matter.
  { id: 'sports', name: 'Sports', topics: [
    { name: 'Cricket', take: 1, feeds: [['ESPNcricinfo', 'https://www.espncricinfo.com/rss/content/story/feeds/0.xml'], ['Indian Express', 'https://indianexpress.com/section/sports/cricket/feed/'],
      ['Hindustan Times', 'https://www.hindustantimes.com/feeds/rss/cricket/rssfeed.xml'], ['BBC', 'https://feeds.bbci.co.uk/sport/cricket/rss.xml']] },
    { name: 'Formula 1', take: 1, maxAgeH: 72, feeds: [['Motorsport', 'https://www.motorsport.com/rss/f1/news/'], ['Autosport', 'https://www.autosport.com/rss/f1/news/'],
      ['ESPN', 'https://www.espn.com/espn/rss/f1/news'], ['BBC', 'https://feeds.bbci.co.uk/sport/formula1/rss.xml']] },
    { name: 'NFL', take: 1, feeds: [['ESPN', 'https://www.espn.com/espn/rss/nfl/news'], ['CBS Sports', 'https://www.cbssports.com/rss/headlines/nfl/']] },
    { name: 'Dallas Stars', take: 1, maxAgeH: 96, min: 700, star: /\bDallas\b|\bStars\b/, feeds: [['NBC 5', 'https://www.nbcdfw.com/tag/dallas-stars/feed/'],
      ['ESPN', 'https://www.espn.com/espn/rss/nhl/news', /\bDallas\b|\bStars\b/], ['Blades of Teal', 'https://bladesofteal.com/feed/']] },
    { name: 'Soccer', take: 1, maxAgeH: 72, star: /haaland|mbapp/i, like: /man(chester)? city|real madrid|norway|\bfrance\b|champions league|world cup/i, feeds: [
      ['BBC', 'https://feeds.bbci.co.uk/sport/football/rss.xml'], ['BBC', 'https://feeds.bbci.co.uk/sport/football/teams/manchester-city/rss.xml'], ['ESPN', 'https://www.espn.com/espn/rss/soccer/news'],
      ['Managing Madrid', 'https://www.managingmadrid.com/rss/index.xml'], ['Sky Sports', 'https://www.skysports.com/rss/11679']] },
  ] },
  { id: 'entertainment', name: 'Entertainment', topics: [
    { name: 'Tollywood', take: 2, min: 600,
      star: /pawan kalyan|mahesh babu|\bNTR\b|allu arjun|ram charan|\bNani\b|vijay dev[ae]rakonda|prabhas/i,
      like: /chiranjeevi|bala(krishna|yya)|nagarjuna|venkatesh|ravi teja|rajamouli|sukumar|trivikram|koratala|prashanth neel|sandeep reddy vanga|boyapati|anil ravipudi|buchi babu|nag ashwin|prasanth varma|harish shankar|sujeeth|gopichand malineni|puri jagan|sekhar kammula|gowtam tinnanuri|vamshi paidipally|samantha|rashmika|sreeleela|pooja hegde|anushka|tamannaah|keerthy suresh|sai pallavi|nayanthara|janhvi|mrunal|srinidhi|meenakshi chaudhary|bhagyashri|shruti haasan|nidhhi/i,
      feeds: [['123telugu', 'https://www.123telugu.com/feed'], ['TeluguCinema', 'https://telugucinema.com/feed'], ['Indian Express', 'https://indianexpress.com/section/entertainment/telugu/feed/'],
        ['Hindustan Times', 'https://www.hindustantimes.com/feeds/rss/entertainment/telugu-cinema/rssfeed.xml'], ['Great Andhra', 'https://www.greatandhra.com/rss', FILM()], ['M9', 'https://www.m9.news/feed/', FILM()]] },
    { name: 'Hollywood', take: 2, feeds: [['Variety', 'https://variety.com/feed/'], ['Hollywood Reporter', 'https://www.hollywoodreporter.com/feed/'], ['Deadline', 'https://deadline.com/feed/']] },
    { name: 'Bollywood', take: 1, most: 1, shared: true, feeds: [['Hindustan Times', 'https://www.hindustantimes.com/feeds/rss/entertainment/bollywood/rssfeed.xml'],
      ['Indian Express', 'https://indianexpress.com/section/entertainment/bollywood/feed/'], ['Bollywood Hungama', 'https://www.bollywoodhungama.com/rss/news.xml']] },
  ] },
];
export const MAX_STORIES = 5;
const UA = 'Mozilla/5.0 (compatible; GlanceReader/1.0)';

// Shopping, betting, listings and video-only posts aren't news.
const SKIP = /\b(deals?|coupons?|promo code|discount|% off|save \$|on sale|black friday|gift guide|best .* to buy|is down to|how to watch|where to watch|odds|picks|predictions?|best bets|start 'em|fantasy|horoscope|quiz|crossword|wordle|podcast|newsletter|live updates?|mock draft|live stream|full list|movie posters?|new photos?|photos?:|pics?:|video :|review|dates, (loc|times))\b/i;
const SKIP_URL = /\/(video|videos|live|podcast|podcasts|audio|programmes|gallery|shopping|deals|sounds)\//i;

const text = s => String(s || '').replace(/\s+/g, ' ').trim();
function plain(html) {
  const h = String(html || ''); if (!/[<&]/.test(h)) return text(h);
  const { document } = parseHTML(`<!doctype html><html><body>${h}</body></html>`);
  for (const e of document.querySelectorAll('script,style,figure,img')) e.remove();
  return text(document.body.textContent);
}

// ---------------------------------------------------------------- RSS / Atom
export function parseFeed(xml, source) {
  const doc = new DOMParser().parseFromString(String(xml).trim(), 'text/xml');
  const child = (n, ...names) => { for (const name of names) for (const c of n.children) if (c.tagName.toLowerCase() === name) return c; return null; };
  return [...doc.querySelectorAll('item, entry')].map((n, i) => {
    const link = child(n, 'link');
    const url = text((link && (link.getAttribute('href') || link.textContent)) || '');
    const when = new Date(text((child(n, 'pubdate', 'published', 'updated', 'dc:date') || {}).textContent));
    return { title: plain((child(n, 'title') || {}).textContent), desc: plain((child(n, 'description', 'summary') || {}).textContent),
      url, source, at: isNaN(when) ? null : when.getTime(), pos: i };
  }).filter(x => x.title && /^https:\/\//.test(x.url));
}

// ---------------------------------------------------------------- ranking
const STOP = new Set('the a an and or of to in on at for from by with after before over as is are was were be been it its his her their this that how why what who when new says say said will has have had not no more than about into out up off amid report reports sources update us'.split(' '));
export function keywords(t) {
  return new Set(String(t).toLowerCase().replace(/[’']s\b/g, '').replace(/[^a-z0-9 ]+/g, ' ').split(' ').filter(w => w.length > 1 && !STOP.has(w)).map(w => w.length > 4 ? w.replace(/(ing|ed|es|s|e)$/, '') : w));
}
export function sameStory(a, b) {
  let n = 0; for (const w of a) if (b.has(w)) n++;
  return n >= 3 && n / Math.min(a.size, b.size) >= .5;
}
/** Groups the same story across outlets, best first. Each group's items are in order of preference. */
export function rank(items, { now = Date.now(), boost = null, star = null, like = null, maxAgeH = 36 } = {}) {
  const groups = [];
  for (const x of items) {
    if (SKIP.test(x.title) || SKIP_URL.test(x.url)) continue;
    if (x.at && (now - x.at > maxAgeH * 3600e3 || x.at - now > 3600e3)) continue;
    const k = keywords(x.title);
    const g = groups.find(q => q.items.some(y => y.url === x.url) || q.keys.some(z => sameStory(z, k)));
    if (g) { if (!g.items.some(y => y.url === x.url)) { g.items.push(x); g.keys.push(k); } } else groups.push({ items: [x], keys: [k] });
  }
  for (const g of groups) {
    const one = x => 2 * Math.max(0, 1 - x.pos / 15) + 2 * Math.exp(-(x.at ? (now - x.at) / 3600e3 : 12) / 12);
    g.items.sort((a, b) => one(b) - one(a));
    g.outlets = [...new Set(g.items.map(x => x.source))];
    const all = g.items.map(x => x.title).join(' '), lead = g.items[0].desc;
    g.score = (star && star.test(all) ? 5 : star && star.test(lead) ? 2.5 : like && like.test(all) ? 2 : 0) + one(g.items[0]) + 3 * (g.outlets.length - 1) + (boost && boost.test(g.items[0].title + ' ' + g.items[0].desc) ? 1.5 : 0);
  }
  return groups.sort((a, b) => b.score - a.score);
}

// ---------------------------------------------------------------- articles
const JUNK = /^(advertisement|related:?|read more|read also|also read|more:|see also|watch:|watch the .* (video|preview) below|listen:|sign up|subscribe|follow us|click here|get (the|our|more|breaking)|download|copyright|©|this (article|story) (was|originally)|share this|recommended|story continues|loading|published |updated |add cbs news|view bio|logo text|when you purchase|accuracy and availability|[a-z]+\.? \d{1,2}, 20\d\d\b.{0,40}$|\S+\s?\S*$)|\d+ min read$|is an? ([\w-]+ ){0,4}(writer|reporter|editor|journalist) (at|for|with|covering)\b/i;
const JUNK_CASE = /^By[A-Z]|\(\d+:\d\d\)$/;   // glued bylines, video captions with a running time
const BROADCAST = /\(SOUNDBITE OF|, (HOST|BYLINE):/;   // radio transcripts don't read as articles
/** Readable article → ordered blocks: { t: 'p'|'h'|'q'|'li', x } or { t: 'img', src, x: caption }. */
export function extractArticle(html, url) {
  const { document } = parseHTML(html);
  const meta = (...names) => { for (const n of names) { const m = document.querySelector(`meta[property="${n}"],meta[name="${n}"]`); if (m && text(m.getAttribute('content'))) return text(m.getAttribute('content')); } return null; };
  const abs = u => { try { const x = new URL(String(u || '').trim(), url); return x.protocol === 'https:' ? x.href : null; } catch { return null; } };
  const image = abs(meta('og:image', 'twitter:image')), site = meta('og:site_name'), desc = meta('og:description', 'description');
  for (const img of document.querySelectorAll('img')) {   // lazy images keep the real address elsewhere
    const s = img.getAttribute('data-src') || img.getAttribute('data-lazy-src') || ((img.getAttribute('srcset') || img.getAttribute('data-srcset') || '').split(/,\s+/).pop() || '').trim().split(/\s+/)[0];
    if (s && !/^data:/.test(s)) img.setAttribute('src', s);
  }
  const a = new Readability(document, { charThreshold: 400 }).parse();
  if (!a || !a.content) return null;
  const body = parseHTML(`<!doctype html><html><body>${a.content}</body></html>`).document.body;
  const blocks = []; const seen = new Set(); const key = u => { try { return new URL(u).pathname.split('/').pop(); } catch { return u; } };
  if (image) seen.add(key(image));
  const heading = text(a.title);
  const push = (t, x) => { const s = text(x); if (!s || (t !== 'h' && (JUNK.test(s) || JUNK_CASE.test(s))) || seen.has(s) || s === heading) return; seen.add(s); blocks.push({ t, x: s.slice(0, 3000) }); };
  (function walk(n) {
    for (const c of n.childNodes) {
      if (c.nodeType === 3) { if (text(c.textContent).length > 40) push('p', c.textContent); continue; }
      if (c.nodeType !== 1) continue;
      const tag = c.tagName.toLowerCase();
      if (tag === 'p') { const im = c.querySelector('img'); if (im) picture(im, null); push('p', c.textContent); }
      else if (/^h[1-6]$/.test(tag)) push('h', c.textContent);
      else if (tag === 'blockquote') push('q', c.textContent);
      else if (tag === 'li') push('li', c.textContent);
      else if (tag === 'figure') { const im = c.querySelector('img'); if (im) picture(im, c.querySelector('figcaption')); }
      else if (tag === 'img') picture(c, null);
      else if (!/^(script|style|table|form|button|iframe|svg|video|audio|aside)$/.test(tag)) walk(c);
    }
  })(body);
  function picture(im, cap) {
    const src = abs(im.getAttribute('src')); const w = Number(im.getAttribute('width') || 999);
    if (!src || w < 200 || /\.(svg|gif)(\?|$)/i.test(src) || seen.has(key(src))) return;
    seen.add(key(src)); blocks.push({ t: 'img', src, x: text(cap && cap.textContent).slice(0, 240) });
  }
  // Start at the first real paragraph (bylines and dates come before it); end before topic tags and stray headings.
  const first = blocks.findIndex(b => b.t === 'p' && b.x.length >= 60);
  if (first < 0 || blocks.some(b => BROADCAST.test(b.x))) return null;
  blocks.splice(0, first, ...blocks.slice(0, first).filter(b => b.t === 'img'));
  while (blocks.length && (blocks[blocks.length - 1].t === 'h' || (blocks[blocks.length - 1].t === 'li' && blocks[blocks.length - 1].x.length < 40))) blocks.pop();
  const chars = blocks.reduce((n, b) => n + (b.t === 'img' ? 0 : b.x.length), 0);
  return { title: text(a.title), byline: text(a.byline).replace(/^by\s+/i, '').slice(0, 90) || null, site, desc, image, blocks: blocks.slice(0, 120), chars };
}

/** Two or three lines for the front page: whole sentences, about 130–230 characters. */
export function summarize(desc, art) {
  const clean = s => text(s).replace(/\s*(The post .* appeared first on .*|Continue reading.*|Read more.*|\[…\]|\[\.\.\.\])$/i, '').trim();
  const cut = /(…|\.\.\.)$/;
  let s = clean(desc);
  if (!s || cut.test(s) || s.length > 300) { const d = clean(art && art.desc); s = d && !cut.test(d) && d.length <= 300 ? d : ''; }
  const body = ((art && art.blocks) || []).filter(b => b.t === 'p' && b.x.length > 50).map(b => b.x);
  if (s && !/[.!?”"]$/.test(s)) s += '.';
  const norm = x => x.toLowerCase().replace(/[^a-z0-9]/g, '').slice(0, 40);
  for (const p of body.slice(0, 3)) {
    if (s.length >= 130) break;
    for (const q of p.match(/[^.!?]+(?:[.!?](?![\s”"])[^.!?]*)*[.!?]+[”"]?|[^.!?]+$/g) || [p]) {
      const z = q.trim(); if (norm(s).includes(norm(z)) || (s && s.length + z.length > 240)) break;
      s = (s + ' ' + z).trim(); if (s.length >= 130) break;
    }
  }
  if (s.length > 260) s = s.slice(0, 257).replace(/\s+\S*$/, '') + '…';
  return s;
}

// ---------------------------------------------------------------- building the paper
async function getText(url, fetchImpl, ms) {
  const r = await fetchImpl(url, { headers: { 'user-agent': UA, accept: 'text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8' }, signal: AbortSignal.timeout(ms) });
  if (!r.ok) throw new Error(`HTTP ${r.status}`);
  return (await r.text()).slice(0, 4e6);
}
const MIN_CHARS = 900;   // shorter means a paywall teaser or a video page
/** The best readable stories from some feeds: at most `want`, varied across outlets, best first. */
async function pick({ feeds, want, boost, star, like, maxAgeH, min = MIN_CHARS, shared = false, perOutlet = 2, topic = null }, { now, fetchImpl, image, onError }) {
  const lists = await Promise.all(feeds.map(async ([name, url, only]) => {
    try { return parseFeed(await getText(url, fetchImpl, 8000), name).filter(x => !only || only.test(x.title)); } catch (e) { onError(url, e.message); return []; }
  }));
  const groups = rank(lists.flat(), { now, boost, star, like, maxAgeH }).filter(g => !shared || g.outlets.length > 1);
  const out = [], spare = [], count = {}, people = new Set();
  const who = r => ((star && star.exec(r.x.title)) || [''])[0].toLowerCase();
  // In rank order, a few at a time; stop once enough stories have a readable article.
  for (let i = 0; i < Math.min(groups.length, 20) && out.length < want; i += 3) {
    const got = await Promise.all(groups.slice(i, i + 3).map(async g => {
      for (const x of g.items.slice(0, 2)) {
        try { const a = extractArticle(await getText(x.url, fetchImpl, 7000), x.url); if (a && a.chars >= min) return { g, x, a }; onError(x.url, a ? `short (${a.chars})` : 'not an article'); } catch (e) { onError(x.url, e.message); }   // then the next outlet
      }
      return null;
    }));
    for (const r of got) {
      if (!r || out.length >= want) continue;
      if ((count[r.x.source] || 0) >= perOutlet || (who(r) && people.has(who(r)))) { spare.push(r); continue; }   // variety first…
      count[r.x.source] = (count[r.x.source] || 0) + 1; people.add(who(r)); out.push(r);
    }
  }
  out.push(...spare.slice(0, want - out.length));                               // …then fill up
  // Some picture hosts refuse the cloud: take the first picture that really loads (the story's own, else one from the text).
  await Promise.all(out.map(async r => {
    const inText = r.a.blocks.filter(b => b.t === 'img').map(b => b.src);
    r.hero = null;
    for (const u of [r.a.image, ...inText].filter(Boolean).slice(0, 3)) if (await loads(u, fetchImpl)) { r.hero = u; break; }
    if (!r.hero && r.a.image) onError(r.a.image, 'picture');
    r.a.blocks = r.a.blocks.filter(b => b.src !== r.hero || b.t !== 'img');
  }));
  return out.map(r => ({ score: r.g.score, story: {
    id: crypto.createHash('sha1').update(r.x.url).digest('hex').slice(0, 12), topic, title: r.x.title, summary: summarize(r.x.desc, r.a), source: r.x.source,
    also: r.g.outlets.filter(o => o !== r.x.source), url: r.x.url, at: r.x.at ? new Date(r.x.at).toISOString() : null, byline: r.a.byline,
    image: r.hero ? image(r.hero) : null, body: r.a.blocks.map(b => b.t === 'img' ? { ...b, src: image(b.src) } : b),
  } }));
}
async function section(s, ctx) {
  let chosen;
  if (s.topics) {
    // Every topic gets its places first; places a quiet topic leaves empty go to the others' next best (never past `most`).
    const got = await Promise.all(s.topics.map(t => pick({ ...t, topic: t.name, want: t.most || t.take + 2 }, ctx)));
    chosen = got.flatMap((g, i) => g.slice(0, s.topics[i].take)).slice(0, MAX_STORIES);
    const rest = got.flatMap((g, i) => g.slice(s.topics[i].take)).sort((a, b) => b.score - a.score);
    for (const r of rest) if (chosen.length < MAX_STORIES && !chosen.some(c => c.story.id === r.story.id)) chosen.push(r);
    chosen.sort((a, b) => b.score - a.score);
  } else {
    const local = s.id === 'local' ? localFeeds() : [];
    chosen = await pick({ ...s, feeds: local.length ? local : s.feeds, want: MAX_STORIES }, ctx);
  }
  return { id: s.id, name: s.name, stories: chosen.map(c => c.story) };
}
export async function buildNews({ now = Date.now(), fetchImpl = fetch, key = '', sections = SECTIONS, onError = () => {} } = {}) {
  const out = [];
  const image = u => imagePath(u, key);
  await Promise.all(sections.map(async (s, i) => { out[i] = await section(s, { now, fetchImpl, image, onError }); }));
  return { v: 1, generatedAt: new Date(now).toISOString(), sections: out };
}

// ---------------------------------------------------------------- pictures
// News pictures live on many hosts the frame can't reach itself. Each address is signed here, so the
// picture route only ever fetches addresses this module produced (no open proxy, no key in the URL).
const sign = (u, key) => crypto.createHmac('sha256', key).update(u).digest('hex').slice(0, 24);
export const imagePath = (u, key) => `/glanceNews/image?u=${encodeURIComponent(u)}&s=${sign(u, key)}`;
const PICTURE = /^image\/(jpe?g|png|webp)/;
const ask = (u, fetchImpl, ms) => fetchImpl(String(u), { headers: { 'user-agent': UA, accept: 'image/jpeg,image/png' }, signal: AbortSignal.timeout(ms) });
async function loads(u, fetchImpl) {
  try { const r = await ask(u, fetchImpl, 6000), ok = r.ok && PICTURE.test(r.headers.get('content-type') || ''); if (r.body) await r.body.cancel(); return ok; } catch { return false; }
}
export async function fetchImage(u, s, key, fetchImpl = fetch) {
  const bad = (status, m) => Object.assign(new Error(m), { status });
  if (!key || !u || String(s) !== sign(String(u), key)) throw bad(403, 'bad signature');
  const r = await ask(u, fetchImpl, 10000);
  const type = r.headers.get('content-type') || '';
  if (!r.ok || !PICTURE.test(type)) throw bad(502, 'no picture');
  const body = Buffer.from(await r.arrayBuffer());
  if (body.length > 6e6) throw bad(502, 'too large');
  return { type, body };
}
