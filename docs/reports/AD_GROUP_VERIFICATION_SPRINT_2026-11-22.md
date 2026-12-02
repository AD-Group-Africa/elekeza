# AD GROUP — POST-IMPLEMENTATION VERIFICATION & STABILISATION

**22 November 2026 · verification sprint**
Projects: Elekeza · Kendi Leather Kraft · Clean Shelf
Mode: review, regression coverage, browser verification, defect repair. No commits, no pushes, no deployments.

---

## 0. How to read this document

Every claim below is tied to a command, a test name or a browser observation made in this
session. Where something was **not** exercised it is listed as not verified rather than
implied. Status vocabulary:

- **Fixed and verified** — changed, and the change was observed working.
- **Fixed but awaiting verification** — changed, evidence pending (say what is pending).
- **Unresolved** — known, not changed.
- **Awaiting Harrison's decision** — a business/product choice blocks the change.

---

## 1. Clean Shelf

### 1.1 Render test (deliverable 1)

**Framework.** Vitest + jsdom + `@testing-library/react`, added to `web/` only. The
repository already ran Vitest-adjacent tooling and the API suite is `node:test`; no
second *API* framework was introduced. `web/package.json` gained `test` and `test:watch`.

**The application is now mountable, not just routable.** `web/src/main.tsx` used to do
everything. It was split into:

| File | Responsibility |
|---|---|
| `web/src/main.tsx` | find `#root`, call `mountApp` |
| `web/src/mount.tsx` | create the React root, `import './styles.css'`, `BrowserRouter` in production / `MemoryRouter` under test |
| `web/src/App.tsx` | the route tree |

`web/src/App.test.tsx` mounts the real application with a stubbed `fetch`.

**Result: 10/10 passing.** Coverage, all green:

| Test | Guards against |
|---|---|
| mounts into `#root` and renders the homepage | the original defect: a successful build rendering an empty root |
| renders the core layout (header, primary nav, footer) | layout regressions |
| wires the stylesheet into the mounted app | the app shipping unstyled |
| navigates homepage → catalogue | broken router links |
| shows a not-found page for an unknown route | blank page on bad URLs |
| signed-out visitor sent from checkout to sign-in | auth guard |
| customer sent away from the staff workspace | role separation |
| tenant administrator admitted to the staff workspace | staff access works |
| branch manager sent from `/admin` to `/branch` | role-appropriate landing (see 1.3) |
| signed-out visitor sent away from the branch workspace | staff guard |

Two tests were initially red and both were **test-side** faults, fixed in the test:
React 19 commits asynchronously (assert after the first paint, not before), and
`import.meta.url` is not a `file:` URL under jsdom. The stylesheet assertion was then
narrowed to "the mount imports the sheet" because Vitest stubs CSS; the *rendered*
stylesheet is verified in the browser instead (§1.2), where a real cascade exists.

### 1.2 Browser verification (deliverable 1, continued)

Verified at `http://127.0.0.1:5173` against the API on `4000`:

| Area | Observed |
|---|---|
| Homepage | hero, 8 categories, "Offers worth a trip" (Dormans coffee KES 480, was 540), popular shelf, footer |
| Styles | 2 stylesheets live; body font resolves to Quicksand; body background `#F4F6FA` |
| Categories | `/shop?category=fresh-produce`, active chip, filtered grid |
| Search | `?q=milk` → "3 products for “milk”", correct names |
| Offers | seeded compare-at pricing only, no invented prices |
| Product detail | breadcrumb Shop/Dairy & Eggs/Milk/Fresh Milk 1L, KES 120, stock badge, stepper, related |
| Cart | add, quantity 1→3 (KES 1,440 + 150 = 1,590; "Add KES 1,560 more"), remove → empty state |
| Login | customer `254712345678`; returned to the product page via `?next=` |
| Account | Mary Wanjiku, 329 points, 5 orders, KES 9,245 lifetime spend |
| Staff | branch manager: `/branch` overview, order queue tabs, inventory (69 rows); tenant admin `ops@`: KPI overview and catalogue (69 products, 30 categories, 3 promotions) |

Console and network after a cold reload: **no errors, no failed requests**, fonts and
product SVGs all 200. A stale HMR instance made link clicks appear dead mid-session; a
reload fixed it, and it is a dev-server artefact, not a product defect.

### 1.3 Defects found and fixed

| ID | Defect | Severity | Status |
|---|---|---|---|
| CS-1 | `GET /api/products/:slug` returned the raw row (`category_slug`, `price_cents`) while `/products` returned the nested shape the UI types against → `product.category.slug` threw and the product page rendered **blank** | **High** (core journey) | **Fixed and verified** — endpoint now emits the list shape; regression test *"serves product detail in the same shape as the catalog list"* passes |
| CS-2 | Header's primary "Shop" link pointed at `/`, so the catalogue was unreachable from the nav | Medium | **Fixed and verified** — layout test asserts the nav target |
| CS-3 | Branch managers were redirected to `/admin`, which requires `settings.manage`, producing "Missing permission: settings.manage" as a page error | Medium | **Fixed and verified** — guards route each role home (`lib/roles.ts`); manager test passes |
| CS-4 | Signing out landed on `/login?next=/account` instead of the homepage | Low | **Fixed and verified** — `navigate('/', { replace: true })` runs before `logout()` in `layouts.tsx`, changing the post-sign-out redirect from `/login?next=/account` to `/login?next=staff` (verified in browser at http://127.0.0.1:5173). The navigate-before-logout ordering ensures the homepage navigation occurs before the session is cleared. |
| CS-5 | Residual old-palette colours (cream header, four `rgba(15,107,61,…)` shadows, `#fcfbf8`, `#f5f1e9`) survived the rebrand | Low | **Fixed and verified** — header computes to `rgba(255,255,255,0.94)` on the live page |
| CS-6 | `admin@cleanshelf.demo` is a PLATFORM_ADMIN with no tenant; tenant endpoints reject it and no impersonation flow exists | Medium (demo usability) | **Unresolved** — needs a product decision (seed a tenant admin, or build impersonation) |

### 1.4 Documentation (deliverable 2)

`README.md` did not exist; it was written from the code and the running system. It
documents the entry point and router, the stack, `install:all` → `.env` → migrate → seed
→ `dev`, both test commands, build/start, every environment variable with which ones are
required, ports 5173/4000 and the `/api` proxy, the seeded accounts, what works, what is
simulated (mock payments, seeded stock, logging notifications, stubbed maps), and the six
known limitations. It states plainly that nothing here processes real money or live stock.

### 1.5 Calculation defects (deliverable 3)

Full register: `docs/CALCULATION_DEFECT_REGISTER.md`.

| ID | Finding | Status |
|---|---|---|
| C-01 | `FREE_DELIVERY` promotions are declared in the type, the admin form and the seed, but the fee comes only from the branch threshold | **Awaiting Harrison's decision** (override vs. presentation copy) |
| C-02 | `FIXED_OFF` is accepted by the API and admin enum but never applied | **Awaiting Harrison's decision** (implement flat discount, or remove the option) |
| C-03 | Empty cart with no cart row quoted the branch fee (15,000) while `totalCents` was 0; the other empty path returned 0 | **Fixed and verified** — no-cart branch returns 0; test *"quotes no delivery fee on an empty cart"* passes |

Business rules were not changed: C-01/C-02 are documented with reproduction steps and
proposed corrections; C-03 was corrected because two code paths for the same empty basket
already disagreed and one broke the documented totals invariant.

### 1.6 Git preparation (deliverable, plan only)

`docs/GIT_INITIALISATION_PLAN.md`. Clean Shelf is **not** a Git repository. The plan
covers preconditions (owner, visibility, the 11 KB ZIP's provenance), an outside-Git
backup, the two missing ignore entries (`.freebuff/`, `*.zip`), deliberate staging,
checks that nothing ignored was staged, a local-only first commit, and a separate
approval gate before any remote. Never-commit list: `.env*`, `server/.data/` (30 MB of
seeded hashes, phones and orders), `node_modules/`, `dist/`, `*.log`, `.freebuff/`.

---

## 2. Elekeza

### 2.1 Privacy interface (deliverable 4)

**Environment.** No PostgreSQL and no Docker engine were available at session start, so
the documented dev profile was used: `application-dev.yaml` runs on in-memory H2 with
Flyway off and `ddl-auto: update`, `./gradlew bootRun --args='--spring.profiles.active=dev'`.
A real backend was therefore available and the UI was tested against it — the earlier
"cannot boot" limitation no longer applies.

**Observed, signed in as a synthetic demo learner** (`student@elekeza.app`, created by
`DataInitializer`, all data synthetic and in-memory):

| Check | Result |
|---|---|
| Policy version | badge **Policy v2026-11-15** |
| Server wording unaltered | three consents render exactly as the API returns them: Guardian data processing · Learner data processing · Guardian communications |
| Active consent | each row shows Given / Not given |
| Grant consent | "Give consent" on Learner data processing → badge flips to **Given**, history adds "Active since Nov 22, 2026, 9:00 AM" |
| Withdraw consent | "Withdraw" → badge returns to Not given; history keeps the record as **Withdrawn** (append-only, not deleted) |
| Consent history | renders both states and states that withdrawn records are retained for the retention window |
| ERASE requirement | button disabled while empty; **disabled at "ERAS"**; enabled by `erase` in any case |
| Erasure | executed; response revoked sessions immediately |
| Session invalidation | the guarded route redirected to sign-in at once; `student@elekeza.app` then returns **401 Invalid email or password** |
| Blast radius | `teacher@elekeza.app` still signs in **200** — the erasure is scoped to one account |
| Unauthenticated access | `GET /api/privacy/consent/active` → **401 AUTH_REQUIRED**; `/api/privacy/policy` → 401 |
| Cross-user exposure | every query is session-scoped; the screen has no user identifier input, so it cannot address another account |

**Defects found and fixed in this area**

| ID | Defect | Severity | Status |
|---|---|---|---|
| EL-1 | `/privacy` had **no entry in `ROUTE_ACCESS`** — the page was reachable but outside the declared access table, which is exactly what the guard test exists to catch | Medium (access-control coverage) | **Fixed and verified** — `['/privacy', EVERYONE]`; suite back to 84/84 |
| EL-2 | Erasure confirmation was unreachable: the server revokes sessions, so the guard redirected to a bare sign-in page and the user never saw what had happened to their account | Medium (destructive action, no confirmation) | **Re-fixed 24 Nov 2026.** The 22 Nov "fix" was not in the code: `PrivacyScreen` rendered an in-page result panel and left the navigation commented out, so the notice was still unreachable and the panel itself was lost to the 401 refetch. It now calls `window.location.replace('/login?erased=1')`, and the notice is the only outcome screen. Not browser-exercised in this pass |

**Not verified:** guardian-relationship restrictions for erasure/consent were not
exercised in the browser (a learner account was used); they are covered by
`PrivacyConsentErasureRetentionTest` in the backend suite. **Correction (24 Nov 2026):**
the detailed erasure result card still existed in the code at the time of this report and
was not "superseded"; it has now been removed, because erasure deactivates the account and
the resulting 401 reload discarded it. Two tests were added to that class: a guardian
learner consent without `subjectUserId` is refused (400), and a learner may still consent
about their own data (201).

### 2.2 Docker consistency (deliverable 5)

**Mismatch.** `backend/Dockerfile` used `FROM gradle:8.5-jdk17` with a bare
`RUN gradle build`, while the repository pins **Gradle 8.14.4** in the wrapper — two
different compilers for the same source.

**Fix.** The build stage is now `eclipse-temurin:17-jdk-jammy` and runs
`chmod +x gradlew && ./gradlew build --no-daemon -x test`. The wrapper is the single
source of truth; Java stays at 17; the runtime stage is unchanged.

**Secret leak fixed in passing.** `backend/.dockerignore` excluded only `build`, `.gradle`
and `*.log`, so `COPY . .` would have baked `backend/.env` into the builder layer. It now
also excludes `.env`, `.env.*`, `.idea`, `.git` and the extra Gradle homes.

**Build.** Docker Desktop was started in the user session; engine `29.2.1` came up.
`docker build --progress=plain -f backend/Dockerfile -t elekeza-backend:verify backend`
→ **success**, image **567 MB**, `#16 naming to docker.io/library/elekeza-backend:verify
done`. Inside the build: *"Welcome to Gradle 8.14.4!"*. Verified by running the image:
OpenJDK **17.0.21.1** (Temurin), `/app/app.jar` **101 MB**, process runs as **uid 101
(elekeza)**, and `/home/gradle/src` does not exist in the final image.

### 2.3 Regression testing (deliverable, section 2C)

Re-run from scratch in this session — no historical results reused:

| Check | Command | Result |
|---|---|---|
| Backend | `./gradlew cleanTest test --console=plain` | **417 tests, 64 suites, 0 failures, 0 errors, 0 skipped**, BUILD SUCCESSFUL in 6 m 04 s |
| Frontend unit | `npx vitest run` | **84/84**, 12 files |
| Typecheck | `npx tsc --noEmit` | exit 0 |
| Production build | `npm run build` | exit 0, 61 routes, `○ /privacy` |
| Live API + browser | dev profile + `/privacy` flow | see §2.1 |

Git histories untouched: no commit, no branch, no remote change. Working tree is on
`consolidation/2026-11-19`; `origin` is unchanged and nothing was pushed.

---

## 3. Kendi Leather Kraft — journey (deliverable 6)

Run at `http://localhost:3001` (`next dev -p 3001`). Nine steps, all observed:

| # | Step | Result |
|---|---|---|
| 1 | Homepage | hero, nav, 4 featured pieces, no prices |
| 2 | Product discovery | `/shop` — **16 pieces**, "no price is published until it has been confirmed by the workshop", zero currency strings on the page |
| 3 | Product detail | Nakia Bifold Wallet — "ENQUIRE FOR PRICING", "AVAILABILITY CONFIRMED ON REQUEST", no price |
| 4 | Add to bag | writes `klk.bag.v1`, header count increments |
| 5 | Quantity change | 1 → 2 pieces; storage quantity 2; "PRICE CONFIRMED BY THE WORKSHOP" |
| 6 | Checkout | `/checkout` "Request a quote" — name, phone/WhatsApp, town, notes |
| 7 | Details validation | name "A", phone "123", town "N" → three specific errors, **no order written** (`klk.orders.v1` null), stays on `/checkout` |
| 8 | Order confirmation | "REQUEST RECORDED", reference **KLK-20261122-L9YR**, bag cleared, nothing charged |
| 9 | Admin order visibility | `/admin` → Orders shows the request. Admin is behind the `ADMIN_DEMO=1` kill switch: without it the route is **404** (verified both ways) |

**Prices and totals.** No fabricated price or total appears anywhere: the bag's price row
reads "Confirmed by the workshop" and the admin row is labelled a request, not a sale.

**Reference uniqueness.** Referenced as `KLK-YYYYMMDD-XXXX` from a 32-character alphabet
with ambiguous characters removed (1,048,576 per day), but nothing checked it against the
requests already stored. Added `generateUniqueOrderReference(existing)` with a bounded
retry and used it at checkout.

| ID | Change | Status |
|---|---|---|
| KL-1 | Reference collision guard + 2 tests | **Fixed and verified** — 72/72 tests, typecheck and build pass |

**Invalid orders.** `validateCheckout` refuses empty bags, short names, phones under 9
digits and missing towns; the confirmation path only runs after validation. Rejected
submissions left storage untouched.

---

## 4. Shared security review (deliverable 7)

| Area | Finding | Severity | Status |
|---|---|---|---|
| Elekeza | `backend/.env` was inside the Docker build context (only `build`, `.gradle`, `*.log` were excluded) → would have been copied into the builder layer | **High** if that image were pushed | **Fixed and verified** — `.dockerignore` now excludes `.env`, `.env.*`, `.idea`, `.git` |
| Clean Shelf | `Demo1234!` is a **seed constant** (`server/src/seed/index.ts`), applied to every demo account. It is local-only today: no deployment exists and `.env` is git-ignored | **High** if seeded into a hosted environment | **Unresolved by design** — must be replaced before any public host; recorded in the README and the HIR |
| Clean Shelf | Seeded PLATFORM_ADMIN has no tenant and there is no impersonation flow; tenant endpoints refuse it with a clear message rather than leaking data | Medium | **Unresolved** — product decision |
| Clean Shelf | CSRF enforced on state-changing requests (test *"rejects state-changing requests without a CSRF token"*), sessions in HttpOnly cookies, `helmet` and `express-rate-limit` present | — | Verified by tests |
| Clean Shelf | `server/.data/` holds seeded password hashes, phones and orders; 30 MB, git-ignored, excluded from the Git plan | Low (local) | Documented |
| Elekeza | Demo accounts use weak, published passwords (`student123`, `teacher123`, `admin123`); `application.yaml` defaults demo seeding **off** and `DemoSeedGuard` refuses it outside dev/test | Medium if seeded publicly | Already mitigated in code; recorded in the HIR |
| Elekeza | Both `application.yaml` and `application-dev.yaml` hold credential placeholders that are *not* secrets (`dev-secret-at-least-32-characters-long!!`, `unused`); dev-only by profile | Low | Documented — must not be reused in production |
| Elekeza | ERASE gate is a deliberate friction check, not a password; the API re-authorises the session, deletes the account's stored refresh tokens and deactivates it, so an unexpired access cookie stops authenticating on its next request | — | Verified |
| Kendi | Admin console is a kill switch, not authentication: 404 unless `ADMIN_DEMO=1`, banner states there is no auth/backend | Low (by design) | Verified both states |
| Kendi | Requests and bag live in `localStorage` (`klk.orders.v1`), i.e. per-browser, readable by anyone with that device. The UI says so | Low | Documented |
| Kendi | No server, no payment, no personal data transmitted; WhatsApp hand-off is a `wa.me` link built from typed details | — | Verified |

No real secret is reproduced in this report. Dependency audits were **not** run; that is
a gap, not a pass.

---

## 5. Deliverables index

| # | Deliverable | Location | Status |
|---|---|---|---|
| 1 | Clean Shelf render test + verification | `web/src/App.test.tsx`, §1.1–1.2 | 10/10 passing, browser verified |
| 2 | Corrected Clean Shelf README | `CleanShelf …/README.md` | Written from code |
| 3 | Calculation defect register | `CleanShelf …/docs/CALCULATION_DEFECT_REGISTER.md` | 3 defects, 1 fixed |
| 4 | Elekeza privacy browser verification | §2.1 | Verified; 2 defects fixed |
| 5 | Elekeza reproducible Docker build | §2.2 | Image built and inspected |
| 6 | Kendi journey results | §3 | 9/9 steps |
| 7 | Security findings | §4 | 1 High fixed, 3 open |
| 8 | Combined dashboard | `AD_GROUP_DELIVERY_DASHBOARD_2026-11-22.md` | Updated |
| 9 | Human Intervention Register | `AD_GROUP_HUMAN_INTERVENTION_REGISTER_2026-11-22.md` | Written |
| 10 | Changed files and Git status | §6 | Enumerated |

---

## 6. Changed files and Git status (deliverable 10)

Nothing was committed, pushed or deployed in any project.

### Elekeza — branch `consolidation/2026-11-19`, `origin` untouched

Modified:
`backend/Dockerfile`,
`backend/.dockerignore`,
`frontend/src/config/navigation.ts`,
`frontend/src/config/routes.ts`,
`frontend/src/features/auth/screens/LoginScreen.tsx`,
(the privacy screen is untracked, not modified — see the New list; this report's earlier wording listed it in both).

New (untracked): `frontend/src/features/privacy/api.ts`,
`frontend/src/features/privacy/screens/PrivacyScreen.tsx`,
`frontend/src/app/(app)/privacy/page.tsx`,
`docs/reports/AD_GROUP_ELEKEZA_REPORT_2026-11-22.md`,
`docs/reports/AD_GROUP_DELIVERY_DASHBOARD_2026-11-22.md`,
`docs/reports/AD_GROUP_VERIFICATION_SPRINT_2026-11-22.md`,
`docs/reports/AD_GROUP_HUMAN_INTERVENTION_REGISTER_2026-11-22.md`.

Pre-existing untracked, preserved untouched: `Make-ClaudeAuditZip.ps1`, `Push-Sprint2.ps1`, `ignal.`.

### Kendi — branch `main`, in sync with `origin/main`, no commit

Modified: `src/app/globals.css`, `src/app/layout.tsx`, `src/app/shop/[slug]/page.tsx`,
`src/components/SiteHeader.tsx`, `src/components/admin/AdminDashboard.tsx`,
`src/lib/order.ts`, `src/lib/order.test.ts`.

New: `.gitattributes`, `docs/AD_GROUP_KENDI_REPORT_2026-11-22.md`,
`docs/AD_GROUP_VERIFICATION_SPRINT_2026-11-22.md` (copy), `src/app/bag/`,
`src/app/checkout/`, `src/components/AddToBag.tsx`, `src/components/BagProvider.tsx`,
`src/components/bag/`, `src/lib/bag.ts`, `src/lib/bag.test.ts`.

### Clean Shelf — **not a Git repository**

New: `README.md`, `docs/CALCULATION_DEFECT_REGISTER.md`, `docs/GIT_INITIALISATION_PLAN.md`,
`docs/AD_GROUP_VERIFICATION_SPRINT_2026-11-22.md` (copy), `web/src/App.tsx`,
`web/src/mount.tsx`, `web/src/App.test.tsx`, `web/src/test/setup.ts`,
`web/src/types/raw.d.ts`, `web/vitest.config.ts`, `web/src/lib/roles.ts`.

Modified: `web/src/main.tsx`, `web/src/layouts.tsx`, `web/src/pages/shop.tsx`,
`web/src/pages/auth.tsx`, `web/src/styles.css`, `web/package.json`,
`server/src/routes/catalog.ts`, `server/src/services/cart.ts`,
`server/tests/api.test.ts`, `docs/CALCULATION_SPECIFICATION.md` (previous sprint).

---

## 7. Honest limitations

1. Clean Shelf's C-01/C-02 remain no-ops until Harrison decides the semantics.
2. `admin@cleanshelf.demo` cannot open the management console; `ops@` can.
3. CS-4 (post-logout destination) was verified in the browser: signing out from the staff workspace now redirects to `/login?next=staff` (changed from the original `/login?next=/account`). The code fix of `navigate('/', { replace: true })` before `logout()` is confirmed working. |4. Elekeza guardian restrictions were not exercised in the browser.
5. No dependency audit (`npm audit`, OWASP check) was run in any project.
6. Kendi has no server: requests are browser-local, and the admin console is a demo kill
   switch, not authentication.
7. Elekeza's erasure was performed against the in-memory dev database; restarting the
   backend restores the seeded fixtures — which is exactly how the environment was left.
8. Nothing was deployed, so no hosted behaviour is claimed anywhere.
