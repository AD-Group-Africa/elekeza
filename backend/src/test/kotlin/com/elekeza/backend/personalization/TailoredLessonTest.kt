package com.elekeza.backend.personalization

import com.elekeza.backend.auth.SneType
import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.common.ai.AiSection
import com.elekeza.backend.common.ai.LessonJSON
import com.elekeza.backend.common.ai.SimplifyTextRequest
import com.elekeza.backend.content.Content
import com.elekeza.backend.content.ContentRepository
import com.elekeza.backend.content.ContentStatus
import com.elekeza.backend.learner.LearnerProfile
import com.elekeza.backend.learner.LearnerProfileRepository
import com.elekeza.backend.testutil.ApiTestSupport
import com.elekeza.backend.testutil.FakeAiClient
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional

/** The lesson a learner reads is written for their support need and the version they picked. */
@Transactional
class TailoredLessonTest : ApiTestSupport() {

    @Autowired lateinit var contents: ContentRepository
    @Autowired lateinit var versions: ContentAdaptationRepository
    @Autowired lateinit var events: AdaptationEventRepository
    @Autowired lateinit var personalization: PersonalizationService
    @Autowired lateinit var profiles: LearnerProfileRepository

    private val ai = FakeAiClient(write = ::faithful)
    private lateinit var service: ContentAdaptationService
    private lateinit var learner: User
    private lateinit var lesson: Content

    private fun faithful(request: SimplifyTextRequest) = LessonJSON(
        title = "Plants",
        sections = listOf(AiSection(heading = "${request.presentation}", body = "Plants need water. ${request.learnerContext.cognitiveProfiles}")),
    )

    @BeforeEach
    fun setUp() {
        service = ContentAdaptationService(contents, versions, events, personalization, profiles, ai, "real", objectMapper)
        learner = createUser("tailored-${System.nanoTime()}@test.local", "pass1234", "Learner", UserRole.STUDENT)
        need(SneType.DYSLEXIA)
        lesson = contents.save(Content(
            userId = learner.id, title = "Plants", status = ContentStatus.READY, rawText = "Unchecked upload about plants.",
            simplifiedText = """{"lesson":{"title":"Plants","sections":[{"heading":"Water","body":"Plants need water to grow."}],"key_terms":[]}}""",
        ))
    }

    private fun need(type: SneType) {
        val current = profiles.findByUserId(learner.id)
        profiles.saveAndFlush(current?.copy(sneType = type) ?: LearnerProfile(user = learner, sneType = type))
    }

    private fun open(code: String) = service.getVariant(learner, lesson, code)

    @Test
    fun `each version is asked for separately, from the checked lesson and for this learner`() {
        listOf("clearer", "step_by_step", "detailed").forEach { assertThat(open(it)["source"]).isEqualTo("AI") }

        assertThat(ai.requests.map { it.presentation }).containsExactly("clearer", "step_by_step", "detailed")
        assertThat(ai.requests).allSatisfy {
            assertThat(it.learnerContext.cognitiveProfiles).containsExactly("dyslexia")
            assertThat(it.rawText).contains("Plants need water to grow.").doesNotContain("Unchecked upload")
        }
        assertThat(service.isTailored(learner)).isTrue()
    }

    @Test
    fun `a version is written once, and again when the support need or the lesson changes`() {
        open("clearer")
        assertThat(open("clearer")["source"]).isEqualTo("CACHE")
        assertThat(ai.requests).hasSize(1)

        need(SneType.AUTISM)
        assertThat(open("clearer")["text"] as String).contains("autism")
        assertThat(ai.requests).hasSize(2)

        lesson = contents.save(lesson.withSimplified(lesson.simplifiedText!!.replace("to grow", "every day")))
        open("clearer")
        assertThat(ai.requests).hasSize(3)
        assertThat(versions.countByLearnerId(learner.id)).isEqualTo(1)
    }

    @Test
    fun `when the AI fails or changes the facts, the lesson's own words are shown and the AI is tried again`() {
        ai.write = { throw IllegalStateException("down") }
        val failed = open("clearer")
        assertThat(failed["source"]).isEqualTo("LOCAL")
        assertThat(failed["aiWritten"]).isEqualTo(false)
        assertThat(failed["text"] as String).contains("Plants need water to grow.")

        ai.write = { LessonJSON(sections = listOf(AiSection("Water", "Plants need 7 buckets of water to grow."))) }
        assertThat(open("clearer")["source"]).isEqualTo("LOCAL")

        ai.write = ::faithful
        assertThat(open("clearer")["source"]).isEqualTo("AI")
    }

    @Test
    fun `spaced out is a layout of the learner's own version`() {
        val spaced = open("spaced")
        assertThat(ai.requests.map { it.presentation }).containsExactly("clearer")
        assertThat(spaced["text"] as String).contains("dyslexia")

        need(SneType.NONE)
        assertThat(service.isTailored(learner)).isFalse()
        assertThat(open("spaced")["text"] as String).contains("Plants need water to grow.")
        assertThat(ai.requests).describedAs("no AI call for a layout").hasSize(1)
    }
}
