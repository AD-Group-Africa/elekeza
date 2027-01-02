"""Kiswahili lessons are detected, stay in Kiswahili, and are not graded with English formulas."""
import asyncio
import json

import pytest

import ai_client
import config
from endpoints.quiz import quiz_generate, wrong_answer_flow
from endpoints.tutor import tutor_chat
from models.requests import LearnerContext, QuizGenerateRequest, TutorChatRequest, WrongAnswerFlowRequest
from models.responses import LessonJSON
from pipeline.stage1_profile import build_system_prompt
from pipeline.stage2_simplify import simplify
from pipeline.stage4_concepts import measure_readability, standardise_visual_hints
from utils.language import detect_language, language_rules

SW = "Maji ni muhimu kwa maisha ya watu na wanyama. Mvua hunyesha kutoka mawinguni. Maji ya mvua huenda katika mito."
EN = "Water is important for the life of people and animals. Rain falls from the clouds."
MARK = "OUTPUT LANGUAGE: KISWAHILI"


def lesson(body):
    return {
        "title": "Maji", "sections": [{"heading": "Mvua", "body": body, "visual_hint": "picha ya mvua", "reading_level": 3}],
        "key_terms": [], "estimated_minutes": 3, "profile": "none",
        "stage_flags": {"verification_triggered": False, "correction_applied": False, "profile_merged": False},
    }


@pytest.fixture
def sent(monkeypatch):
    calls = []

    async def provider(system_prompt, user_prompt, model, temperature, extra_params=None):
        calls.append((system_prompt, user_prompt))
        return json.dumps(lesson(SW)), 1, 1

    monkeypatch.setattr(config, "AI_PROVIDER", "fake")
    monkeypatch.setitem(ai_client._DISPATCH, "fake", provider)
    monkeypatch.setattr(ai_client, "trace_ai_call", lambda **kw: None)
    return calls


def ctx(profile="dyslexia"):
    return LearnerContext(learner_id="1", cognitive_profiles=[profile], language_level=2, content_difficulty=2,
                          pathway_stage="Foundation")


@pytest.mark.parametrize("text,expected", [
    (SW, "sw"), (EN, "en"), ("", "en"), ("12 + 7 = 19", "en"),
    ("Nambari tano ni kubwa kuliko nne.", "sw"), ("Simba anakula nyama porini.", "sw"),
    ("Hesabu: jumla ya 4 na 5", "sw"), ("Name three animals", "en"), ("Solve 4 + 5", "en"),
    ("Mzunguko wa maji ni nini?", "sw"), ("What is ugali?", "en"),
    ("In Kiswahili, the word maji is used for water and jua is the word for sun.", "en"),
])
def test_detect_language(text, expected):
    assert detect_language(text) == expected


def test_english_prompts_are_unchanged(sent):
    assert language_rules(EN) == ""
    prompt = build_system_prompt(ctx())
    asyncio.run(simplify(prompt, EN, ctx()))
    assert sent[0][0] == prompt


def test_kiswahili_reaches_lesson_quiz_and_reexplanation(sent):
    asyncio.run(simplify(build_system_prompt(ctx(), "sw"), SW, ctx()))
    asyncio.run(quiz_generate(QuizGenerateRequest(learner_context=ctx(), lesson_json=lesson(SW), num_questions=3)))
    asyncio.run(wrong_answer_flow(WrongAnswerFlowRequest(learner_context=ctx(), question="Maji ni nini?", section_content=SW)))
    assert len(sent) == 4
    assert all(MARK in system for system, _ in sent)


def tutor(lesson_text, action="explain"):
    return asyncio.run(tutor_chat(TutorChatRequest(
        learner_context=ctx(), lesson_context=lesson_text, current_action=action,
        messages=[{"role": "user", "content": "Please explain this lesson: Maji"}])))


def test_tutor_sees_the_lesson_and_answers_in_its_language(sent):
    tutor(SW)
    tutor(EN)
    assert SW in sent[0][1] and "Please explain this lesson" in sent[0][1]
    assert "Reply in clear standard Kiswahili" in sent[0][0]
    assert "Always respond in English" in sent[1][0]


def test_kiswahili_is_not_scored_with_english_formulas():
    long_sentence = "Maji ya mvua ni muhimu kwa " + "watu " * 20 + "wote."
    result = LessonJSON(**lesson(SW + " " + long_sentence))
    measured = standardise_visual_hints(measure_readability(result, ctx()), ctx())
    warnings = measured.stage_flags.readability_warnings
    assert measured.readability_summary is None
    assert not any("Flesch" in w or "SMOG" in w for w in warnings)
    assert any("exceeds the 12-word limit" in w for w in warnings)
    assert measured.sections[0].visual_hint == "picha ya mvua"


PROFILES = ["none", "dyslexia", "adhd", "autism", "intellectual_disability"]


@pytest.mark.parametrize("profile", PROFILES)
def test_each_style_has_its_own_kiswahili_prompt(profile):
    prompt = build_system_prompt(ctx(profile), "sw")
    assert "Andika somo lote kwa Kiswahili sanifu" in prompt
    assert "SENTENCE RULES" not in prompt and "LANGUAGE RULES" not in prompt
    # Same style name as the English prompt, and the learner's level.
    assert prompt.splitlines()[0] == build_system_prompt(ctx(profile)).lstrip("\ufeff").splitlines()[0]
    assert "Language Level: 2" in prompt


def test_kiswahili_styles_differ():
    assert len({build_system_prompt(ctx(p), "sw") for p in PROFILES}) == len(PROFILES)


def test_combined_styles_use_kiswahili_rules_and_limits():
    both = ctx()
    both.cognitive_profiles = ["dyslexia", "intellectual_disability"]
    prompt = build_system_prompt(both, "sw")
    assert "Sentensi isizidi maneno 9" in prompt and "Sentensi isizidi maneno 6" in prompt
    assert "limits in this note are for English" in prompt and "'Kumbuka:'" in prompt
