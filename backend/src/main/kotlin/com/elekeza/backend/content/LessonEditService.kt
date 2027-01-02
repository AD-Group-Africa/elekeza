package com.elekeza.backend.content

import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.common.AuditLogService
import com.elekeza.backend.quiz.AiQuizParser
import com.elekeza.backend.quiz.QuizRepository
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException
import java.time.LocalDateTime

data class EditableSection(val heading: String = "", val body: String = "")
data class EditableTerm(val term: String = "", val definition: String = "")

/** [correct] is the position in [options], from 0. */
data class EditableQuestion(
    val text: String = "",
    val options: List<String> = emptyList(),
    val correct: Int = 0,
    val explanation: String = "",
)

data class LessonEdit(
    val title: String = "",
    val sections: List<EditableSection> = emptyList(),
    val keyTerms: List<EditableTerm> = emptyList(),
    val questions: List<EditableQuestion> = emptyList(),
)

data class EditableLesson(val id: Long, val lesson: LessonEdit, val quizLocked: Boolean, val reviewed: Boolean)

/**
 * Lets a teacher correct a lesson the AI wrote: the text, the key terms and the
 * quiz with its answer key. Learners see the corrected version straight away,
 * including in the tutor and in adapted versions. The original source text is
 * kept untouched in `raw_text`.
 *
 * Quiz questions can change only until the first learner starts the quiz; after
 * that they are the record of what learners were marked on.
 */
@Service
class LessonEditService(
    private val contentRepository: ContentRepository,
    private val quizRepository: QuizRepository,
    private val quizParser: AiQuizParser,
    private val objectMapper: ObjectMapper,
    private val auditLogService: AuditLogService,
) {
    companion object {
        const val MAX_TITLE = 255
        const val MAX_SECTIONS = 50
        const val MAX_SECTION_CHARS = 20_000
        const val MAX_TERMS = 100
        const val MAX_QUESTIONS = 20
        private val LETTERS = listOf("a", "b", "c", "d")

        /** The first problem with an edit in words for the teacher, or null. */
        fun problem(edit: LessonEdit): String? = when {
            edit.title.isBlank() -> "The lesson needs a title"
            edit.title.trim().length > MAX_TITLE -> "The title is too long"
            edit.sections.isEmpty() -> "The lesson needs at least one section"
            edit.sections.size > MAX_SECTIONS -> "A lesson can have at most $MAX_SECTIONS sections"
            edit.sections.any { it.body.isBlank() } -> "Every section needs some text"
            edit.sections.any { it.body.length + it.heading.length > MAX_SECTION_CHARS } -> "One section is too long. Split it into two"
            edit.keyTerms.size > MAX_TERMS -> "A lesson can have at most $MAX_TERMS key words"
            edit.keyTerms.any { it.term.isBlank() || it.definition.isBlank() } -> "Every key word needs a meaning"
            edit.questions.size > MAX_QUESTIONS -> "A quiz can have at most $MAX_QUESTIONS questions"
            edit.questions.any { it.text.isBlank() } -> "Every question needs some text"
            edit.questions.any { q -> q.options.size !in 2..LETTERS.size || q.options.any { it.isBlank() } } ->
                "Every question needs 2 to ${LETTERS.size} answers, with none left empty"
            edit.questions.any { it.correct !in it.options.indices } -> "Choose the correct answer for every question"
            else -> null
        }
    }

    fun load(user: User, contentId: Long): EditableLesson = view(requireEditable(user, contentId))

    @Transactional
    fun save(user: User, contentId: Long, edit: LessonEdit): EditableLesson {
        val content = requireEditable(user, contentId)
        problem(edit)?.let { throw ResponseStatusException(HttpStatus.BAD_REQUEST, it) }

        val document = documentOf(content)
        val quizLocked = isQuizLocked(contentId)
        // An existing quiz may be corrected but not emptied: a lesson is finished by taking its quiz.
        val hadQuestions = quizParser.parse(content.simplifiedText).orEmpty().isNotEmpty()
        if (hadQuestions && !quizLocked && edit.questions.isEmpty()) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Keep at least one quiz question")
        }
        val lesson = document.get("lesson") as? ObjectNode ?: document.putObject("lesson")
        lesson.put("title", edit.title.trim())
        lesson.set<ObjectNode>("sections", objectMapper.valueToTree(edit.sections.map {
            mapOf("heading" to it.heading.trim(), "body" to it.body.trim())
        }))
        lesson.set<ObjectNode>("key_terms", objectMapper.valueToTree(edit.keyTerms.map {
            mapOf("term" to it.term.trim(), "definition" to it.definition.trim())
        }))
        if (edit.questions.isNotEmpty() && !quizLocked) {
            document.set<ObjectNode>("quiz", objectMapper.valueToTree(mapOf("questions" to edit.questions.mapIndexed(::storedQuestion))))
        }
        document.put(LessonView.EDITED_AT, LocalDateTime.now().toString())

        val saved = contentRepository.save(
            content.withSimplified(
                newSimplifiedText = objectMapper.writeValueAsString(document),
                newTitle = edit.title.trim(),
                newStatus = ContentStatus.READY,
            )
        )
        auditLogService.log(action = "LESSON_EDITED", category = "CONTENT", userId = user.id, detail = "contentId=$contentId")
        return view(saved)
    }

    /** The teacher confirms the lesson and its answers are right. Only then can it be assigned. */
    @Transactional
    fun review(user: User, contentId: Long): EditableLesson {
        val content = requireEditable(user, contentId)
        val current = view(content)
        if (current.lesson.sections.none { it.body.isNotBlank() }) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "This lesson has no text yet. Add some before you mark it as checked")
        }
        if (current.lesson.questions.isEmpty() && !current.quizLocked) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "This lesson has no quiz yet. Add at least one question before you mark it as checked")
        }
        val saved = contentRepository.save(content.copy(reviewedAt = LocalDateTime.now(), reviewedBy = user.id))
        auditLogService.log(action = "LESSON_REVIEWED", category = "CONTENT", userId = user.id, detail = "contentId=$contentId")
        return view(saved)
    }

    private fun storedQuestion(index: Int, q: EditableQuestion): Map<String, Any> = mapOf(
        "id" to "q${index + 1}",
        "text" to q.text.trim(),
        "options" to q.options.mapIndexed { i, text -> mapOf("id" to LETTERS[i], "text" to text.trim()) },
        "correct_id" to LETTERS[q.correct],
        "explanation" to q.explanation.trim(),
    )

    private fun view(content: Content): EditableLesson {
        val rendered = LessonView.parseSimplified(content.simplifiedText, objectMapper)
        val sections = rendered.sections.map { EditableSection(it.heading, it.body) }
            .ifEmpty { listOf(EditableSection(body = content.rawText.orEmpty())) }
        val questions = quizParser.parse(content.simplifiedText).orEmpty().map { q ->
            val options = listOf(q.optionA, q.optionB, q.optionC, q.optionD)
            val filled = options.withIndex().filter { it.value.isNotBlank() }
            EditableQuestion(
                text = q.question,
                options = filled.map { it.value },
                correct = filled.indexOfFirst { LETTERS[it.index].equals(q.correctOption, ignoreCase = true) }.coerceAtLeast(0),
                explanation = q.explanation.orEmpty(),
            )
        }
        return EditableLesson(
            id = content.id,
            lesson = LessonEdit(
                title = rendered.title.ifBlank { content.title.orEmpty() },
                sections = sections,
                keyTerms = rendered.keyTerms.map { (term, definition) -> EditableTerm(term, definition) },
                questions = questions,
            ),
            quizLocked = isQuizLocked(content.id),
            reviewed = content.reviewedAt != null,
        )
    }

    /** The stored document in its current shape: `{"lesson": {...}, "quiz": {...}}`. */
    private fun documentOf(content: Content): ObjectNode {
        val stored = content.simplifiedText?.let { runCatching { objectMapper.readTree(it) }.getOrNull() } as? ObjectNode
            ?: return objectMapper.createObjectNode()
        if (stored.get("lesson") is ObjectNode) return stored
        // Older lessons keep their fields at the top level. The edit replaces those.
        return objectMapper.createObjectNode().also { new -> stored.get("quiz")?.let { new.set<ObjectNode>("quiz", it) } }
    }

    private fun isQuizLocked(contentId: Long): Boolean = quizRepository.findFirstByContentIdOrderByIdAsc(contentId) != null

    private fun requireEditable(user: User, contentId: Long): Content {
        val content = contentRepository.findById(contentId)
            .orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "Lesson not found") }
        if (user.role != UserRole.ADMIN && content.userId != user.id) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You can only edit lessons you created")
        }
        if (content.status == ContentStatus.UPLOADING || content.status == ContentStatus.PROCESSING) {
            // The pipeline would overwrite the edit when it finishes.
            throw ResponseStatusException(HttpStatus.CONFLICT, "This lesson is still being prepared. Try again in a minute")
        }
        return content
    }
}

@RestController
@RequestMapping("/api/content/lessons/{id}/edit")
@PreAuthorize("hasAnyRole('TEACHER', 'SCHOOL_ADMIN', 'ADMIN')")
class LessonEditController(private val lessonEditService: LessonEditService) {

    @GetMapping
    fun load(@PathVariable id: Long, @AuthenticationPrincipal user: User): ResponseEntity<EditableLesson> =
        ResponseEntity.ok(lessonEditService.load(user, id))

    @PutMapping
    fun save(
        @PathVariable id: Long,
        @RequestBody edit: LessonEdit,
        @AuthenticationPrincipal user: User,
    ): ResponseEntity<EditableLesson> = ResponseEntity.ok(lessonEditService.save(user, id, edit))
}

@RestController
@RequestMapping("/api/content/{id}/review")
@PreAuthorize("hasAnyRole('TEACHER', 'SCHOOL_ADMIN', 'ADMIN')")
class LessonReviewController(private val lessonEditService: LessonEditService) {

    @PostMapping
    fun review(@PathVariable id: Long, @AuthenticationPrincipal user: User): ResponseEntity<EditableLesson> =
        ResponseEntity.ok(lessonEditService.review(user, id))
}
