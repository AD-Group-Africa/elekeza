# Elekeza — ACCESSIBILITY & LEARNING

> **Authoritative accessibility and learning-experience reference.** Maintained set: see the root
> [`README.md`](../README.md).

## 1. Accessibility principles

- **WCAG 2.1 AA** as the current target; **WCAG 2.2 AA** as the next hardening pass.
- Accessibility is **Universal Design** — built into the platform, not an isolated "SNE feature".
- **No clinical claims.** Elekeza does not diagnose disabilities.

## 2. Supported assistive features (verified vs. aspirational)

| Capability | Implementation | Status |
|---|---|---|
| Reading difficulties / dyslexia-type | OpenDyslexic + font scaling, spacing controls, chunked sections, TTS read-aloud, adaptation codes (CLEARER / STEP_BY_STEP / SPACED) | IV |
| Dyscalculia-type | Step-by-step structuring, examples-first, low-distraction surfaces | IV (presentation-level) |
| Autism-related sensory/cognitive | Calm theme + calm mode (flat surfaces, motion ≈ 0), controlled visual complexity, predictable navigation | IV |
| Attention difficulties | One primary action per screen, focus mode, spaced presentation | IV |
| Intellectual disabilities | Validated simplified language (AI adaptation, curriculum-preserving), larger targets, forgiving feedback | IV |
| Cerebral palsy / motor access | Large touch targets, no precision gestures, full keyboard operability, no timed lesson gates | IV |
| Language barriers | Kiswahili toggle where implemented; simplified explanations | **P** |
| Different speeds | Self-paced lessons, persistent progress, no penalty for repetition | IV |
| Different communication preferences | Read-aloud, visual support, guardian/teacher in-app messaging | **P** — Phase 1 messaging works in-app; SMS/email delivery is mock-only |

**Never claimed:** diagnosis, therapy, clinical outcomes. AI output screened against a diagnostic-
phrase blacklist (`AdaptationSafety`); teacher/guardian summaries tested to never contain diagnostic
terms.

## 3. Preference systems (both verified)

| System | Store | Scope | Surface |
|---|---|---|---|
| Instant a11y settings | `localStorage['elekeza-settings']` → `useAccessibilitySettings` hook → `a11y-*` body classes | per-device, all roles | AccessibilityToolbar, dashboard settings |
| Server learner preferences | `/learner/preferences` (PUT `{key,value}`) + `/dashboard/settings` mirror → `accessibility_profiles` | per-user, cross-device | How I Learn, lesson TTS gate (`serverTts`) |

The two systems coexist deliberately: instant local rendering + durable server profile.

## 4. Implemented WCAG-oriented controls (verified)

- **Perceivable:** `lang="en"`; metadata titles; `role="status"` / `"alert"` / aria-live on load/save/
  error/offline across learner surfaces; readable type scale; high-contrast preference; non-colour-only
  meaning (icons + text everywhere); calm/large-type modes.
- **Operable:** skip link ("Skip to main content" → `main#main-content`) in shared `AppShell` (every
  signed-in page); `aria-current="page"` on nav links; global `*:focus-visible` ring (token-driven per
  theme); reduced-motion honoured globally; no drag-only / gesture-only interactions; large touch targets
  (learner primary actions ≥ ~40–92px); exam timing server-authoritative and never a lesson gate.
- **Understandable:** one primary action per learner screen; plain-language errors; honest empty states;
  forgiving quiz feedback; consistent shells.
- **Robust:** semantic HTML (`main`/`nav`/`aside`/`headings`); native elements over ARIA reinvention;
  accessible names on icon-only controls (sidebar collapse, mobile menu, logout).

## 5. Cognitive-load design

- Adaptation visible but unobtrusive: one idea per card/step for high-support learners; pill-sized
  presentation bar; feedback asked once; "Back to the original" always in reach.
- Learner agency rule: **EXPLICIT > TEACHER > GUARDIAN > OBSERVED > SYSTEM**; single interactions never
  re-label a learner — observed preferences require ≥3 consistent events, ≥0.6 confidence, time decay.

## 6. Elekeza Assist (accessibility-related)

The floating assistant is: keyboard operable (trigger focusable, Esc closes, focus returns — verified
live), screen-reader labelled, `role="dialog"` + focus trap when open, reduced-motion aware, ≥44px
trigger target, never auto-opens, honest about being automated, geometry-safe (anchored to content column
via sidebar-width-aware `collapsed` prop; never intercepts sidebar Logout or mobile bottom nav).

## 7. Honest gaps (outstanding accessibility requirements)

1. Real-user validation with learners with disabilities not yet done — primary pilot deliverable;
   automation cannot substitute.
2. Full screen-reader walkthrough (NVDA / VoiceOver) per journey — manual only so far.
3. Zoom / reflow 400%, high-contrast OS themes, 200% text — audit scheduled.
4. Automated axe / Playwright WCAG suite **not yet in CI** (manual checks done this closure; CI suite
   tracked as post-closure work).
5. Switch-access / alternative-input testing — not started.
6. WCAG 2.2 additions (focus appearance, dragging alternatives, target-size minimum) — formal audit
   pending.

**Status: YELLOW** — strong verified foundation; formal assistive-technology validation with real users is
a pilot-phase requirement, not a completed one.

## 8. Learning experience and interaction patterns

- Self-paced lessons; persistent progress; no penalty for repetition.
- Deterministic curriculum-safe adaptation: ORIGINAL / CLEARER / STEP_BY_STEP / SPACED / DETAILED;
  never invents facts, never drops key terms (`AdaptationSafety`); original always one click away.
- AI tutor (`POST /api/tutor` with actions EXPLAIN / PRACTICE / TRANSLATE / SUMMARY / DIAGRAM) with
  AI-down degradation journey.

## 9. Mobile and low-connectivity considerations

- Mobile bottom navigation; responsive grids collapse to single column; 0px horizontal overflow at
  320px; large touch targets; safe-area insets respected.
- PWA: app-shell precache; NetworkFirst for content / quiz starts / progress / notifications /
  preferences (7-day, 100-entry caches).
- Offline answers queue in IndexedDB and sync on reconnect; offline reads cached.
- Personal notes capability: **not present** in the current codebase (see product boundaries).

## 10. Testing and validation approach

- Backend suites: accessibility-related (TTS gate, adaptation safety, diagnostic-phrase blacklist,
  plain-language summaries, dignity language).
- Frontend: Vitest units, Playwright journeys, axe-core (`@axe-core/playwright`), offline spec.
- Verified: skip links, aria-current, focus rings, reduced motion, aria-live, semantic HTML, keyboard
  operability of Elekeza Assist, responsive sweep 320–1440.
- Not verified: automated axe CI suite, real-user AT validation, switch access, screen-reader output,
  zoom/reflow, WCAG 2.2 formal audit.
