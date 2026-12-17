import test from 'node:test';
import assert from 'node:assert/strict';
import { parseFeed, rank, extractArticle, summarize, buildNews, imagePath, fetchImage } from '../lib/news.js';

const NOW = Date.parse('2026-12-16T13:00:00Z');
const item = (title, url, mins = 60, desc = 'A short description.') => `<item><title><![CDATA[${title}]]></title><link>${url}</link><description>${desc}</description><pubDate>${new Date(NOW - mins * 60e3).toUTCString()}</pubDate></item>`;
const rss = (...i) => `<?xml version="1.0"?><rss version="2.0"><channel><title>T</title><link>https://t.example</link>${i.join('')}</channel></rss>`;
const P = 'This is a long enough paragraph about the event that happened in the city, with details from officials. ';
const page = (n = 14, extra = '') => `<html><head><meta property="og:image" content="https://img.example/a.jpg"><meta property="og:description" content="Officials explain what happened."><title>T</title></head><body><article><h1>Big event</h1><p>By Someone</p><p>December 16, 2026</p>${Array.from({ length: n }, (_, i) => `<p>${i} ${P}</p>`).join('')}${extra}<p>Sign up for our newsletter</p><ul><li>Texas</li><li>Crime</li></ul></article></body></html>`;

test('news: RSS and Atom parse to the same shape', () => {
  const a = parseFeed(rss(item('Fire &amp; rescue', 'https://x.example/1')), 'X');
  assert.equal(a.length, 1); assert.equal(a[0].title, 'Fire & rescue'); assert.equal(a[0].url, 'https://x.example/1'); assert.equal(a[0].at, NOW - 3600e3);
  const b = parseFeed('<feed xmlns="http://www.w3.org/2005/Atom"><entry><title>Chip plant opens</title><link rel="alternate" href="https://y.example/2"/><updated>2026-12-16T10:00:00Z</updated><summary>S</summary></entry></feed>', 'Y');
  assert.equal(b[0].url, 'https://y.example/2'); assert.equal(b[0].at, Date.parse('2026-12-16T10:00:00Z'));
});
test('news: a story carried by several outlets leads; shopping, video and old stories are dropped', () => {
  const x = (title, source, url, pos = 5, h = 2) => ({ title, desc: '', source, url, pos, at: NOW - h * 3600e3 });
  const g = rank([x('City council passes budget', 'A', 'https://a/1', 0), x('Plane crash near Kaufman investigated', 'A', 'https://a/2'), x('Investigators detail Kaufman plane crash', 'B', 'https://b/1'),
    x('Best TV deals today', 'A', 'https://a/3', 0), x('Storm footage', 'A', 'https://a/video/4', 0), x('Old museum story', 'A', 'https://a/5', 0, 60)], { now: NOW });
  assert.deepEqual(g.map(q => q.items[0].url), ['https://a/2', 'https://a/1']);
  assert.deepEqual(g[0].outlets, ['A', 'B']);
});
test('news: article text starts at the first paragraph and drops bylines, sign-ups and tags', () => {
  const a = extractArticle(page(), 'https://x.example/1');
  assert.match(a.blocks[0].x, /^0 This is/); assert.match(a.blocks.at(-1).x, /^13 This is/); assert.equal(a.image, 'https://img.example/a.jpg');
  assert.equal(extractArticle(page(14, '<p>(SOUNDBITE OF MUSIC) and then a long line follows for the transcript text here.</p>'), 'https://x.example/1'), null);
});
test('news: summaries are whole sentences of two or three lines', () => {
  const art = { desc: '', blocks: [{ t: 'p', x: 'The council voted 9-4 on Tuesday night after a long debate. It takes effect in January.' }, { t: 'p', x: P }] };
  const s = summarize('Dallas has a new budget', art);
  assert.ok(s.startsWith('Dallas has a new budget. The council voted 9-4')); assert.ok(s.length <= 260);
  assert.ok(summarize('x'.repeat(20) + ' word'.repeat(100), { desc: 'word '.repeat(80), blocks: [{ t: 'p', x: 'word '.repeat(200) }] }).length <= 260);
});
test('news: at most five readable stories per section; a paywalled story falls back to another outlet', async () => {
  const web = {
    'https://a.example/rss': rss(item('Mayor resigns after budget vote', 'https://a.example/pay'), ...Array.from({ length: 8 }, (_, i) => item(`Unique${i} subject${i} topic${i}`, `https://a.example/${i}`))),
    'https://b.example/rss': rss(item('Mayor resigns following budget vote', 'https://b.example/free'), ...Array.from({ length: 8 }, (_, i) => item(`Other${i} matter${i} thing${i}`, `https://b.example/${i}`))),
  };
  const fetchImpl = async u => u.endsWith('/rss') ? (web[u] ? new Response(web[u]) : new Response('', { status: 403 })) : u.endsWith('.jpg') ? new Response('j', { status: u.includes('img.example') ? 200 : 403, headers: { 'content-type': 'image/jpeg' } }) : new Response(page(u.endsWith('/pay') ? 1 : 14));
  const n = await buildNews({ now: NOW, key: 'k', fetchImpl, sections: [{ id: 't', name: 'T', perOutlet: 3, feeds: [['A', 'https://a.example/rss'], ['B', 'https://b.example/rss'], ['C', 'https://down.example/rss']] }] });
  const s = n.sections[0].stories;
  assert.equal(s.length, 5); assert.equal(s[0].url, 'https://b.example/free'); assert.deepEqual(s[0].also, ['A']);
  assert.ok(s.every(x => x.body.length && x.summary && x.image.startsWith('/glanceNews/image?')));
  assert.ok(!JSON.stringify(n).includes('"k"'));
});
test('news: pictures need a valid signature', async () => {
  const q = new URL('http://x' + imagePath('https://img.example/a.jpg', 'k')).searchParams;
  const ok = async () => new Response('jpg', { headers: { 'content-type': 'image/jpeg' } });
  assert.equal((await fetchImage(q.get('u'), q.get('s'), 'k', ok)).type, 'image/jpeg');
  await assert.rejects(fetchImage('https://169.254.169.254/', q.get('s'), 'k', ok), { status: 403 });
});
test('news: topics keep their places, stars lead, Bollywood is capped, quiet topics are filled by others', async () => {
  const many = (h, words) => rss(...words.map((w, i) => item(w, `https://${h}.example/${i}`, 60 + i)));
  const web = {
    'https://tolly.example/rss': many('tolly', ['Village drama announces music launch', 'Comedy sequel begins regular shoot', 'Prabhas wraps final schedule']),
    'https://holly.example/rss': many('holly', ['Studio unveils winter slate', 'Festival jury named today', 'Director signs space epic', 'Network renews hospital series']),
    'https://b1.example/rss': many('b1', ['Famous actor opens charity hospital Mumbai', 'Lone gossip item here']), 'https://b2.example/rss': many('b2', ['Actor opens charity hospital in Mumbai']),
  };
  const fetchImpl = async u => u.endsWith('/rss') ? new Response(web[u] || '', { status: web[u] ? 200 : 404 }) : new Response(page());
  const f = n => [[n, `https://${n}.example/rss`]];
  const n = await buildNews({ now: NOW, key: 'k', fetchImpl, sections: [{ id: 'e', name: 'E', topics: [
    { name: 'T', take: 2, star: /prabhas/i, feeds: f('tolly') }, { name: 'H', take: 2, perOutlet: 5, feeds: f('holly') }, { name: 'B', take: 1, most: 1, shared: true, feeds: [...f('b1'), ...f('b2')] }, { name: 'Quiet', take: 1, feeds: f('none') }] }] });
  const s = n.sections[0].stories, by = t => s.filter(x => x.topic === t).length;
  assert.equal(s.length, 5); assert.match(s[0].title, /Prabhas/); assert.equal(by('B'), 1); assert.equal(by('T'), 2); assert.equal(by('H'), 2);
  const m = await buildNews({ now: NOW, key: 'k', fetchImpl, sections: [{ id: 'e', name: 'E', topics: [{ name: 'T', take: 2, feeds: f('tolly') }, { name: 'Quiet', take: 2, feeds: f('none') }] }] });
  assert.equal(m.sections[0].stories.length, 3);
});
test('news: a picture that will not load is replaced by one from the article, or left out', async () => {
  const run = async okHost => (await buildNews({ now: NOW, key: 'k', sections: [{ id: 't', name: 'T', feeds: [['A', 'https://a.example/rss']] }], fetchImpl: async u => u.endsWith('/rss') ? new Response(rss(item('One story here', 'https://a.example/1')))
    : u.endsWith('.jpg') ? new Response('j', { status: u.includes(okHost) ? 200 : 403, headers: { 'content-type': 'image/jpeg' } }) : new Response(page(14, '<figure><img src="https://second.example/b.jpg"><figcaption>C</figcaption></figure>')) })).sections[0].stories[0];
  assert.match((await run('second.example')).image, /second\.example/); assert.equal((await run('nowhere')).image, null);
});
