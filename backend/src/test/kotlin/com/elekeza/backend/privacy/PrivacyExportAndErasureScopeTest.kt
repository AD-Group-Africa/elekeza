package com.elekeza.backend.privacy

import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.institution.Institution
import com.elekeza.backend.institution.InstitutionRepository
import com.elekeza.backend.learner.LessonProgress
import com.elekeza.backend.learner.LessonProgressRepository
import com.elekeza.backend.testutil.ApiTestSupport
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import java.time.LocalDateTime

/**
 * Data portability (`GET /api/privacy/export`) and the school scope of
 * administrative erasure (`POST /api/privacy/erasure` with a userId).
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PrivacyExportAndErasureScopeTest : ApiTestSupport() {

    @Autowired lateinit var institutionRepo: InstitutionRepository
    @Autowired lateinit var consentRepo: ConsentRepository
    @Autowired lateinit var lessonProgressRepo: LessonProgressRepository

    private lateinit var schoolA: Institution
    private lateinit var schoolB: Institution
    private lateinit var learnerA: User
    private lateinit var learnerB: User
    private lateinit var learnerToErase: User
    private lateinit var otherToErase: User
    private lateinit var platformAdmin: User

    private val adminAEmail = "export-scope-admin-a@test.local"
    private val adminBEmail = "export-scope-admin-b@test.local"
    private val platformAdminEmail = "export-scope-platform-admin@test.local"
    private val learnerAEmail = "export-scope-learner-a@test.local"
    private val learnerBEmail = "export-scope-learner-b@test.local"
    private val learnerEraseEmail = "export-scope-learner-erase@test.local"
    private val otherEraseEmail = "export-scope-other-erase@test.local"

    private val password = "pass123"

    @BeforeAll
    fun setup() {
        schoolA = institutionRepo.save(Institution(name = "Export Scope School A"))
        schoolB = institutionRepo.save(Institution(name = "Export Scope School B"))

        learnerA = createUser(learnerAEmail, password, "Scope Learner A", UserRole.STUDENT, schoolA.id)
        learnerB = createUser(learnerBEmail, password, "Scope Learner B", UserRole.STUDENT, schoolB.id)
        learnerToErase = createUser(learnerEraseEmail, password, "Erase Scope Learner", UserRole.STUDENT, schoolA.id)
        otherToErase = createUser(otherEraseEmail, password, "Other School Learner", UserRole.STUDENT, schoolB.id)

        createUser(adminAEmail, password, "Scope Admin A", UserRole.SCHOOL_ADMIN, schoolA.id)
        createUser(adminBEmail, password, "Scope Admin B", UserRole.SCHOOL_ADMIN, schoolB.id)
        platformAdmin = createUser(platformAdminEmail, password, "Scope Platform Admin", UserRole.ADMIN)

        consentRepo.save(
            ConsentRecord(
                userId = learnerA.id,
                consentType = ConsentType.GUARDIAN_DATA_PROCESSING,
                policyVersion = ConsentService.POLICY_VERSION,
                institutionId = schoolA.id
            )
        )
        lessonProgressRepo.save(
            LessonProgress(
                user = learnerA,
                contentId = 4242,
                quizScore = 80.0,
                completed = true,
                completedAt = LocalDateTime.now()
            )
        )
    }

    private fun jsonBody(email: String): String {
        val session = login(email, password)
        val res = get("/api/privacy/export", session)
        assertEquals(200, res.status, res.bodyText)
        assertEquals("attachment; filename=\"elekeza-data-export.json\"", res.result.response.getHeader("Content-Disposition"))
        assertEquals("no-store", res.result.response.getHeader("Cache-Control"))
        return res.bodyText
    }

    @Test
    fun `a learner exports their own persisted data and no secret fields`() {
        val body = jsonBody(learnerAEmail)
        val root = objectMapper.readTree(body)
        assertEquals(DataExportService.FORMAT_VERSION, root["formatVersion"].asText())
        assertEquals(learnerA.id, root["subject"]["id"].asLong())
        assertEquals(learnerAEmail, root["subject"]["email"].asText())
        assertTrue(root["consents"].isArray && root["consents"].size() >= 1, "consent history must be exported")
        assertTrue(root["lessonProgress"].any { it["contentId"].asLong() == 4242L }, "lesson progress must be exported")
        assertFalse(body.contains("\"password\""), "no password field may be exported")
    }

    @Test
    fun `a learner cannot export another account`() {
        val session = login(learnerAEmail, password)
        val res = get("/api/privacy/export?userId=${learnerB.id}", session)
        assertEquals(403, res.status)
    }

    @Test
    fun `a school admin exports only accounts in its own school`() {
        val session = login(adminAEmail, password)
        assertEquals(200, get("/api/privacy/export?userId=${learnerA.id}", session).status)
        assertEquals(403, get("/api/privacy/export?userId=${learnerB.id}", session).status)
        assertEquals(403, get("/api/privacy/export?userId=${platformAdmin.id}", session).status)
    }

    @Test
    fun `a platform admin can export any learner`() {
        val session = login(platformAdminEmail, password)
        val res = get("/api/privacy/export?userId=${learnerB.id}", session)
        assertEquals(200, res.status)
        assertEquals(learnerB.id, res.body!!["subject"]["id"].asLong())
    }

    @Test
    fun `a school admin erases a learner in its own school`() {
        val session = login(adminAEmail, password)
        val res = postJson("/api/privacy/erasure", """{"userId":${learnerToErase.id}}""", session)
        assertEquals(200, res.status, res.bodyText)
        assertFalse(res.body!!["alreadyErased"].asBoolean())
        val erased = userRepo.findById(learnerToErase.id).orElseThrow()
        assertTrue(erased.email.startsWith(AccountErasureService.ERASED_EMAIL_PREFIX))
        assertFalse(erased.active)
        assertEquals(AccountErasureService.ERASED_NAME, erased.name)
    }

    @Test
    fun `a school admin cannot erase a learner in another school`() {
        val session = login(adminAEmail, password)
        val res = postJson("/api/privacy/erasure", """{"userId":${otherToErase.id}}""", session)
        assertEquals(403, res.status)
        assertTrue(userRepo.findById(otherToErase.id).orElseThrow().active)
    }

    @Test
    fun `a school admin cannot erase a platform admin`() {
        val session = login(adminBEmail, password)
        val res = postJson("/api/privacy/erasure", """{"userId":${platformAdmin.id}}""", session)
        assertEquals(403, res.status)
    }

    @Test
    fun `a learner cannot erase another account`() {
        val session = login(learnerAEmail, password)
        val res = postJson("/api/privacy/erasure", """{"userId":${learnerB.id}}""", session)
        assertEquals(403, res.status)
    }
}
