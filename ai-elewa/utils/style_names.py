"""
Neutral names for the learner profiles, used in everything that leaves this
service (AI provider prompts and Langfuse traces).

Inside the service a profile keeps its real name and still selects the prompt,
readability target and rhythm rule. A third party only ever needs the writing
rules, so it receives a style name instead of a child's disability.

complete() in ai_client.py applies both functions to every call, so a prompt
added later cannot leak a label by accident. User prompts are NOT rewritten:
they carry lesson text, and a lesson about autism must stay about autism.
Builders of user prompts must call style_label() themselves.
"""
import re

STYLE_NAMES = {
    "none": "standard",
    "dyslexia": "clear_text",
    "adhd": "quick_start",
    "autism": "literal",
    "intellectual_disability": "small_steps",
}

# Longest phrases first, so "autism spectrum" is not left as "literal spectrum".
_LABEL_PATTERNS = [
    (re.compile(r"\bintellectual[ _-]disabilit(?:y|ies)\b", re.IGNORECASE), "small_steps"),
    (re.compile(r"\bautism spectrum\b|\bautism\b|\bautistic\b", re.IGNORECASE), "literal"),
    (re.compile(r"\bdyslexi[ac]\b", re.IGNORECASE), "clear_text"),
    (re.compile(r"\badhd\b", re.IGNORECASE), "quick_start"),
    (re.compile(r"\bcomorbid\b", re.IGNORECASE), "combined"),
]


def style_label(profile: str) -> str:
    """'dyslexia+adhd' -> 'clear_text+quick_start'. Unknown names become 'standard'."""
    names = (p.strip().lower() for p in profile.split("+"))
    return "+".join(n if n in STYLE_NAMES.values() else STYLE_NAMES.get(n, "standard") for n in names)


def neutral_text(text: str) -> str:
    """Replace profile labels in our own prompt text. Never use on lesson or learner text."""
    for pattern, style in _LABEL_PATTERNS:
        text = pattern.sub(style, text)
    return text


def lesson_for_provider(lesson: dict) -> dict:
    """A copy of a lesson without the fields that name the learner's profile."""
    return {k: v for k, v in lesson.items() if k not in ("profile", "stage_flags")}
