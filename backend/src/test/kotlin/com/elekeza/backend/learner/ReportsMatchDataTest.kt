package com.elekeza.backend.learner

import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.institution.GuardianLink
import com.elekeza.backend.institution.GuardianLinkRepository
import com.elekeza.backend.institution.Institution
import com.elekeza.backend.institution.InstitutionRepository
import com.elekeza.backend.testutil.ApiTestSupport
import com.fasterxml.jackson.databind.JsonNode
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

/** Every report about a learner must show the numbers that are stored, and the same ones everywhere. */
@Transactional
class ReportsMatchDataTest : ApiTestSupport() {

    @Autowired lateinit var progress: LessonProgressRepository
    @Autowired lateinit var institutions: InstitutionRepository
    @Autowired lateinit var links: GuardianLinkRepository

    private val password = "pass1234"
    private val n = System.nanoTime()
    private var school = 0L
    private lateinit var teacher: User
    private lateinit var head: User
    private lateinit var guardian: User
    private lateinit var learner: User

    @BeforeEach
    fun setup() {
        school = institutions.save(Institution(name = "Report School $n")).id
        teacher = createUser("rep-teacher-$n@test.local", password, "Report Teacher", UserRole.TEACHER, school)
        head = createUser("rep-head-$n@test.local", password, "Report Head", UserRole.SCHOOL_ADMIN, school)
        guardian = createUser("rep-guardian-$n@test.local", password, "Report Guardian", UserRole.GUARDIAN)
        learner = createUser("rep-learner-$n@test.local", password, "Report Learner", UserRole.STUDENT, school)
        links.save(GuardianLink(guardianId = guardian.id, learnerId = learner.id, relationship = "PARENT"))
    }

    private fun lesson(id: Long, score: Double?, finished: LocalDateTime?, given: LocalDateTime) {
        progress.save(
            LessonProgress(
                user = learner, contentId = id, quizScore = score, completed = finished != null,
                completedAt = finished, createdAt = given
            )
        )
    }

    private fun read(user: User, url: String): JsonNode {
        val out = get(url, login(user.email, password))
        assertThat(out.status).describedAs("$url ${out.bodyText}").isEqualTo(200)
        assertThat(out.bodyText).describedAs(url).doesNotContain("NaN")
        return out.body!!
    }

    private fun JsonNode.row(field: String, id: Long) = first { it[field].asText() == id.toString() }

    /** place -> (finished, average) */
    private fun everyReport(): Map<String, Pair<Int, Double>> {
        val own = read(learner, "/api/progress/dashboard")
        val classList = read(teacher, "/api/teacher/student/progress").row("studentId", learner.id)
        val one = read(teacher, "/api/teacher/student/${learner.id}/progress")
        val report = read(guardian, "/api/guardian/reports").row("id", learner.id)
        val ward = read(guardian, "/api/guardian/wards").row("id", learner.id)
        val wardProgress = read(guardian, "/api/guardian/wards/${learner.id}/progress")
        val digest = read(guardian, "/api/guardian/wards/${learner.id}/digest")["learning"]
        val schoolRow = read(head, "/api/institutions/$school/students").first { it.toString().contains(learner.email) }
        return mapOf(
            "learner" to (own["completedLessons"].asInt() to own["averageScore"].asDouble()),
            "class list" to (classList["completedLessons"].asInt() to classList["averageScore"].asDouble()),
            "teacher, one learner" to (one["completedLessons"].asInt() to one["averageScore"].asDouble()),
            "guardian report" to (report["lessonsCompleted"].asInt() to report["averageScore"].asDouble()),
            "guardian home" to (ward["lessonsCompleted"].asInt() to ward["averageScore"].asDouble()),
            "guardian progress" to (wardProgress["completedLessons"].asInt() to wardProgress["averageScore"].asDouble()),
            "guardian digest" to (digest["lessonsCompleted"].asInt() to digest["averageScore"].asDouble()),
            "school list" to (schoolRow["lessonsCompleted"].asInt() to schoolRow["averageScore"].asDouble()),
        )
    }

    @Test
    fun `the learner, teacher, guardian and school all see the stored numbers`() {
        val day = LocalDateTime.of(2026, 11, 2, 9, 0)
        lesson(9001, 50.0, day, day.minusDays(3))
        lesson(9002, 100.0, day.plusDays(1), day.minusDays(2))
        lesson(9003, 60.0, day.plusDays(2), day.minusDays(1))
        lesson(9004, null, null, day.plusDays(5))

        assertThat(everyReport().values).allMatch { it == (3 to 70.0) }

        val report = read(guardian, "/api/guardian/reports").row("id", learner.id)
        assertThat(report["lessonsPending"].asInt()).isEqualTo(1)
        // the last lesson finished, not the newest one given and not today
        assertThat(report["date"].asText()).isEqualTo("2026-11-04")
    }

    @Test
    fun `finished lessons without a score give zero, not a broken number`() {
        val day = LocalDateTime.of(2026, 11, 2, 9, 0)
        lesson(9001, null, day, day)

        assertThat(everyReport().values).allMatch { it == (1 to 0.0) }
    }

    @Test
    fun `a learner who has finished nothing has no last lesson date`() {
        lesson(9001, null, null, LocalDateTime.of(2026, 11, 2, 9, 0))

        assertThat(read(guardian, "/api/guardian/reports").row("id", learner.id)["date"].asText()).isEmpty()
        assertThat(everyReport().values).allMatch { it == (0 to 0.0) }
    }

    @Test
    fun `recent quizzes are the latest ones`() {
        val start = LocalDateTime.of(2026, 11, 1, 9, 0)
        for (i in 1..7) lesson(9000L + i, i * 10.0, start.plusDays(i.toLong()), start.plusDays(i.toLong()))

        val digest = read(guardian, "/api/guardian/wards/${learner.id}/digest")["learning"]["recentQuizzes"]
        assertThat(digest.map { it["score"].asDouble() }).containsExactly(70.0, 60.0, 50.0)
        val home = read(guardian, "/api/guardian/wards").row("id", learner.id)["recentQuizzes"]
        assertThat(home.map { it["score"].asDouble() }).containsExactly(70.0, 60.0, 50.0, 40.0, 30.0)
    }
}
