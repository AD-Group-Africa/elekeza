package com.elekeza.backend.common

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Result of sending an SMS, used for idempotency tracking and audit.
 * `recipient` is the masked phone number; the full number is never persisted in
 * the delivery ledger or logged.
 */
data class SmsResult(
    val messageId: String,
    val recipient: String,
    val message: String,
    val sentAt: Long = System.currentTimeMillis()
)

@Service
class SmsService(
    private val smsProvider: SmsProvider,
    private val deliveryService: SmsDeliveryService? = null,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    /**
     * Send SMS notification via the configured provider.
     * Returns null when the recipient fails provider validation or delivery
     * could not be submitted. Provider failures never fabricate success.
     */
    @Transactional
    fun sendSms(recipient: String, message: String): SmsResult? =
        sendSms(recipient, message, institutionId = null, userId = null, idempotencyKey = null)

    @Transactional
    fun sendSms(
        recipient: String,
        message: String,
        institutionId: Long?,
        userId: Long?,
        idempotencyKey: String?,
    ): SmsResult? {
        val validation = smsProvider.validateRecipient(recipient)
        if (validation != null) {
            log.warn("SMS validation failed for recipient={}: {}", PhoneMask.mask(recipient), validation)
            return null
        }

        if (deliveryService != null) {
            return deliveryService.sendOrQueue(institutionId, userId, recipient, message, idempotencyKey)
        }

        // Direct path (unit tests / providers without a ledger).
        val messageId = smsProvider.sendMessage(recipient, message).messageId
        return SmsResult(
            messageId = messageId,
            recipient = PhoneMask.mask(recipient),
            message = message
        )
    }
}
