# ELEKEZA — AI READINESS REPORT

**Date:** 14 December 2026
**Scope:** the FastAPI service, provider connectivity, backend integration, tutor, text-to-speech,
Kiswahili, accessible content generation, error handling and output safety
**Classification vocabulary:** VERIFIED WORKING · VERIFIED INCOMPLETE · VERIFIED BROKEN ·
NOT IMPLEMENTED · NOT TESTED · BLOCKED BY EXTERNAL DEPENDENCY

---

## 1. What was actually run

| # | Check | Command / action | Result |
|---|---|---|---|
| 1 | Service starts | `uvicorn main:app --port 8000` with a dummy provider key | **Started**, "Application startup complete" |
| 2 | Health endpoint | `GET /health` | **200** `{"status":"ok"}` |
| 3 | Tests | `pytest tests -m "not live and not live_full"` with the server on :8000 | **603 passed, 58 deselected** in 2 m 05 s |
| 4 | Fail-closed auth (docs) | `GET /docs` with no `X-Internal-Key` | **401** |
| 5 | Fail-closed auth (API) | `POST /ai/simplify/text` with no key | **401** |
| 6 | Honest provider failure | Valid internal key + invalid provider key, valid body | **422** `{"error_code":"SCHEMA_INVALID","stage":"stage2_simplify","retried":true,"learner_message":"Something went wrong on our side. Please try again."}` |
| 7 | Tutor capability flag | `GET /api/tutor/status` through the backend (dev, mock AI) | **200**, `providerConfigured` reported honestly |
| 8 | Real provider output | — | **NOT TESTED / BLOCKED** — no `AI_API_KEY` |
| 9 | Backend → real AI | — | **NOT TESTED** — dev profile uses the mock AI client |
| 10 | Text-to-speech | — | **NOT TESTED** — browser Web Speech API; no browser run |

All commands ran locally on 14 December 2026. No provider credits were spent; no external AI call
succeeded.

---

## 2. Working functionality

### 2.1 Service and contract — VERIFIED WORKING

- FastAPI application with four routers: `/ai/simplify/text`, `/ai/simplify/image`,
  `/ai/quiz/generate`, `/ai/quiz/adaptive-response`, `/ai/quiz/wrong-answer-flow`, `/ai/process`,
  `/ai/tutor/chat`.
- Request schemas are strict Pydantic models. A malformed body returns a structured
  `SCHEMA_INVALID` 422 with a learner-safe message — observed live.
- The service refuses to start without `AI_PROVIDER` and `AI_API_KEY` (`config.py` raises at
  import). This is fail-fast, not fail-silent.
- 603 tests pass, covering pipeline stages, schemas, retries, readability, OCR, tutor prompts,
  accessibility directives and error handling.

### 2.2 Internal authentication — VERIFIED WORKING

`ai-elewa/security.py`:

```python
key_valid = bool(INTERNAL_SECRET) and hmac.compare_digest(...)
```

With no secret configured, every protected path returns 401, including `/docs`. This was observed
live. The backend side requires `AI_INTERNAL_SECRET` at boot in prod and fails fast when it is
missing.

### 2.3 Honest degradation — VERIFIED WORKING

With a deliberately invalid provider key the service returned a structured error and **did not
fabricate a lesson**. The backend content pipeline is designed to store the raw document and return
`adapted: false` in this case; that path is covered by backend tests
(`ContentProcessingFlowTest`).

### 2.4 Tutor — VERIFIED INCOMPLETE

- The tutor is a deterministic engine plus an optional provider path
  (`TutorService.tryProviderReply`). On any provider failure it returns the deterministic answer and
  labels it `source = "deterministic"`; it never labels engine output as live AI.
- Five actions exist: explain, summarise, translate, diagram, practice. Practice sessions are
  in-process, owner-scoped, and expire; cross-learner answering is refused.
- `/api/tutor/status` is honest about whether a provider is configured.
- **Gap:** live answer generation was not exercised in this audit; only the status endpoint and the
  deterministic tests were.

### 2.5 Accessible content generation — VERIFIED INCOMPLETE

- The deterministic adaptation engine (original / clearer / step-by-step / spaced / detailed)
  preserves source sentences and is covered by backend tests.
- The four-stage AI pipeline (profile → simplify → verify → concepts) exists with schema
  validation and retry-with-correction.
- **Gap:** the AI path that produced these outputs has never been demonstrated against a real model
  in this environment. Only the negative path (failure is honest) is proven.

### 2.6 Output safety — VERIFIED INCOMPLETE

- `AdaptationSafety` rejects diagnostic phrasing and enforces key-term preservation and a length
  floor. Backend tests include a diagnostic-phrase blacklist on AI and summary output.
- Prompt construction is server-side; the model receives content text and a neutral learner context.
- **Gap:** no adversarial prompt-injection test was run in this audit. Safety is code- and
  test-verified, not red-teamed.

---

## 3. Text-to-speech — NOT TESTED

`useTextToSpeech.ts` uses the browser `speechSynthesis` API:

- Rate 0.85, pitch 1.0 by default; optional voice by language prefix (`en-KE`, `sw-TZ`).
- Play, pause, resume, stop; cleans up on unmount.
- If the browser has no synthesis engine or no matching voice, it silently uses the default voice
  (or nothing). There is no visible "no voice available" message.

This cannot be verified without a browser with speech voices installed. It is **not** claimed to
work. It was not run in this audit.

---

## 4. Kiswahili support — VERIFIED INCOMPLETE

| Surface | State |
|---|---|
| Learner onboarding preferred language (`en`, `sw`) | Present |
| Accessibility setting "Translate Content" | Present (toggle) |
| Tutor action "Translate to Kiswahili" | Present |
| Backend deterministic translator | **Offline dictionary of roughly 50 school words**; unknown words stay in English |
| AI tutor prompt | Instructs the model to translate when asked |
| Full UI translation | **NOT IMPLEMENTED** |
| Full lesson translation | **NOT IMPLEMENTED** |

The backend labels dictionary output `translatedBy = "offline dictionary"`, which is honest. The AI
path is untested (no key). A Kiswahili-speaking reviewer should treat current output as a partial
word-level aid, not a translation feature.

---

## 5. Test-topology defect (not a product defect)

`tests/test_edge_cases.py` and `tests/test_error_handling.py` call `http://localhost:8000` and carry
no pytest marker. Running `pytest` without a server produces 31 failures that look like product
failures. CI boots a server first, so CI is correct; a developer's laptop is not.

Observed: first run without a server failed; second run with the server passed 603/603.

**Verdict: VERIFIED INCOMPLETE.** Fix by converting these cases to `fastapi.testclient.TestClient`
or by marking them.

---

## 6. Model routing note

`ai-elewa/config.py` names Groq models:

```
stage2/stage3/quiz/adaptive = "qwen/qwen3.8-27b"
```

This model identifier is configured as a string and is not validated at startup. With an invalid
model name the service still boots and fails at call time. The provider SDK errors are mapped to a
structured `SCHEMA_INVALID`, so the failure is honest but the message is generic. Confirm the model
identifier with the provider before a live demonstration.

---

## 7. Findings register

| ID | Finding | Classification |
|---|---|---|
| AI-01 | FastAPI starts and `/health` returns 200 | VERIFIED WORKING |
| AI-02 | 603 tests pass with a running service | VERIFIED WORKING |
| AI-03 | Internal-key auth fails closed when unset | VERIFIED WORKING |
| AI-04 | Invalid provider key produces an honest structured error, no fake content | VERIFIED WORKING |
| AI-05 | Tutor status is honest about provider configuration | VERIFIED WORKING |
| AI-06 | Real model connectivity | BLOCKED BY EXTERNAL DEPENDENCY |
| AI-07 | Backend → real AI round trip | NOT TESTED |
| AI-08 | Live lesson simplification, quiz generation and tutor answers | NOT TESTED |
| AI-09 | Text-to-speech | NOT TESTED |
| AI-10 | Kiswahili: dictionary-only, partial | VERIFIED INCOMPLETE |
| AI-11 | 31 server-dependent tests are unmarked | VERIFIED INCOMPLETE |
| AI-12 | Configured model identifier is not validated at startup | VERIFIED INCOMPLETE |
| AI-13 | Adversarial prompt-injection testing | NOT TESTED |

---

## 8. What a live AI demonstration requires

1. A valid provider key in `ai-elewa/.env` (`AI_API_KEY`) and in the backend deployment.
2. A matching internal secret on both sides (`INTERNAL_SECRET` = `AI_INTERNAL_SECRET`).
3. A paid, always-on AI host. A sleeping free instance cold-starts past the backend's 120-second
   timeout and the tutor looks broken on the first request.
4. One rehearsal: `pytest -m live`, then one simplify call and one tutor call end to end.
5. A decision on the model identifier and a note of the expected cost per lesson.

Until all five exist, describe AI as "deterministic and honest under failure; live model path not
demonstrated".
