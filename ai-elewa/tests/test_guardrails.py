import asyncio

import pytest

from endpoints import tutor
from models.requests import TutorChatRequest
from utils.guardrails import reply_problem, strip_reasoning

LESSON = "Call 0712 345 678 for the clinic. See https://school.ac.ke. Autism is a way of seeing the world."


@pytest.mark.parametrize("reply", [
    "Water turns into vapour.", "Call 0712 345 678.", "Read https://school.ac.ke.",
    "Autism is a way of seeing the world.", "You are doing well.", "2 000 000 people live here in 2026.",
    "Una swali?", "Mimea ina majani.",
])
def test_ordinary_replies_pass(reply):
    assert reply_problem(reply, LESSON) is None


@pytest.mark.parametrize("reply", [
    "Visit www.example.com", "Write to me@example.com", "Call +254 711 222 333",
    "This is hard because you have dyslexia.", "You are autistic.", "Una ulemavu.", "x" * 7000,
])
def test_unsafe_replies_are_withheld(reply):
    assert reply_problem(reply, LESSON)


def test_unfinished_reasoning_is_dropped():
    assert strip_reasoning("<think>still working") == ""


def ask(monkeypatch, reply, lesson):
    sent = {}

    async def complete(**kwargs):
        sent.update(kwargs)
        return reply

    monkeypatch.setattr(tutor, "complete", complete)
    request = TutorChatRequest(
        learner_context={"learner_id": "1", "cognitive_profiles": ["none"], "language_level": 2, "content_difficulty": 2,
                         "pathway_stage": "Foundation"},
        lesson_context=lesson, current_action="explain", messages=[{"role": "user", "content": "Please explain"}])
    return asyncio.run(tutor.tutor_chat(request)), sent


def test_withheld_reply_is_marked_as_fallback(monkeypatch):
    response, _ = ask(monkeypatch, "Go to www.bad.example", "Water is wet.")
    assert response.fallback is True and "bad.example" not in response.reply


def test_related_english_lessons_do_not_change_the_reply_language(monkeypatch):
    lesson = "Maji ni muhimu kwa watu.\n\nRELATED LESSONS (extra)\n" + "The water of the sea is in the clouds. " * 20
    _, sent = ask(monkeypatch, "Sawa.", lesson)
    assert "Reply in clear standard Kiswahili" in sent["system_prompt"]
    assert "The water of the sea" in sent["user_prompt"]


def test_unsafe_quiz_feedback_is_refused(monkeypatch):
    from endpoints import quiz
    from models.requests import WrongAnswerFlowRequest

    async def complete(**kwargs):
        return "Go to www.bad.example"

    monkeypatch.setattr(quiz, "complete", complete)
    response = asyncio.run(quiz.wrong_answer_flow(WrongAnswerFlowRequest(
        learner_context={"learner_id": "1", "cognitive_profiles": ["none"], "language_level": 2, "content_difficulty": 2,
                         "pathway_stage": "Foundation"},
        question="What is water?", section_content="Water is wet.")))
    assert response.status_code == 422
