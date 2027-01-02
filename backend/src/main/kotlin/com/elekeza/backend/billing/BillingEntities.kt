package com.elekeza.backend.billing

import jakarta.persistence.*
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.math.BigDecimal
import java.time.Instant

enum class PlanAudience { SCHOOL, FAMILY }

/** What is sold and its price. Prices are edited in the platform admin screen, not in code. */
@Entity
@Table(name = "billing_plans")
data class BillingPlan(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,
    @Column(nullable = false, unique = true, length = 64)
    val code: String,
    @Column(nullable = false)
    var name: String = "",
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    val audience: PlanAudience = PlanAudience.SCHOOL,
    @Column(name = "max_students", nullable = false)
    var maxStudents: Int = 50,
    /** Unused: staff accounts are not limited. */
    @Column(name = "max_teachers", nullable = false)
    var maxTeachers: Int = 0,
    /** Zero when the plan is not sold by the month. */
    @Column(name = "price_monthly", nullable = false, precision = 12, scale = 2)
    var priceMonthly: BigDecimal = BigDecimal.ZERO,
    @Column(name = "price_term", nullable = false, precision = 12, scale = 2)
    var priceTerm: BigDecimal = BigDecimal.ZERO,
    /** For each learner above [maxStudents]. Zero means the plan stops at [maxStudents]. */
    @Column(name = "extra_learner_price", nullable = false, precision = 12, scale = 2)
    var extraLearnerPrice: BigDecimal = BigDecimal.ZERO,
    @Column(name = "currency_code", nullable = false, length = 3)
    var currencyCode: String = "KES",
    @Column(nullable = false)
    var active: Boolean = true,
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now(),
)

/** Paid time for one school or one child. Whether it is running follows from [currentPeriodEnd]. */
@Entity
@Table(name = "billing_subscriptions")
data class BillingSubscription(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,
    @Column(name = "institution_id")
    val institutionId: Long? = null,
    @Column(name = "learner_id")
    val learnerId: Long? = null,
    @Column(name = "plan_id", nullable = false)
    var planId: Long,
    @Column(nullable = false, length = 20)
    var status: String = "ACTIVE",
    @Column(name = "started_at", nullable = false)
    val startedAt: Instant = Instant.now(),
    @Column(name = "current_period_end")
    var currentPeriodEnd: Instant? = null,
    @Column(name = "cancelled_at")
    var cancelledAt: Instant? = null,
    /** The last reminder sent and the end date it was about, so each goes out once. */
    @Column(name = "last_reminder", length = 40)
    var lastReminder: String? = null,
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now(),
)

/** One request for payment. OPEN until Safaricom confirms the money, then PAID. */
@Entity
@Table(name = "billing_invoices")
data class BillingInvoice(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,
    @Column(name = "institution_id")
    val institutionId: Long? = null,
    @Column(name = "learner_id")
    val learnerId: Long? = null,
    @Column(name = "payer_id")
    val payerId: Long? = null,
    @Column(name = "plan_id")
    val planId: Long? = null,
    /** How much time the payment buys. */
    @Column(nullable = false)
    val months: Int = 0,
    /** The number of learners the price was worked out from. */
    @Column(name = "learner_count", nullable = false)
    val learnerCount: Int = 0,
    @Column(name = "subscription_id")
    var subscriptionId: Long? = null,
    @Column(nullable = false, precision = 12, scale = 2)
    val amount: BigDecimal = BigDecimal.ZERO,
    @Column(name = "currency_code", nullable = false, length = 3)
    val currencyCode: String = "KES",
    @Column(nullable = false, length = 20)
    var status: String = OPEN,
    @Column(name = "checkout_request_id", length = 100)
    var checkoutRequestId: String? = null,
    @Column(name = "mpesa_receipt", length = 100)
    var mpesaReceipt: String? = null,
    @Column(name = "period_start")
    var periodStart: Instant? = null,
    @Column(name = "period_end")
    var periodEnd: Instant? = null,
    @Column(name = "issued_at", nullable = false)
    val issuedAt: Instant = Instant.now(),
    @Column(name = "paid_at")
    var paidAt: Instant? = null,
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now(),
) {
    companion object {
        const val OPEN = "OPEN"
        const val PAID = "PAID"
        const val VOID = "VOID"
    }
}

interface BillingPlanRepository : JpaRepository<BillingPlan, Long> {
    fun findByCode(code: String): BillingPlan?
    fun findByActiveTrueOrderByPriceTermAsc(): List<BillingPlan>
}

interface BillingSubscriptionRepository : JpaRepository<BillingSubscription, Long> {
    fun findFirstByInstitutionIdAndStatusNot(institutionId: Long, status: String): BillingSubscription?
    fun findFirstByLearnerIdAndStatusNot(learnerId: Long, status: String): BillingSubscription?
    fun findByStatusNotAndCurrentPeriodEndBefore(status: String, before: Instant): List<BillingSubscription>
    fun findByStatusNot(status: String): List<BillingSubscription>

    /** Locked, so two payments confirmed at the same moment both add their time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM BillingSubscription s WHERE s.id = :id")
    fun lock(@Param("id") id: Long): BillingSubscription?
}

interface BillingInvoiceRepository : JpaRepository<BillingInvoice, Long> {
    fun findByInstitutionIdAndStatusOrderByPaidAtDesc(institutionId: Long, status: String): List<BillingInvoice>
    fun findByLearnerIdAndStatusOrderByPaidAtDesc(learnerId: Long, status: String): List<BillingInvoice>
    fun findFirstByInstitutionIdAndStatusOrderByIssuedAtDesc(institutionId: Long, status: String): BillingInvoice?
    fun findFirstByLearnerIdAndStatusOrderByIssuedAtDesc(learnerId: Long, status: String): BillingInvoice?

    /** Touches one column only: the confirmation may already have marked the row PAID. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE BillingInvoice i SET i.checkoutRequestId = :checkout WHERE i.id = :id")
    fun setCheckout(@Param("id") id: Long, @Param("checkout") checkout: String): Int

    /** 1 for the single caller that may add the paid time, 0 for everyone after it. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
        "UPDATE BillingInvoice i SET i.status = 'PAID', i.mpesaReceipt = :receipt, i.paidAt = :at, i.updatedAt = :at " +
            "WHERE i.id = :id AND i.status <> 'PAID'"
    )
    fun claimPaid(@Param("id") id: Long, @Param("receipt") receipt: String?, @Param("at") at: Instant): Int
}
