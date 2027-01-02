package com.elekeza.backend.lessonsearch

import com.elekeza.backend.aiusage.AiErrorCategory
import com.elekeza.backend.aiusage.AiUsageContext
import com.elekeza.backend.auth.UserRepository
import com.elekeza.backend.common.ai.AiClient
import com.elekeza.backend.common.ai.AiClientException
import com.elekeza.backend.common.ai.RealAiClient
import com.elekeza.backend.content.ContentRepository
import com.elekeza.backend.content.LessonView
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Duration
import java.time.Instant

/**
 * Keeps the lesson index up to date in the background: new lessons, corrected
 * lessons, and every lesson after a model change. Saving a lesson never waits
 * for it. Does nothing until the AI service has an embedding key.
 */
@Component
class LessonIndexer(
    private val index: LessonIndex,
    private val contents: ContentRepository,
    private val users: UserRepository,
    private val objectMapper: ObjectMapper,
    @Autowired(required = false) private val aiClient: AiClient? = null,
) {
    companion object {
        const val MODULE = "LESSON_SEARCH"
        private const val LESSONS_PER_RUN = 10
        private val TIMEOUT = Duration.ofSeconds(20)
        private val PAUSE = Duration.ofMinutes(10)
        private val PROVIDER_IS_DOWN = setOf(
            AiErrorCategory.RATE_LIMIT, AiErrorCategory.TIMEOUT,
            AiErrorCategory.PROVIDER_ERROR, AiErrorCategory.UPSTREAM_UNAVAILABLE
        )
    }

    private val log = LoggerFactory.getLogger(javaClass)

    /** The embedding model in use, or null while lesson search by meaning is off. */
    val activeModel: String? get() = model
    @Volatile private var model: String? = null

    @Volatile private var checkAgainAt: Instant = Instant.EPOCH

    @Scheduled(initialDelay = 30_000, fixedDelay = 60_000)
    fun run() {
        val client = aiClient as? RealAiClient ?: return
        if (!index.ready) return
        refreshStatus(client)
        val current = model ?: return
        for (contentId in index.pending(current, LESSONS_PER_RUN)) {
            if (!indexOne(client, contentId, current)) return
        }
    }

    private fun refreshStatus(client: RealAiClient) {
        val now = Instant.now()
        if (now.isBefore(checkAgainAt)) return
        checkAgainAt = now.plus(PAUSE)
        val status = client.embedStatus()
        val usable = status != null && status.enabled && status.dimensions == LessonIndex.DIMENSIONS
        val found = if (usable) status!!.model else null
        if (found != model) log.info("Lesson search by meaning is {}", found?.let { "on ($it)" } ?: "off")
        model = found
    }

    /** False when the provider is failing, which ends this run and pauses the next ones. */
    private fun indexOne(client: RealAiClient, contentId: Long, model: String): Boolean {
        val version = index.versionOf(contentId) ?: return true
        val content = contents.findById(contentId).orElse(null) ?: return true
        val chunks = LessonChunker.chunks(LessonView.parseSimplified(content.simplifiedText, objectMapper), content.rawText)
        return try {
            val vectors = if (chunks.isEmpty()) emptyList() else {
                val school = users.findById(content.userId).orElse(null)?.institutionId
                val title = content.title.orEmpty()
                AiUsageContext.with(MODULE, content.userId, school) {
                    client.embed(chunks.map { "$title\n$it" }, TIMEOUT).vectors
                }
            }
            index.save(contentId, version, model, chunks, vectors)
            true
        } catch (e: AiClientException) {
            if (e.errorCategory in PROVIDER_IS_DOWN) {
                log.warn("Lesson indexing paused: {}", e.errorCategory)
                this.model = null // checked again after the pause; search falls back to words
                checkAgainAt = Instant.now().plus(PAUSE)
                return false
            }
            index.markFailed(contentId, version, model)
            true
        } catch (e: Exception) {
            // Often a lesson deleted meanwhile. One bad lesson must not stop the rest.
            log.warn("Could not index lesson {}: {}", contentId, e.javaClass.simpleName)
            runCatching { index.markFailed(contentId, version, model) }
            true
        }
    }
}
