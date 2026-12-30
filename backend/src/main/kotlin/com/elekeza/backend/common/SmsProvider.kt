package com.elekeza.backend.common

import java.security.MessageDigest

/** Delivery states recorded for every SMS attempt. */
object SmsDeliveryStatus {
    const val QUEUED = "QUEUED"          // stored, attempt pending / scheduled for retry
    const val SUBMITTED = "SUBMITTED"    // provider accepted the message (not yet final delivery)
    const val DELIVERED = "DELIVERED"    // provider delivery report confirmed delivery
    const val FAILED = "FAILED"          // permanent failure or retry exhaustion
    const val UNKNOWN = "UNKNOWN"        // provider outcome could not be determined
}

/** Structured provider result. No identifier is ever invented. */
data class SmsSendOutcome(
    val messageId: String,
    val providerStatus: String = SmsDeliveryStatus.SUBMITTED,
)

/**
 * Provider failure. `permanent = true` means the request will never succeed as
 * sent (invalid number, rejected sender, bad credentials) and must not be
 * retried indefinitely. Transient failures are retried with bounded backoff.
 */
class SmsProviderException(
    message: String,
    val permanent: Boolean,
    val category: String,
    val statusCode: Int? = null,
    cause: Throwable? = null,
) : RuntimeException(message, cause)

interface SmsProvider {
    /** Send SMS to a single recipient. Returns the provider message ID. */
    fun send(recipient: String, message: String): String

    /** Validate a phone number format. Returns null if valid, error message if not. */
    fun validateRecipient(recipient: String): String?

    /** Provider label stored in delivery records. */
    fun providerName(): String = javaClass.simpleName

    /** Structured send. Default adapts simple providers that only return an id. */
    fun sendMessage(recipient: String, message: String): SmsSendOutcome =
        SmsSendOutcome(messageId = send(recipient, message))
}

/** PII-safe helpers: recipient phone numbers must never appear in logs or admin views. */
object PhoneMask {
    fun mask(recipient: String): String {
        val t = recipient.trim()
        if (t.length <= 4) return "****"
        val digits = t.filter { it.isDigit() }
        val prefix = when {
            t.startsWith("+") && digits.length >= 4 -> "+" + digits.take(2)
            digits.length >= 4 -> digits.take(2)
            else -> ""
        }
        return "$prefix***${t.takeLast(3)}"
    }

    fun hash(recipient: String): String {
        val normalized = recipient.trim().let { if (it.startsWith("+")) it.drop(1) else it }.filter { it.isDigit() }
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
