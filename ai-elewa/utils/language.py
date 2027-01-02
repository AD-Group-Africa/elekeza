"""
Which language a lesson is written in, and what to tell the AI about it.

A Kiswahili lesson must come back in Kiswahili. Lessons use the Kiswahili prompt
for the learner's style (prompts/sw/). language_rules() adds the general language
rules there, and is all the quiz and checking prompts need on top of their
English instructions.

Detection counts very common function words. It needs no library, works offline,
and only has to separate Kiswahili from English, the two languages of
instruction. Anything unclear is treated as English, which is the old behaviour.
"""
import re

ENGLISH = "en"
KISWAHILI = "sw"

# Function words only: topic words are often borrowed between the two languages.
# English has no word "na"; "a" and "to" exist in both, so they are left out.
_SW_WORDS = frozenset("""
ya wa za na kwa ni katika kwamba kuwa hii hiyo hizi huu hao wao yao wake yake zake
sana pia lakini kama au ili hadi bila baada kabla wakati kila wote yote zote
nini nani wapi gani vipi kwenye hapa hapo huko sisi wewe yeye mimi nyinyi
ambao ambayo ambaye ambazo hutumia hufanya huitwa inaitwa ina yana wana zina
moja mbili tatu watu mtu mtoto watoto maji jua mwalimu mwanafunzi somo
""".split())
_EN_WORDS = frozenset("""
the of and is are was were in on it that this these those for with as by from
be been has have had can will would they their there which what who when where
how not but or an at we you he she his her its into about
""".split())


def detect_language(text: str) -> str:
    words = re.findall(r"[a-z']+", text.lower())
    kiswahili = sum(w in _SW_WORDS for w in words)
    english = sum(w in _EN_WORDS for w in words)
    # Two hits, so one borrowed word in a short English question is not enough.
    if kiswahili >= 2 and kiswahili > english:
        return KISWAHILI
    # Short sentences may hold no function words. Kiswahili words end in a vowel
    # almost without exception; English ones mostly do not.
    if len(words) >= 4 and english == 0:
        vowel_endings = sum(w[-1] in "aeiou" for w in words)
        if vowel_endings / len(words) >= 0.9:
            return KISWAHILI
    return ENGLISH


# These rules, prompts/sw/ and the tutor's Kiswahili rules need review by a
# Kiswahili teacher before real use: see docs/product/PRODUCT.md.
_KISWAHILI_RULES = """
OUTPUT LANGUAGE: KISWAHILI
The source is in Kiswahili. Write every word the learner reads in Kiswahili.
- Use clear standard Kiswahili (Kiswahili sanifu) as taught in Kenyan primary schools. No Sheng.
- Do not translate to English and do not mix in English words. Keep an English term only when the
  source uses it and pupils know no Kiswahili word for it.
- Where the rules above give English example words, use the natural Kiswahili equivalent instead
  (for example: Kwanza, Kisha, Mwisho, Kumbuka).
- One Kiswahili word often does the work of two or three English ones, so these limits replace any
  English word limit above: clear_text 9 words per sentence, quick_start 10, literal 11,
  small_steps 6 (3 per quiz option). When two styles are combined, use the smaller limit.
- One Kiswahili verb can carry a whole English phrase. Prefer short, common verb forms. Split a long
  verb form into two simple sentences.
- Keep noun class agreement correct (maji haya, mti huu, watoto hawa).
- Prefer everyday words to rare or literary ones. Explain a subject term the first time it appears.
- JSON field names and fixed labels such as "Question:" and "Answer:" stay in English.
"""


def language_rules(text: str, extra: str = "") -> str:
    """Instructions to append to a system prompt. Empty for English, so English prompts are unchanged."""
    return _KISWAHILI_RULES + extra.lstrip("\n") if detect_language(text) == KISWAHILI else ""
