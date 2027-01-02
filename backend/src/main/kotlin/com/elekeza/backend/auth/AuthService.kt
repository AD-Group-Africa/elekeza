package com.elekeza.backend.auth

import com.elekeza.backend.auth.dto.LoginRequest
import com.elekeza.backend.auth.dto.RegisterRequest
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import com.elekeza.backend.common.EmailProvider
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Base64

@Service
@Transactional
class AuthService(
    private val userRepository: UserRepository,
    private val passwordEncoder: PasswordEncoder,
    private val emailProvider: EmailProvider,
    private val passwordResetTokenRepository: PasswordResetTokenRepository,
    private val institutionRepository: com.elekeza.backend.institution.InstitutionRepository,
) {
    private val log = LoggerFactory.getLogger(AuthService::class.java)

    fun register(req: RegisterRequest, role: UserRole = UserRole.STUDENT): User {
        val emailClean = req.email.lowercase().trim()
        if (!EMAIL_PATTERN.matches(emailClean)) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid email address is required")
        }
        val password = req.password
        if (password.length < MIN_PASSWORD_LENGTH) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be at least $MIN_PASSWORD_LENGTH characters")
        }
        if (!password.any { it.isLetter() } || !password.any { it.isDigit() }) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must contain at least one letter and one number")
        }
        if (req.name.isBlank()) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Name is required")
        }
        if (!req.termsAccepted) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Terms must be accepted")
        }
        if (userRepository.existsByEmail(emailClean)) {
            // Generic message — do not reveal account existence beyond the
            // conflict itself, which is inherent to open self-registration.
            throw ResponseStatusException(HttpStatus.CONFLICT, "Email already registered")
        }
        val user = User(
            email = emailClean,
            name = req.name.trim(),
            password = passwordEncoder.encode(password),
            role = role,
            gender = req.gender,
            phone = req.phone
        )
        return userRepository.save(user)
    }

    fun login(req: LoginRequest): User {
        val emailClean = req.email.lowercase().trim()
        val user = userRepository.findByEmail(emailClean)
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password")
        if (!passwordEncoder.matches(req.password, user.password)) {
            throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password")
        }
        if (!user.active) {
            // Deactivated by the school. Deliberately the SAME message as a
            // wrong password so account status is not revealed to strangers.
            throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password")
        }
        // Checked only after the password matched, so it reveals nothing to strangers.
        val expiresAt = user.tempPasswordExpiresAt
        if (user.mustChangePassword && expiresAt != null && expiresAt.isBefore(Instant.now())) {
            throw ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "This temporary password has expired. Ask your school for a new one."
            )
        }
        // Platform-admin school lifecycle: pending/suspended schools cannot
        // sign in with a school admin account until approved/reactivated.
        val institutionId = user.institutionId
        if (user.role == UserRole.SCHOOL_ADMIN && institutionId != null) {
            institutionRepository.findById(institutionId).ifPresent { inst ->
                if (inst.status == "SUSPENDED") {
                    throw ResponseStatusException(HttpStatus.FORBIDDEN, "This school account is suspended. Contact the platform administrator.")
                }
                if (inst.status == "PENDING_APPROVAL") {
                    throw ResponseStatusException(HttpStatus.FORBIDDEN, "This school account is pending platform approval.")
                }
            }
        }
        return user
    }

    /**
     * Complete forgot-password flow: for a registered email, invalidate any
     * outstanding tokens, issue a fresh single-use token (only its SHA-256
     * hash is stored), and email the raw token as the reset handle. The
     * calling endpoint's response is uniform in every case — no enumeration.
     */
    fun forgotPassword(email: String) {
        val user = userRepository.findByEmail(email.lowercase().trim()) ?: return  // uniform behaviour
        if (!sendPasswordResetLink(user)) {
            // Keep the HTTP response uniform for known and unknown addresses:
            // throwing 500 only for registered emails would enumerate accounts.
            // Operators diagnose delivery failure from this server-side log.
            log.error("Password reset email was not delivered for user {}", user.id)
        }
    }

    /**
     * Issues a fresh single-use reset link and emails it. Returns false when it
     * could not be delivered, including for generated logins with no mailbox.
     */
    fun sendPasswordResetLink(user: User): Boolean {
        if (GeneratedEmailAddresses.isGenerated(user.email)) return false
        val frontendUrl =
            (System.getenv("FRONTEND_URL") ?: System.getProperty("frontend.url")
                ?: "http://localhost:3000").trim().trimEnd('/')

        // One live token per user: issuing a new one invalidates the old.
        passwordResetTokenRepository.deleteByUserId(user.id)
        val rawToken = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) })
        passwordResetTokenRepository.save(
            PasswordResetToken(
                userId = user.id,
                tokenHash = sha256(rawToken),
                expiresAt = OffsetDateTime.now().plus(RESET_TOKEN_TTL),
            )
        )

        return emailProvider.sendPasswordReset(user.email, "$frontendUrl/reset-password?token=$rawToken")
    }

    /** Signed-in password change; also how a temporary password is replaced. */
    fun changePassword(userId: Long, currentPassword: String, newPassword: String): User {
        val user = userRepository.findById(userId).orElseThrow {
            ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated")
        }
        if (!passwordEncoder.matches(currentPassword, user.password)) {
            // 400, not 401: the session is valid, and clients treat 401 as signed out.
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Your current password is not correct")
        }
        requireAcceptablePassword(newPassword)
        if (passwordEncoder.matches(newPassword, user.password)) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a password that is different from your current one")
        }
        setPersonalPassword(user, newPassword)
        passwordResetTokenRepository.deleteByUserId(user.id)
        log.info("Password changed by user {}", user.id)
        return user
    }

    private fun setPersonalPassword(user: User, newPassword: String) {
        user.password = passwordEncoder.encode(newPassword)
        user.mustChangePassword = false
        user.tempPasswordExpiresAt = null
        userRepository.save(user)
    }

    private fun requireAcceptablePassword(newPassword: String) {
        if (newPassword.length < MIN_PASSWORD_LENGTH) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be at least $MIN_PASSWORD_LENGTH characters")
        }
        if (!newPassword.any { it.isLetter() } || !newPassword.any { it.isDigit() }) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must contain at least one letter and one number")
        }
    }

    /**
     * Complete reset flow: validate single-use + expiry, replace the password,
     * mark the token consumed, and invalidate every outstanding token for the
     * user. (Refresh-token revocation happens in the controller.)
     */
    fun resetPassword(token: String, newPassword: String): User {
        requireAcceptablePassword(newPassword)
        val failure = ResponseStatusException(
            HttpStatus.BAD_REQUEST,
            "This password reset link is invalid or has expired. Please request a new one."
        )
        val stored = passwordResetTokenRepository.findByTokenHash(sha256(token.trim())) ?: throw failure
        if (stored.usedAt != null || stored.expiresAt.isBefore(OffsetDateTime.now())) throw failure
        val user = userRepository.findById(stored.userId).orElse(null) ?: throw failure

        val consumed = PasswordResetToken(
            id = stored.id,
            userId = stored.userId,
            tokenHash = stored.tokenHash,
            expiresAt = stored.expiresAt,
            usedAt = OffsetDateTime.now(),
        )
        passwordResetTokenRepository.save(consumed)
        setPersonalPassword(user, newPassword)
        // Invalidate any other outstanding reset tokens for this user.
        passwordResetTokenRepository.deleteByUserId(user.id)
        log.info("Password reset completed for user {}", user.id)
        return user
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private val EMAIL_PATTERN = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
        private const val MIN_PASSWORD_LENGTH = 8
        private val RESET_TOKEN_TTL: Duration = Duration.ofHours(1)
    }
}
