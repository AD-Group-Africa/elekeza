package com.elekeza.backend.content

import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.learner.LessonProgress
import com.elekeza.backend.learner.LessonProgressRepository
import com.elekeza.backend.quiz.AiQuizParser
import com.elekeza.backend.quiz.Quiz
import com.elekeza.backend.quiz.QuizRepository
import com.elekeza.backend.testutil.ApiTestSupport
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional

@Transactional
class LessonEditTest : ApiTestSupport() {

    @Autowired lateinit var contents: ContentRepository
    @Autowired lateinit var quizzes: QuizRepository
    @Autowired lateinit var parser: AiQuizParser
    @Autowired lateinit var progress: LessonProgressRepository

    private lateinit var teacher: User
    private lateinit var lesson: Content
    private val password = "pass1234"
    private val school get() = userRepo.findByEmail("teacher@elekeza.app")!!.institutionId

    @BeforeEach
    fun setup() {
        teacher = createUser("edit-${System.nanoTime()}@test.local", password, "Edit Teacher", UserRole.TEACHER, school)
        lesson = contents.save(
            Content(
                userId = teacher.id, title = "Water", status = ContentStatus.READY, rawText = "Source text.",
                simplifiedText = """{"lesson":{"title":"Water","summary":"kept","sections":[{"heading":"A","body":"Wrong fact."}],"key_terms":[]},
                    "quiz":{"questions":[{"id":"q1","text":"Q?","options":[{"id":"a","text":"Yes"},{"id":"b","text":"No"}],"correct_id":"a","explanation":""}]}}"""
            )
        )
    }

    private val url get() = "/api/content/lessons/${lesson.id}/edit"
    private val edit = """{"title":"Water cycle","sections":[{"heading":"A","body":"Right fact."}],
        "keyTerms":[{"term":"Vapour","definition":"Water as a gas"}],
        "questions":[{"text":"Q?","options":["Yes","No"],"correct":1,"explanation":"Because."}]}"""

    @Test
    fun `the owner corrects text and answer key, and learners see it`() {
        val session = login(teacher.email, password)
        assertThat(get(url, session).body!!["lesson"]["questions"][0]["correct"].asInt()).isZero()

        assertThat(putJson(url, edit, session).status).isEqualTo(200)

        val saved = contents.findById(lesson.id).get()
        assertThat(LessonView.render(saved, objectMapper).toString()).contains("Right fact.", "Vapour").doesNotContain("Wrong fact.")
        assertThat(parser.parse(saved.simplifiedText)!!.single().correctOption).isEqualTo("B")
        assertThat(LessonView.isEdited(saved.simplifiedText, objectMapper)).isTrue()
        assertThat(saved.simplifiedText).describedAs("other stored fields survive").contains("kept")
        assertThat(saved.rawText).isEqualTo("Source text.")
    }

    @Test
    fun `quiz questions stay as they are once a learner has opened the quiz`() {
        quizzes.save(Quiz(contentId = lesson.id, userId = teacher.id))
        val out = putJson(url, edit, login(teacher.email, password))
        assertThat(out.body!!["quizLocked"].asBoolean()).isTrue()
        val saved = contents.findById(lesson.id).get()
        assertThat(parser.parse(saved.simplifiedText)!!.single().correctOption).isEqualTo("A")
        assertThat(saved.simplifiedText).contains("Right fact.")
    }

    private val reviewUrl get() = "/api/content/${lesson.id}/review"
    private fun learner() = createUser("rev-learner-${System.nanoTime()}@test.local", password, "Learner", UserRole.STUDENT, school)

    @Test
    fun `a lesson is assigned only after its teacher has checked it`() {
        val session = login(teacher.email, password)
        val learner = learner()
        val assign = """{"contentId":${lesson.id},"studentIds":[${learner.id}]}"""

        val early = postJson("/api/teacher/content/assign", assign, session)
        assertThat(early.status).isEqualTo(409)
        assertThat(get("/api/content/list", session).body!!.single()["reviewed"].asBoolean()).isFalse()

        val other = createUser("rev-other-${System.nanoTime()}@test.local", password, "Other", UserRole.TEACHER)
        assertThat(postJson(reviewUrl, "{}", login(other.email, password)).status).isEqualTo(403)
        assertThat(postJson(reviewUrl, "{}", login(learner.email, password)).status).isEqualTo(403)
        assertThat(contents.findById(lesson.id).get().reviewedAt).isNull()

        assertThat(postJson(reviewUrl, "{}", session).body!!["reviewed"].asBoolean()).isTrue()
        assertThat(contents.findById(lesson.id).get().reviewedBy).isEqualTo(teacher.id)
        assertThat(postJson("/api/teacher/content/assign", assign, session).body!!["assigned"].asInt()).isEqualTo(1)
    }

    @Test
    fun `a lesson without a quiz cannot be marked as checked or scored`() {
        val plain = contents.save(
            Content(userId = teacher.id, title = "Plain", status = ContentStatus.READY, rawText = "Plants need water.")
        )
        val refused = postJson("/api/content/${plain.id}/review", "{}", login(teacher.email, password))
        assertThat(refused.status).isEqualTo(409)
        assertThat(refused.bodyText).contains("no quiz")

        val learner = learner()
        progress.save(LessonProgress(user = learner, contentId = plain.id))
        val start = postJson("/api/quiz/${plain.id}/start", "{}", login(learner.email, password))
        assertThat(start.status).isEqualTo(409)
        assertThat(quizzes.findByContentIdIn(listOf(plain.id))).describedAs("no made-up quiz").isEmpty()
    }

    @Test
    fun `a teacher looking at a quiz does not fix its questions`() {
        assertThat(postJson("/api/quiz/${lesson.id}/start", "{}", login(teacher.email, password)).status).isEqualTo(403)
        assertThat(quizzes.findByContentIdIn(listOf(lesson.id))).isEmpty()
    }

    @Test
    fun `other teachers and learners are refused, and bad edits are explained`() {
        val n = System.nanoTime()
        val other = createUser("edit-other-$n@test.local", password, "Other", UserRole.TEACHER)
        val learner = createUser("edit-learner-$n@test.local", password, "Learner", UserRole.STUDENT)
        assertThat(putJson(url, edit, login(other.email, password)).status).isEqualTo(403)
        assertThat(get(url, login(learner.email, password)).status).describedAs("the answer key").isEqualTo(403)

        val blank = putJson(url, """{"title":"","sections":[{"heading":"","body":"x"}]}""", login(teacher.email, password))
        assertThat(blank.status).isEqualTo(400)
        assertThat(blank.bodyText).contains("needs a title")
    }
}
