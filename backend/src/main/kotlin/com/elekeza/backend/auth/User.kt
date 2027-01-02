package com.elekeza.backend.auth

import jakarta.persistence.*
import java.time.Instant

@Entity
@Table(name = "users")
data class User(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,
    @Column(nullable = false, unique = true)
    val email: String,
    var password: String,
    val name: String,
    @Enumerated(EnumType.STRING)
    val role: UserRole = UserRole.STUDENT,
    var institutionId: Long? = null,
    var gender: String? = null,          // "MALE" or "FEMALE"
    var phone: String? = null,
    /** Deactivated accounts cannot log in; enforced in [AuthService.login]. */
    var active: Boolean = true,
    /** Set when someone else knows the password; enforced on every request in [JwtAuthFilter]. */
    @Column(name = "must_change_password", nullable = false)
    var mustChangePassword: Boolean = false,
    /** After this moment an unchanged temporary password no longer signs in. */
    @Column(name = "temp_password_expires_at")
    var tempPasswordExpiresAt: Instant? = null,
    /** Encrypted authenticator secret. Set during setup, before [totpEnabled]. See [MfaService]. */
    @Column(name = "totp_secret")
    var totpSecret: String? = null,
    @Column(name = "totp_enabled", nullable = false)
    var totpEnabled: Boolean = false,
    @Column(name = "totp_last_step")
    var totpLastStep: Long? = null,
    val createdAt: Instant = Instant.now(),
    val updatedAt: Instant = Instant.now()
) {
    val title: String
        get() = when (gender) {
            "MALE" -> "Mr."
            "FEMALE" -> "Ms."
            else -> ""
        }
}
