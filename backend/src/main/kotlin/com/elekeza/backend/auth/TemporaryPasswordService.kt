package com.elekeza.backend.auth

import org.springframework.beans.factory.annotation.Value
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant

/**
 * The one place temporary passwords are made. A temporary password is known to
 * whoever handed it over, so every account that receives one must also be saved
 * with `mustChangePassword = true` and [Issued.expiresAt].
 */
@Service
class TemporaryPasswordService(
    private val passwordEncoder: PasswordEncoder,
    @Value("\${app.temp-password-ttl-days:14}") private val ttlDays: Long,
) {
    class Issued(val raw: String, val hash: String, val expiresAt: Instant)

    fun issue(): Issued {
        val raw = generate()
        return Issued(raw, passwordEncoder.encode(raw), expiry())
    }

    fun expiry(): Instant = Instant.now().plus(Duration.ofDays(ttlDays))

    companion object {
        // No 0/o, 1/l/i: learners copy these from paper.
        private const val ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789"
        private const val GROUPS = 3
        private const val GROUP_LENGTH = 4
        private val random = SecureRandom()

        /** Three groups of four (about 59 bits), for example `kt7m-w3hb-9pxe`. */
        fun generate(): String =
            (1..GROUPS).joinToString("-") {
                (1..GROUP_LENGTH).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("")
            }
    }
}
