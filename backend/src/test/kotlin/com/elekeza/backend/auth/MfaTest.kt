package com.elekeza.backend.auth

import com.elekeza.backend.testutil.ApiTestSupport
import com.elekeza.backend.testutil.HttpOutcome
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

@Transactional
class MfaTest : ApiTestSupport() {

    @Autowired lateinit var limiter: LoginRateLimiter
    private val password = "pass1234"

    private fun signIn(email: String, code: String? = null): HttpOutcome {
        limiter.clear()
        val codeField = code?.let { ""","code":"$it"""" }.orEmpty()
        return postJson("/api/auth/login", """{"email":"$email","password":"$password"$codeField}""", null)
    }

    /** Codes from different steps, because each code works only once. */
    private fun code(secret: String, stepOffset: Long = 0) = Totp.codeFor(secret, Totp.stepAt(Instant.now()) + stepOffset)

    @Test
    fun `codes match the RFC 6238 test vectors`() {
        val secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ" // "12345678901234567890"
        assertThat(Totp.codeFor(secret, Totp.stepAt(Instant.ofEpochSecond(59)))).isEqualTo("287082")
        assertThat(Totp.codeFor(secret, Totp.stepAt(Instant.ofEpochSecond(1111111109)))).isEqualTo("081804")
    }

    @Test
    fun `an admin turns it on, needs a code to sign in, and can use a recovery code once`() {
        val email = "mfa-${System.nanoTime()}@test.local"
        createUser(email, password, "Mfa Admin", UserRole.ADMIN)
        val session = login(email, password)
        val secret = postJson("/api/account/two-step/setup", """{"password":"$password"}""", session).body!!["secret"].asText()

        assertThat(signIn(email).status).describedAs("setup alone changes nothing").isEqualTo(200)

        val enabled = postJson("/api/account/two-step/enable", """{"code":"${code(secret, -1)}"}""", session)
        assertThat(enabled.status).isEqualTo(200)
        val recovery = enabled.body!!["recoveryCodes"][0].asText()

        val withoutCode = signIn(email)
        assertThat(withoutCode.status).isEqualTo(403)
        assertThat(withoutCode.body!!["code"].asText()).isEqualTo("MFA_REQUIRED")
        assertThat(withoutCode.result.response.getCookie("elekeza_access")).isNull()
        assertThat(signIn(email, "000").body!!["code"].asText()).isEqualTo("MFA_INVALID")

        val current = code(secret)
        assertThat(signIn(email, current).status).isEqualTo(200)
        assertThat(signIn(email, current).status).describedAs("a code works once").isEqualTo(403)
        assertThat(signIn(email, recovery).status).isEqualTo(200)
        assertThat(signIn(email, recovery).status).describedAs("a recovery code works once").isEqualTo(403)
    }

    @Test
    fun `only platform admins can set it up`() {
        val email = "mfa-teacher-${System.nanoTime()}@test.local"
        createUser(email, password, "Teacher", UserRole.TEACHER)
        val out = postJson("/api/account/two-step/setup", """{"password":"$password"}""", login(email, password))
        assertThat(out.status).isEqualTo(403)
    }
}
