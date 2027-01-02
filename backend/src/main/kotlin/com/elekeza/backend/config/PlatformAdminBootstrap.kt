package com.elekeza.backend.config

import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRepository
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.common.AuditLogService
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component

/**
 * Creates the first platform ADMIN from the environment.
 *
 * New schools wait for platform approval in production, and no API can create a
 * platform ADMIN (deliberately), so a fresh production database would otherwise
 * have nobody able to approve the first school.
 *
 *  - Runs only when PLATFORM_ADMIN_EMAIL / PLATFORM_ADMIN_INITIAL_PASSWORD are set.
 *  - Does nothing once an active platform ADMIN exists: it can never reset or
 *    replace one, so leaving the variables set is not a back door.
 *  - Never promotes an existing account.
 *  - The admin must choose a new password at first sign-in.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
class PlatformAdminBootstrap(
    private val userRepository: UserRepository,
    private val passwordEncoder: PasswordEncoder,
    private val auditLogService: AuditLogService,
    @Value("\${app.platform-admin.email:}") private val email: String,
    @Value("\${app.platform-admin.initial-password:}") private val initialPassword: String,
    @Value("\${app.platform-admin.name:Platform Administrator}") private val name: String,
) : ApplicationRunner {

    private val log = LoggerFactory.getLogger(PlatformAdminBootstrap::class.java)

    override fun run(args: ApplicationArguments) {
        val configured = email.isNotBlank() || initialPassword.isNotBlank()

        if (userRepository.existsByRoleAndActiveTrue(UserRole.ADMIN)) {
            if (configured) {
                log.warn("A platform admin already exists; PLATFORM_ADMIN_* is ignored. Remove these variables from the host.")
            }
            return
        }
        if (!configured) {
            log.warn(
                "No platform admin exists, so new schools cannot be approved. " +
                    "Set PLATFORM_ADMIN_EMAIL and PLATFORM_ADMIN_INITIAL_PASSWORD and restart to create one."
            )
            return
        }

        val problems = problems(email, initialPassword)
        check(problems.isEmpty()) { "Cannot create the first platform admin: ${problems.joinToString("; ")}" }

        val emailClean = email.trim().lowercase()
        check(!userRepository.existsByEmail(emailClean)) {
            "Cannot create the first platform admin: PLATFORM_ADMIN_EMAIL already belongs to another account"
        }

        val admin = userRepository.save(
            User(
                email = emailClean,
                name = name.trim().ifEmpty { "Platform Administrator" },
                password = passwordEncoder.encode(initialPassword),
                role = UserRole.ADMIN,
                mustChangePassword = true,
            )
        )
        auditLogService.log(
            action = "PLATFORM_ADMIN_BOOTSTRAPPED",
            category = "ADMIN",
            userId = admin.id,
            detail = "source=environment",
        )
        log.info("First platform admin created (user {}). Sign in, choose a new password, then remove PLATFORM_ADMIN_*.", admin.id)
    }

    companion object {
        const val MIN_INITIAL_PASSWORD_LENGTH = 14
        private val EMAIL_PATTERN = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

        /** Pure validation. Messages never contain the values themselves. */
        fun problems(email: String, initialPassword: String): List<String> = buildList {
            if (!EMAIL_PATTERN.matches(email.trim())) add("PLATFORM_ADMIN_EMAIL must be a valid email address")
            if (initialPassword.length < MIN_INITIAL_PASSWORD_LENGTH) {
                add("PLATFORM_ADMIN_INITIAL_PASSWORD must be at least $MIN_INITIAL_PASSWORD_LENGTH characters")
            }
        }
    }
}
