# Launch Decisions — Elekeza v0.2.0-launch

**Date:** 2026-12-02
**Approver:** Harrison (owner, AD Group / Afrika Digitalis)
**Scope:** Defines what "launch" means for the 30 November 2026 target and what is explicitly deferred.

---

## 1. M-Pesa — sandbox now, live on written authorisation

- Canonical implementation: `backend/payments/MpesaService` (Daraja-backed).
- `backend/finance/MpesaGateway` remains as the facade used by the finance module; its
  `mock` mode is retained for tests and local development only.
- **Production configuration:** `MPESA_ENVIRONMENT=sandbox`, `fees.mpesa-mode=live`,
  real sandbox credentials in Render environment.
- **Live money movement is NOT authorised** by this document. A separate written
  authorisation is required before setting `MPESA_ENVIRONMENT=production`.
- Sandbox acceptance test required before any deploy is signed off:
  1 STK push → 1 callback → 1 confirmed transaction → 1 reconciliation row.

## 2. Push `main` and flip default branch

- Approved. Executed after the consolidation commit and full re-verification.
- `main`, `develop`, `staging` all move to the consolidated head.
- GitHub default branch flips from `staging` to `main`.
- Branch protection: `main` requires PR + passing CI; force-push disabled.

## 3. Deploy — Render + Netlify, spend approved

- Starter tier to start ($7/mo × 2 = $14/mo); Standard only on documented OOM.
- Render: backend + AI. Netlify: frontend.
- **Keep-alive cron is mandatory** — without it, free/starter tier sleeps and the
  tutor appears broken on first request.

## 4. AI provider — free + open-weights now; paid on revenue

- Primary: **Groq — Llama 3.3 70B** (open-weights, LPU, no cold start).
- Fallback 1: **Cerebras — Llama 3.3 70B** (same model, different infra).
- Fallback 2: **Google AI Studio — Gemma 3 27B** (open-weights).
- **Honest phrasing for funders:** "open-weights model, self-hostable if required."
- Paid tier unlocks when monthly revenue exceeds $50.
- **Not authorised:** Ollama on Render free/starter (512 MB RAM cannot hold a 7B model).

## 5. Branch deletion

- Delete: `freebuff/*`, `backup/*`, `Ai`, `reconciliation-recovery-b139b8e`,
  `jules-9509086085202126839-c3303c01`, `feature/auth-onboarding-quiz`,
  `feature/frontend-integration`.
- Keep: `main`, `develop`, `staging`, `consolidation/2026-11-19`,
  `sprint-3-safe-config`, `feat/elekeza-pilot-completion`, `release/v0.1.0`,
  `audit/sprint-2-payment-security` (until M-Pesa live), `Iyann`.
- Every deletion is preceded by a `git bundle` to `backups/branches/`.

## 6. Stash drop

- `stash@{1}`, `stash@{2}`, `stash@{3}`: dropped (empty or Gradle artifacts only).
- `stash@{0}`: backed up to `backups/stashes/stash-0.patch`; will be diffed and
  dropped if no unique work remains.

## 7. Keep-alive cron

- Ping every 10 minutes:
  - `https://elekeza-backend.onrender.com/actuator/health`
  - `https://elekeza-ai.onrender.com/health`
- Provider: cron-job.org (free, 2 jobs). UptimeRobot as backup monitor.

## 8. What "launch" excludes

- Live M-Pesa money movement.
- Play Store submission.
- USSD, WhatsApp/Twilio, Google OAuth.
- Always-on AI on a paid instance.

Signed: __________________  Harrison, AD Group
