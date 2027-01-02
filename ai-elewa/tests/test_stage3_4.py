import asyncio
import json

import pytest

import ai_client
import config
from models.errors import AIServiceError
from models.responses import LessonJSON, Section, KeyTerm, StageFlags
from models.requests import LearnerContext
from pipeline.stage4_concepts import extract_concepts
from pipeline.stage2_simplify import _without_stray_headings, simplify
from pipeline.stage3_verify import verify


def make_lesson(key_terms=None, sections=None):
    return LessonJSON(
        title="Test Lesson",
        sections=sections or [
            Section(heading="Test", body="Test body.", visual_hint=None, reading_level=2)
        ],
        key_terms=key_terms or [],
        estimated_minutes=3,
        profile="dyslexia",
        stage_flags=StageFlags(),
    )


# ---------------------------------------------------------------------------
# Stage 4 — concept extraction
# ---------------------------------------------------------------------------

def test_extract_concepts_returns_clean_terms():
    lesson = make_lesson(key_terms=[
        KeyTerm(term="Photosynthesis", definition="Making food from sunlight."),
        KeyTerm(term="Chlorophyll", definition="Green pigment in plants."),
    ])
    result = extract_concepts(lesson)
    assert len(result.key_terms) == 2
    assert result.key_terms[0].term == "Photosynthesis"


def test_extract_concepts_deduplicates():
    lesson = make_lesson(key_terms=[
        KeyTerm(term="Photosynthesis", definition="Making food from sunlight."),
        KeyTerm(term="photosynthesis", definition="Duplicate entry."),
    ])
    result = extract_concepts(lesson)
    assert len(result.key_terms) == 1


def test_extract_concepts_removes_empty_terms():
    lesson = make_lesson(key_terms=[
        KeyTerm(term="", definition="No term here."),
        KeyTerm(term="Chlorophyll", definition="Green pigment."),
    ])
    result = extract_concepts(lesson)
    assert len(result.key_terms) == 1
    assert result.key_terms[0].term == "Chlorophyll"


def test_extract_concepts_handles_empty_list():
    lesson = make_lesson(key_terms=[])
    result = extract_concepts(lesson)
    assert result.key_terms == []


# ---------------------------------------------------------------------------
# Stage 3 — meaning check
# ---------------------------------------------------------------------------

def test_short_lessons_are_checked_for_meaning(monkeypatch):
    checked = []

    async def provider(system_prompt, user_prompt, model, temperature, extra_params=None):
        checked.append(user_prompt)
        return json.dumps({"issues_found": False, "issues": []}), 1, 1

    monkeypatch.setattr(config, "AI_PROVIDER", "fake")
    monkeypatch.setitem(ai_client._DISPATCH, "fake", provider)
    monkeypatch.setattr(ai_client, "trace_ai_call", lambda **kw: None)
    learner = LearnerContext(learner_id="1", cognitive_profiles=["none"], language_level=2, content_difficulty=2,
                             pathway_stage="Foundation")
    result = asyncio.run(verify(make_lesson(), "Plants need water.", learner))
    assert len(checked) == 1 and "Plants need water." in checked[0]
    assert result.stage_flags.verification_triggered is True


# ---------------------------------------------------------------------------
# Stage 2 — badly formed lessons
# ---------------------------------------------------------------------------

@pytest.mark.parametrize("bad", ["not json", "[]", '{"title": "T", "sections": ["Water"]}'])
def test_a_badly_formed_lesson_is_asked_for_once_more(monkeypatch, bad):
    answers = []

    async def provider(system_prompt, user_prompt, model, temperature, extra_params=None):
        return answers.pop(0), 1, 1

    monkeypatch.setattr(config, "AI_PROVIDER", "fake")
    monkeypatch.setitem(ai_client._DISPATCH, "fake", provider)
    monkeypatch.setattr(ai_client, "trace_ai_call", lambda **kw: None)
    learner = LearnerContext(learner_id="1", cognitive_profiles=["none"], language_level=2, content_difficulty=2,
                             pathway_stage="Foundation")
    good = make_lesson().model_dump_json()

    answers[:] = [bad, good]
    assert asyncio.run(simplify("system", "Plants need water.", learner)).title == "Test Lesson"

    answers[:] = [bad, bad, good]
    with pytest.raises(AIServiceError):
        asyncio.run(simplify("system", "Plants need water.", learner))
    assert answers == [good], "asked at most twice"


def test_a_stray_heading_is_dropped_but_loose_lesson_text_is_not():
    section = {"heading": "Food", "body": "Plants make food."}
    assert _without_stray_headings({"sections": [section, "Key Ingredients", section]})["sections"] == [section, section]
    for loose in (["Chlorophyll", "Chlorophyll is a green pigment that captures light."], ["Chlorophyll", 2]):
        broken = {"sections": [section, *loose]}
        assert _without_stray_headings(broken) == broken
    assert _without_stray_headings({"sections": ["Water"]}) == {"sections": ["Water"]}
