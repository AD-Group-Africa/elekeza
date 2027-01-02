"""
A child's disability must not reach the AI provider or Langfuse. These tests
replace only the provider call, run every AI feature for every profile and
pair of profiles, and read what would have been sent.
"""
import asyncio
import itertools
import json
import re

import pytest

import ai_client
import config
from endpoints.quiz import adaptive_response, quiz_generate, wrong_answer_flow
from endpoints.tutor import tutor_chat
from models.requests import (
    AdaptiveResponseRequest, LearnerContext, QuizGenerateRequest, TutorChatRequest, WrongAnswerFlowRequest,
)
from models.responses import LessonJSON
from pipeline.stage1_profile import build_system_prompt
from pipeline.stage2_simplify import simplify
from pipeline.stage3_verify import verify
from utils.explanation_strategies import build_reexplanation_system_prompt
from utils.style_names import neutral_text, style_label

LABELS = re.compile(r"dyslexi|adhd|autis|intellectual[ _-]disab|cognitive disab|comorbid|special educational", re.I)
SINGLE = ["dyslexia", "adhd", "autism", "intellectual_disability"]
PROFILES = [["none"]] + [[p] for p in SINGLE] + [list(p) for p in itertools.combinations(SINGLE, 2)]
IDS = ["+".join(p) for p in PROFILES]

LESSON = {
    "title": "Water", "sections": [{"heading": "Rain", "body": "Rain falls.", "visual_hint": None, "reading_level": 3}],
    "key_terms": [], "estimated_minutes": 3, "profile": "dyslexia+adhd",
    "stage_flags": {"verification_triggered": False, "correction_applied": False, "profile_merged": True},
}


@pytest.fixture
def sent(monkeypatch):
    """Everything handed to the provider and to Langfuse."""
    calls = []

    async def provider(system_prompt, user_prompt, model, temperature, extra_params=None):
        calls.append(system_prompt + "\n" + user_prompt)
        return json.dumps({**LESSON, "learner_message": "Good try."}), 1, 1

    monkeypatch.setattr(config, "AI_PROVIDER", "fake")
    monkeypatch.setitem(ai_client._DISPATCH, "fake", provider)
    monkeypatch.setattr(ai_client, "trace_ai_call", lambda **kw: calls.append(str(kw)))
    return calls


def context(profiles):
    return LearnerContext(
        learner_id="learner-4711", cognitive_profiles=profiles, language_level=2, content_difficulty=2,
        pathway_stage="Foundation",
    )


async def use_every_feature(ctx):
    long_text = "Rain falls from clouds. " * 200  # long enough for the stage 3 check
    await simplify(build_system_prompt(ctx), long_text, ctx)
    await verify(LessonJSON(**LESSON), long_text, ctx)
    await quiz_generate(QuizGenerateRequest(learner_context=ctx, lesson_json=dict(LESSON), num_questions=3))
    await adaptive_response(AdaptiveResponseRequest(
        learner_context=ctx, question="What falls?", selected_option="a", is_correct=False, latency_ms=1000))
    await wrong_answer_flow(WrongAnswerFlowRequest(
        learner_context=ctx, question="What falls?", section_content="Rain falls."))
    await tutor_chat(TutorChatRequest(
        learner_context=ctx, lesson_context="Rain falls.", messages=[{"role": "user", "content": "Why?"}],
        current_action="explain"))


@pytest.mark.parametrize("profiles", PROFILES, ids=IDS)
def test_no_label_or_learner_id_is_sent(sent, profiles):
    asyncio.run(use_every_feature(context(profiles)))
    # 7 features call the provider; each also writes a trace.
    assert len(sent) >= 14
    for text in sent:
        assert not LABELS.search(text), LABELS.search(text)
        assert "learner-4711" not in text


@pytest.mark.parametrize("profile", IDS)
def test_reexplanation_prompt_has_no_label(profile):
    assert not LABELS.search(build_reexplanation_system_prompt(profile))


def test_each_profile_still_gets_its_own_rules():
    prompts = {p: build_system_prompt(context([p])) for p in SINGLE}
    assert "Maximum 12 words per sentence" in prompts["dyslexia"]
    assert "one-sentence hook" in prompts["adhd"]
    assert "Never use idioms" in prompts["autism"]
    assert "Maximum 8 words per sentence" in prompts["intellectual_disability"]


def test_lesson_text_about_a_condition_is_not_changed(sent):
    ctx = context(["dyslexia"])
    asyncio.run(simplify(build_system_prompt(ctx), "Autism is a way of seeing the world.", ctx))
    assert "Autism is a way of seeing the world." in sent[0]


def test_style_label():
    assert style_label("dyslexia+adhd") == "clear_text+quick_start"
    assert style_label("clear_text") == "clear_text"
    assert style_label("something_new") == "standard"
    assert neutral_text("Autism Spectrum and Intellectual Disability") == "literal and small_steps"
