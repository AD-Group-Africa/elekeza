package com.elekeza.backend.payments

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.time.Instant

/**
 * Operator reconciliation queue for payment callbacks that could not be matched
 * to an initiated transaction (unknown checkout id, amount mismatch, ...).
 * Rows are evidence for a human; they never credit a payment by themselves.
 */
@Entity
@Table(
    name = "payment_reconciliation_events",
    uniqueConstraints = [UniqueConstraint(name = "ux_recon_events_ref_key", columnNames = ["reference_key"])],
    indexes = [
        Index(name = "idx_recon_events_status", columnList = "status, created_at"),
        Index(name = "idx_recon_events_checkout", columnList = "checkout_request_id"),
    ],
)
data class PaymentReconciliationEvent(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,
    @Column(name = "reference_key", nullable = false) val referenceKey: String,
    @Column(name = "checkout_request_id") val checkoutRequestId: String? = null,
    @Column(name = "merchant_request_id") val merchantRequestId: String? = null,
    @Column(name = "phone_masked", length = 40) val phoneMasked: String? = null,
    val amount: Double? = null,
    @Column(name = "account_reference") val accountReference: String? = null,
    @Column(length = 60, nullable = false) val reason: String,
    @Column(columnDefinition = "TEXT") val detail: String? = null,
    @Column(length = 20, nullable = false) var status: String = "OPEN",
    @Column(name = "resolution_note", length = 500) var resolutionNote: String? = null,
    @Column(name = "resolved_by") var resolvedBy: Long? = null,
    @Column(name = "created_at") val createdAt: Instant = Instant.now(),
    @Column(name = "resolved_at") var resolvedAt: Instant? = null,
)

@Repository
interface PaymentReconciliationEventRepository : JpaRepository<PaymentReconciliationEvent, Long> {
    fun findByReferenceKey(referenceKey: String): PaymentReconciliationEvent?
    fun findTop200ByOrderByCreatedAtDesc(): List<PaymentReconciliationEvent>
    fun findTop200ByStatusOrderByCreatedAtDesc(status: String): List<PaymentReconciliationEvent>
}
