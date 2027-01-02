package com.elekeza.backend.config

import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.common.AuditLogService
import com.elekeza.backend.testutil.ApiTestSupport
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.DefaultApplicationArguments
import org.springframework.transaction.annotation.Transactional

@Transactional
class PlatformAdminBootstrapTest : ApiTestSupport() {

    @Autowired lateinit var auditLogService: AuditLogService

    private val password = "a-long-initial-pass-1"

    private fun run(email: String, initialPassword: String) =
        PlatformAdminBootstrap(userRepo, passwordEncoder, auditLogService, email, initialPassword, "Platform Administrator")
            .run(DefaultApplicationArguments())

    /** The dev seed has an admin; the first production boot does not. Rolled back afterwards. */
    private fun removeSeededAdmins() {
        userRepo.findByRole(UserRole.ADMIN).forEach { it.active = false; userRepo.save(it) }
        userRepo.flush()
    }

    @Test
    fun `creates one admin who must change the initial password`() {
        removeSeededAdmins()
        val email = "first-admin-${System.nanoTime()}@example.com"
        run(" ${email.uppercase()} ", password)

        val admin = userRepo.findByEmail(email)!!
        assertThat(admin.role).isEqualTo(UserRole.ADMIN)
        assertThat(admin.institutionId).isNull()
        assertThat(admin.mustChangePassword).isTrue()
        assertThat(passwordEncoder.matches(password, admin.password)).isTrue()
    }

    @Test
    fun `does nothing when an active admin already exists`() {
        val email = "second-admin-${System.nanoTime()}@example.com"
        createUser("existing-${System.nanoTime()}@example.com", "adminpass1", "Existing", UserRole.ADMIN)
        run(email, password)
        assertThat(userRepo.findByEmail(email)).isNull()
    }

    @Test
    fun `never promotes an existing account`() {
        removeSeededAdmins()
        val email = "teacher-${System.nanoTime()}@example.com"
        createUser(email, "teacherpass1", "Teacher", UserRole.TEACHER, 1)
        assertThatThrownBy { run(email, password) }.isInstanceOf(IllegalStateException::class.java)
        assertThat(userRepo.findByEmail(email)!!.role).isEqualTo(UserRole.TEACHER)
    }

    @Test
    fun `starts normally when nothing is configured, and refuses a bad configuration`() {
        removeSeededAdmins()
        run("", "")
        assertThatThrownBy { run("admin@example.com", "short") }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessageNotContaining("admin@example.com")
        assertThat(PlatformAdminBootstrap.problems("not-an-email", "short")).hasSize(2)
    }
}
