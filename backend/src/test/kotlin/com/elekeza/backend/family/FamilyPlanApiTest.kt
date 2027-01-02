package com.elekeza.backend.family

import com.elekeza.backend.auth.UserRepository
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.billing.BillingInvoiceRepository
import com.elekeza.backend.billing.BillingSubscriptionRepository
import com.elekeza.backend.content.Content
import com.elekeza.backend.content.ContentRepository
import com.elekeza.backend.content.ContentStatus
import com.elekeza.backend.institution.GuardianLink
import com.elekeza.backend.institution.GuardianLinkRepository
import com.elekeza.backend.institution.Institution
import com.elekeza.backend.institution.InstitutionRepository
import com.elekeza.backend.privacy.LearnerConsentService
import com.elekeza.backend.privacy.LearnerConsentStatus
import com.elekeza.backend.testutil.ApiTestSupport
import com.fasterxml.jackson.databind.JsonNode
import jakarta.servlet.http.Cookie
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.context.TestPropertySource
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant

/** A parent signs up, adds a child, pays, and the child learns without a school. */
@Transactional
@TestPropertySource(properties = ["app.billing.family-enabled=true", "spring.datasource.url=jdbc:h2:mem:family;DB_CLOSE_DELAY=-1;MODE=PostgreSQL"])
class FamilyPlanApiTest : ApiTestSupport() {

    @Autowired lateinit var users: UserRepository
    @Autowired lateinit var contents: ContentRepository
    @Autowired lateinit var invoices: BillingInvoiceRepository
    @Autowired lateinit var subscriptions: BillingSubscriptionRepository
    @Autowired lateinit var institutions: InstitutionRepository
    @Autowired lateinit var links: GuardianLinkRepository
    @Autowired lateinit var consent: LearnerConsentService

    private val password = "pass1234"
    private val n = System.nanoTime()

    private fun newParent(tag: String): Cookie {
        val email = "parent-$tag-$n@test.local"
        val made = postJson(
            "/api/auth/register",
            """{"email":"$email","password":"$password","name":"Parent $tag","termsAccepted":true,"accountType":"GUARDIAN"}""", null,
        )
        assertThat(made.status).describedAs(made.bodyText).isEqualTo(201)
        assertThat(users.findByEmail(email)!!.role).isEqualTo(UserRole.GUARDIAN)
        return login(email, password)
    }

    private fun addChild(parent: Cookie, consent: Boolean = true) = postJson(
        "/api/family/children",
        """{"name":"Amani Otieno","password":"$password","supportNeed":"DYSLEXIA","consent":$consent}""", parent,
    )

    private fun libraryLesson(title: String): Long {
        val admin = createUser("team-$title-$n@test.local", password, "Team", UserRole.ADMIN)
        val id = contents.save(
            Content(userId = admin.id, title = title, status = ContentStatus.READY, rawText = "Text", simplifiedText = """{"text":"Text"}""", reviewedAt = java.time.LocalDateTime.now())
        ).id
        assertThat(putJson("/api/family/admin/library/$id", """{"included":true}""", login(admin.email, password)).status).isEqualTo(200)
        return id
    }

    private fun payAndConfirm(parent: Cookie, child: Long, period: String, amount: Int): JsonNode {
        val sent = postJson("/api/family/children/$child/pay", """{"phone":"254712345678","period":"$period"}""", parent)
        assertThat(sent.status).describedAs(sent.bodyText).isEqualTo(200)
        assertThat(sent.body!!["amount"].asInt()).isEqualTo(amount)
        val id = sent.body!!["id"].asLong()
        postJson(
            "/api/payments/callback",
            """{"Body":{"stkCallback":{"CheckoutRequestID":"${invoices.findById(id).get().checkoutRequestId}","ResultCode":0,
               "CallbackMetadata":{"Item":[{"Name":"Amount","Value":$amount},{"Name":"MpesaReceiptNumber","Value":"FAM$id"}]}}}}""",
            null, withCsrf = false,
        )
        return get("/api/family/payments/$id", parent).body!!
    }

    @Test
    fun `a parent adds a child, pays for a month, and the child picks a lesson`() {
        val lesson = libraryLesson("Seeds")
        val parent = newParent("a")
        assertThat(addChild(parent, consent = false).status).isEqualTo(400)
        val child = addChild(parent)
        assertThat(child.status).describedAs(child.bodyText).isEqualTo(200)
        val childId = child.body!!["id"].asLong()
        assertThat(consent.statusOf(childId)).isEqualTo(LearnerConsentStatus.GIVEN)

        val kid = login(child.body!!["signInName"].asText(), password)
        assertThat(postJson("/api/family/library/$lesson/start", "{}", kid).status).isEqualTo(402)
        assertThat(get("/api/content/lessons/$lesson", kid).status).isEqualTo(403)

        assertThat(payAndConfirm(parent, childId, "MONTH", 300)["progress"].asText()).isEqualTo("PAID")
        assertThat(postJson("/api/family/library/$lesson/start", "{}", kid).status).isEqualTo(200)
        assertThat(get("/api/content/lessons/$lesson", kid).status).isEqualTo(200)
        assertThat(get("/api/progress/lessons", kid).bodyText).contains("Seeds")
        // the parent sees the child like any other guardian
        assertThat(get("/api/guardian/wards", parent).bodyText).contains("Amani Otieno")
    }

    @Test
    fun `when the plan ends the child keeps opened lessons and cannot start new ones`() {
        val opened = libraryLesson("Opened")
        val fresh = libraryLesson("Fresh")
        val parent = newParent("b")
        val child = addChild(parent).body!!
        val childId = child["id"].asLong()
        payAndConfirm(parent, childId, "TERM", 1000)
        val kid = login(child["signInName"].asText(), password)
        postJson("/api/family/library/$opened/start", "{}", kid)

        val sub = subscriptions.findFirstByLearnerIdAndStatusNot(childId, "CANCELLED")!!
        sub.currentPeriodEnd = Instant.now().minus(Duration.ofDays(15))
        subscriptions.saveAndFlush(sub)

        assertThat(get("/api/content/lessons/$opened", kid).status).isEqualTo(200)
        assertThat(postJson("/api/family/library/$opened/start", "{}", kid).status).isEqualTo(200)
        assertThat(postJson("/api/family/library/$fresh/start", "{}", kid).status).isEqualTo(402)
    }

    @Test
    fun `parents cannot pay for or see another family's child, and school learners are already covered`() {
        val childId = addChild(newParent("c")).body!!["id"].asLong()
        val other = newParent("d")
        assertThat(postJson("/api/family/children/$childId/pay", """{"phone":"254712345678","period":"MONTH"}""", other).status).isEqualTo(404)
        assertThat(get("/api/family", other).body!!["children"].size()).isZero()

        val school = institutions.save(Institution(name = "Covered $n")).id
        val pupil = createUser("covered-$n@test.local", password, "Covered Pupil", UserRole.STUDENT, school)
        links.save(GuardianLink(guardianId = users.findByEmail("parent-d-$n@test.local")!!.id, learnerId = pupil.id))
        val mine = get("/api/family", other).body!!
        assertThat(mine["children"].size()).isZero()
        assertThat(mine["coveredBySchool"].map { it.asText() }).containsExactly("Covered Pupil")
        assertThat(postJson("/api/family/children/${pupil.id}/pay", """{"phone":"254712345678","period":"MONTH"}""", other).status).isEqualTo(404)
        assertThat(postJson("/api/family/library/1/start", "{}", login(pupil.email, password)).status).isEqualTo(403)
    }

    @Test
    fun `a parent changes their home child's support need, font and spacing, and nothing else`() {
        val parent = newParent("e")
        val child = addChild(parent).body!!
        val id = child["id"].asLong()
        val kid = login(child["signInName"].asText(), password)
        val need = { who: Cookie, body: String -> putJson("/api/family/children/$id/support-need", body, who).status }
        val settings = { who: Cookie, body: String -> putJson("/api/accessibility-profiles/$id", """{"settings":$body}""", who).status }
        val screen = { get("/api/accessibility-profiles/$id", kid).body!! }

        assertThat(screen()["supportStyle"].asText()).isEqualTo("clear_text")
        assertThat(need(parent, """{"sneType":"ADHD"}""")).isEqualTo(200)
        assertThat(screen()["supportStyle"].asText()).isEqualTo("quick_start")
        assertThat(need(parent, """{"sneType":"SOMETHING"}""")).isEqualTo(400)
        assertThat(need(parent, "{}")).isEqualTo(400)
        assertThat(settings(parent, """{"readableFont":true,"textSpacing":"wider"}""")).isEqualTo(200)
        assertThat(screen()["settings"]["textSpacing"].asText()).isEqualTo("wider")
        assertThat(settings(parent, """{"rewards":false}""")).isEqualTo(403)

        // The child keeps control of the screen, but not of the recorded need.
        assertThat(settings(kid, """{"readableFont":false}""")).isEqualTo(200)
        assertThat(need(kid, """{"sneType":"NONE"}""")).isEqualTo(403)

        val detail = get("/api/guardian/wards/$id", parent).body!!
        assertThat(detail["sneType"].asText()).isEqualTo("ADHD")
        assertThat(detail["learnsAtHome"].asBoolean()).isTrue()

        val stranger = newParent("f")
        val teacher = createUser("t-home-$n@test.local", password, "T", UserRole.TEACHER, institutions.save(Institution(name = "Near $n")).id)
        assertThat(need(stranger, """{"sneType":"NONE"}""")).isEqualTo(404)
        assertThat(settings(stranger, """{"readableFont":true}""")).isEqualTo(403)
        val staff = login(teacher.email, password)
        assertThat(settings(staff, """{"readableFont":true}""")).isEqualTo(403)
        assertThat(putJson("/api/teacher/student/$id/support-need", """{"sneType":"NONE"}""", staff).status).isEqualTo(403)

        links.saveAndFlush(links.findByLearnerId(id).single().copy(revokedAt = Instant.now()))
        assertThat(need(parent, """{"sneType":"NONE"}""")).isEqualTo(404)
        assertThat(settings(parent, """{"readableFont":true}""")).isEqualTo(403)
    }

    @Test
    fun `when a parent records no support need, the child cannot choose one in setup`() {
        val parent = newParent("g")
        val child = addChild(parent).body!!
        putJson("/api/family/children/${child["id"].asLong()}/support-need", """{"sneType":"NONE"}""", parent)
        val kid = login(child["signInName"].asText(), password)
        postJson("/api/onboarding/profile", """{"preferredLanguage":"en","ageGroup":"CHILD","cognitiveProfiles":["autism"]}""", kid)
        val screen = get("/api/accessibility-profiles/${child["id"].asLong()}", kid).body!!
        assertThat(screen["supportStyle"].asText()).isEqualTo("standard")
        assertThat(screen["mayChooseSupport"].asBoolean()).isFalse()
    }

    @Test
    fun `a parent cannot change a school learner's support need`() {
        val parent = newParent("h")
        val school = institutions.save(Institution(name = "School H $n")).id
        val pupil = createUser("pupil-h-$n@test.local", password, "Pupil", UserRole.STUDENT, school)
        links.save(GuardianLink(guardianId = users.findByEmail("parent-h-$n@test.local")!!.id, learnerId = pupil.id))
        assertThat(putJson("/api/family/children/${pupil.id}/support-need", """{"sneType":"ADHD"}""", parent).status).isEqualTo(404)
        assertThat(get("/api/guardian/wards/${pupil.id}", parent).body!!["learnsAtHome"].asBoolean()).isFalse()
    }

    @Test
    fun `a school's lesson can never be put in the home library`() {
        val school = institutions.save(Institution(name = "Owner $n")).id
        val teacher = createUser("owner-$n@test.local", password, "Owner", UserRole.TEACHER, school)
        val lesson = contents.save(Content(userId = teacher.id, title = "Theirs", status = ContentStatus.READY)).id
        val admin = createUser("team-$n@test.local", password, "Team", UserRole.ADMIN)
        assertThat(putJson("/api/family/admin/library/$lesson", """{"included":true}""", login(admin.email, password)).status).isEqualTo(404)
    }

    @Test
    fun `a lesson nobody has checked cannot be put in the home library`() {
        val admin = createUser("team-check-$n@test.local", password, "Team", UserRole.ADMIN)
        val lesson = contents.save(
            Content(
                userId = admin.id, title = "Unchecked $n", status = ContentStatus.READY,
                simplifiedText = """{"lesson":{"title":"T","sections":[{"heading":"A","body":"Text"}],"key_terms":[]},"quiz":{"questions":[
                    {"id":"q1","text":"Q?","options":[{"id":"a","text":"Yes"},{"id":"b","text":"No"}],"correct_id":"a","explanation":""}]}}""",
            )
        ).id
        val session = login(admin.email, password)
        val add = { putJson("/api/family/admin/library/$lesson", """{"included":true}""", session).status }

        assertThat(add()).isEqualTo(409)
        assertThat(postJson("/api/content/$lesson/review", "{}", session).status).isEqualTo(200)
        assertThat(add()).isEqualTo(200)
    }

    @Test
    fun `nobody becomes staff from the public form`() {
        for (role in listOf("ADMIN", "TEACHER", "SCHOOL_ADMIN")) {
            val email = "x-${role.lowercase()}-$n@test.local"
            postJson("/api/auth/register", """{"email":"$email","password":"$password","name":"X","termsAccepted":true,"accountType":"$role"}""", null)
            assertThat(users.findByEmail(email)!!.role).isEqualTo(UserRole.STUDENT)
        }
    }
}
