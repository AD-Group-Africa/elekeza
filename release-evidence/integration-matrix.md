# ELEKEZA INTEGRATION MATRIX

Verified live 2026-10-02. "Tested" = evidence exists from this engagement (probe/journey/DB row).
"No secrets committed" verified: runtime creds live only in `backend/.env` / `ai-elewa/.env` / compose `.env` (gitignored).

| Integration | Status | Credential | Callback | Tested | Production Ready |
|---|---|---|---|---|---|
| **Database** (PostgreSQL, Flyway V1–V16) | **FUNCTIONAL** | DB_USER/DB_PASSWORD in backend/.env (not committed) | n/a | ✅ live queries, migrations, persistence rows, backup+restore drill | ✅ (host managed at pilot) |
| **AI** (ai-elewa → Groq, `AI_API_KEY`) | **FUNCTIONAL** (mock provider available but `real` default) | `AI_API_KEY` in ai-elewa/.env (not committed); internal handshake `INTERNAL_SECRET`/`X-Internal-Key` | n/a (backend→AI internal) | ✅ tutor/adaptive/simplify live 200s; AI-down + invalid-key degradation; retries (Retry-After honored); no secrets in browser | ⚠️ code-ready; **P0**: `INTERNAL_SECRET` empty ⇒ fail-open (frozen r2) — needs r3 |
| **M-Pesa / Daraja** | **PARTIAL — mock gateway** | none at runtime; compose slots `MPESA_CONSUMER_KEY/SECRET/PASSKEY/SHORTCODE/CALLBACK_URL` (empty by default) | `/api/payments/callback` — public by design, Safaricom ack shape, idempotent (checkoutRequestId key), amount-mismatch + replay rejected (verified in code + probes) | ✅ full initiate→STK(mock)→callback→payment chain, duplicate + tamper cases | ❌ needs real Daraja creds + `FEES_MPESA_MODE=live` + edge signature verification |
| **Email (SMTP)** | **NOT CONFIGURED** (wired-inert `JavaMailEmailProvider`; `EMAIL_PROVIDER=mock`) | none at runtime; compose `MAIL_*` slots exist | n/a | in-app notification persistence ✅; delivery ❌ (no provider) | ❌ needs MAIL_* creds |
| **SMS (Africa's Talking)** | **NOT CONFIGURED** (wired-inert `AfricaTalkingSmsProvider`; `SMS_PROVIDER=mock`) | none at runtime; compose `AFRICA_TALKING_*` slots exist | n/a | in-app ✅; delivery ❌ | ❌ needs API key + sender ID |
| **Safiri (transport/safety)** | **NOT IMPLEMENTED** | n/a | n/a | ❌ module does not exist (verified repo-wide) | ❌ build-or-descope decision required |
| **Storage** | **LOCAL DISK functional**; external (R2) not configured | `CLOUDFLARE_R2_*` compose slots exist (empty) | n/a | ✅ content upload → READY (id=6) | ⚠️ local-disk only for pilot; R2 post-pilot or with creds |
| **Redis** | **NOT USED** at runtime (template in compose) | `REDIS_PASSWORD` slot | n/a | n/a (not required for pilot) | ✅ optional |
| **Google OAuth** | **NOT CONFIGURED** (dead config; no flow in code) | `GOOGLE_CLIENT_ID/SECRET` slots | n/a | ❌ | ❌ implement-or-remove decision |
| **Observability** (Langfuse/Sentry) | **NOT CONFIGURED** | slots exist; Langfuse self-disables without keys (verified in boot log) | n/a | ❌ | ❌ needs DSNs (pilot-optional) |

## Notification provider test results (in-app channel)

| Notification | Generated | Recipient correct | Provider delivery |
|---|---|---|---|
| Welcome (onboarding) | ✅ on register/onboarding (notifications table) | learner self | mock only |
| Attendance marked | ✅ (notification rows on session save) | learner/guardian (in-app) | mock only |
| Quiz/progress | ✅ (progress/gamification events) | learner/guardian | mock only |
| Guardian message | ✅ but **sender-addressed only** (EL-NEW-02) | ❌ counterpart never receives | mock only |
| Safiri boarding/arrival | ❌ no Safiri module | — | — |
| Password reset | ✅ token persisted (`password_reset_tokens`); **no email sent** (enumeration-safe responses verified) | n/a until SMTP | ❌ |
| Queue/retry | in-app writes synchronous + audit-logged; provider queue/retry exists in provider interfaces but inert without creds | — | mock only |

## Key correction vs earlier notes

- AI service reads `AI_PROVIDER` / `AI_API_KEY` / `INTERNAL_SECRET` from `ai-elewa/.env` (config.py) — `GROQ_API_KEY` in `backend/.env` is a separate backend-side value.
- **P0 security finding (live-verified):** `ai-elewa/security.py` fails OPEN when `INTERNAL_SECRET` is unset (scratch instance: no-key POST → 422 schema error, not 401). Frozen release r2 must be superseded (r3) before any internet-facing deployment. Backend `dev-secret` fallback (`RealAiClient.kt:18`, `AiWebClientConfig.kt:15`) should also be removed (P2 hardening).






indows PowerShell Copyright (C) Microsoft Corporation. All rights reserved. Try the new cross-platform PowerShell https://aka.ms/pscore6 PS C:\Users\thrillerpark\Desktop\Flagship Projects\Elekeza> cd ..\frontend; npx tsc --noEmit; npx vitest run cd : Cannot find path 'C:\Users\

PASTED
Three test suites, three different problems. None of them is a mystery, and only one is a real bug.

1. Frontend: you ran from the wrong directory
   Your first command was cd ..\frontend from inside Elekeza, which landed nowhere (the cd failed). So npx ran in the repo root, found no local typescript or vitest, and downloaded the wrong packages (tsc@2.0.4 is a deprecated stub, not TypeScript). Vitest then ran from the root, which explains the failures:

window is not defined / document is not defined: the root-level run isn’t using the jsdom environment from your frontend Vitest config.
Cannot find package '@/lib/roles': the @ alias is defined in frontend/vite.config.ts (or vitest.config.ts), which wasn’t picked up.
Playwright Test did not expect test.describe(): Vitest swept up frontend/e2e/*.spec.ts, which are Playwright files and must not run under Vitest.
Fix:

powershell
cd "C:\Users\thrillerpark\Desktop\Flagship Projects\Elekeza\frontend"
npm install
npx tsc --noEmit
npx vitest run
If the e2e specs are still collected, exclude them in your Vitest config:

ts
test: {
environment: 'jsdom',
exclude: ['e2e/**', 'node_modules/**'],
}
Run Playwright separately with npx playwright test. The 34 tests that passed in that run (phone, format, pluralize, etc.) were pure-logic tests that don’t need the environment, so expect the rest to pass once you’re in the right folder.

2. ai-elewa (Python): 33 failures, two causes
   31 failures are ConnectError [WinError 10061] in test_edge_cases.py. Those tests make real HTTP calls to BASE_URL, and nothing is listening. Start the FastAPI server first (in another terminal, with whatever command you normally use, e.g. uvicorn main:app --port 8000), then rerun. Longer term, these should either carry a marker (like your existing live) so they’re deselected by default, or use FastAPI’s TestClient so they don’t need a running server. The TestClient route is better, since several of them are pure validation checks (422s, auth 401s) that don’t need a live server at all.

2 failures are No module named 'pytesseract' in test_ocr.py. Fix with:

powershell
pip install pytesseract
You also need the Tesseract binary installed, with TESSERACT_CMD in utils/ocr.py pointing at it. Alternatively, mock _configure_tesseract in those two tests, since they already patch _run_tesseract, and the import check is what’s breaking them.

3. Backend (Kotlin): one real failure
   432 tests ran and 1 failed:

GuardianRevocationAuthorizationTest > re-linking a revoked guardian reuses the row instead of creating a duplicate()
AssertionError at GuardianRevocationAuthorizationTest.kt:302
This is the only genuine code or test-logic issue. The test expects that re-linking a revoked guardian reuses the existing row, and the assertion at line 302 says that isn’t happening. Open the HTML report from the output (backend/build/reports/tests/test/index.html) to see the expected vs actual values. The likely culprits are:

the re-link path inserting a new row instead of reactivating the revoked one (a missing lookup by guardian/learner pair that includes revoked status), or
a unique constraint or a status filter that excludes revoked rows, so the lookup never finds the old row.
If you paste the test around line 302 and the re-link service method, I can pinpoint it. Since this is a guardian authorization path in a learner-safety product, it’s worth getting right rather than loosening the assertion.

Suggested order
Frontend: rerun from the correct directory (should clear nearly everything).
Python: start the server, install pytesseract, rerun.
Backend: look at the one guardian re-link failure.
Want me to dig into the guardian test if you send the two files?


Windows PowerShell Copyright (C) Microsoft Corporation. All rights reserved. Try the new cross-platform PowerShell https://aka.ms/pscore6 PS C:\Users\thrillerpark\Desktop\Flagship Projects\Elekeza> cd "C:\Users\thrillerpark\Desktop\Flagship Projects\Elekeza\frontend" PS C:\Users\thrillerpark

PASTED
The frontend is clean now: tsc --noEmit printed nothing (no type errors), and Vitest reports 14 files and 101 tests, all passing. That confirms the earlier failures were purely the wrong-directory run, not real bugs.

Two minor things in that output are worth a look, neither blocking:

1. Received true for a non-boolean attribute jsx (in the Celebration and LearningCompanion tests)

This is almost certainly a <style jsx> block (styled-jsx syntax) in those components. Plain React doesn’t understand that attribute, so it lands on the DOM element as a warning. It’s harmless to the tests, but it means either styled-jsx isn’t set up in your Vite build (so those styles may not be applying in the real app either) or it’s a leftover from a Next.js pattern. Search for <style jsx in src/features/learner/components/ and switch to CSS modules, Tailwind classes, or a regular <style> tag if styled-jsx isn’t intended.

2. Vite config warning about configLoader: 'native'

vitest.config.ts uses ESM import syntax but is being loaded as CommonJS. Either add "type": "module" to frontend/package.json or rename the file to vitest.config.mts. Setting "type": "module" can affect other config files (like a postcss.config.js or tailwind.config.js using module.exports), so renaming to .mts is the lower-risk option.

Separately, npm install reported 17 vulnerabilities, including 1 critical and 2 high. Run npm audit to see which packages are affected before you ship. Many are often dev-only dependencies, but the critical one is worth checking. I’d avoid npm audit fix --force blindly, since it can introduce breaking major-version bumps.

That leaves two items from the earlier run:

Python (ai-elewa): start the FastAPI server and install pytesseract (plus the Tesseract binary), then rerun.
Backend: the single failing GuardianRevocationAuthorizationTest re-link case. If you paste the test around line 302 and the re-link service method, I can find the cause.
Also, you haven’t run the Playwright e2e specs yet. Those need the app and backend running, so they’re a separate step once the above is settled.





Claude is AI and can make mistakes.
SELECT

EXPORT

Claude finished the response
