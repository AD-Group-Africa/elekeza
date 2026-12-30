/** Probe failing browser mutations and record exact HTTP status + body. */
import { createRequire } from 'node:module';
import path from 'node:path';
import { mkdirSync } from 'node:fs';

const require = createRequire(path.resolve('frontend/package.json'));
const { chromium } = require('playwright');
const BASE = 'http://localhost:3000';
const OUT = path.resolve('sprint2-evidence/browser/shots');
mkdirSync(OUT, { recursive: true });

const browser = await chromium.launch();
const log = [];

async function session(email, password) {
  const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
  const page = await ctx.newPage();
  page.on('response', async (r) => {
    if (!r.url().includes('/api/')) return;
    if (r.status() >= 400) {
      let body = '';
      try { body = (await r.text()).slice(0, 300); } catch {}
      log.push({ status: r.status(), method: r.request().method(), url: r.url(), body });
    }
  });
  await page.goto(`${BASE}/login`);
  await page.fill('#login-email', email);
  await page.fill('#login-password', password);
  await Promise.all([
    page.waitForURL((u) => !u.pathname.startsWith('/login'), { timeout: 25000 }).catch(() => {}),
    page.getByRole('button', { name: /^Login$/ }).click(),
  ]);
  await page.waitForLoadState('networkidle').catch(() => {});
  return { ctx, page };
}

const admin = await session('schooladmin@elekeza.app', 'schooladmin123');
await admin.page.goto(`${BASE}/classes`);
await admin.page.waitForLoadState('networkidle').catch(() => {});
await admin.page.screenshot({ path: path.join(OUT, 'probe-classes-before.png'), fullPage: true });
await admin.page.locator('#class-name').fill(`Probe Blue ${Date.now()}`);
await admin.page.locator('#class-grade').fill('Grade 4');
const createResp = admin.page.waitForResponse((r) => r.url().includes('/api/attendance/classes') && r.request().method() === 'POST', { timeout: 20000 }).catch(() => null);
await admin.page.getByRole('button', { name: /Create class/i }).click();
const cr = await createResp;
log.push({ note: 'create class response', status: cr ? cr.status() : 'NO RESPONSE', body: cr ? (await cr.text()).slice(0, 400) : '' });
await admin.page.waitForTimeout(2500);
await admin.page.screenshot({ path: path.join(OUT, 'probe-classes-after.png'), fullPage: true });

const guardian = await session('parent@elekeza.app', 'parent123');
await guardian.page.goto(`${BASE}/guardian/communication`);
await guardian.page.waitForLoadState('networkidle').catch(() => {});
await guardian.page.getByPlaceholder('Type a message to the teacher…').fill(`Probe message ${Date.now()}`);
const sendResp = guardian.page.waitForResponse((r) => r.url().includes('/messages') && r.request().method() === 'POST', { timeout: 20000 }).catch(() => null);
await guardian.page.getByRole('button', { name: 'Send message' }).click();
const sr = await sendResp;
log.push({ note: 'send message response', status: sr ? sr.status() : 'NO RESPONSE', body: sr ? (await sr.text()).slice(0, 400) : '' });
await guardian.page.waitForTimeout(2500);
await guardian.page.screenshot({ path: path.join(OUT, 'probe-messaging-after.png'), fullPage: true });

await admin.ctx.close();
await guardian.ctx.close();
await browser.close();
console.log(JSON.stringify(log, null, 2));
