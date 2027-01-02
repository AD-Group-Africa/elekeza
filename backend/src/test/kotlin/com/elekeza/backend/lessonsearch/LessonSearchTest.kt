package com.elekeza.backend.lessonsearch

import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.content.Content
import com.elekeza.backend.content.ContentRepository
import com.elekeza.backend.content.ContentStatus
import com.elekeza.backend.content.LessonContent
import com.elekeza.backend.content.LessonView
import com.elekeza.backend.content.SectionView
import com.elekeza.backend.institution.Institution
import com.elekeza.backend.institution.InstitutionRepository
import com.elekeza.backend.learner.LessonProgress
import com.elekeza.backend.learner.LessonProgressRepository
import com.elekeza.backend.testutil.ApiTestSupport
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional

/** The tests run on H2, so these cover the word search that every database has, and the text rules. */
@Transactional
class LessonSearchTest : ApiTestSupport() {

    @Autowired lateinit var contents: ContentRepository
    @Autowired lateinit var institutions: InstitutionRepository
    @Autowired lateinit var progress: LessonProgressRepository

    private val password = "pass1234"
    private val n = System.nanoTime()

    private fun person(name: String, role: UserRole, school: Long) = createUser("ls-$name-$n@test.local", password, name, role, school)
    private fun lesson(owner: User, title: String) =
        contents.saveAndFlush(Content(userId = owner.id, title = title, status = ContentStatus.READY, rawText = "About zebramoja$n."))
    private fun found(user: User, query: String = "zebramoja$n") =
        get("/api/content/search?q=$query", login(user.email, password)).body!!["results"].map { it["lessonId"].asLong() }

    @Test
    fun `everyone finds only lessons they may open`() {
        val schoolA = institutions.save(Institution(name = "Search A $n")).id
        val schoolB = institutions.save(Institution(name = "Search B $n")).id
        val teacher = person("teacher", UserRole.TEACHER, schoolA)
        val colleague = person("colleague", UserRole.TEACHER, schoolA)
        val outsider = person("outsider", UserRole.TEACHER, schoolB)
        val learner = person("learner", UserRole.STUDENT, schoolA)
        val assigned = lesson(teacher, "Assigned")
        val other = lesson(teacher, "Not assigned")
        progress.saveAndFlush(LessonProgress(user = learner, contentId = assigned.id))

        assertThat(found(teacher)).containsExactlyInAnyOrder(assigned.id, other.id)
        assertThat(found(colleague)).containsExactlyInAnyOrder(assigned.id, other.id)
        assertThat(found(learner)).containsExactly(assigned.id)
        assertThat(found(outsider)).isEmpty()
    }

    @Test
    fun `too short a query is explained`() {
        val teacher = person("short", UserRole.TEACHER, institutions.save(Institution(name = "Search C $n")).id)
        assertThat(get("/api/content/search?q=ab", login(teacher.email, password)).status).isEqualTo(400)
    }

    @Test
    fun `the quiz and its answers never reach the index`() {
        val stored = """{"lesson":{"title":"T","sections":[{"heading":"Rain","body":"Rain falls."}],"key_terms":[]},
            "quiz":{"questions":[{"id":"q1","text":"SECRET","options":[],"correct_id":"a"}]}}"""
        val chunks = LessonChunker.chunks(LessonView.parseSimplified(stored, objectMapper), "source")
        assertThat(chunks).containsExactly("Rain\nRain falls.")
    }

    @Test
    fun `long lessons are cut into bounded passages`() {
        val long = LessonContent(sections = listOf(SectionView("H", "One two three. ".repeat(500)), SectionView("", "a".repeat(5_000))))
        assertThat(LessonChunker.chunks(long, null)).allMatch { it.length <= LessonChunker.MAX_CHARS }.hasSizeGreaterThan(8)
    }

    @Test
    fun `contact details are removed before a query leaves the app`() {
        assertThat(LessonSearchService.withoutContacts("rain +254 712 345 678 me@example.com in 2026"))
            .contains("rain", "2026").doesNotContain("712", "@")
    }
}
