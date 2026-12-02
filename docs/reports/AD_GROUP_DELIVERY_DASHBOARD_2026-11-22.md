# AD GROUP — DELIVERY DASHBOARD

**22 November 2026 · updated after the verification & stabilisation sprint**
**AD Group — One Group. Many Solutions. One Africa.**

---

## 1. Portfolio status

| Project | Priority | Verified state | This sprint | Remaining blockers | Readiness |
|---|---:|---|---|---|---|
| **Elekeza** | 1 | Backend **417/417** (64 suites, 6 m 04 s), frontend **84/84**, typecheck clean, **61-route** build, `/privacy` verified against a live backend, **container image built** | Fixed the Docker/Gradle-wrapper mismatch, removed `.env` from the Docker context, closed two privacy defects (`/privacy` outside the access table; erasure confirmation unreachable), verified the full consent lifecycle | Canonical branch (no shared ancestor), credential rotation, hosting + domain | **Local demo: READY** (five roles). **Container build: REPRODUCIBLE.** Hosted: not ready |
| **Kendi Leather Kraft** | 2 | **16-piece** catalogue with no published prices, full bag → checkout → request journey, admin view behind a kill switch, **72/72** tests, typecheck clean, build clean | Verified all 9 journey steps in a browser; added reference-collision protection; confirmed the admin 404 gate works both ways | Confirmed price list (or enquiry-only decision); backend decision; payment decision; domain | **Local demo: READY** as an enquiry journey. Priced commerce: not ready |
| **Clean Shelf** | 3 | API **30/30**, web **10/10**, typecheck clean, build clean, storefront and staff consoles verified in a browser | Fixed a product-page crash, the dead "Shop" nav link, wrong staff landing, stale brand colours and the empty-cart fee; wrote the README, the defect register and the Git plan | Git repository + remote; `FREE_DELIVERY`/`FIXED_OFF` semantics; platform-admin path; managed Postgres | **Local demo: READY** (customer, branch, management). Hosted: not ready |

No percentages. Every figure below is a command run in this session.

---

## 2. Verification evidence

| Project | Check | Command | Result |
|---|---|---|---|
| Elekeza | Backend suite | `./gradlew cleanTest test --console=plain` | **417 tests / 64 suites / 0 failures / 0 errors / 0 skipped**, 6 m 04 s |
| Elekeza | Frontend unit | `npx vitest run` | **84/84**, 12 files |
| Elekeza | Types | `npx tsc --noEmit` | exit 0 |
| Elekeza | Build | `npm run build` | exit 0, 61 routes, `○ /privacy` |
| Elekeza | Container | `docker build -f backend/Dockerfile .` | image **567 MB**, Gradle **8.14.4** inside, JRE **17.0.21.1**, non-root uid 101 |
| Elekeza | Privacy flow | dev profile (H2) + browser | policy v2026-11-15, grant, withdraw, ERASE gate, erasure, 401 afterwards, teacher still 200 |
| Kendi | Types | `npx tsc --noEmit` | exit 0 |
| Kendi | Unit | `npx vitest run` | **72/72**, 5 files (70 → 72) |
| Kendi | Build | `npm run build` | exit 0, 36 routes |
| Kendi | Journey | browser, 9 steps | complete; no prices displayed; request `KLK-20261122-L9YR` visible in admin |
| Clean Shelf | Web suite | `npm --prefix web test` | **10/10** |
| Clean Shelf | API suite | `npm test` | **30/30** (28 → 30) |
| Clean Shelf | Types | `npm run typecheck` | exit 0 (server + web) |
| Clean Shelf | Build | `npm run build` | exit 0; 431 KB JS + 32.7 KB CSS |
| Clean Shelf | Browser | storefront + staff | home, categories, search, offers, product, cart, login, account, branch, management — no console errors, all requests 200 |

**Not run, therefore not claimed:** deployed environments, dependency audits,
accessibility audits, load tests, Playwright/E2E suites, mobile builds.

---

## 3. Defects closed this sprint

| Project | Defect | Severity | Status |
|---|---|---|---|
| Clean Shelf | Product detail returned the wrong JSON shape → **blank page** for every product | High | Fixed and verified |
| Clean Shelf | Header "Shop" linked to `/`, catalogue unreachable from the nav | Medium | Fixed and verified |
| Clean Shelf | Branch managers landed on `/admin` and hit a permission error | Medium | Fixed and verified |
| Clean Shelf | Empty cart quoted a delivery fee while the total was zero | Low | Fixed and verified |
| Clean Shelf | Old cream/green palette survived the rebrand in the header and shadows | Low | Fixed and verified |
| Clean Shelf | Sign-out landed on `?next=/account` instead of home | Low | Fixed but awaiting verification |
| Elekeza | `/privacy` was outside the declared route-access table | Medium | Fixed and verified |
| Elekeza | Erasure success screen was unreachable (guard redirect won) | Medium | Fixed and verified |
| Elekeza | `.env` was inside the Docker build context | High if published | Fixed and verified |
| Kendi | Order references could collide within a browser | Low | Fixed and verified |

Open by decision: Clean Shelf `FREE_DELIVERY` (C-01), `FIXED_OFF` (C-02), the platform-admin
dead end (CS-6). See the register and the HIR.

---

## 4. Human actions outstanding

Five decisions and four approvals gate everything else; they are enumerated with owners
in `AD_GROUP_HUMAN_INTERVENTION_REGISTER_2026-11-22.md`. The shortest path to a hosted
demo is: choose hosts (H-13), rotate demo passwords (H-08), decide the Clean Shelf pricing
semantics (H-01/H-02), decide the Kendi price list (H-03), approve a Git repository for
Clean Shelf (H-17/H-18).

---

## 5. Repository state

| Project | Branch | Commits made | Working tree |
|---|---|---|---|
| Elekeza | `consolidation/2026-11-19` | none | **15 modified, 25 untracked (24 Nov 2026)** — R-01 change set plus the privacy-erasure remediation; the 22 Nov figures (6 modified, 7 new) are stale. Nothing committed |
| Kendi | `main` (in sync with `origin/main`) | none | 7 modified, 9 new |
| Clean Shelf | — (no repository) | none | plan written, nothing initialised |

No push, no deploy, no tag, no remote change in any project.
