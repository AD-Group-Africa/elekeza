package com.elekeza.backend.auth

import com.elekeza.backend.testutil.ApiTestSupport
import com.elekeza.backend.testutil.HttpOutcome
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

/**
 * Temporary passwords end to end over HTTP: who can issue one, what the holder
 * can do before replacing it, and that it really stops working.
 */
@Transactional
class TemporaryPasswordTest : ApiTestSupport() {

    @Autowired lateinit var resetTokens: PasswordResetTokenRepository

    private fun unique(prefix: String) = "$prefix-${System.nanoTime()}@example.com"

    private fun tryLogin(email: String, password: String): HttpOutcome = HttpOutcome(
        mockMvc.perform(
            MockMvcRequestBuilders.post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"$email","password":"$password"}""")
        ).andReturn()
    )

    private fun schoolAdminSession(institutionId: Long = 1) = unique("tp-admin").let {
        createUser(it, "adminpass1", "School Admin", UserRole.SCHOOL_ADMIN, institutionId)
        login(it, "adminpass1")
    }

    private fun issue(session: jakarta.servlet.http.Cookie, userId: Long, institutionId: Long = 1) =
        postForm("/api/institutions/$institutionId/staff/$userId/temporary-password", session)

    @Test
    fun `learner gets a new password, must replace it, then works normally`() {
        val email = "amina.test${System.nanoTime()}.s1@elekeza.school"
        val learner = createUser(email, "forgotten1", "Amina Demo", UserRole.STUDENT, 1)

        val issued = issue(schoolAdminSession(), learner.id)
        assertThat(issued.status).isEqualTo(200)
        val temp = issued.body!!["tempPassword"].asText()

        assertThat(tryLogin(email, "forgotten1").status).isEqualTo(401)
        val signedIn = tryLogin(email, temp)
        assertThat(signedIn.status).isEqualTo(200)
        assertThat(signedIn.body!!["mustChangePassword"].asBoolean()).isTrue()

        // Nothing but the auth endpoints works, even when called directly.
        val session = login(email, temp)
        val blocked = get("/api/privacy/consent", session)
        assertThat(blocked.status).isEqualTo(403)
        assertThat(blocked.bodyText).contains("PASSWORD_CHANGE_REQUIRED")
        assertThat(get("/api/auth/me", session).status).isEqualTo(200)

        val changed = postJson(
            "/api/auth/change-password",
            """{"currentPassword":"$temp","newPassword":"myownpass1"}""",
            session
        )
        assertThat(changed.status).isEqualTo(200)
        assertThat(changed.body!!["mustChangePassword"].asBoolean()).isFalse()

        assertThat(tryLogin(email, temp).status).isEqualTo(401)
        assertThat(get("/api/privacy/consent", login(email, "myownpass1")).status).isEqualTo(200)
    }

    @Test
    fun `an expired temporary password is refused only after it matches`() {
        val email = unique("tp-expired")
        val user = createUser(email, "temporary1", "Expired", UserRole.TEACHER, 1)
        user.mustChangePassword = true
        user.tempPasswordExpiresAt = Instant.now().minusSeconds(60)
        userRepo.saveAndFlush(user)

        assertThat(tryLogin(email, "temporary1").status).isEqualTo(403)
        assertThat(tryLogin(email, "wrongpass1").status).isEqualTo(401)
    }

    @Test
    fun `change password rejects a wrong, weak or unchanged password`() {
        val email = unique("tp-change")
        createUser(email, "original11", "Changer", UserRole.TEACHER, 1)
        val session = login(email, "original11")
        fun change(current: String, new: String) =
            postJson("/api/auth/change-password", """{"currentPassword":"$current","newPassword":"$new"}""", session).status

        assertThat(change("notmypass1", "replacement1")).isEqualTo(400)
        assertThat(change("original11", "short1")).isEqualTo(400)
        assertThat(change("original11", "original11")).isEqualTo(400)
        assertThat(postJson("/api/auth/change-password", """{"currentPassword":"a","newPassword":"b"}""", null).status)
            .isEqualTo(401)
        assertThat(tryLogin(email, "original11").status).isEqualTo(200)
    }

    @Test
    fun `issuing is limited to the school, and never to other school admins`() {
        val session = schoolAdminSession()
        val elsewhere = createUser(unique("tp-other"), "password11", "Other School", UserRole.STUDENT, 2)
        val peer = createUser(unique("tp-peer"), "password11", "Peer Admin", UserRole.SCHOOL_ADMIN, 1)
        val teacherEmail = unique("tp-teacher")
        val teacher = createUser(teacherEmail, "password11", "Teacher", UserRole.TEACHER, 1)

        assertThat(issue(session, elsewhere.id).status).isEqualTo(404)
        assertThat(issue(session, elsewhere.id, institutionId = 2).status).isEqualTo(403)
        assertThat(issue(session, peer.id).status).isEqualTo(403)
        assertThat(issue(login(teacherEmail, "password11"), teacher.id).status).isEqualTo(403)
    }

    @Test
    fun `staff reset sends a real link, and generated addresses are never mailed`() {
        val session = schoolAdminSession()
        val teacher = createUser(unique("tp-reset"), "password11", "Teacher", UserRole.TEACHER, 1)
        assertThat(postForm("/api/institutions/1/staff/${teacher.id}/password-reset", session).status).isEqualTo(200)
        assertThat(resetTokens.findAll().filter { it.userId == teacher.id }).hasSize(1)

        val guardianEmail = "guardian_demo_${System.nanoTime()}@placeholder.elekeza.app"
        val guardian = createUser(guardianEmail, "password11", "Guardian", UserRole.GUARDIAN, 1)
        assertThat(postForm("/api/institutions/1/staff/${guardian.id}/password-reset", session).status).isEqualTo(409)
        // The public form answers the same as always but issues nothing.
        assertThat(postJson("/api/auth/forgot-password", """{"email":"$guardianEmail"}""", null).status).isEqualTo(200)
        assertThat(resetTokens.findAll().filter { it.userId == guardian.id }).isEmpty()
    }

    @Test
    fun `imported learners and guardians start with temporary passwords`() {
        val name = "Zed" + ('a'..'z').shuffled().take(10).joinToString("")
        val csv = "firstName,lastName,grade,sneType,guardianEmail,guardianPhone,guardianName,guardianRelationship\n" +
            "$name,Demo,Grade 4,NONE,,+254700000099,Guardian Demo,PARENT\n"
        val out = multipartPost(
            "/api/institutions/1/students/import",
            MockMultipartFile("file", "learners.csv", "text/csv", csv.toByteArray()),
            schoolAdminSession()
        )
        assertThat(out.status).isEqualTo(200)
        val emails = listOf("studentCredentials", "guardianCredentials").map { out.body!![it][0]["email"].asText() }
        emails.forEach {
            val user = userRepo.findByEmail(it)!!
            assertThat(user.mustChangePassword).isTrue()
            assertThat(user.tempPasswordExpiresAt).isAfter(Instant.now())
            assertThat(GeneratedEmailAddresses.isGenerated(it)).isTrue()
        }
    }

    @Test
    fun `generated passwords are readable and do not repeat`() {
        val made = (1..500).map { TemporaryPasswordService.generate() }
        assertThat(made).allMatch { it.matches(Regex("^[a-hjkmnp-z2-9]{4}(-[a-hjkmnp-z2-9]{4}){2}$")) }
        assertThat(made.toSet()).hasSize(500)
    }
}
