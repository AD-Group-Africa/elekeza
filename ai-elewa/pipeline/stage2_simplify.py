import json
import logging

import config
from ai_client import complete
from models.requests import LearnerContext
from utils.language import language_rules
from models.responses import LessonJSON
from models.errors import AIServiceError, ErrorResponse, ERROR_SCHEMA_INVALID

logger = logging.getLogger(__name__)

# ---------------------------------------------------------------------------
# JSON output schema injected into every simplify prompt
# ---------------------------------------------------------------------------

LESSON_JSON_SCHEMA = """
You must respond with ONLY a valid JSON object. No markdown fences, no extra
text before or after. The JSON must exactly match this schema:

{
  "title": "string — lesson title",
  "sections": [
    {
      "heading": "string — section heading",
      "body": "string — simplified body text",
      "visual_hint": "string or null — suggested visual",
      "reading_level": integer
    }
  ],
  "key_terms": [
    {
      "term": "string",
      "definition": "string"
    }
  ],
  "estimated_minutes": integer,
  "profile": "string — active writing style name",
  "stage_flags": {
    "verification_triggered": false,
    "correction_applied": false,
    "profile_merged": false
  }
}

Rules:
- sections must contain at least 1 item
- key_terms may be an empty list if no terms apply
- estimated_minutes must be a positive integer
- profile must be the writing style named in the system prompt
- stage_flags must always be present with all three boolean fields set to false
  (they will be updated by later pipeline stages)
"""


CORRECTION_NOTE = """
[CORRECTION NOTE: Your previous response did not match the schema. Every item in
"sections" must be a complete object with its own "heading" and "body".]
"""


class _BadLesson(Exception):
    """The model answered, but not with a usable lesson."""


async def simplify(
    system_prompt: str,
    raw_text: str,
    learner_context: LearnerContext,
) -> LessonJSON:
    """
    Stage 2 — calls the large AI model to simplify raw_text into LessonJSON.
    Uses the provider's JSON object response mode (verified supported by
    qwen/qwen3.8-27b on Groq) with an explicit completion-token bound, so
    truncated or fence-wrapped output is far less likely. Pydantic validation
    remains the final authority. A response that is not a valid lesson is asked
    for once more; rate limits and timeouts are retried inside complete().
    """
    profiles = learner_context.cognitive_profiles
    profile_label = (
        profiles[0] if len(profiles) == 1
        else f"{profiles[0]}+{profiles[1]}"
    )
    profile_merged = len(profiles) == 2

    user_prompt = f"""{LESSON_JSON_SCHEMA}

Now simplify the following educational content for the learner described in
the system prompt. Return ONLY the JSON object.

CONTENT TO SIMPLIFY:
{raw_text}
"""

    try:
        lesson = await _ask(system_prompt, user_prompt, raw_text, profile_label)
    except _BadLesson as first:
        # The same prompt usually comes out right the second time.
        logger.warning(f"Stage 2 returned an unusable lesson, asking once more: {first}")
        try:
            lesson = await _ask(system_prompt, user_prompt + CORRECTION_NOTE, raw_text, profile_label)
        except _BadLesson as e:
            logger.error(f"Stage 2 returned an unusable lesson twice: {e}")
            raise AIServiceError(ErrorResponse(
                error_code=ERROR_SCHEMA_INVALID,
                message=f"Model response did not match LessonJSON schema: {e}",
                stage="stage2_simplify",
                retried=True,
            ))

    # Override profile and stage_flags with server-side values
    # (never trust what the model puts here)
    lesson.profile = profile_label
    lesson.stage_flags.profile_merged = profile_merged
    lesson.stage_flags.verification_triggered = False
    lesson.stage_flags.correction_applied = False

    return lesson


def _without_stray_headings(data):
    """
    The model sometimes puts a loose heading between complete sections. Dropping
    it loses nothing. Anything longer may be lesson text, so that stays and fails.
    """
    sections = data.get("sections") if isinstance(data, dict) else None
    if isinstance(sections, list) and any(isinstance(s, dict) for s in sections):
        loose = [s for s in sections if not isinstance(s, dict)]
        if all(isinstance(s, str) and len(s.split()) <= 5 for s in loose):
            return {**data, "sections": [s for s in sections if isinstance(s, dict)]}
    return data


async def _ask(system_prompt: str, user_prompt: str, raw_text: str, profile_label: str) -> LessonJSON:
    raw_response = await complete(
        system_prompt=system_prompt + language_rules(raw_text),
        user_prompt=user_prompt,
        model=config.STAGE2_MODEL,
        temperature=config.TEMPERATURE_SIMPLIFY,
        stage="stage2_simplify",
        profile=profile_label,
        extra_params={
            "response_format": {"type": "json_object"},
            "max_completion_tokens": config.STAGE2_MAX_COMPLETION_TOKENS,
        },
    )

    # Strip markdown fences if model adds them despite instructions
    cleaned = raw_response.strip()
    if cleaned.startswith("```"):
        lines = cleaned.split("\n")
        # Remove first line (```json or ```) and last line (```)
        cleaned = "\n".join(lines[1:-1]).strip()

    try:
        return LessonJSON(**_without_stray_headings(json.loads(cleaned)))
    except (ValueError, TypeError) as e:  # not JSON, not an object, or not a lesson
        raise _BadLesson(str(e)) from e
