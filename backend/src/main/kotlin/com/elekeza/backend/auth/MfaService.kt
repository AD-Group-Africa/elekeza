package com.elekeza.backend.auth

import com.elekeza.backend.common.AuditLogService
import jakarta.persistence.*
import org.springframework.beans.factory.annotation.Value
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.http.HttpStatus
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

@Entity
@Table(name = "mfa_recovery_codes")
data class MfaRecoveryCode(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,
    @Column(name = "user_id", nullable = false) val userId: Long,
    @Column(name = "code_hash", nullable = false, length = 64) val codeHash: String,
    @Column(name = "used_at") var usedAt: Instant? = null,
)

interface MfaRecoveryCodeRepository : JpaRepository<MfaRecoveryCode, Long> {
    fun findByUserId(userId: Long): List<MfaRecoveryCode>
}

/**
 * Encrypts authenticator secrets at rest, so a leaked database dump cannot
 * produce codes. Changing the key makes stored secrets unreadable: affected
 * admins must have two-step sign-in cleared (docs/operations/OPERATIONS.md).
 */
@Component
class MfaSecretCipher(
    @Value("\${app.mfa-encryption-key:}") configuredKey: String,
    @Value("\${jwt.secret}") jwtSecret: String,
) {
    private val key = SecretKeySpec(
        MessageDigest.getInstance("SHA-256").digest("elekeza-mfa:${configuredKey.ifBlank { jwtSecret }}".toByteArray()),
        "AES",
    )

    fun encrypt(plain: String): String {
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv)) }
        return Base64.getEncoder().encodeToString(iv + cipher.doFinal(plain.toByteArray()))
    }

    fun decrypt(stored: String): String {
        val bytes = Base64.getDecoder().decode(stored)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            .apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes.copyOfRange(0, IV_BYTES))) }
        return String(cipher.doFinal(bytes.copyOfRange(IV_BYTES, bytes.size)))
    }

    private companion object { const val IV_BYTES = 12 }
}

/** Two-step sign-in for platform administrators. Optional until the admin turns it on. */
@Service
@Transactional
class MfaService(
    private val userRepository: UserRepository,
    private val recoveryCodes: MfaRecoveryCodeRepository,
    private val passwordEncoder: PasswordEncoder,
    private val cipher: MfaSecretCipher,
    private val auditLogService: AuditLogService,
) {
    enum class Check { NOT_NEEDED, OK, CODE_MISSING, CODE_WRONG }

    data class Setup(val secret: String, val otpauthUri: String)

    companion object {
        const val RECOVERY_CODE_COUNT = 8
    }

    /** The second step of sign-in. Call only after the password was accepted. */
    fun check(userId: Long, code: String?): Check {
        val user = load(userId)
        return when {
            !user.totpEnabled -> Check.NOT_NEEDED
            code.isNullOrBlank() -> Check.CODE_MISSING
            acceptCode(user, code) -> Check.OK
            else -> Check.CODE_WRONG
        }
    }

    /** Creates a secret for the authenticator app. Sign-in does not change until [enable]. */
    fun begin(userId: Long, password: String): Setup {
        val user = load(userId)
        if (user.role != UserRole.ADMIN) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Two-step sign-in is for platform administrators")
        }
        requirePassword(user, password)
        if (user.totpEnabled) throw ResponseStatusException(HttpStatus.CONFLICT, "Two-step sign-in is already on")
        val secret = Totp.newSecret()
        user.totpSecret = cipher.encrypt(secret)
        user.totpLastStep = null
        userRepository.save(user)
        val label = URLEncoder.encode("Elekeza:${user.email}", "UTF-8")
        return Setup(secret, "otpauth://totp/$label?secret=$secret&issuer=Elekeza")
    }

    /** Turns it on once the app has produced a valid code. Returns the recovery codes, shown once. */
    fun enable(userId: Long, code: String): List<String> {
        val user = load(userId)
        if (user.totpEnabled) throw ResponseStatusException(HttpStatus.CONFLICT, "Two-step sign-in is already on")
        if (user.totpSecret == null) throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Start the setup first")
        if (!acceptTotp(user, normalise(code))) throw wrongCode()
        user.totpEnabled = true
        userRepository.save(user)
        recoveryCodes.deleteAll(recoveryCodes.findByUserId(user.id))
        val raw = List(RECOVERY_CODE_COUNT) { TemporaryPasswordService.generate() }
        raw.forEach { recoveryCodes.save(MfaRecoveryCode(userId = user.id, codeHash = sha256(normalise(it)))) }
        auditLogService.log(action = "MFA_ENABLED", category = "AUTH", userId = user.id)
        return raw
    }

    fun disable(userId: Long, password: String, code: String) {
        val user = load(userId)
        requirePassword(user, password)
        if (!user.totpEnabled) return
        if (!acceptCode(user, code)) throw wrongCode()
        user.totpEnabled = false
        user.totpSecret = null
        user.totpLastStep = null
        userRepository.save(user)
        recoveryCodes.deleteAll(recoveryCodes.findByUserId(user.id))
        auditLogService.log(action = "MFA_DISABLED", category = "AUTH", userId = user.id)
    }

    private fun acceptCode(user: User, code: String): Boolean {
        val clean = normalise(code)
        return acceptTotp(user, clean) || acceptRecoveryCode(user, clean)
    }

    private fun acceptTotp(user: User, code: String): Boolean {
        // Unreadable after a key change; recovery codes still work then.
        val secret = user.totpSecret?.let { runCatching { cipher.decrypt(it) }.getOrNull() } ?: return false
        val step = Totp.matchingStep(secret, code, Instant.now(), user.totpLastStep) ?: return false
        user.totpLastStep = step
        userRepository.save(user)
        return true
    }

    private fun acceptRecoveryCode(user: User, code: String): Boolean {
        val hash = sha256(code)
        val match = recoveryCodes.findByUserId(user.id).firstOrNull { it.usedAt == null && it.codeHash == hash } ?: return false
        match.usedAt = Instant.now()
        recoveryCodes.save(match)
        auditLogService.log(action = "MFA_RECOVERY_CODE_USED", category = "AUTH", userId = user.id)
        return true
    }

    private fun load(userId: Long): User = userRepository.findById(userId).orElseThrow {
        ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated")
    }

    private fun requirePassword(user: User, password: String) {
        if (!passwordEncoder.matches(password, user.password)) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Your password is not correct")
        }
    }

    private fun wrongCode() = ResponseStatusException(HttpStatus.BAD_REQUEST, "That code is not correct. Wait for a new one and try again.")

    private fun normalise(code: String): String = code.lowercase().filter { it.isLetterOrDigit() }

    private fun sha256(input: String): String =
        MessageDigest.getInstance("SHA-256").digest(input.toByteArray()).joinToString("") { "%02x".format(it) }
}
