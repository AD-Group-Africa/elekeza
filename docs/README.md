# Elekeza — Documentation

**Owner:** Harrison Muturi, Founder and CEO, AD Group Africa.
**Maintainer:** Engineering.
**Last verified:** 2026-12-30, branch `consolidation/2026-11-19`.
**Current position:** engineering baseline complete for founder review. External integrations, hosting and legal approvals are pending. Read [FINAL_DELIVERY_REPORT.md](FINAL_DELIVERY_REPORT.md) for the full status.

All maintained project documentation lives in `docs/`. The repository root holds only `README.md` and the actual build, configuration and source files.

## Read these documents

| # | Document | What it answers |
|---|---|---|
| 1 | [`README.md`](README.md) | This index. |
| 2 | [`architecture/ARCHITECTURE.md`](architecture/ARCHITECTURE.md) | System architecture, services, stack, data flow, database architecture and security boundaries. |
| 3 | [`engineering/ENGINEERING.md`](engineering/ENGINEERING.md) | Implementation reference: modules, API contracts, data models, AI service, tests, integration contracts and engineering limits. |
| 4 | [`operations/OPERATIONS.md`](operations/OPERATIONS.md) | Local setup, environment variables, build and test commands, deployment, monitoring, backup, recovery, release and troubleshooting. |
| 5 | [`product/PRODUCT.md`](product/PRODUCT.md) | Product modules, roles, accessibility, inclusive learning, pilot acceptance, external integrations and founder handover. |
| 6 | [`FINAL_DELIVERY_REPORT.md`](FINAL_DELIVERY_REPORT.md) | Final report: starting state, work completed, verification results, remaining work and next phase. |
| 7 | [`operations/ELEKEZA_STAGING_ENV_TEMPLATE.env`](operations/ELEKEZA_STAGING_ENV_TEMPLATE.env) | Environment template for a staging or pilot host. Values are placeholders. |

## Authority

- These six documents replace the earlier root reports and the earlier `docs/` sets. Where an old report disagrees with this set, this set wins unless it points to a newer verified result.
- Every claim in this set was checked against the code or an executed test on 2026-12-30. Claims inherited from older reports are marked as inherited.
- No live AI provider, M-Pesa, SMS, SMTP, storage or telecom transaction is claimed.
- No customer, contract, revenue, approval or partnership is claimed.

## Archive

Superseded material is kept for history under [`archive/`](archive/). It is **not maintained** and may contain stale or contradictory statements. Do not use it for decisions.

| Archive path | Contents |
|---|---|
| `archive/root-reports/` | The 25 earlier `ELEKEZA_*.md` root reports (2026-12-04 to 2026-12-30). |
| `archive/previous-docs/` | The earlier eight-file documentation set and the two 2026-12-13 founder reports. |
| `archive/previous-sets/audit/2026-12/` | December 2026 independent audit. |
| `archive/previous-sets/engineering/`, `security/`, `compliance/`, `operations/` | December 2026 engineering, security, compliance and operations reports, policies and templates. |
| `archive/previous-sets/commercial/` | Business plan, sales strategy, legal templates, financial model and presentation. |

The complete old-path to new-path mapping is in [FINAL_DELIVERY_REPORT.md](FINAL_DELIVERY_REPORT.md), Appendix A.

## Evidence outside `docs/`

These folders hold recorded evidence, not maintained documentation. They stay where the scripts write them:

- `release-evidence/` — test logs, release checks and database evidence.
- `e2e-evidence/`, `sprint2-evidence/`, `artifacts/` — browser, journey and audit artefacts.
- `demo-data/README.md` — instructions for the synthetic demonstration CSV.
- `ai-elewa/prompts/COMORBID_RULES.md` — a runtime prompt asset.
- `frontend/AGENTS.md` — generated tooling note.

## Rules

1. Edit the six maintained documents; do not add a new Markdown file for each feature or task.
2. Put new evidence in the evidence folders. Link to it; do not copy it.
3. Use dates, branch names and commit hashes when stating what was verified.
4. Never record a secret, a real child's data or a live credential value.
5. Mark anything not executed as not verified.
