"""Reading versions ask for really different lessons, and scanned pages can be read."""
import base64
import os

import pytest
from fastapi.testclient import TestClient

import main
import utils.ocr as ocr
from models.errors import AIServiceError, ErrorResponse, ERROR_OCR_FAILED
from models.requests import LearnerContext
from pipeline.stage1_profile import build_system_prompt

client = TestClient(main.app)
AUTH = {"X-Internal-Key": os.environ["INTERNAL_SECRET"]}
PAGE = {"base64_image": base64.b64encode(b"page").decode(), "media_type": "image/png"}
VERSIONS = [None, "clearer", "step_by_step", "detailed"]


def prompt(version, language="en", profile="dyslexia"):
    ctx = LearnerContext(learner_id="1", cognitive_profiles=[profile], language_level=2, content_difficulty=2,
                         pathway_stage="Foundation")
    return build_system_prompt(ctx, language, version)


@pytest.mark.parametrize("language", ["en", "sw"])
def test_each_version_has_its_own_instructions(language):
    assert len({prompt(v, language) for v in VERSIONS}) == len(VERSIONS)


def test_a_version_adds_to_the_style_and_does_not_replace_it():
    for v in VERSIONS[1:]:
        assert "SENTENCE RULES" in prompt(v)
        assert prompt(v, profile="adhd") != prompt(v, profile="autism")


def test_unknown_version_is_refused():
    body = {"learner_context": {"learner_id": "1", "cognitive_profiles": ["none"], "language_level": 2,
                                "content_difficulty": 2, "pathway_stage": "Foundation"},
            "raw_text": "Plants need water.", "presentation": "spaced"}
    assert client.post("/ai/simplify/text", json=body, headers=AUTH).status_code == 422


def test_ocr_returns_the_text_and_accepts_a_blank_page(monkeypatch):
    monkeypatch.setattr(ocr, "_run_tesseract", lambda path: "Plants  need water.\n")
    assert client.post("/ai/ocr", json=PAGE, headers=AUTH).json() == {"text": "Plants need water."}
    monkeypatch.setattr(ocr, "_run_tesseract", lambda path: " \n")
    blank = client.post("/ai/ocr", json=PAGE, headers=AUTH)
    assert blank.status_code == 200 and blank.json() == {"text": ""}


def test_ocr_failure_is_an_error_and_needs_the_internal_key(monkeypatch):
    def broken(path):
        raise AIServiceError(ErrorResponse(error_code=ERROR_OCR_FAILED, message="no tesseract", stage="ocr"))
    monkeypatch.setattr(ocr, "_run_tesseract", broken)
    assert client.post("/ai/ocr", json=PAGE, headers=AUTH).status_code >= 400
    assert client.post("/ai/ocr", json=PAGE).status_code == 401
