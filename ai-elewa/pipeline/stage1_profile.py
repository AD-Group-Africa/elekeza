import os
import logging
from pathlib import Path
from models.requests import LearnerContext
from utils.language import ENGLISH, KISWAHILI
from utils.style_names import style_label

logger = logging.getLogger(__name__)

# ---------------------------------------------------------------------------
# Path to prompts folder — resolved relative to this file
# ---------------------------------------------------------------------------

PROMPTS_DIR = Path(__file__).parent.parent / "prompts"

PROFILE_FILES = {
    "none":                   "none.txt",   # neutral — no SNE-specific constraints
    "dyslexia":               "dyslexia.txt",
    "adhd":                   "adhd.txt",
    "autism":                 "autism.txt",
    "intellectual_disability": "intellectual_disability.txt",
}

# ---------------------------------------------------------------------------
# Comorbid merge priority table
# Defines which profile's rules take priority for each rule category
# Mirrors COMORBID_RULES.md exactly
# ---------------------------------------------------------------------------

COMORBID_PRIORITY = {
    frozenset(["dyslexia", "adhd"]): {
        "sentence_length":   "adhd",
        "vocabulary":        "dyslexia",
        "structure":         "adhd",
        "headings":          "adhd",
        "visuals":           "adhd",
        "engagement":        "adhd",
        "reading_level":     "dyslexia",
        "timing":            "adhd",
        "note": (
            "Sentence rhythm from quick_start takes priority — use 6–12 word range. "
            "Vocabulary and reading level from clear_text. "
            "Structure, headings, engagement, and visuals from quick_start. "
            "Reduce estimated_minutes by 20%."
        ),
    },
    frozenset(["dyslexia", "autism"]): {
        "sentence_length":   "dyslexia",
        "vocabulary":        "dyslexia",
        "figurative":        "autism",
        "structure":         "autism",
        "headings":          "autism",
        "cause_effect":      "autism",
        "tone":              "autism",
        "visuals":           "dyslexia",
        "note": (
            "literal's literal language rule is non-negotiable — no idioms or metaphors. "
            "clear_text sentence length (max 12 words) and vocabulary apply. "
            "literal 3-part section structure: fact → why → example. "
            "Factual statement headings. Calm, factual tone."
        ),
    },
    frozenset(["dyslexia", "intellectual_disability"]): {
        "sentence_length":   "intellectual_disability",
        "vocabulary":        "intellectual_disability",
        "structure":         "intellectual_disability",
        "summary":           "intellectual_disability",
        "visuals":           "intellectual_disability",
        "tone":              "intellectual_disability",
        "active_voice":      "dyslexia",
        "note": (
            "small_steps is the stricter baseline — max 8 words per sentence, 1000 common words. "
            "clear_text active voice rule applied on top. "
            "Max 3 sections, max 2 sentences per paragraph. "
            "Every section ends with 'Remember:' sentence. "
            "Reading age 8–10 regardless of language_level."
        ),
    },
    frozenset(["adhd", "autism"]): {
        "sentence_length":   "autism",
        "vocabulary":        "autism",
        "figurative":        "autism",
        "structure":         "autism",
        "headings":          "adhd",
        "engagement":        "adhd",
        "transitions":       "autism",
        "visuals":           "adhd",
        "timing":            "adhd",
        "note": (
            "literal structural and language rules dominate. "
            "quick_start engagement (hook sentence, second-person, dynamic visuals) layered on top. "
            "Headings: factual questions (satisfies both styles). "
            "Explicit transition signals required. "
            "Reduce estimated_minutes by 20%."
        ),
    },
    frozenset(["adhd", "intellectual_disability"]): {
        "sentence_length":   "intellectual_disability",
        "vocabulary":        "intellectual_disability",
        "structure":         "adhd",
        "headings":          "adhd",
        "engagement":        "adhd",
        "summary":           "intellectual_disability",
        "visuals":           "adhd",
        "timing":            "adhd",
        "tone":              "intellectual_disability",
        "note": (
            "small_steps vocabulary and sentence length limits are non-negotiable. "
            "quick_start structural energy applied within those limits: chunks, hooks, numbered steps. "
            "Every section ends with 'Remember:' sentence. "
            "Warm encouraging tone. Reduce estimated_minutes by 20%."
        ),
    },
    frozenset(["autism", "intellectual_disability"]): {
        "sentence_length":   "intellectual_disability",
        "vocabulary":        "intellectual_disability",
        "figurative":        "autism",
        "structure":         "intellectual_disability",
        "cause_effect":      "autism",
        "transitions":       "autism",
        "summary":           "intellectual_disability",
        "visuals":           "intellectual_disability",
        "tone":              "intellectual_disability",
        "note": (
            "Most restrictive combination. small_steps sentence and vocabulary limits apply. "
            "literal precision and literal language layer on top without conflict. "
            "Explicit transitions in simple language. "
            "Every section ends with 'Remember:' sentence. "
            "Concrete photo-based visuals. Warm and calm tone."
        ),
    },
}


def _load_profile(profile: str, language: str = ENGLISH) -> str:
    """Load a single profile prompt file, in the language of the lesson."""
    folder = PROMPTS_DIR / "sw" if language == KISWAHILI else PROMPTS_DIR
    path = folder / PROFILE_FILES[profile]
    return path.read_text(encoding="utf-8")


def _build_comorbid_prompt(profile_a: str, profile_b: str, language: str = ENGLISH) -> str:
    """
    Merge two profile prompts using the priority rules from COMORBID_RULES.md.
    Returns a single merged system prompt string.
    """
    key = frozenset([profile_a, profile_b])
    rules = COMORBID_PRIORITY.get(key)

    if rules is None:
        # Fallback — should never happen given validation, but safe default
        logger.warning(f"No comorbid rules found for {profile_a}+{profile_b}, concatenating")
        return _load_profile(profile_a, language) + "\n\n" + _load_profile(profile_b, language)

    text_a = _load_profile(profile_a, language)
    text_b = _load_profile(profile_b, language)
    note = rules["note"]
    if language == KISWAHILI:
        note = note.replace("'Remember:'", "'Kumbuka:'") + (
            " The word limits in this note are for English. Use the limits in the Kiswahili rules below instead."
        )

    # The provider sees style names only; the real profile names stay in here.
    style_a, style_b = style_label(profile_a), style_label(profile_b)

    merged = f"""WRITING STYLE: Combined — {style_a} + {style_b}

Two sets of rules apply together. They have been merged according to priority
guidelines. Where the styles conflict, the priority rule applies.

MERGE PRIORITY NOTE:
{note}

--- RULES FROM {style_a} STYLE ---
{text_a}

--- RULES FROM {style_b} STYLE ---
{text_b}

--- ACTIVE PRIORITY OVERRIDES ---
"""
    for category, winner in rules.items():
        if category == "note":
            continue
        merged += f"- {category.upper()}: follow {style_label(winner)} style rules\n"

    return merged


# ---------------------------------------------------------------------------
# How the learner asked to read the lesson. Added on top of the writing style.
# The Kiswahili rules need review by a Kiswahili teacher, like prompts/sw/.
# ---------------------------------------------------------------------------

_KEEP_FACTS = {
    ENGLISH: "Keep every fact and every key word, because the learner takes a quiz on this lesson. Never add facts, examples or numbers that are not in the source.",
    KISWAHILI: "Hifadhi kila ukweli na kila neno muhimu, kwa sababu mwanafunzi atafanya jaribio la somo hili. Usiongeze ukweli, mifano wala namba ambazo hazimo katika maandishi ya awali.",
}

PRESENTATION_RULES = {
    "clearer": {
        ENGLISH: "- Write short sections, each about one idea.\n- Start each section with its main point.\n- Use the simplest wording that is still correct.\n- Use as many sections as the content needs, even if the style asks for fewer.",
        KISWAHILI: "- Andika sehemu fupi, kila moja iwe na wazo moja.\n- Anza kila sehemu na jambo lake kuu.\n- Tumia maneno rahisi zaidi ambayo bado ni sahihi.\n- Tumia sehemu nyingi kadiri somo linavyohitaji, hata kama mtindo unaomba chache.",
    },
    "step_by_step": {
        ENGLISH: "- Make each section one step. Begin its heading with \"Step 1:\", \"Step 2:\" and so on.\n- Put one idea or action in each step, in the order it happens or is best learned.\n- Say how each step leads to the next. Use as many steps as the content needs, even if the style asks for fewer sections.",
        KISWAHILI: "- Kila sehemu iwe hatua moja. Anza kichwa chake na \"Hatua ya 1:\", \"Hatua ya 2:\" na kuendelea.\n- Weka wazo au tendo moja katika kila hatua, kwa mpangilio unaofaa kujifunza.\n- Eleza jinsi kila hatua inavyoongoza kwa inayofuata. Tumia hatua nyingi kadiri somo linavyohitaji, hata kama mtindo unaomba sehemu chache.",
    },
    "detailed": {
        ENGLISH: "- Keep the full detail of the source: every explanation, example and number. Do not shorten or summarise it.\n- Explain each key word where it first appears.\n- Use as many sections as the content needs, even if the style asks for fewer. The sentence rules of the style still apply.",
        KISWAHILI: "- Hifadhi maelezo yote ya maandishi ya awali: kila ufafanuzi, mfano na namba. Usifupishe.\n- Eleza kila neno muhimu linapotokea mara ya kwanza.\n- Tumia sehemu nyingi kadiri somo linavyohitaji, hata kama mtindo unaomba chache. Kanuni za sentensi za mtindo bado zinatumika.",
    },
}


def _presentation_block(presentation: str | None, language: str) -> str:
    if presentation is None:
        return ""
    return f"""
--- HOW THE LEARNER ASKED TO READ THIS ---
{PRESENTATION_RULES[presentation][language]}
- {_KEEP_FACTS[language]}
"""


def build_system_prompt(
    learner_context: LearnerContext, language: str = ENGLISH, presentation: str | None = None
) -> str:
    """
    Pure function — no API call.
    Builds the complete system prompt for the AI based on learner context.
    Single profile: loads that profile's .txt directly.
    Two profiles: applies comorbid merge logic.
    Injects language_level, content_difficulty, pathway_stage into the prompt.
    """
    profiles = learner_context.cognitive_profiles

    if len(profiles) == 1:
        base_prompt = _load_profile(profiles[0], language)
        profile_label = profiles[0]
    else:
        base_prompt = _build_comorbid_prompt(profiles[0], profiles[1], language)
        profile_label = f"{profiles[0]}+{profiles[1]}"

    # Inject learner context into the prompt
    context_block = f"""
--- LEARNER CONTEXT ---
Writing Style: {style_label(profile_label)}
Language Level: {learner_context.language_level} (1=basic, 2=intermediate, 3=advanced)
Content Difficulty: {learner_context.content_difficulty} (1=easy, 2=medium, 3=hard)
Pathway Stage: {learner_context.pathway_stage}

Apply the language_level and content_difficulty values when choosing vocabulary
complexity and sentence structure. A learner at language_level 1 needs simpler
language than a learner at language_level 3, even within the same style.
"""

    return base_prompt + context_block + _presentation_block(presentation, language)

