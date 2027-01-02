package com.elekeza.backend.lessonsearch

import com.elekeza.backend.aiusage.AiUsageContext
import com.elekeza.backend.auth.LoginRateLimiter
import com.elekeza.backend.auth.User
import com.elekeza.backend.common.ai.AiClient
import com.elekeza.backend.common.ai.RealAiClient
import com.elekeza.backend.content.ContentAccessGuard
import com.elekeza.backend.content.ContentRepository
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.stereotype.Service
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.time.Duration

/**
 * Finds lessons by meaning, for the tutor and for the search box. Any problem
 * leads to a simpler answer (word search, or no related lessons), never an error.
 */
@Service
class LessonSearchService(
    private val index: LessonIndex,
    private val indexer: LessonIndexer,
    private val contents: ContentRepository,
    private val accessGuard: ContentAccessGuard,
    /** Passages less similar than this are ignored. Tune it on real lessons. */
    @Value("\${app.lesson-search.min-similarity:0.45}") private val minSimilarity: Double,
    @Autowired(required = false) private val aiClient: AiClient? = null,
) {
    data class Result(val lessonId: Long, val title: String, val snippet: String)
    data class Results(val results: List<Result>, val byMeaning: Boolean)

    companion object {
        /** The AI service looks for this heading (ai-elewa/endpoints/tutor.py). */
        const val RELATED_HEADING = "RELATED LESSONS"
        const val MIN_QUERY = 3
        const val MAX_QUERY = 200
        private const val MAX_RESULTS = 10
        private const val MAX_RELATED = 3
        private const val CANDIDATES = 40
        private const val SNIPPET_CHARS = 200
        private val QUERY_TIMEOUT = Duration.ofSeconds(4)
        private val CONTACTS = Regex("[\\w.+-]+@[\\w-]+\\.[\\w.-]+|\\+?\\d[\\d\\s-]{7,}\\d")

        /** Learners sometimes type contact details. They must not go to the embedding provider. */
        fun withoutContacts(text: String): String = text.replace(CONTACTS, " ").trim()

        /** Best passage per lesson, best first. */
        fun bestPerLesson(passages: List<Passage>, minSimilarity: Double): List<Passage> =
            passages.filter { it.score >= minSimilarity }.sortedByDescending { it.score }.distinctBy { it.lessonId }
    }

    private val log = LoggerFactory.getLogger(javaClass)
    private val meaningLimiter = LoginRateLimiter(maxAttempts = 20, windowSeconds = 60)

    /**
     * Text to add after the open lesson, or "" when nothing is close enough.
     * Compares stored embeddings only, so it costs nothing and sends nothing out.
     */
    fun relatedForTutor(user: User, contentId: Long): String = runCatching {
        if (indexer.activeModel == null) return ""
        val model = index.modelOf(contentId) ?: return ""
        val found = bestPerLesson(index.relatedTo(user, contentId, model, CANDIDATES), minSimilarity)
            .filter { mayOpen(user, it.lessonId) }
            .take(MAX_RELATED)
        if (found.isEmpty()) return ""
        found.joinToString("\n\n", prefix = "\n\n$RELATED_HEADING (use only if they help with the lesson above, and say which lesson it is from)\n") {
            "[${it.title}]\n${it.text}"
        }
    }.getOrElse {
        log.warn("Related lessons skipped: {}", it.javaClass.simpleName)
        ""
    }

    fun search(user: User, rawQuery: String): Results {
        val query = rawQuery.trim()
        if (query.length !in MIN_QUERY..MAX_QUERY) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Type between $MIN_QUERY and $MAX_QUERY letters")
        }
        val byMeaning = searchByMeaning(user, query)
        val passages = byMeaning.orEmpty().ifEmpty { index.wordSearch(user, query, CANDIDATES) }
        return Results(
            results = passages.filter { mayOpen(user, it.lessonId) }.take(MAX_RESULTS)
                .map { Result(it.lessonId, it.title, it.text.take(SNIPPET_CHARS)) },
            byMeaning = !byMeaning.isNullOrEmpty(),
        )
    }

    /** Null when it is off, over the limit or failing. */
    private fun searchByMeaning(user: User, query: String): List<Passage>? {
        val client = aiClient as? RealAiClient ?: return null
        val model = indexer.activeModel ?: return null
        val safeQuery = withoutContacts(query)
        if (safeQuery.length < MIN_QUERY || !meaningLimiter.tryAcquire("search:${user.id}")) return null
        return runCatching {
            val vector = AiUsageContext.with(LessonIndexer.MODULE, user.id, user.institutionId) {
                client.embed(listOf(safeQuery), QUERY_TIMEOUT).vectors.single()
            }
            bestPerLesson(index.search(user, model, vector, CANDIDATES), minSimilarity)
        }.onFailure { log.warn("Search by meaning failed, using words: {}", it.javaClass.simpleName) }.getOrNull()
    }

    /** The app's own access rule has the last word, even though the SQL already applied it. */
    private fun mayOpen(user: User, contentId: Long): Boolean {
        val content = contents.findById(contentId).orElse(null) ?: return false
        return runCatching { accessGuard.requireAccess(user, content) }.isSuccess
    }
}

@RestController
@RequestMapping("/api/content/search")
class LessonSearchController(private val service: LessonSearchService) {
    @GetMapping
    fun search(@RequestParam q: String, @AuthenticationPrincipal user: User): ResponseEntity<LessonSearchService.Results> =
        ResponseEntity.ok(service.search(user, q))
}
