/**
 * Sprint 2 browser demonstration (real Chromium via Playwright).
 *
 * Serves the already-built production frontend on :3000 and the dev backend on
 * :8096 (the API URL baked into that build). Synthetic records only.
 *
 * Usage: node scripts/sprint2_browser_verify.mjs
 * Evidence: sprint2-evidence/browser/*.png + results.json
 */
import { createRequire } from 'node:module';
import { mkdirSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';

const require = createRequire(path.resolve('frontend/package.json'));
const { chromium } = require('playwright');

const BASE = 'http://localhost:3000';
const OUT = path.resolve('sprint2-evidence/browser');
const SHOTS = path.resolve('sprint2-evidence/browser/shots');
mkdirSync(SHOTS, { recursive: true });

const runId = Date.now().toString(36);
const results = [];
const allConsoleErrors = [];

const ACCOUNTS = {
  schooladmin: { email: 'schooladmin@elekeza.app', password: 'schooladmin123' },
  teacher: { email: 'teacher@elekeza.app', password: 'teacher123' },
  guardian: { email: 'parent@elekeza.app', password: 'parent123' },
  learner: { email: 'student@elekeza.app', password: 'student123' },
};

function slug(s) {
  return s.replace(/[^a-z0-9]+/gi, '-').replace(/^-|-$/g, '').toLowerCase();
}

async function newSession(browser, role, viewport = { width: 1440, height: 900 }) {
  const context = await browser.newContext({ viewport });
  const page = await context.newPage();
  const errors = [];
  page.on('console', (m) => {
    if (m.type() === 'error') errors.push(`console: ${m.text()}`);
  });
  page.on('pageerror', (e) => errors.push(`pageerror: ${e.message}`));
  page.on('response', (r) => {
    if (r.status() >= 500) errors.push(`http ${r.status()} ${r.url()}`);
  });

  await page.goto(`${BASE}/login`, { waitUntil: 'domcontentloaded' });
  await page.fill('#login-email', ACCOUNTS[role].email);
  await page.fill('#login-password', ACCOUNTS[role].password);
  await Promise.all([
    page.waitForURL((u) => !u.pathname.startsWith('/login'), { timeout: 60000 }).catch(() => {}),
    page.getByRole('button', { name: /^Login$/ }).click(),
  ]);
  await page.waitForLoadState('networkidle').catch(() => {});
  const url = page.url();
  if (url.includes('/login')) {
    const body = (await page.locator('body').innerText()).slice(0, 400);
    throw new Error(`${role} login failed, still on /login. Page says: ${body}`);
  }
  return { context, page, errors, role };
}

async function visit(session, name, urlPath, opts = {}) {
  const { page } = session;
  const record = { role: session.role, name, path: urlPath, ok: false };
  try {
    const resp = await page.goto(`${BASE}${urlPath}`, { waitUntil: 'domcontentloaded', timeout: 90000 });
    await page.waitForLoadState('networkidle').catch(() => {});
    record.httpStatus = resp ? resp.status() : null;
    record.url = page.url();
    record.title = await page.title();
    record.h1 = await page
      .locator('h1')
      .first()
      .innerText({ timeout: 5000 })
      .catch(() => null);
    record.buttons = await page.locator('button:visible').count();
    record.links = await page.locator('a:visible').count();
    record.bodySnippet = (await page.locator('body').innerText()).slice(0, 300);
    if (opts.action) record.action = await opts.action(page, session);
    record.ok = (record.httpStatus ?? 200) < 400 && !page.url().includes('/login');
    record.screenshot = path.join(SHOTS, `${String(results.length + 1).padStart(2, '0')}-${slug(session.role)}-${slug(name)}.png`);
    await page.screenshot({ path: record.screenshot, fullPage: true });
  } catch (e) {
    record.error = e.message;
    record.screenshot = path.join(SHOTS, `${String(results.length + 1).padStart(2, '0')}-${slug(session.role)}-${slug(name)}-FAILED.png`);
    await page.screenshot({ path: record.screenshot, fullPage: true }).catch(() => {});
  }
  record.consoleErrors = [...new Set(session.errors)];
  session.errors.length = 0;
  allConsoleErrors.push(...record.consoleErrors);
  results.push(record);
  console.log(`${record.ok ? 'PASS' : 'FAIL'} ${session.role} ${urlPath}${record.error ? ' — ' + record.error : ''}`);
  return record;
}

const browser = await chromium.launch();
let failure = null;

try {
  // ── School administration ────────────────────────────────────────────────
  const admin = await newSession(browser, 'schooladmin');
  await visit(admin, 'School administration', '/admin');
  await visit(admin, 'Learner register', '/admin/learners');
  await visit(admin, 'Staff management', '/admin/staff');
  await visit(admin, 'Learner registration (import)', '/school/import', {
    action: async (page) => {
      const csv = [
        'firstName,lastName,grade,sneType,guardianEmail,guardianPhone,guardianName,guardianRelationship',
        `Sprint2A${runId},Demo,Grade 4,NONE,,,`,
        `Sprint2B${runId},Demo,Grade 5,DYSLEXIA,guardian.${runId}@example.invalid,+254700000001,Test Guardian,PARENT`,
      ].join('\n');
      const csvPath = path.join(tmpdir(), `sprint2-learners-${runId}.csv`);
      writeFileSync(csvPath, csv);
      await page.setInputFiles('#csv-file', csvPath);
      await page.getByRole('button', { name: /^Import .*\.csv$/ }).click();
      await page.getByText('Import complete').waitFor({ timeout: 20000 });
      const text = await page.locator('body').innerText();
      return {
        sawSuccess: text.includes('Import complete'),
        importedMention: text.match(/\d+\s+(learner|student)s?/i)?.[0] ?? null,
        credentialList: text.includes('Learner logins created'),
      };
    },
  });
  const classRecord = await visit(admin, 'Class management', '/classes', {
    action: async (page) => {
      const name = `Sprint 2 Blue ${runId}`;
      await page.locator('#class-name').fill(name);
      await page.locator('#class-grade').fill('Grade 4');
      await page.getByRole('button', { name: /Create class/i }).click();
      await page.getByText(`Class "${name}" created`).waitFor({ timeout: 15000 });
      const listed = await page.getByText(name, { exact: true }).count();
      return { className: name, createdVisible: listed > 0 };
    },
  });
  await visit(admin, 'Attendance', '/attendance');
  await visit(admin, 'Finance', '/finance');

  // ── Teacher ───────────────────────────────────────────────────────────────
  const teacher = await newSession(browser, 'teacher');
  await visit(teacher, 'Teacher dashboard', '/teacher');
  const students = await visit(teacher, 'Teacher students', '/teacher/students', {
    action: async (page) => {
      const rows = await page.locator('tbody tr').count();
      return { rows };
    },
  });
  await visit(teacher, 'Assessment results', '/teacher/quiz-results');
  await visit(teacher, 'Teacher messaging', '/teacher/communication');
  await visit(teacher, 'Teacher content', '/teacher/content');

  // ── Guardian (learner profile + messaging + reports) ──────────────────────
  const guardian = await newSession(browser, 'guardian');
  await visit(guardian, 'Guardian dashboard', '/guardian');
  const wards = await visit(guardian, 'Guardian wards', '/guardian/wards');
  const wardLink = await guardian.page.locator('a[href*="/guardian/wards/"]').first().getAttribute('href').catch(() => null);
  if (wardLink) {
    await visit(guardian, 'Learner profile (guardian ward)', wardLink);
  } else {
    results.push({ role: 'guardian', name: 'Learner profile (guardian ward)', ok: false, error: 'No ward link found on /guardian/wards' });
  }
  await visit(guardian, 'Guardian messaging', '/guardian/communication', {
    action: async (page) => {
      const msg = `Sprint 2 synthetic message ${runId}`;
      await page.getByPlaceholder('Type a message to the teacher…').fill(msg);
      await page.getByRole('button', { name: 'Send message' }).click();
      await page.getByText('Message sent!').waitFor({ timeout: 15000 });
      await page.getByText(msg).first().waitFor({ timeout: 15000 });
      return { sentVisible: true };
    },
  });
  await visit(guardian, 'Guardian reports', '/guardian/reports');

  // ── Learner ───────────────────────────────────────────────────────────────
  const learner = await newSession(browser, 'learner');
  await visit(learner, 'Learner home', '/student-home');
  await visit(learner, 'Learner lessons', '/student-lessons');
  await visit(learner, 'Learner progress', '/progress');
  await visit(learner, 'How I learn', '/learner/preferences');

  // ── Responsive (phone) ────────────────────────────────────────────────────
  const adminPhone = await newSession(browser, 'schooladmin', { width: 390, height: 844 });
  await visit(adminPhone, 'School administration (390px)', '/admin');
  const learnerPhone = await newSession(browser, 'learner', { width: 390, height: 844 });
  await visit(learnerPhone, 'Learner home (390px)', '/student-home');

  await admin.context.close();
  await teacher.context.close();
  await guardian.context.close();
  await learner.context.close();
  await adminPhone.context.close();
  await learnerPhone.context.close();
} catch (e) {
  failure = e.stack ?? String(e);
  console.error('RUN FAILED:', failure);
} finally {
  await browser.close();
}

const summary = {
  baseUrl: BASE,
  generatedAt: new Date().toISOString(),
  syntheticRunId: runId,
  pages: results.length,
  passed: results.filter((r) => r.ok).length,
  failed: results.filter((r) => !r.ok).length,
  consoleErrorCount: allConsoleErrors.length,
  runFailure: failure,
  results,
};
writeFileSync(path.join(OUT, 'results.json'), JSON.stringify(summary, null, 2));

const lines = [
  `# Sprint 2 browser run — ${summary.generatedAt}`,
  '',
  `Base: ${BASE} · pages: ${summary.pages} · passed: ${summary.passed} · failed: ${summary.failed}`,
  '',
  '| Role | Screen | Path | Result | Screenshot |',
  '|---|---|---|---|---|',
  ...results.map(
    (r) =>
      `| ${r.role} | ${r.name} | ${r.path} | ${r.ok ? 'PASS' : 'FAIL' + (r.error ? ': ' + r.error.replace(/\|/g, '/') : '')} | ${r.screenshot ? path.basename(r.screenshot) : '—'} |`,
  ),
];
writeFileSync(path.join(OUT, 'summary.md'), lines.join('\n'));
console.log(`\n${summary.passed}/${summary.pages} passed. Evidence in ${OUT}`);
if (failure) process.exitCode = 1;
