"""The backup AI takes over when the main one fails, and main is rested after repeated failures."""
import asyncio

import pytest

import ai_client
import config
from models.errors import AIServiceError


@pytest.fixture
def ai(monkeypatch):
    calls = []
    state = {"main": "main answer", "backup": "backup answer"}

    def provider(name):
        async def call(system_prompt, user_prompt, model, temperature, extra_params=None, slot="main"):
            calls.append((name, slot, model))
            if isinstance(state[name], Exception):
                raise state[name]
            return state[name], 5, 7
        return call

    monkeypatch.setattr(config, "AI_PROVIDER", "a")
    monkeypatch.setattr(config, "BACKUP_PROVIDER", "b")
    monkeypatch.setattr(config, "BACKUP_MODEL", "backup-model")
    monkeypatch.setattr(config, "BACKUP_ENABLED", True)
    monkeypatch.setitem(ai_client._DISPATCH, "a", provider("main"))
    monkeypatch.setitem(ai_client._DISPATCH, "b", provider("backup"))
    monkeypatch.setattr(ai_client, "trace_ai_call", lambda **kw: None)
    monkeypatch.setattr(ai_client, "_failures_in_a_row", 0)
    monkeypatch.setattr(ai_client, "_skip_main_until", 0.0)
    return state, calls


async def _ask():
    acc = ai_client.reset_usage_acc()
    return await ai_client.complete("s", "u", "main-model", 0.3, "stage", "none"), acc


def ask():
    return asyncio.run(_ask())


def test_backup_is_not_used_while_main_works(ai):
    text, acc = ask()
    assert text == "main answer" and acc["fallback"] is False and acc["provider"] == "a"
    assert ai[1] == [("main", "main", "main-model")]


@pytest.mark.parametrize("failure", [
    RuntimeError("Request timed out"), RuntimeError("429 rate limit"), RuntimeError("401 bad key"), "   ",
])
def test_backup_answers_after_one_failed_try(ai, failure):
    ai[0]["main"] = failure
    text, acc = ask()
    assert text == "backup answer"
    assert ai[1] == [("main", "main", "main-model"), ("backup", "backup", "backup-model")]
    assert acc["fallback"] is True and acc["provider"] == "b" and acc["model"] == "backup-model"


def test_main_is_rested_after_three_failures_and_tried_again_later(ai, monkeypatch):
    ai[0]["main"] = RuntimeError("timed out")
    for _ in range(config.BREAKER_FAILURES):
        ask()
    ai[1].clear()
    ask()
    assert [c[0] for c in ai[1]] == ["backup"]

    ai[0]["main"] = "main answer"
    monkeypatch.setattr(ai_client, "_skip_main_until", 0.0)
    assert ask()[0] == "main answer"
    assert ai_client._failures_in_a_row == 0


def test_error_reaches_the_caller_when_both_fail(ai):
    ai[0]["main"] = ai[0]["backup"] = RuntimeError("timed out")
    with pytest.raises(AIServiceError):
        ask()


def test_without_a_backup_main_is_retried_as_before(ai, monkeypatch):
    monkeypatch.setattr(config, "BACKUP_ENABLED", False)
    ai[0]["main"] = RuntimeError("timed out")
    with pytest.raises(AIServiceError):
        ask()
    assert [c[0] for c in ai[1]] == ["main"] * 3


def test_private_reasoning_is_removed(ai):
    ai[0]["main"] = "<think>The child is slow</think>Water is wet."
    assert ask()[0] == "Water is wet."
