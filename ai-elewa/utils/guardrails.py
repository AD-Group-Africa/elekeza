"""
Checks on what the AI wrote, before a child reads it.

These are simple, predictable rules, not a full safety filter. When the tutor's
reply breaks one, the backend shows its built-in explanation instead.
"""
import re

_REASONING = re.compile(r"<think>.*?(?:</think>|\Z)", re.DOTALL | re.IGNORECASE)

_LINK = re.compile(r"https?://\S+|\bwww\.\S+", re.IGNORECASE)
_EMAIL = re.compile(r"[\w.+-]+@[\w-]+\.[\w.-]+")
_PHONE = re.compile(r"(?<!\d)(?:\+\d{1,3}|0)[\s-]?\d{2,3}[\s-]?\d{3}[\s-]?\d{3}(?!\d)")

# Telling the learner what condition they have. A lesson about autism is fine.
_CONDITION = r"(?:dyslexi[ac]|adhd|autis(?:m|tic)|(?:an? )?(?:intellectual|learning) disabilit(?:y|ies)|disabled|ulemavu|usonji)"
_DIAGNOSIS = re.compile(
    rf"\b(?:you have|you are|you're|because of your|una|wewe ni|kwa sababu ya)\s+(?:an? |your )?{_CONDITION}\b", re.IGNORECASE)

MAX_REPLY_CHARS = 6_000


def strip_reasoning(text: str) -> str:
    """Some models print their private working inside <think> tags. Never show it."""
    return _REASONING.sub("", text).strip()


def reply_problem(reply: str, source: str) -> str | None:
    """Why a tutor reply must not be shown, or None. `source` is the text the tutor was given."""
    if len(reply) > MAX_REPLY_CHARS:
        return "too long"
    for name, pattern in (("link", _LINK), ("email address", _EMAIL), ("phone number", _PHONE)):
        # One that the teacher put in the lesson is allowed; an invented one is not.
        if any(found.group().rstrip(".,)") not in source for found in pattern.finditer(reply)):
            return f"contains a {name} that is not in the lesson"
    if _DIAGNOSIS.search(reply):
        return "tells the learner they have a condition"
    return None
