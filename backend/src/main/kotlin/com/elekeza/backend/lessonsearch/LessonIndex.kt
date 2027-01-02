package com.elekeza.backend.lessonsearch

import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRole
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import javax.sql.DataSource

/** A passage found by search. [score] is cosine similarity: 1 means the same meaning. */
data class Passage(val lessonId: Long, val title: String, val text: String, val score: Double)

/**
 * Lesson passages with their embeddings, in PostgreSQL with the pgvector extension.
 *
 * The tables are created here at startup, not by Flyway, on purpose: a database
 * without pgvector must still start, and a migration that was skipped could not
 * run later. They hold only copies, so dropping them loses nothing; the indexer
 * fills them again. Without pgvector [ready] is false and nothing here runs.
 */
@Component
class LessonIndex(private val dataSource: DataSource) {

    companion object {
        /** Must match EMBEDDING_DIMENSIONS in ai-elewa/config.py. */
        const val DIMENSIONS = 1024
        const val RETRY_FAILED_AFTER_HOURS = 6
        private const val SEARCH_TIMEOUT_SECONDS = 2

        val SCHEMA = listOf(
            """CREATE TABLE IF NOT EXISTS lesson_index (
                content_id      BIGINT PRIMARY KEY REFERENCES content(id) ON DELETE CASCADE,
                content_version TEXT         NOT NULL,
                model           VARCHAR(120) NOT NULL,
                failed          BOOLEAN      NOT NULL DEFAULT FALSE,
                indexed_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
            )""",
            """CREATE TABLE IF NOT EXISTS lesson_chunks (
                id         BIGSERIAL PRIMARY KEY,
                content_id BIGINT NOT NULL REFERENCES lesson_index(content_id) ON DELETE CASCADE,
                position   INT    NOT NULL,
                body       TEXT   NOT NULL,
                embedding  vector($DIMENSIONS) NOT NULL
            )""",
            "CREATE INDEX IF NOT EXISTS idx_lesson_chunks_content ON lesson_chunks(content_id)",
        )

        /** New and changed lessons, lessons indexed with another model, and old failures. */
        const val PENDING = """
            SELECT c.id FROM content c LEFT JOIN lesson_index i ON i.content_id = c.id
            WHERE c.status = 'READY' AND (
                i.content_id IS NULL OR i.content_version <> CAST(c.updated_at AS TEXT) OR i.model <> ?
                OR (i.failed AND i.indexed_at < now() - INTERVAL '$RETRY_FAILED_AFTER_HOURS hours'))
            ORDER BY random() LIMIT ?"""

        /** Only passages of the current text: a corrected lesson is not found until it is indexed again. */
        private const val CURRENT_PASSAGES = """
            FROM lesson_chunks k
            JOIN lesson_index i ON i.content_id = k.content_id AND NOT i.failed AND i.model = ?
            JOIN content c ON c.id = k.content_id AND c.status = 'READY' AND i.content_version = CAST(c.updated_at AS TEXT)"""

        fun relatedSql(access: String) = """
            WITH q AS (SELECT avg(embedding) AS v FROM lesson_chunks WHERE content_id = ?)
            SELECT c.id, c.title, k.body, 1 - (k.embedding <=> q.v) AS score
            $CURRENT_PASSAGES CROSS JOIN q
            WHERE c.id <> ? AND q.v IS NOT NULL AND ($access)
            ORDER BY k.embedding <=> q.v LIMIT ?"""

        fun searchSql(access: String) = """
            SELECT c.id, c.title, k.body, 1 - (k.embedding <=> CAST(? AS vector)) AS score
            $CURRENT_PASSAGES
            WHERE ($access)
            ORDER BY k.embedding <=> CAST(? AS vector) LIMIT ?"""

        fun wordSql(access: String) = """
            SELECT c.id, c.title FROM content c
            WHERE c.status = 'READY' AND ($access)
              AND (LOWER(c.title) LIKE ? ESCAPE '!' OR LOWER(c.raw_text) LIKE ? ESCAPE '!')
            ORDER BY c.id DESC LIMIT ?"""

        /**
         * The rules of ContentAccessGuard as SQL, so that a lesson the user may not
         * open never leaves the database. LessonSearchService checks again with the guard.
         */
        fun accessRule(user: User): Pair<String, List<Any>> {
            if (user.role == UserRole.ADMIN) return "TRUE" to emptyList()
            val own = "c.user_id = ? OR EXISTS (SELECT 1 FROM lesson_progress p WHERE p.content_id = c.id AND p.user_id = ?)"
            val school = user.institutionId
            if (user.role in setOf(UserRole.TEACHER, UserRole.SCHOOL_ADMIN) && school != null) {
                return "$own OR EXISTS (SELECT 1 FROM users o WHERE o.id = c.user_id AND o.institution_id = ?)" to
                    listOf(user.id, user.id, school)
            }
            return own to listOf(user.id, user.id)
        }

        fun vectorText(vector: List<Double>): String = vector.joinToString(",", "[", "]")
    }

    private val log = LoggerFactory.getLogger(javaClass)
    private val jdbc = JdbcTemplate(dataSource)
    private val searchJdbc = JdbcTemplate(dataSource).apply { queryTimeout = SEARCH_TIMEOUT_SECONDS }

    /** Checked once per start. */
    val ready: Boolean by lazy {
        runCatching { createSchema() }
            .onFailure { log.warn("Lesson search by meaning is off: {}", it.message) }
            .getOrDefault(false)
    }

    private fun createSchema(): Boolean {
        val database = dataSource.connection.use { it.metaData.databaseProductName }
        if (database != "PostgreSQL") return false
        val known = jdbc.queryForObject("SELECT count(*) FROM pg_available_extensions WHERE name = 'vector'", Int::class.java) ?: 0
        if (known == 0) {
            log.warn("Lesson search by meaning is off: this PostgreSQL has no pgvector extension")
            return false
        }
        jdbc.execute("CREATE EXTENSION IF NOT EXISTS vector")
        SCHEMA.forEach { jdbc.execute(it) }
        return true
    }

    fun pending(model: String, limit: Int): List<Long> = jdbc.queryForList(PENDING, Long::class.java, model, limit)

    /** Read this BEFORE the lesson text, so an edit made in between is indexed again. */
    fun versionOf(contentId: Long): String? =
        jdbc.queryForList("SELECT CAST(updated_at AS TEXT) FROM content WHERE id = ?", String::class.java, contentId).firstOrNull()

    /** Replaces everything stored for a lesson. */
    @Transactional
    fun save(contentId: Long, version: String, model: String, chunks: List<String>, vectors: List<List<Double>>) {
        writeRow(contentId, version, model, failed = false)
        chunks.zip(vectors).forEachIndexed { position, (body, vector) ->
            jdbc.update(
                "INSERT INTO lesson_chunks (content_id, position, body, embedding) VALUES (?, ?, ?, CAST(? AS vector))",
                contentId, position, body, vectorText(vector)
            )
        }
    }

    @Transactional
    fun markFailed(contentId: Long, version: String, model: String) = writeRow(contentId, version, model, failed = true)

    private fun writeRow(contentId: Long, version: String, model: String, failed: Boolean) {
        jdbc.update("DELETE FROM lesson_index WHERE content_id = ?", contentId)
        jdbc.update(
            "INSERT INTO lesson_index (content_id, content_version, model, failed) VALUES (?, ?, ?, ?)",
            contentId, version, model, failed
        )
    }

    /** The model of the stored passages for this lesson, or null when it is not indexed. */
    fun modelOf(contentId: Long): String? = searchJdbc.queryForList(
        "SELECT model FROM lesson_index WHERE content_id = ? AND NOT failed", String::class.java, contentId
    ).firstOrNull()

    /** Passages of OTHER lessons this user may open that are closest to the given lesson. Makes no AI call. */
    fun relatedTo(user: User, contentId: Long, model: String, limit: Int): List<Passage> {
        val (access, args) = accessRule(user)
        return passages(relatedSql(access), listOf<Any>(contentId, model, contentId) + args + limit)
    }

    fun search(user: User, model: String, vector: List<Double>, limit: Int): List<Passage> {
        val (access, args) = accessRule(user)
        val text = vectorText(vector)
        return passages(searchSql(access), listOf<Any>(text, model) + args + listOf(text, limit))
    }

    /** Plain word search on titles and source text. Works on any database, without AI. */
    fun wordSearch(user: User, words: String, limit: Int): List<Passage> {
        val (access, args) = accessRule(user)
        val pattern = "%" + words.lowercase().replace(Regex("[!%_]")) { "!" + it.value } + "%"
        return searchJdbc.query(
            wordSql(access),
            { rs, _ -> Passage(rs.getLong(1), rs.getString(2).orEmpty(), "", 0.0) },
            *(args + listOf(pattern, pattern, limit)).toTypedArray()
        )
    }

    private fun passages(sql: String, args: List<Any>): List<Passage> = searchJdbc.query(
        sql,
        { rs, _ -> Passage(rs.getLong(1), rs.getString(2).orEmpty(), rs.getString(3), rs.getDouble(4)) },
        *args.toTypedArray()
    )
}
