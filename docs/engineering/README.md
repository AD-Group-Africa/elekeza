# ENGINEERING DOCUMENT SET (2027 PROGRAMME)

Read in this order.

| # | Document | Answers |
|---|---|---|
| 1 | [`REPOSITORY_AUDIT.md`](REPOSITORY_AUDIT.md) | What is actually in the repository, and what state is it in? |
| 2 | [`CLEANUP_AND_PRESERVATION.md`](CLEANUP_AND_PRESERVATION.md) | What should be removed, what must be kept, and why nothing was removed yet |
| 3 | [`FEATURE_DEFECT_REGISTER.md`](FEATURE_DEFECT_REGISTER.md) | Which feature is broken, partial, blocked or fine |
| 4 | [`JOURNEY_ACCEPTANCE_MATRIX.md`](JOURNEY_ACCEPTANCE_MATRIX.md) | What a pilot must prove, per role, with 42 journeys |
| 5 | [`TEST_EVIDENCE.md`](TEST_EVIDENCE.md) | What was run, what passed, what was not run and why |
| 6 | [`AI_SERVICE_ASSESSMENT.md`](AI_SERVICE_ASSESSMENT.md) | Is the AI layer safe, honest and affordable? |
| 7 | [`DEPLOYMENT_ASSESSMENT.md`](DEPLOYMENT_ASSESSMENT.md) | Can this be deployed, and what is missing? |
| 8 | [`BLOCKERS_REGISTER.md`](BLOCKERS_REGISTER.md) | Every blocker with owner, action and verification |
| 9 | [`RELEASE_READINESS_2027.md`](RELEASE_READINESS_2027.md) | The five classifications and what each needs |
| 10 | [`DOCUMENT_VERIFICATION_2027.md`](DOCUMENT_VERIFICATION_2027.md) | Which claims were true, which were corrected, and what remains unproven |

Related sets:

- Security and privacy: [`../security/SECURITY_ASSESSMENT_2027.md`](../security/SECURITY_ASSESSMENT_2027.md)
- Compliance: [`../compliance/REGULATORY_AND_LICENSING_CHECKLIST.md`](../compliance/REGULATORY_AND_LICENSING_CHECKLIST.md), [`../compliance/POLICIES.md`](../compliance/POLICIES.md)
- Commercial: [`../commercial/COMMERCIAL_DOCUMENT_PACK.md`](../commercial/COMMERCIAL_DOCUMENT_PACK.md)
- Executive summary: [`../FOUNDER_REPORT_2027.md`](../FOUNDER_REPORT_2027.md)
- Decision report: [`../FOUNDER_DECISION_REPORT_2027.md`](../FOUNDER_DECISION_REPORT_2027.md)

**Status of the claims in this set:** all numbers were measured on 2026-12-13 against
`6247791` plus the uncommitted working tree. Anything not executed is labelled NOT RUN or INHERITED.

**Second pass, 2026-12-13:** PostgreSQL 16.9, the AI suite and 52 browser tests were executed.
Documents 3–5, 8 and 9 were updated with the results. Document 10 records every claim that was
re-checked and every correction made.
