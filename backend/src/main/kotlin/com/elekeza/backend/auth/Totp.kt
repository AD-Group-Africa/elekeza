package com.elekeza.backend.auth

import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Time-based one-time codes (RFC 6238: SHA-1, 30 seconds, 6 digits), as authenticator apps expect. */
object Totp {
    private const val STEP_SECONDS = 30L
    private const val DIGITS = 6
    private const val BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    /** Accept one step either side, for phones whose clock is slightly off. */
    private const val DRIFT_STEPS = 1L

    fun newSecret(): String = base32(ByteArray(20).also { SecureRandom().nextBytes(it) })

    fun stepAt(time: Instant): Long = time.epochSecond / STEP_SECONDS

    fun codeFor(secret: String, step: Long): String {
        val message = ByteArray(8) { i -> (step shr (8 * (7 - i))).toByte() }
        val mac = Mac.getInstance("HmacSHA1").apply { init(SecretKeySpec(unbase32(secret), "HmacSHA1")) }
        val hash = mac.doFinal(message)
        val offset = hash.last().toInt() and 0x0f
        val value = ((hash[offset].toInt() and 0x7f) shl 24) or
            ((hash[offset + 1].toInt() and 0xff) shl 16) or
            ((hash[offset + 2].toInt() and 0xff) shl 8) or
            (hash[offset + 3].toInt() and 0xff)
        return (value % 1_000_000).toString().padStart(DIGITS, '0')
    }

    /** The step this code belongs to, or null. Steps up to [lastUsedStep] are refused, so a code works once. */
    fun matchingStep(secret: String, code: String, now: Instant, lastUsedStep: Long?): Long? {
        val current = stepAt(now)
        return (current - DRIFT_STEPS..current + DRIFT_STEPS).firstOrNull { step ->
            (lastUsedStep == null || step > lastUsedStep) &&
                MessageDigest.isEqual(codeFor(secret, step).toByteArray(), code.toByteArray())
        }
    }

    private fun base32(bytes: ByteArray): String {
        val bits = bytes.joinToString("") { (it.toInt() and 0xff).toString(2).padStart(8, '0') }
        return bits.chunked(5).joinToString("") { BASE32[it.padEnd(5, '0').toInt(2)].toString() }
    }

    private fun unbase32(text: String): ByteArray {
        val bits = text.map { BASE32.indexOf(it).toString(2).padStart(5, '0') }.joinToString("")
        return bits.chunked(8).filter { it.length == 8 }.map { it.toInt(2).toByte() }.toByteArray()
    }
}
