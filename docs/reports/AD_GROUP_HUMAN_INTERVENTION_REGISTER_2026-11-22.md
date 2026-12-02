# AD GROUP — HUMAN INTERVENTION REGISTER

**22 November 2026**
Actions that cannot be completed by an agent, either because they need a business
decision, an account, a credential or a legal/ownership call. Each row says what is
blocked until it is done.

Legend — **Blocking**: what stops if nobody acts. **Owner**: who must act.

---

## 1. Decisions only Harrison can make

| # | Decision | Why it matters | Blocking | Owner |
|---|---|---|---|---|
| H-01 | **`FREE_DELIVERY` semantics** — does an active promotion override the branch free-delivery threshold, or is it presentation copy for the branch setting? | The promotion exists in the admin form, the type union and the seed data but changes nothing. Operators can create a no-op today | Clean Shelf C-01; the pricing spec's §9.1 | Harrison |
| H-02 | **`FIXED_OFF` fate** — implement a flat-amount discount (clamped to the payable total), or remove it from the admin enum and the type union? | Same class of no-op; an operator can select a discount that never applies | Clean Shelf C-02 | Harrison |
| H-03 | **Kendi price list** — confirm the commercial prices for the 16 pieces, or confirm the permanent enquiry-only model | Every product is `priceStatus: "unconfirmed"`; totals cannot be shown until decided | Kendi priced commerce and any "total" UI | Harrison / June Mwenda |
| H-04 | **Kendi backend** — do enquiries stay browser-local plus WhatsApp, or do they need a server store with a notification? | Today a request lives in one browser's `localStorage`; the workshop only sees it if the customer sends the WhatsApp message | Any "orders" claim; multi-device; analytics | Harrison |
| H-05 | **Clean Shelf platform admin** — seed `admin@cleanshelf.demo` as a tenant admin, or build tenant impersonation? | The account is seeded as PLATFORM_ADMIN with no tenant, so `/admin` refuses it with "Platform administrators must impersonate a tenant context" and there is no impersonation UI | Demo usability; a documented dead end | Harrison |
| H-06 | **Elekeza canonical branch** — `consolidation/2026-11-19` shares no ancestor with `main`, `develop` or `staging` | Merging is not a fast-forward in either direction; someone has to choose the line of record | Any push, release or deploy | Harrison |
| H-07 | **Clean Shelf Git owner and visibility** — which account/repository, private or public | Initialising without this risks publishing without an owner | Clean Shelf Git plan steps 5–6 | Harrison |

---

## 2. Credentials and accounts

| # | Action | Why | Blocking | Owner |
|---|---|---|---|---|
| H-08 | **Rotate every seeded password before any public host.** Clean Shelf uses `Demo1234!` for all demo accounts (a constant in `server/src/seed/index.ts`); Elekeza seeds `student123`/`teacher123`/`admin123` | A published demo password becomes a real credential the moment the app is reachable | Any public deployment | Harrison / ops |
| H-09 | Set a real `SESSION_SECRET` (≥32 chars) and `COOKIE_SECURE=true` for Clean Shelf behind HTTPS | The example value is a placeholder | Hosted Clean Shelf | ops |
| H-10 | Provide Safaricom Daraja credentials if M-Pesa is to be demonstrated live | Payments are a mock provider today; nothing real is charged | Live payment demo | Harrison |
| H-11 | Provide notification credentials (Africa's Talking / WhatsApp / SMTP) | Messages currently log to `notification_log` | SMS/WhatsApp/email demo | Harrison |
| H-12 | Provide map provider key (optional) | Adapter is stubbed | Address/route features | Harrison |

---

## 3. Hosting and infrastructure

| # | Action | Why | Blocking | Owner |
|---|---|---|---|---|
| H-13 | Choose hosts and pay for them (API + database + web) | No environment exists; everything verified here is local | Any hosted demo | Harrison |
| H-14 | Provision managed PostgreSQL for Clean Shelf if it is deployed | Local development uses embedded PGlite; the container/API expects a real database when `DATABASE_URL` is set. Note: this is local PGlite, so no `DATABASE_URL` is configured | Hosted Clean Shelf | ops |
| H-15 | Domain and TLS for Elekeza/Kendi/Clean Shelf | Links, cookies and callbacks assume HTTPS origins | Public access | Harrison |
| H-16 | Keep Docker Desktop running on the build machine if container images are to be rebuilt | It was stopped at session start; it had to be launched to produce the Elekeza image | Reproducible container builds | ops |

---

## 4. Approvals

| # | Approval | Status |
|---|---|---|
| H-17 | Authorise `git init` + first commit for Clean Shelf | **Not given** — plan written, nothing initialised |
| H-18 | Authorise publishing Clean Shelf to GitHub | **Not given** |
| H-19 | Authorise commits in Elekeza and Kendi | **Not given** — both trees left dirty with all work preserved |
| H-20 | Authorise any deployment | **Not given** — nothing was deployed |

---

## 5. Things that were deliberately *not* escalated

| Item | Why it was left alone |
|---|---|
| Elekeza demo seeding | `DemoSeedGuard` already refuses content seeding outside dev/test; changing it is not needed to verify the privacy screen |
| Clean Shelf `FREE_DELIVERY`/`FIXED_OFF` | Changing pricing semantics without a business decision would invent a rule |
| Kendi prices | Any number would be fabricated |
| Docker service elevation | The engine was started from the user session instead of elevating a Windows service |
| Elekeza erasure data | Only synthetic, in-memory demo accounts were erased; the backend restart restores them |
