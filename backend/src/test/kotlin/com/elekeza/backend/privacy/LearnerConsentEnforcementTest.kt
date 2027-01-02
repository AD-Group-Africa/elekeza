package com.elekeza.backend.privacy

import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.institution.GuardianLink
import com.elekeza.backend.institution.GuardianLinkRepository
import com.elekeza.backend.institution.Institution
import com.elekeza.backend.institution.InstitutionRepository
import com.elekeza.backend.notification.NotificationRepository
import com.elekeza.backend.testutil.ApiTestSupport
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.context.TestPropertySource
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

/** Consent enforcement, switched on as it is in production. */
@Transactional
@TestPropertySource(properties = ["app.privacy.learner-consent-required=true"])
class LearnerConsentEnforcementTest : ApiTestSupport() {

    @Autowired lateinit var links: GuardianLinkRepository
    @Autowired lateinit var institutions: InstitutionRepository
    @Autowired lateinit var notifications: NotificationRepository

    private lateinit var school: Institution
    private lateinit var learner: User
    private lateinit var mother: User
    private lateinit var father: User
    private lateinit var admin: User
    private val password = "pass1234"

    @BeforeEach
    fun setup() {
        val n = System.nanoTime()
        school = institutions.save(Institution(name = "Consent School $n"))
        learner = createUser("ce-learner-$n@test.local", password, "Consent Learner", UserRole.STUDENT, school.id)
        mother = createUser("ce-mother-$n@test.local", password, "Mother Demo", UserRole.GUARDIAN, school.id)
        father = createUser("ce-father-$n@test.local", password, "Father Demo", UserRole.GUARDIAN, school.id)
        admin = createUser("ce-admin-$n@test.local", password, "Admin Demo", UserRole.SCHOOL_ADMIN, school.id)
        links.save(GuardianLink(guardianId = mother.id, learnerId = learner.id))
        links.save(GuardianLink(guardianId = father.id, learnerId = learner.id))
    }

    private fun learnerStatus(path: String = "/api/assignments/learner/mine") = get(path, login(learner.email, password))
    private fun blocked() = learnerStatus().let { it.status == 403 && it.bodyText.contains("GUARDIAN_CONSENT_REQUIRED") }

    private fun agree(guardian: User) = postJson(
        "/api/privacy/consent",
        """{"type":"LEARNER_DATA_PROCESSING","subjectUserId":${learner.id}}""",
        login(guardian.email, password)
    )

    private fun paper(guardianId: Long, given: Boolean, reference: String = "File A, form 14", actor: User = admin, schoolId: Long = school.id) =
        postJson(
            "/api/institutions/$schoolId/learner-consents/${learner.id}",
            """{"guardianId":$guardianId,"given":$given,"reference":"$reference"}""",
            login(actor.email, password)
        )

    @Test
    fun `a learner is blocked until a guardian agrees, and again when they withdraw`() {
        assertThat(blocked()).isTrue()
        val me = learnerStatus("/api/auth/me")
        assertThat(me.status).isEqualTo(200)
        assertThat(me.body!!["guardianConsentRequired"].asBoolean()).isTrue()

        val consentId = agree(mother).body!!["id"].asLong()
        assertThat(blocked()).isFalse()

        postJson("/api/privacy/consent/$consentId/withdraw", "{}", login(mother.email, password))
        assertThat(blocked()).isTrue()
    }

    @Test
    fun `the learner agreeing for themselves does not count`() {
        val own = postJson("/api/privacy/consent", """{"type":"LEARNER_DATA_PROCESSING"}""", login(learner.email, password))
        assertThat(own.status).isEqualTo(201)
        assertThat(blocked()).isTrue()
    }

    @Test
    fun `one guardian's withdrawal outweighs the other's agreement`() {
        agree(mother)
        val fathers = agree(father).body!!["id"].asLong()
        postJson("/api/privacy/consent/$fathers/withdraw", "{}", login(father.email, password))
        assertThat(blocked()).isTrue()
        agree(father)
        assertThat(blocked()).isFalse()
    }

    @Test
    fun `consent stops counting when the guardian link is revoked`() {
        agree(mother)
        links.findByLearnerId(learner.id).filter { it.guardianId == mother.id }
            .forEach { links.save(it.copy(revokedAt = Instant.now().minusSeconds(5))) }
        links.flush()
        assertThat(blocked()).isTrue()
    }

    @Test
    fun `the school records a paper form and the guardian is told and can withdraw it`() {
        assertThat(paper(mother.id, given = true).body!!["status"].asText()).isEqualTo("GIVEN")
        assertThat(blocked()).isFalse()
        assertThat(notifications.findByUserIdOrderByCreatedAtDesc(mother.id).map { it.type }).contains("CONSENT_UPDATED")

        val session = login(mother.email, password)
        val record = get("/api/privacy/consent", session).body!!.first()
        assertThat(record["source"].asText()).isEqualTo("SCHOOL_PAPER")
        assertThat(postJson("/api/privacy/consent/${record["id"].asLong()}/withdraw", "{}", session).status).isEqualTo(200)
        assertThat(blocked()).isTrue()
    }

    @Test
    fun `paper consent needs a linked guardian, a reference and this school's admin`() {
        val stranger = createUser("ce-x-${System.nanoTime()}@test.local", password, "Stranger", UserRole.GUARDIAN, school.id)
        val teacher = createUser("ce-t-${System.nanoTime()}@test.local", password, "Teacher", UserRole.TEACHER, school.id)
        val other = institutions.save(Institution(name = "Other ${System.nanoTime()}"))
        val otherAdmin = createUser("ce-o-${System.nanoTime()}@test.local", password, "Other", UserRole.SCHOOL_ADMIN, other.id)

        assertThat(paper(stranger.id, given = true).status).isEqualTo(400)
        assertThat(paper(mother.id, given = true, reference = " ").status).isEqualTo(400)
        assertThat(paper(mother.id, given = true, actor = teacher).status).isEqualTo(403)
        assertThat(paper(mother.id, given = true, actor = otherAdmin).status).isEqualTo(403)
        assertThat(paper(mother.id, given = true, actor = otherAdmin, schoolId = other.id).status).isEqualTo(404)
        assertThat(blocked()).isTrue()
    }

    @Test
    fun `the school sees who is waiting, and staff are not blocked`() {
        val list = get("/api/institutions/${school.id}/learner-consents", login(admin.email, password))
        assertThat(list.status).isEqualTo(200)
        val row = list.body!!.single()
        assertThat(row["status"].asText()).isEqualTo("MISSING")
        assertThat(row["guardians"].map { it["name"].asText() }).containsExactlyInAnyOrder("Mother Demo", "Father Demo")
    }
}
