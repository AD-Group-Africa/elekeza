"""AI usage accounting headers: middleware emits per-request token metadata.

These tests exercise the response headers the backend uses for persistent AI
usage accounting. Token counts are marked reported only when the provider
returned usage metadata; otherwise the backend must store null (never invent).
"""
from fastapi.testclient import TestClient

import ai_client
import security
import main
from endpoints import tutor as tutor_endpoint


def _payload():
    return {
        "learner_context": {
            "learner_id": "42",
            "cognitive_profiles": ["dyslexia"],
            "language_level": 2,
            "content_difficulty": 2,
            "pathway_stage": "Foundation",
        },
        "messages": [{"role": "user", "content": "What is evaporation?"}],
        "current_action": "explain",
    }


def test_usage_headers_reported_when_provider_returns_tokens(monkeypatch):
    async def fake_complete(**kwargs):
        ai_client.record_usage_in_acc(kwargs["model"], 120, 30)
        return "Water turns into gas."

    monkeypatch.setattr(tutor_endpoint, "complete", fake_complete)
    monkeypatch.setattr(security, "INTERNAL_SECRET", "test-internal-secret")
    client = TestClient(main.app)
    resp = client.post("/ai/tutor/chat", json=_payload(), headers={"X-Internal-Key": "test-internal-secret"})
    assert resp.status_code == 200
    assert resp.headers["X-AI-Usage-Reported"] == "true"
    assert resp.headers["X-AI-Input-Tokens"] == "120"
    assert resp.headers["X-AI-Output-Tokens"] == "30"
    assert resp.headers["X-AI-Model"]
    assert resp.headers["X-AI-Provider"]


def test_usage_headers_unreported_when_provider_omits_tokens(monkeypatch):
    async def fake_complete(**kwargs):
        ai_client.record_usage_in_acc(kwargs["model"], 0, 0)
        return "Water turns into gas."

    monkeypatch.setattr(tutor_endpoint, "complete", fake_complete)
    monkeypatch.setattr(security, "INTERNAL_SECRET", "test-internal-secret")
    client = TestClient(main.app)
    resp = client.post("/ai/tutor/chat", json=_payload(), headers={"X-Internal-Key": "test-internal-secret"})
    assert resp.status_code == 200
    assert resp.headers["X-AI-Usage-Reported"] == "false"
    assert resp.headers["X-AI-Input-Tokens"] == "0"
    assert resp.headers["X-AI-Output-Tokens"] == "0"
