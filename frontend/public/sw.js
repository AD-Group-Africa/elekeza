/*
 * Offline support for learners.
 *
 * Kept on the device: the app's own files, the learner pages that were opened,
 * and a short list of the learner's own answers from the server. Answers from
 * the server are always asked for first; the copy is used only when the
 * network fails. src/lib/deviceData.ts empties DATA at sign-in and sign-out,
 * so a shared tablet never shows one learner another learner's work.
 */
const STATIC = 'elekeza-static-v1';
const PAGES = 'elekeza-pages-v1';
const DATA = 'elekeza-data-v1';
const LIMITS = { [STATIC]: 300, [PAGES]: 60, [DATA]: 120 };

const PAGE_WAIT_MS = 6000;
const LESSON_WAIT_MS = 10000;
const PAGE_FRESH_MS = 24 * 60 * 60 * 1000;

const LEARNER_PAGE = /^\/(student-home|student-lessons|student-quizzes|progress|learner\/preferences|lesson\/\d+|quiz\/\d+)?$/;
const LESSON = /^\/api\/content\/lessons\/\d+(\/adapted)?$/;
const KEPT_DATA = [
  LESSON,
  /^\/api\/auth\/me$/,
  /^\/api\/progress\/(dashboard|lessons)$/,
  /^\/api\/quiz\/\d+\/start$/,
  /^\/api\/gamification\/student$/,
  /^\/api\/learner\/preferences$/,
  /^\/api\/accessibility-profiles\/\d+$/,
  /^\/api\/notifications(\/unread)?$/,
];

const OFFLINE_PAGE = `<!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>No internet · Elekeza</title><style>body{font-family:system-ui,sans-serif;background:#faf8ff;color:#2e1065;margin:0;min-height:100vh;display:grid;place-items:center}
main{max-width:26rem;padding:2rem;text-align:center;font-size:1.15rem;line-height:1.6}h1{font-size:1.6rem}
a,button{display:block;width:100%;box-sizing:border-box;min-height:52px;margin-top:1rem;padding:.8rem;border:2px solid #6d28d9;border-radius:12px;background:#6d28d9;color:#fff;font:inherit;font-weight:600;text-decoration:none;cursor:pointer}
a{background:#fff;color:#5b21b6}</style>
<main><h1>No internet right now</h1><p>This page has not been opened on this device before, so it needs the internet.</p>
<p>Lessons you have already opened still work.</p><button onclick="location.reload()">Try again</button><a href="/student-lessons">My lessons</a></main></html>`;

self.addEventListener('install', () => self.skipWaiting());

self.addEventListener('activate', (event) => {
  event.waitUntil(
    (async () => {
      for (const name of await caches.keys()) if (!(name in LIMITS)) await caches.delete(name);
      await self.clients.claim();
    })(),
  );
});

async function keep(cacheName, key, response) {
  const cache = await caches.open(cacheName);
  await cache.put(key, response);
  const keys = await cache.keys();
  for (const old of keys.slice(0, Math.max(0, keys.length - LIMITS[cacheName]))) await cache.delete(old);
}

/** Asks the network first. The copy is used when the network fails or takes longer than `waitMs`. */
async function networkFirst(event, cacheName, key, waitMs) {
  const cache = await caches.open(cacheName);
  const copy = await cache.match(key);
  const network = fetch(event.request).then(async (response) => {
    if (response.ok && !response.redirected) await keep(cacheName, key, response.clone());
    // signed out, or no longer allowed: the copy must not outlive that
    else if (response.status === 401 || response.status === 403) await cache.delete(key);
    return response;
  });
  if (!copy) return network;
  event.waitUntil(network.catch(() => undefined));
  const contenders = [network.catch(() => copy)];
  if (waitMs) contenders.push(new Promise((done) => setTimeout(() => done(copy), waitMs)));
  return Promise.race(contenders);
}

async function openPage(event, url) {
  try {
    if (LEARNER_PAGE.test(url.pathname)) return await networkFirst(event, PAGES, url.pathname, PAGE_WAIT_MS);
    return await fetch(event.request);
  } catch {
    // not an error status: the Android app replaces error pages with its own
    return new Response(OFFLINE_PAGE, { status: 200, headers: { 'Content-Type': 'text/html; charset=utf-8' } });
  }
}

async function appFile(request) {
  const copy = await caches.match(request, { cacheName: STATIC });
  if (copy) return copy;
  const response = await fetch(request);
  if (response.ok) await keep(STATIC, request, response.clone());
  return response;
}

self.addEventListener('fetch', (event) => {
  const { request } = event;
  if (request.method !== 'GET') return;
  const url = new URL(request.url);
  if (url.origin !== self.location.origin) return;
  if (request.mode === 'navigate') event.respondWith(openPage(event, url));
  // the names of these files change with their content, so a copy is never out of date
  else if (url.pathname.startsWith('/_next/static/')) event.respondWith(appFile(request));
  else if (KEPT_DATA.some((path) => path.test(url.pathname)))
    event.respondWith(networkFirst(event, DATA, url.pathname + url.search, LESSON.test(url.pathname) ? LESSON_WAIT_MS : 0));
});

/**
 * Moving between pages inside the app never asks for the page itself, so the
 * app names each learner page it opens and it is saved here with its files.
 */
async function savePage(path, files) {
  if (!LEARNER_PAGE.test(path)) return;
  const pages = await caches.open(PAGES);
  const copy = await pages.match(path);
  const age = copy ? Date.now() - Date.parse(copy.headers.get('date') || 0) : Infinity;
  let html;
  if (age < PAGE_FRESH_MS) html = await copy.text();
  else {
    const response = await fetch(path, { credentials: 'same-origin' });
    if (!response.ok || response.redirected) return;
    await keep(PAGES, path, response.clone());
    html = await response.text();
  }
  const named = html.match(/static\/(chunks|css|media)\/[^"'\\\s<>]+?\.(js|css|woff2)/g) || [];
  const needed = new Set([...named.map((file) => `/_next/${file}`), ...files]);
  const kept = await caches.open(STATIC);
  for (const file of needed) {
    if (!file.startsWith('/_next/static/') || (await kept.match(file))) continue;
    const response = await fetch(file);
    if (response.ok) await keep(STATIC, file, response);
  }
}

self.addEventListener('message', (event) => {
  const data = event.data || {};
  if (data.type === 'save-page' && typeof data.path === 'string' && Array.isArray(data.files))
    event.waitUntil(savePage(data.path, data.files).catch(() => undefined));
});
