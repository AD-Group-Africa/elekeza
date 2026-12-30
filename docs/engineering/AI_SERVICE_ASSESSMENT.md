# AI SERVICE ASSESSMENT (`ai-elewa`)

**Date:** 2026-12-13
**Scope:** FastAPI service, pipeline, provider layer, tests, security, cost, governance.
**Test run:** not executed in this pass (see §7). All status claims are code-level unless stated.

## 1. Shape

| Item | Measured |
|---|---|
| First-party Python files | 52 |
| Endpoints | 4 modules: `process`, `simplify`, `quiz`, `tutor` |
| Pipeline stages | 4: `stage1_profile`, `stage2_simplify`, `stage3_verify`, `stage4_concepts` |
| Providers | 4: `groq`, `openai`, `anthropic`, `google` (`config.py:10-17`) |
| Models | Per provider, per stage (`config.py:57-60`), temperature fixed (`config.py:63`) |
| Auth | `X-Internal-Key`, fail-closed (`security.py`) |
| Tracing | Langfuse (optional) |
| `TODO`/`FIXME` markers | **0** in first-party Python |

**Correction:** earlier reporting cited 723 `TODO`/`FIXME` markers. That count included `.venv`
site-packages. The project’s own code has none. The technical debt is real but it is not marked with
those tags.

## 2. What the pipeline does

1. **Stage 1 — profile.** Reads the learner’s accessibility profile (presentation, reading level,
   language) and produces the adaptation directive.
2. **Stage 2 — simplify.** Rewrites the source text for the requested reading level and adaptation
   code (`original`, `clearer`, `step_by_step`, `spaced`, `detailed`).
3. **Stage 3 — verify.** Checks the simplified text against the source for meaning loss and schema
   validity. A failure returns `SCHEMA_INVALID` with `retried:true` rather than a fabricated lesson.
4. **Stage 4 — concepts.** Extracts key terms for the lesson.

The tutor path answers questions against lesson context and returns `400` when no lesson is in
context. It does not invent a topic.

## 3. Provider configuration

| Variable | Purpose | Default |
|---|---|---|
| `AI_PROVIDER` | Selects provider; invalid values fail at import | empty (must be set) |
| `AI_API_KEY` | Provider key | none |
| `INTERNAL_SECRET` | Shared key with the backend | none; empty means deny all |
| `LANGFUSE_*` | Tracing | optional |

Mock/deterministic output exists for tests and for the no-key case. **Mock output must never be
presented to a school as AI output.** The backend surfaces provider failure honestly.

## 4. Security posture

| Control | State |
|---|---|
| Fail-closed shared key | Good — verified by code and by a prior live probe |
| Constant-time comparison | Good |
| `/docs` protected | Good (prior probe: 401) |
| Provider key server-side only | Good |
| Prompt injection defence | **Not found.** No input sanitiser, no instruction hierarchy, no output policy check |
| Learner data in prompts | Lesson text and profile only; no name or contact fields were found in the prompt builders |
| Learner data in logs | **Not verified.** Several local `.log` files exist next to the source; they must be checked before sharing |
| Token/cost budget | **Absent.** No per-school or per-request cap |
| Rate limiting inside the AI service | **Absent** — relies on the backend |

## 5. Reliability behaviour

| Case | Behaviour | Evidence |
|---|---|---|
| Provider key missing or invalid | `422` with a safe learner message; no fake content | prior live probe |
| Schema-invalid model output | One retry, then `SCHEMA_INVALID` | `stage2_simplify`, prior probe |
| Provider timeout | Timeout configured; retry test exists | `tests/test_retry.py` (not run) |
| Provider outage | Surfaces an error to the backend, which shows a failure state | code path |
| Long document | Chunking exists in `utils/`; limit not measured | **NOT VERIFIED** |
| Kiswahili output | Supported in the tutor path; not full UI translation | code presence |

## 6. Content safety and oversight

- The service produces learning simplifications, quizzes and tutor answers. No diagnostic or clinical
  claim was found in the reviewed code or endpoints.
- There is **no automated content review** before a simplified lesson reaches a learner. The teacher
  is the human check, but nothing enforces that a teacher approves AI output before use.
- Recommendation: add a “teacher approved” state to AI-generated lessons before commercial use, plus
  a content policy for age-appropriate output.

## 7. Tests

| Module | Purpose | Run today |
|---|---|---|
| `test_stage1`, `test_stage2_json`, `test_stage3_4` | Pipeline stages | No |
| `test_full_pipeline`, `test_contract` | End-to-end contract | No |
| `test_tutor`, `test_adaptive_endpoint`, `test_adaptive_rules` | Tutor and adaptation | No |
| `test_readability`, `test_rhythm`, `test_explanation_strategies`, `test_visual_hints` | Pedagogical quality | No |
| `test_retry`, `test_error_handling`, `test_learner_messages` | Failure behaviour | No |
| `test_edge_cases` | Live server; unmarked | No |
| `test_live_smoke` | Real provider | No — needs key |
| `test_ocr` | OCR path | No |

Historical figure: 603 passed, 58 deselected (2026-12-04). **Inherited, not re-run.**
Reason for not running: the service needs a virtual environment install and a live uvicorn on :8000;
55 tests need a provider key.

## 8. Findings

| ID | Severity | Finding | Fix |
|---|---|---|---|
| AI-01 | P1 | No real provider key; positive path never demonstrated | Supply `AI_API_KEY`; run `pytest -m live` |
| AI-02 | P1 | No token/cost budget | Add per-request and per-school caps; log usage |
| AI-03 | P2 | No prompt-injection defence | Add input policy, delimit lesson text, validate output |
| AI-04 | P2 | No teacher approval gate on AI output | Add `approved` state before learner visibility |
| AI-05 | P2 | Unmarked live tests make local `pytest` red | Convert to `TestClient` or mark |
| AI-06 | P2 | Debug logs next to source | Delete; confirm no learner text in logs |
| AI-07 | P3 | Four provider SDKs increase supply-chain surface | Keep one primary, one fallback |
| AI-08 | P3 | `google-generativeai` is superseded upstream | Migrate before enabling Google |

## 9. Commercial position

The AI layer is the product differentiator (“inclusive learning”), but it is also the highest fixed
cost and the least verified part. For 2027:

1. Run one provider (Groq) with a hard monthly budget.
2. Cache simplifications per lesson + level so repeated reads cost nothing.
3. Make AI an entitlement on Growth and above; Essential keeps pre-simplified content.
4. Publish an AI governance policy before the first school signs (template in the commercial pack).

## 10. What would change the verdict

One live run with a real key, a cost log per request, and one teacher-approved lesson shown to a
learner. That converts “works in tests” into “works for a school”.
