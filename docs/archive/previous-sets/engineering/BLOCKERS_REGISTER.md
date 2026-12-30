# BLOCKERS AND STOPPERS REGISTER

**Date:** 2026-12-13 (updated after the validation sprint)
**Status key:** OPEN · IN PROGRESS · BLOCKED (external) · CLOSED
**Severity:** P0 = cannot operate · P1 = cannot onboard a paying school · P2 = will hurt at scale ·
P3 = quality.

| ID | Description | Severity | Business impact | Dependency | Required action | Responsible | Verification | Status |
|---|---|---|---|---|---|---|---|---|
| B-01 | No reachable deployment | P0 | Nothing can be shown or sold online | Host, DNS, TLS, deploy authorisation | Deploy backend, frontend, AI to the chosen hosts | Founder + engineering | `https://pilot.elekeza.app/api/health` returns 200 UP | OPEN |
| B-02 | No SMTP; password reset sends nothing | P1 | Every real user who forgets a password needs manual support | SMTP provider account | Configure `MAIL_*`; prove reset end-to-end | Founder | Reset mail received, new password works | OPEN |
| B-03 | No per-learner erasure | P1 | Cannot honestly answer a guardian erasure request for one learner | Retention policy decision | Define policy; add learner-record erasure with audit row | Founder + engineering | Request → records handled per policy → audit row | OPEN |
| B-04 | ODPC registration and DPIA not done | P1 (legal) | Cannot lawfully process child data at scale | Legal counsel, ODPC | Register as controller/processor; complete DPIA | Founder + counsel | ODPC certificate; signed DPIA | BLOCKED |
| B-05 | No signed DPA or school agreement | P1 (legal) | A school cannot sign without it | Legal review | Adapt the templates in the commercial pack; legal review | Founder + counsel | Signed DPA | OPEN |
| B-06 | No Daraja credentials; payments are mock | P1 | Fees cannot be collected in-product | Safaricom approval | Supply `MPESA_*`; verify sandbox, then live | Founder + Safaricom | One sandbox payment reconciled; one live payment | BLOCKED |
| B-07 | No AI provider key | P1 | The core differentiator is unproven live | Provider account | Supply `AI_API_KEY`; run live tests | Founder | `pytest -m live` green; one lesson generated | BLOCKED |
| B-08 | PostgreSQL 16 never exercised | P1 | Production schema risk is unproven | PG16 instance | Run the migration gate on PG16 | Engineering | 21/21 migrations, `validate` passes | **CLOSED 2026-12-13** — PostgreSQL 16.9, 21/21, `validate` OK |
| B-09 | No backup schedule or repeat restore drill | P1 | Data loss would end a school relationship | Hosting choice | Define schedule; run one restore | Engineering | Restored database serves a login | OPEN |
| B-10 | No malware scanning on uploads | P2 | A school could upload a malicious file | Scanner service | Add scan step before storage | Engineering | Test file quarantined | OPEN |
| B-11 | Rate limiting is per instance | P2 | Abuse limits weaken under scale-out | Redis or equivalent | Shared bucket store, or keep one instance | Engineering | Two instances share one limit | OPEN |
| B-12 | No error tracking or alerting | P2 | Faults are found by users, not by the team | Sentry account | Set `SENTRY_DSN`; add one alert route | Engineering | Forced error appears in Sentry | OPEN |
| B-13 | Dashboard shows data source unconfirmed | P2 | A school may see demo numbers | Seed policy | Verify analytics against a real seeded school | Engineering | Numbers reconcile | OPEN — finance zeros verified on a fresh school; analytics still unverified |
| B-14 | Docs list EL-NEW-02 and EL-F-007 as open | P2 | Understates delivered work; confuses a buyer | None | Correct roadmap and matrix | Engineering | No open marker remains | OPEN — register corrected; `docs/ROADMAP-AND-RELEASE.md` still stale |
| B-15 | No `LICENSE` or third-party inventory | P2 (commercial) | Cannot warrant software rights in a contract | Founder decision on licence | Add licence and inventory | Founder + engineering | Files present and reviewed | OPEN |
| B-16 | `npm audit` critical transitive advisory | P2 | Supply-chain risk in build tooling | None | `npm audit fix`; re-run build | Engineering | Audit clean or risk accepted in writing | OPEN |
| B-17 | No incident response process | P2 (legal) | A breach would be handled ad hoc | Policy | Adopt the incident template; name an owner | Founder | Named owner; contact list | OPEN |
| B-18 | No automated accessibility gate | P3 | Accessibility claims are unbacked | None | Add an axe CI job | Engineering | CI job runs and passes | OPEN — `a11y.spec.ts` passes locally (7 screens); no CI job |
| B-19 | Redis deployed but unused | P3 | Wasted cost and confusion | None | Remove or use | Engineering | Manifest matches code | OPEN |
| B-20 | `PORT` ignored by backend | P3 | Silent routing failure if changed | None | `server.port: ${PORT:8080}` | Engineering | Boot with `PORT=8097` | OPEN |
| B-21 | 31 AI edge-case tests are unmarked live tests | P2 | A plain `pytest` is red; the team loses trust in the AI suite | None | Mark them `live` or convert to `TestClient` | Engineering | `pytest` green with no server | OPEN |
| B-22 | AI reports a provider auth failure as `SCHEMA_INVALID` | P3 | Monitoring misclassifies credential faults | None | Add a `PROVIDER_ERROR` code | Engineering | Invalid key returns `PROVIDER_ERROR` | OPEN |
| B-23 | Four source files are uncommitted, including `application-prod.yaml` | P2 | Tested behaviour exists in no commit; a clone loses it | Founder decision | Commit or discard deliberately | Founder + engineering | `git status` clean for source | OPEN |
| B-24 | Workstation has under 2 GB free disk | P3 | Builds and browser runs can fail mid-run | Disk space | Free space before the pilot | Founder | 10 GB free | OPEN |

## Sequence

```
B-01 ─┬─> demo URL ─> sales conversations
      ├─> B-09 backups
      └─> B-12 monitoring

B-02 ──> real users can recover accounts ──> pilot school can onboard
B-03 + B-04 + B-05 ──> lawful child-data processing ──> first paying school
B-06 ──> fee collection in-product
B-07 ──> live AI ──> the product's main claim becomes demonstrable
B-08 ──> production database confidence
```

## Closed in the validation sprint

**B-08** — PostgreSQL 16.9 ran all 21 migrations on a clean cluster, Hibernate `validate` passed,
the demo seed stayed off, the seed guard refused an unsafe boot, and 11 HTTP acceptance checks on
real PostgreSQL passed. Production schema risk is now measured, not assumed.

## Stopper for the first paying school

The combination of **B-01, B-02, B-04 and B-05**. A school will not sign without a working URL, a
DPA and an account-recovery path. Engineering alone cannot close any of the four.

## Stopper for 20 schools

The combination of **B-03, B-06, B-09, B-11 and B-12**, plus support capacity. Twenty schools means
concurrent users, real money, and incidents that need detection.
