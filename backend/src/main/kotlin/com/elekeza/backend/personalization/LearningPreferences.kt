package com.elekeza.backend.personalization

import java.time.Instant

/**
 * Canonical per-student learning-presentation preferences.
 *
 * Design rules (see docs/product/PER_STUDENT_PERSONALIZATION.md):
 *  - every adaptation has a [Source]: EXPLICIT (learner), TEACHER, GUARDIAN,
 *    OBSERVED (behaviour), SYSTEM (defaults);
 *  - resolution precedence is EXPLICIT > TEACHER > GUARDIAN > OBSERVED > SYSTEM;
 *  - observed preferences only change persistent state after enough evidence
 *    (never after a single interaction);
 *  - academic expectations are separate from presentation (this model never
 *    contains ability/diagnosis labels — see [DIAGNOSTIC_PHRASES] guards).
 */
enum class Source { EXPLICIT, TEACHER, GUARDIAN, OBSERVED, SYSTEM }

enum class ContentDensity { COMPACT, STANDARD, SPACIOUS }
enum class ExplanationStyle { CONCISE, STEP_BY_STEP, EXAMPLE_FIRST, DETAILED }
enum class ExampleFrequency { LOW, MEDIUM, HIGH }
enum class TextSize { SMALL, MEDIUM, LARGE }
enum class Contrast { STANDARD, HIGH }

/** Adaptation presentation codes (human names are shown to learners instead). */
enum class AdaptationCode(val code: String) {
    ORIGINAL("original"),
    CLEARER("clearer"),          // chunked, key terms emphasized, duplicates removed
    STEP_BY_STEP("step_by_step"), // numbered one-idea-at-a-time steps
    SPACED("spaced"),            // same content, one concept per section
    DETAILED("detailed")         // structured original — no invented content
}

/**
 * One resolved preference value. Immutable; copy with [withSource].
 */
data class PreferenceEntry(
    val value: String,
    val source: Source,
    val confidence: Double = 0.0,
    val evidenceCount: Int = 0,
    val lastUpdatedEpochMs: Long = Instant.now().toEpochMilli()
) {
    fun withSource(newSource: Source) = copy(source = newSource, lastUpdatedEpochMs = Instant.now().toEpochMilli())
}

/**
 * A learning-support signal inferred from behaviour (never a diagnosis).
 * e.g. "benefits from step-by-step explanations" — stored as recommendation
 * data with confidence + evidence, NOT as a label about the learner.
 */
data class LearningSignal(
    val preferenceKey: String,
    val direction: String,           // e.g. explanationStyle=STEP_BY_STEP
    val confidence: Double,
    val evidenceCount: Int,
    val lastUpdatedEpochMs: Long
)

/** Pure helpers for the JSONB `preferences["learning"]` document. */
object LearningPreferences {

    const val DENSITY = "density"
    const val EXPLANATION_STYLE = "explanationStyle"
    const val EXAMPLE_FREQUENCY = "exampleFrequency"
    const val TEXT_SIZE = "textSize"
    const val CONTRAST = "contrast"
    const val VISUAL_SUPPORT = "visualSupport"
    const val READ_ALOUD = "readAloud"

    val KEYS = listOf(DENSITY, EXPLANATION_STYLE, EXAMPLE_FREQUENCY, TEXT_SIZE, CONTRAST, VISUAL_SUPPORT, READ_ALOUD)

    val ENUM_BY_KEY: Map<String, List<Enum<*>>> = mapOf(
        DENSITY to ContentDensity.entries.toList(),
        EXPLANATION_STYLE to ExplanationStyle.entries.toList(),
        EXAMPLE_FREQUENCY to ExampleFrequency.entries.toList(),
        TEXT_SIZE to TextSize.entries.toList(),
        CONTRAST to Contrast.entries.toList()
    )

    const val LEARNING_NS = "learning"

    fun parseEntry(raw: Any?): PreferenceEntry? {
        if (raw !is Map<*, *>) return null
        val value = raw["v"] as? String ?: return null
        val source = when (raw["s"] as? String) {
            "EXPLICIT" -> Source.EXPLICIT
            "TEACHER" -> Source.TEACHER
            "GUARDIAN" -> Source.GUARDIAN
            "OBSERVED" -> Source.OBSERVED
            else -> Source.SYSTEM
        }
        val confidence = (raw["c"] as? Number)?.toDouble() ?: 0.0
        val evidence = (raw["e"] as? Number)?.toInt() ?: 0
        return PreferenceEntry(value, source, confidence, evidence, System.currentTimeMillis())
    }

    fun entryToMap(e: PreferenceEntry): Map<String, Any> = mapOf(
        "v" to e.value, "s" to e.source.name, "c" to e.confidence, "e" to e.evidenceCount
    )
}

/**
 * Pure deterministic adaptation engine (local + offline safe).
 *
 * These transforms NEVER invent facts, examples or curriculum content: every
 * content sentence survives (duplicates may be dropped for CLEARER; steps are
 * re-ordered only by original order). Heading/step structure is presentation,
 * not semantics, so curriculum integrity is preserved by construction.
 * Real-AI variants (when `ai.client.type=real`) are run through
 * [AdaptationSafety.validate] before being cached.
 */
object TextAdaptation {

    private val SENTENCE_SPLIT = Regex("(?<=[.!?])\\s+")

    fun adapt(rawText: String, code: AdaptationCode): String {
        if (code == AdaptationCode.ORIGINAL) return rawText.trim()
        val sentences = rawText.trim().split(SENTENCE_SPLIT).map { it.trim() }.filter { it.isNotEmpty() }
        if (sentences.isEmpty()) return rawText.trim()
        return when (code) {
            AdaptationCode.ORIGINAL -> rawText.trim()
            AdaptationCode.CLEARER -> {
                val seen = mutableSetOf<String>()
                val body = sentences.filter { seen.add(it.lowercase()) }.joinToString(" ") { it }
                "Key idea\n$body"
            }
            AdaptationCode.STEP_BY_STEP -> sentences.withIndex()
                .joinToString("\n\n") { (i, s) -> "Step ${i + 1}\n$s" }
            AdaptationCode.SPACED -> sentences.joinToString("\n\n") { s -> "$s\n" }
            AdaptationCode.DETAILED -> sentences.withIndex()
                .joinToString("\n\n") { (i, s) -> "Part ${i + 1}\n$s" }
        }
    }

    /**
     * Curriculum-safety validation for AI-generated variants: reject invented
     * content (dropped key terms, no source sentences left), output far
     * shorter than the original, or diagnostic claims.
     */
    object AdaptationSafety {
        val DIAGNOSTIC_PHRASES = listOf(
            "you have dyslexia", "you have adhd", "you are autistic",
            "you have an intellectual disability", "you are dyslexic", "diagnosed with"
        )

        private val WORD = Regex("\\p{L}{5,}")
        private val NUMBER = Regex("\\d+(?:[.,]\\d+)*")
        /** "Step 1", or "1." at the start of a line, counts the steps. It is not a fact. */
        private val STEP_LABEL = Regex("(?im)\\b(?:step|part|hatua ya|sehemu ya)\\s+\\d+\\b|^\\s*\\d+\\s*[.:)](?!\\d)")
        private val NUMBER_WORDS = mapOf(
            "one" to "1", "two" to "2", "three" to "3", "four" to "4", "five" to "5", "six" to "6",
            "seven" to "7", "eight" to "8", "nine" to "9", "ten" to "10", "eleven" to "11", "twelve" to "12",
            "twenty" to "20", "thirty" to "30", "forty" to "40", "fifty" to "50", "sixty" to "60",
            "seventy" to "70", "eighty" to "80", "ninety" to "90", "hundred" to "100", "thousand" to "1000",
            "moja" to "1", "mbili" to "2", "tatu" to "3", "nne" to "4", "tano" to "5", "sita" to "6",
            "saba" to "7", "nane" to "8", "tisa" to "9", "kumi" to "10",
            "ishirini" to "20", "thelathini" to "30", "arobaini" to "40", "hamsini" to "50", "mia" to "100", "elfu" to "1000",
        )

        /** Simpler wording changes word endings, so words are compared by how they begin. */
        private fun stems(text: String): Set<String> = WORD.findAll(text.lowercase()).map { it.value.take(5) }.toSet()

        private fun numbers(text: String): Set<String> =
            NUMBER.findAll(text).map { it.value.replace(",", "") }.toSet()

        /** [keyTerms] are the lesson's own key words. Without them, a share of its longer words must remain. */
        fun validate(original: String, adapted: String, keyTerms: Collection<String> = emptyList()): List<String> {
            val issues = mutableListOf<String>()
            val lower = adapted.lowercase()
            if (DIAGNOSTIC_PHRASES.any { it in lower }) issues += "contains diagnostic phrasing"

            val kept = stems(adapted)
            val terms = keyTerms.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            val lost = terms.count { term -> term !in lower && stems(term).let { it.isEmpty() || !kept.containsAll(it) } }
            val source = stems(original)
            val tooFew = if (terms.isNotEmpty()) lost * 3 > terms.size
                else source.isNotEmpty() && source.count { it in kept } * 5 < source.size
            if (tooFew) issues += "adapted output loses too many key terms"

            val known = numbers(original) +
                Regex("\\p{L}+").findAll(original.lowercase()).mapNotNull { NUMBER_WORDS[it.value] }
            val invented = numbers(STEP_LABEL.replace(adapted, "")) - known
            if (invented.isNotEmpty()) issues += "adapted output has numbers that are not in the lesson"

            if (adapted.length < original.length / 4) issues += "adapted output implausibly short"
            return issues
        }
    }
}

/**
 * Learning-signal accumulator with confidence and decay. A single interaction
 * never flips a preference: persistent changes require [MIN_EVIDENCE] events
 * and confidence >= [MIN_CONFIDENCE]. Confidence decays with time so stale
 * inferences re-evaluate instead of permanently labelling the learner.
 */
class SignalAccumulator(
    private val minEvidence: Int = 3,
    private val minConfidence: Double = 0.6
) {
    fun record(existing: Map<String, LearningSignal>, key: String, direction: String, helpful: Boolean): LearningSignal {
        val base = existing[key]
        val evidence = (base?.evidenceCount ?: 0) + 1
        val confidence = if (helpful) {
            ((base?.confidence ?: 0.0) * (evidence - 1) + 1.0) / evidence
        } else {
            // Negative evidence halves the confidence each time.
            (base?.confidence ?: 0.0) / 2.0
        }
        return LearningSignal(key, direction, confidence, evidence, Instant.now().toEpochMilli())
    }

    /** A signal becomes a persistent OBSERVED preference only with enough evidence. */
    fun asObservedPreference(signal: LearningSignal): PreferenceEntry? {
        if (signal.evidenceCount < minEvidence || signal.confidence < minConfidence) return null
        return PreferenceEntry(
            value = signal.direction,
            source = Source.OBSERVED,
            confidence = signal.confidence,
            evidenceCount = signal.evidenceCount,
            lastUpdatedEpochMs = signal.lastUpdatedEpochMs
        )
    }

    fun decay(signal: LearningSignal, halfLifeDays: Double = 30.0): LearningSignal {
        val ageDays = (Instant.now().toEpochMilli() - signal.lastUpdatedEpochMs) / 86_400_000.0
        if (ageDays <= 0) return signal
        val factor = Math.pow(0.5, ageDays / halfLifeDays)
        return signal.copy(confidence = signal.confidence * factor)
    }
}
