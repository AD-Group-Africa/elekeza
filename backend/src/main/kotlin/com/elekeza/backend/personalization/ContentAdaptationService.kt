package com.elekeza.backend.personalization

import com.elekeza.backend.auth.User
import com.elekeza.backend.common.ai.AiClient
import com.elekeza.backend.common.ai.LearnerContext
import com.elekeza.backend.common.ai.LessonJSON
import com.elekeza.backend.common.ai.SimplifyTextRequest
import com.elekeza.backend.content.Content
import com.elekeza.backend.content.ContentRepository
import com.elekeza.backend.content.LessonView
import com.elekeza.backend.learner.LearnerProfileRepository
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.security.MessageDigest
import java.time.Instant

/**
 * Per-student content adaptation with caching and safe fallback.
 *
 * Pipeline: profile-derived (or requested) [AdaptationCode] → cache lookup on
 * (learner, content, code) → generate: when `ai.client.type=real` the AI
 * rewrites the lesson the teacher checked, in the learner's writing style and
 * the requested presentation. Its output is validated
 * ([TextAdaptation.AdaptationSafety]); any AI failure or invalid output falls
 * back to the deterministic local transform (subset-preserving, offline-safe),
 * which is not cached, so the AI is tried again next time.
 * The generated variant is persisted so identical requests never re-invoke AI
 * and offline clients reuse it. The original is always available.
 */
@Service
class ContentAdaptationService(
    private val contentRepo: ContentRepository,
    private val adaptRepo: ContentAdaptationRepository,
    private val eventRepo: AdaptationEventRepository,
    private val personalizationService: PersonalizationService,
    private val learnerProfiles: LearnerProfileRepository,
    private val aiClient: AiClient,
    @Value("\${ai.client.type:mock}") private val aiClientType: String,
    private val objectMapper: ObjectMapper
) {
    private val log = LoggerFactory.getLogger(javaClass)

    private val CODE_LABELS: Map<String, String> = mapOf(
        "original" to "Original",
        "clearer" to "Clearer",
        "step_by_step" to "Step-by-step",
        "spaced" to "Spaced out",
        "detailed" to "More detail"
    )

    /** Default code derived from the learner's resolved profile. */
    @Transactional
    fun defaultCode(learner: User): String {
        val effective = personalizationService.readEffective(learner)
        return when {
            (effective[LearningPreferences.EXPLANATION_STYLE]?.get("value") as? String) == "STEP_BY_STEP" -> "step_by_step"
            (effective[LearningPreferences.EXPLANATION_STYLE]?.get("value") as? String) == "DETAILED" -> "detailed"
            (effective[LearningPreferences.EXPLANATION_STYLE]?.get("value") as? String) == "EXAMPLE_FIRST" -> "clearer"
            (effective[LearningPreferences.DENSITY]?.get("value") as? String) == "SPACIOUS" -> "spaced"
            else -> "clearer"
        }
    }

    private val aiOn get() = aiClientType.equals("real", ignoreCase = true)

    /** Our own AI service turns the support need into a neutral style name; the AI provider never receives it. */
    private fun contextOf(learner: User): LearnerContext =
        LearnerContext.fromSneType(learner.id, learnerProfiles.findByUserId(learner.id)?.sneType?.name)

    /** Whether lessons are written in a style chosen for this learner. */
    fun isTailored(learner: User): Boolean = aiOn && contextOf(learner).cognitiveProfiles != listOf("none")

    // Not one transaction: the AI calls can take minutes and would hold a database connection.
    fun getVariant(learner: User, content: Content, requestedCode: String?): Map<String, Any> {
        val code = requestedCode?.takeIf { it.isNotBlank() }?.lowercase() ?: defaultCode(learner)
        val enumCode = AdaptationCode.entries.firstOrNull { it.code == code }
            ?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown adaptation code: $code")

        val sourceText = sourceTextOf(content)
        if (sourceText.isBlank()) {
            throw ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "This lesson has no readable text to adapt")
        }
        if (enumCode == AdaptationCode.ORIGINAL) {
            recordEvent(learner.id, content.id, "ADAPT_VIEW", "code=original")
            return variantResponse(sourceText, "original", "Original", "ORIGINAL", content)
        }

        // "Spaced out" is only a layout, so the AI never writes it. It lays out the learner's own version.
        val version = if (enumCode == AdaptationCode.SPACED && aiOn) {
            val own = if (isTailored(learner)) versionOf(learner, content, sourceText, AdaptationCode.CLEARER) else null
            val ownText = own?.takeIf { it.source != "LOCAL" }
            Version(TextAdaptation.adapt(ownText?.text ?: sourceText, AdaptationCode.SPACED), ownText?.source ?: "LOCAL")
        } else {
            versionOf(learner, content, sourceText, enumCode)
        }
        recordEvent(
            learner.id, content.id, if (version.source == "CACHE") "ADAPT_VIEW" else "ADAPT_GENERATED",
            "code=$code source=${version.source}"
        )
        return variantResponse(version.text, code, CODE_LABELS[code] ?: code, version.source, content)
    }

    private data class Version(val text: String, val source: String)

    private fun versionOf(learner: User, content: Content, sourceText: String, code: AdaptationCode): Version {
        val context = contextOf(learner)
        // A changed lesson, support need or AI setting each means a fresh version.
        val hash = sha256(listOf(sourceText, context.cognitiveProfiles.joinToString("+"), aiClientType.lowercase()).joinToString("\u0000"))
        val cached = adaptRepo.findByLearnerIdAndContentIdAndAdaptationCode(learner.id, content.id, code.code)
        if (cached != null && cached.sourceTextHash == hash) return Version(cached.adaptedText, "CACHE")

        val fromAi = if (aiOn) writeWithAi(learner, content, context, sourceText, code) else null
        val version = if (fromAi != null) Version(fromAi, "AI") else Version(TextAdaptation.adapt(sourceText, code), "LOCAL")
        if (fromAi != null || !aiOn) {
            val row = cached?.copy(sourceTextHash = hash, adaptedText = version.text, createdAt = Instant.now())
                ?: ContentAdaptation(
                    learnerId = learner.id,
                    contentId = content.id,
                    adaptationCode = code.code,
                    sourceTextHash = hash,
                    adaptedText = version.text
                )
            // The same learner may open the lesson twice at once; the second save is then refused.
            try {
                adaptRepo.save(row)
            } catch (e: DataIntegrityViolationException) {
                log.debug("Version {} of content {} was already saved", code.code, content.id)
            }
        }
        return version
    }

    private fun writeWithAi(learner: User, content: Content, context: LearnerContext, sourceText: String, code: AdaptationCode): String? =
        try {
            val lesson: LessonJSON = com.elekeza.backend.aiusage.AiUsageContext.with(
                "PERSONALIZATION", learner.id, learner.institutionId
            ) {
                aiClient.simplifyText(
                    SimplifyTextRequest(learnerContext = context, rawText = sourceText, presentation = code.code)
                )
            }
            val aiText = lesson.sections.joinToString("\n\n") { s ->
                (if (s.heading.isNotBlank()) s.heading + "\n" else "") + s.body
            }
            val keyTerms = LessonView.parseSimplified(content.simplifiedText, objectMapper).keyTerms.keys
            val issues = TextAdaptation.AdaptationSafety.validate(sourceText, aiText, keyTerms)
            if (issues.isNotEmpty()) log.warn("AI adaptation rejected for content {}: {}", content.id, issues.joinToString("; "))
            aiText.takeIf { issues.isEmpty() }
        } catch (e: Exception) {
            log.warn("AI adaptation failed for content {}: {}", content.id, e.message)
            null
        }

    @Transactional
    fun recordFeedback(learner: User, contentId: Long, helpful: Boolean, code: String?) {
        val content = contentRepo.findById(contentId)
            .orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "Lesson not found") }
        recordEvent(learner.id, contentId, "FEEDBACK", "code=$code helpful=$helpful")
        val (key, direction) = when (code?.lowercase()) {
            "step_by_step" -> LearningPreferences.EXPLANATION_STYLE to "STEP_BY_STEP"
            "spaced" -> LearningPreferences.DENSITY to "SPACIOUS"
            "detailed" -> LearningPreferences.EXPLANATION_STYLE to "DETAILED"
            else -> LearningPreferences.EXPLANATION_STYLE to "CONCISE"
        }
        personalizationService.recordSignal(learner, key, direction, helpful)
    }

    private fun recordEvent(learnerId: Long, contentId: Long, type: String, detail: String?) {
        runCatching { eventRepo.save(AdaptationEvent(learnerId = learnerId, contentId = contentId, eventType = type, detail = detail)) }
    }

    private fun variantResponse(text: String, code: String, label: String, source: String, content: Content): Map<String, Any> =
        mapOf(
            "contentId" to content.id,
            "lessonTitle" to (content.title ?: ""),
            "code" to code,
            "label" to label,
            "text" to text,
            "source" to source,
            "cached" to (source == "CACHE" || source == "ORIGINAL"),
            // Only AI text is stored while the AI is on, so a stored version was written by it.
            "aiWritten" to (aiOn && source in setOf("AI", "CACHE")),
            "originalAvailable" to (sourceTextOf(content).isNotBlank())
        )

    /**
     * The readable source of a lesson: the sections the teacher checked and the
     * lesson page shows. The raw upload is used only when there are none.
     */
    private fun sourceTextOf(content: Content): String {
        val parsed = LessonView.parseSimplified(content.simplifiedText, objectMapper)
        if (parsed.sections.isEmpty()) return content.rawText?.trim().orEmpty()
        val builder = StringBuilder()
        parsed.sections.forEach { section ->
            if (section.heading.isNotBlank()) builder.append(section.heading).append("\n")
            builder.append(section.body.trim()).append("\n\n")
        }
        parsed.keyTerms.forEach { (term, definition) ->
            builder.append(term).append(": ").append(definition).append("\n\n")
        }
        return builder.toString().trim()
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
