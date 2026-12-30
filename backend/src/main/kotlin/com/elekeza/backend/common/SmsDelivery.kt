package com.elekeza.backend.common

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.http.ResponseEntity
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Repository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import kotlin.math.min
import kotlin.math.pow

@Entity
@Table(
    name = "sms_deliveries",
    uniqueConstraints = [UniqueConstraint(name = "ux_sms_deliveries_idempotency", columnNames = ["idempotency_key"])],
    indexes = [
        Index(name = "idx_sms_deliveries_institution", columnList = "institution_id, created_at"),
        Index(name = "idx_sms_deliveries_status", columnList = "status, next_attempt_at"),
        Index(name = "idx_sms_deliveries_provider_msg", columnList = "provider_message_id"),
    ],
)
data class SmsDelivery(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,
    @Column(name = "institution_id") val institutionId: Long? = null,
    @Column(name = "user_id") val userId: Long? = null,
    @Column(name = "idempotency_key") val idempotencyKey: String? = null,
    /** Full recipient is kept only in the protected database row so retries work; it is never logged or returned by admin APIs. */
    @Column(length = 32, nullable = false) val recipient: String,
    @Column(name = "recipient_masked", length = 40, nullable = false) val recipientMasked: String,
    @Column(name = "recipient_hash", length = 64, nullable = false) val recipientHash: String,
    @Column(nullable = false, columnDefinition = "TEXT") val message: String,
    @Column(length = 40, nullable = false) val provider: String,
    @Column(name = "provider_message_id") var providerMessageId: String? = null,
    @Column(length = 20, nullable = false) var status: String = SmsDeliveryStatus.QUEUED,
    @Column(name = "error_category", length = 40) var errorCategory: String? = null,
    @Column(name = "last_error", length = 500) var lastError: String? = null,
    @Column(nullable = false) var attempts: Int = 0,
    @Column(name = "max_attempts", nullable = false) val maxAttempts: Int = 4,
    @Column(name = "next_attempt_at") var nextAttemptAt: Instant? = null,
    @Column(name = "delivered_at") var deliveredAt: Instant? = null,
    @Column(name = "created_at") val createdAt: Instant = Instant.now(),
    @Column(name = "updated_at") var updatedAt: Instant = Instant.now(),
)

@Repository
interface SmsDeliveryRepository : JpaRepository<SmsDelivery, Long> {
    fun findByIdempotencyKey(idempotencyKey: String): SmsDelivery?
    fun findByProviderMessageId(providerMessageId: String): SmsDelivery?
    fun findTop50ByStatusAndNextAttemptAtBeforeOrderByNextAttemptAtAsc(status: String, cutoff: Instant): List<SmsDelivery>
    fun findTop200ByOrderByCreatedAtDesc(): List<SmsDelivery>
    fun findByStatusOrderByCreatedAtDesc(status: String, limit: org.springframework.data.domain.Pageable): List<SmsDelivery>
}

@Service
class SmsDeliveryService(
    private val repo: SmsDeliveryRepository,
    private val smsProvider: SmsProvider,
    @Value("\${sms.retry.base-backoff-seconds:30}") private val baseBackoffSeconds: Long,
    @Value("\${sms.retry.max-attempts:4}") private val maxAttempts: Int,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    /** Maximum backoff between attempts (1 hour). */
    private val maxBackoffSeconds: Long = 3600

    /**
     * Idempotent send. When [idempotencyKey] already exists the stored outcome
     * is returned without calling the provider again.
     */
    @Transactional
    fun sendOrQueue(
        institutionId: Long?,
        userId: Long?,
        recipient: String,
        message: String,
        idempotencyKey: String?,
    ): SmsResult? {
        if (idempotencyKey != null) {
            repo.findByIdempotencyKey(idempotencyKey)?.let { existing ->
                return existing.toResultOrNull()
            }
        }
        val delivery = repo.save(
            SmsDelivery(
                institutionId = institutionId,
                userId = userId,
                idempotencyKey = idempotencyKey,
                recipient = recipient.trim(),
                recipientMasked = PhoneMask.mask(recipient),
                recipientHash = PhoneMask.hash(recipient),
                message = message,
                provider = smsProvider.providerName(),
                maxAttempts = maxAttempts,
            )
        )
        val updated = attempt(delivery)
        return updated.toResultOrNull()
    }

    /** Admin-triggered retry of one stored delivery. */
    @Transactional
    fun retryNow(id: Long): SmsDelivery? {
        val row = repo.findById(id).orElse(null) ?: return null
        if (row.status == SmsDeliveryStatus.DELIVERED || row.status == SmsDeliveryStatus.SUBMITTED) return row
        // Manual retry resets the retry budget by one attempt and tries now.
        row.status = SmsDeliveryStatus.QUEUED
        row.nextAttemptAt = null
        row.updatedAt = Instant.now()
        repo.save(row)
        log.info("SMS admin retry requested for delivery {}", id)
        return attempt(row)
    }

    private fun attempt(delivery: SmsDelivery): SmsDelivery {
        val attemptNo = delivery.attempts + 1
        delivery.attempts = attemptNo
        delivery.updatedAt = Instant.now()
        return try {
            val outcome = smsProvider.sendMessage(delivery.recipient, delivery.message)
            delivery.providerMessageId = outcome.messageId
            delivery.status = outcome.providerStatus
            delivery.errorCategory = null
            delivery.lastError = null
            delivery.nextAttemptAt = null
            if (outcome.providerStatus == SmsDeliveryStatus.DELIVERED) delivery.deliveredAt = Instant.now()
            repo.save(delivery)
        } catch (e: SmsProviderException) {
            recordFailure(delivery, e.category, e.message, e.permanent)
            delivery
        } catch (e: Exception) {
            recordFailure(delivery, "PROVIDER_ERROR", e.message ?: e.javaClass.simpleName, permanent = false)
            delivery
        }
    }

    private fun recordFailure(delivery: SmsDelivery, category: String, error: String?, permanent: Boolean) {
        delivery.errorCategory = category
        delivery.lastError = error?.take(480)
        delivery.updatedAt = Instant.now()
        val exhausted = delivery.attempts >= delivery.maxAttempts
        if (permanent || exhausted) {
            delivery.status = SmsDeliveryStatus.FAILED
            delivery.nextAttemptAt = null
            if (exhausted && !permanent) delivery.errorCategory = "RETRY_EXHAUSTED:$category"
            log.warn(
                "SMS delivery {} permanently failed (category={}, attempts={})",
                delivery.id, delivery.errorCategory, delivery.attempts
            )
        } else {
            delivery.status = SmsDeliveryStatus.QUEUED
            val backoff = min(maxBackoffSeconds, baseBackoffSeconds * 2.0.pow((delivery.attempts - 1).toDouble()).toLong())
            delivery.nextAttemptAt = Instant.now().plusSeconds(backoff)
            log.warn(
                "SMS delivery {} transient failure (category={}, attempt={}/{}), retry in {}s",
                delivery.id, category, delivery.attempts, delivery.maxAttempts, backoff
            )
        }
        repo.save(delivery)
    }

    /**
     * Bounded retry worker: re-sends queued rows whose backoff has elapsed.
     * Permanent failures are never queued, and a row becomes FAILED as soon as
     * its bounded attempt budget is exhausted.
     */
    @Scheduled(fixedDelayString = "\${sms.retry.sweep-ms:60000}")
    @Transactional
    fun retryDue() {
        val due = repo.findTop50ByStatusAndNextAttemptAtBeforeOrderByNextAttemptAtAsc(
            SmsDeliveryStatus.QUEUED, Instant.now()
        )
        due.forEach { row -> runCatching { attempt(row) } }
        if (due.isNotEmpty()) log.info("Processed {} due SMS delivery retries", due.size)
    }

    /** Applies an Africa's Talking delivery report. Returns true when a row matched. */
    @Transactional
    fun applyDeliveryReport(messageId: String, status: String, reason: String?): Boolean {
        val row = repo.findByProviderMessageId(messageId) ?: return false
        val normalized = status.trim().lowercase()
        row.updatedAt = Instant.now()
        when (normalized) {
            "success", "delivered" -> {
                row.status = SmsDeliveryStatus.DELIVERED
                row.deliveredAt = Instant.now()
                row.nextAttemptAt = null
                row.errorCategory = null
                row.lastError = null
            }
            "failed", "rejected", "expired" -> {
                row.status = SmsDeliveryStatus.FAILED
                row.errorCategory = "DELIVERY_REPORT_FAILED"
                row.lastError = (reason ?: "Provider delivery report reported failure").take(480)
                row.nextAttemptAt = null
            }
            "submitted", "buffered", "sent", "queued" -> {
                if (row.status == SmsDeliveryStatus.QUEUED) row.status = SmsDeliveryStatus.SUBMITTED
            }
            else -> {
                if (row.status == SmsDeliveryStatus.SUBMITTED) row.status = SmsDeliveryStatus.UNKNOWN
            }
        }
        repo.save(row)
        return true
    }

    private fun SmsDelivery.toResultOrNull(): SmsResult? =
        if (status == SmsDeliveryStatus.SUBMITTED || status == SmsDeliveryStatus.DELIVERED) {
            SmsResult(
                messageId = providerMessageId ?: "",
                recipient = recipientMasked,
                message = message,
                sentAt = createdAt.toEpochMilli(),
            )
        } else null
}

/**
 * Delivery-report callback for Africa's Talking. Optional shared secret when
 * configured (`AFRICA_TALKING_DLR_SECRET`, sent as X-SMS-Delivery-Secret).
 * Unknown message ids are acknowledged and ignored (no fabricated match).
 */
@RestController
@RequestMapping("/api/sms")
class SmsDeliveryReportController(
    private val deliveryService: SmsDeliveryService,
    @Value("\${africa_talking.dlr_secret:}") private val sharedSecret: String,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @PostMapping("/delivery-report")
    fun deliveryReport(
        @RequestBody body: Map<String, Any>,
        @RequestHeader(value = "X-SMS-Delivery-Secret", required = false) providedSecret: String?,
    ): ResponseEntity<Map<String, Any>> {
        if (sharedSecret.isNotBlank() && providedSecret != sharedSecret) {
            return ResponseEntity.status(403).body(mapOf("status" to "forbidden"))
        }
        val messageId = (body["messageId"] ?: body["id"] ?: body["providerMessageId"])?.toString()?.trim().orEmpty()
        val status = (body["status"] ?: body["deliveryStatus"])?.toString()?.trim().orEmpty()
        val reason = (body["failureReason"] ?: body["reason"])?.toString()
        if (messageId.isBlank() || status.isBlank()) {
            return ResponseEntity.ok(mapOf("status" to "ignored", "reason" to "missing messageId or status"))
        }
        val updated = deliveryService.applyDeliveryReport(messageId, status, reason)
        if (!updated) log.info("SMS delivery report for unknown messageId ignored")
        return ResponseEntity.ok(mapOf("status" to if (updated) "updated" else "ignored"))
    }
}
