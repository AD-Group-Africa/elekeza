package com.elekeza.backend.billing

import com.elekeza.backend.auth.LoginRateLimiter
import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRepository
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.common.AuditLogService
import com.elekeza.backend.finance.MpesaGateway
import com.elekeza.backend.institution.InstitutionRepository
import com.elekeza.backend.notification.Notification
import com.elekeza.backend.notification.NotificationRepository
import com.elekeza.backend.payments.MpesaStatus
import com.elekeza.backend.payments.MpesaTransaction
import com.elekeza.backend.payments.MpesaTransactionRepository
import com.elekeza.backend.payments.PaymentReconciliationEvent
import com.elekeza.backend.payments.PaymentReconciliationEventRepository
import com.elekeza.backend.payments.SubscriptionPaymentListener
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.client.RestClientException
import org.springframework.web.server.ResponseStatusException
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * NONE: never had a plan. ACTIVE: paid. GRACE: ended up to 14 days ago, and
 * everything still works. ENDED: no new lessons, but nothing is taken away.
 */
enum class PlanState { NONE, ACTIVE, GRACE, ENDED }

/** Who a plan is for: exactly one of a school or a child added by a parent. */
sealed interface PlanOwner {
    data class School(val id: Long) : PlanOwner
    data class Child(val id: Long) : PlanOwner
}

/**
 * Subscriptions for schools and families: prices, payment by M-Pesa, and
 * whether new lessons may be added.
 *
 * Money rule: only [onConfirmed] adds paid time. It runs after the payment
 * module has verified the payment with Safaricom. No request from a browser
 * can activate a plan, except a platform administrator's [setCoveredUntil].
 */
@Service
class SubscriptionService(
    private val plans: BillingPlanRepository,
    private val subscriptions: BillingSubscriptionRepository,
    private val invoices: BillingInvoiceRepository,
    private val transactions: MpesaTransactionRepository,
    private val reconciliation: PaymentReconciliationEventRepository,
    private val users: UserRepository,
    private val institutions: InstitutionRepository,
    private val notifications: NotificationRepository,
    private val gateway: MpesaGateway,
    private val limiter: LoginRateLimiter,
    private val auditLog: AuditLogService,
    private val tx: TransactionTemplate,
    @Value("\${app.billing.family-enabled:false}") val familyEnabled: Boolean,
) : SubscriptionPaymentListener {
    private val log = LoggerFactory.getLogger(javaClass)

    data class Quote(val plan: BillingPlan, val amount: BigDecimal, val months: Int, val learners: Int)
    data class Standing(val state: PlanState, val endsAt: Instant?, val blockedFrom: Instant?, val planId: Long?)

    companion object {
        const val TERM_MONTHS = 4
        val GRACE: Duration = Duration.ofDays(14)
        val ZONE: ZoneId = ZoneId.of("Africa/Nairobi")
        /** Safaricom refuses a single payment above this. */
        val MPESA_MAX: BigDecimal = BigDecimal(250_000)
        /** A phone prompt is dead well before this, so a new one may be sent. */
        private val PROMPT_LIFE: Duration = Duration.ofMinutes(2)
        private const val CANCELLED = "CANCELLED"
        private val MSISDN = Regex("^254[17]\\d{8}$")

        /** The same plans as migration V27, for databases that are built without migrations. */
        private val FIRST_PLANS = listOf(
            BillingPlan(code = "SCHOOL_SMALL", name = "Small school", maxStudents = 60, priceTerm = BigDecimal(18_000)),
            BillingPlan(code = "SCHOOL_MEDIUM", name = "Medium school", maxStudents = 200, priceTerm = BigDecimal(40_000)),
            BillingPlan(
                code = "SCHOOL_LARGE", name = "Large school", maxStudents = 500,
                priceTerm = BigDecimal(80_000), extraLearnerPrice = BigDecimal(160),
            ),
            BillingPlan(
                code = "FAMILY", name = "Family", audience = PlanAudience.FAMILY, maxStudents = 1,
                priceMonthly = BigDecimal(300), priceTerm = BigDecimal(1_000),
            ),
        )

        fun stateAt(end: Instant?, now: Instant): PlanState = when {
            end == null -> PlanState.NONE
            now.isBefore(end) -> PlanState.ACTIVE
            now.isBefore(end.plus(GRACE)) -> PlanState.GRACE
            else -> PlanState.ENDED
        }

        /** The smallest school plan that fits. The last one grows by a price per extra learner. */
        fun quoteFor(schoolPlans: List<BillingPlan>, learners: Int): Quote? {
            val bySize = schoolPlans.sortedBy { it.maxStudents }
            bySize.firstOrNull { learners <= it.maxStudents }?.let { return Quote(it, it.priceTerm, TERM_MONTHS, learners) }
            val largest = bySize.lastOrNull { it.extraLearnerPrice.signum() > 0 } ?: return null
            val extra = largest.extraLearnerPrice * BigDecimal(learners - largest.maxStudents)
            return Quote(largest, largest.priceTerm + extra, TERM_MONTHS, learners)
        }
    }

    // ── Plans ───────────────────────────────────────────────────────────────

    fun activePlans(): List<BillingPlan> {
        val found = plans.findByActiveTrueOrderByPriceTermAsc()
        if (found.isNotEmpty()) return found
        FIRST_PLANS.filter { plans.findByCode(it.code) == null }.forEach { plans.save(it.copy()) }
        return plans.findByActiveTrueOrderByPriceTermAsc()
    }

    fun changePrice(actor: User, code: String, month: Int, term: Int, maxLearners: Int, extraLearner: Int): BillingPlan {
        val plan = plans.findByCode(code) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Plan not found")
        val family = plan.audience == PlanAudience.FAMILY
        if (term < 1 || BigDecimal(term) > MPESA_MAX || (family && month < 1)) refuse("Enter a price between KES 1 and KES 250,000")
        if (maxLearners < 1 || extraLearner < 0) refuse("Enter how many learners the plan covers")
        val before = "${plan.priceMonthly}/${plan.priceTerm}/${plan.maxStudents}/${plan.extraLearnerPrice}"
        plan.priceTerm = BigDecimal(term)
        plan.updatedAt = Instant.now()
        if (family) {
            plan.priceMonthly = BigDecimal(month)
        } else {
            plan.maxStudents = maxLearners
            plan.extraLearnerPrice = BigDecimal(extraLearner)
        }
        val saved = plans.save(plan)
        auditLog.log(
            action = "BILLING_PRICE_CHANGED", category = "BILLING", userId = actor.id,
            detail = "plan=$code before=$before after=${saved.priceMonthly}/${saved.priceTerm}/${saved.maxStudents}/${saved.extraLearnerPrice}",
        )
        return saved
    }

    fun learnersIn(institutionId: Long): Int =
        users.findByInstitutionIdAndRole(institutionId, UserRole.STUDENT).count { it.active }

    /** Null when the school is larger than any plan. */
    fun schoolQuote(institutionId: Long): Quote? =
        quoteFor(activePlans().filter { it.audience == PlanAudience.SCHOOL }, learnersIn(institutionId))

    fun familyPlan(): BillingPlan? = activePlans().firstOrNull { it.audience == PlanAudience.FAMILY }

    // ── Standing ────────────────────────────────────────────────────────────

    private fun find(owner: PlanOwner): BillingSubscription? = when (owner) {
        is PlanOwner.School -> subscriptions.findFirstByInstitutionIdAndStatusNot(owner.id, CANCELLED)
        is PlanOwner.Child -> subscriptions.findFirstByLearnerIdAndStatusNot(owner.id, CANCELLED)
    }

    fun standing(owner: PlanOwner, now: Instant = Instant.now()): Standing {
        val sub = find(owner)
        val end = sub?.currentPeriodEnd
        return Standing(stateAt(end, now), end, end?.plus(GRACE), sub?.planId)
    }

    /**
     * Refuses new lessons once a school's plan and its grace period are over.
     * A school that never had a plan is not blocked: pilots start without one,
     * and a platform administrator starts the clock with [setCoveredUntil].
     */
    fun requireNewLessonsAllowed(user: User) {
        val school = user.institutionId ?: return
        if (user.role == UserRole.ADMIN || standing(PlanOwner.School(school)).state != PlanState.ENDED) return
        throw ResponseStatusException(
            HttpStatus.PAYMENT_REQUIRED,
            "Your school's Elekeza plan has ended, so new lessons cannot be added. Existing lessons and records still " +
                "work. A school administrator can renew under Subscription.",
        )
    }

    fun childMayStartLessons(childId: Long): Boolean =
        standing(PlanOwner.Child(childId)).state in setOf(PlanState.ACTIVE, PlanState.GRACE)

    // ── Paying ──────────────────────────────────────────────────────────────

    fun payForSchool(actor: User, phone: String?): BillingInvoice {
        val school = actor.institutionId ?: throw ResponseStatusException(HttpStatus.FORBIDDEN, "Your account is not linked to a school")
        val quote = schoolQuote(school) ?: refuse("Your school is larger than our plans. Please contact Elekeza.")
        return sendPrompt(actor, PlanOwner.School(school), quote, phone)
    }

    /** The caller has already checked that [childId] is this guardian's own child. */
    fun payForChild(actor: User, childId: Long, byTerm: Boolean, phone: String?): BillingInvoice {
        val plan = familyPlan() ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "The Family plan is not available")
        val quote = if (byTerm) Quote(plan, plan.priceTerm, TERM_MONTHS, 1) else Quote(plan, plan.priceMonthly, 1, 1)
        return sendPrompt(actor, PlanOwner.Child(childId), quote, phone)
    }

    /**
     * Asks Safaricom to show the payment prompt. Not one transaction on
     * purpose: the invoice must be stored before the request leaves, because
     * the confirmation can arrive while this method is still running.
     */
    private fun sendPrompt(actor: User, owner: PlanOwner, quote: Quote, phone: String?): BillingInvoice {
        val msisdn = phone?.trim().orEmpty()
        if (!MSISDN.matches(msisdn)) refuse("Enter a Safaricom number like 0712 345 678.")
        if (quote.amount > MPESA_MAX) refuse("This is above the M-Pesa limit for one payment. Please contact Elekeza.")
        openInvoice(owner)?.let { open ->
            if (open.issuedAt.isAfter(Instant.now().minus(PROMPT_LIFE)) && progressOf(open) == PaymentProgress.WAITING) {
                throw ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "A payment request was just sent. Check the phone, or wait two minutes and try again.",
                )
            }
        }
        if (!limiter.tryAcquire("subscription-pay:${actor.id}")) {
            throw ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many payment requests. Wait a minute and try again.")
        }

        val invoice = invoices.save(
            BillingInvoice(
                institutionId = (owner as? PlanOwner.School)?.id,
                learnerId = (owner as? PlanOwner.Child)?.id,
                payerId = actor.id,
                planId = quote.plan.id,
                months = quote.months,
                learnerCount = quote.learners,
                amount = quote.amount,
            )
        )
        val checkout = try {
            gateway.stkPush(msisdn, quote.amount.toDouble(), "${SubscriptionPaymentListener.PREFIX}${invoice.id}", "Elekeza plan")["checkoutRequestId"] as? String
        } catch (e: ResponseStatusException) {
            log.warn("Subscription payment {} not sent: {}", invoice.id, e.reason)
            null
        } catch (e: RestClientException) {
            // The message can hold the provider's reply, so only its type is logged.
            log.warn("Subscription payment {} not sent: {}", invoice.id, e.javaClass.simpleName)
            null
        }
        if (checkout.isNullOrBlank()) {
            invoices.save(invoice.copy(status = BillingInvoice.VOID))
            throw ResponseStatusException(HttpStatus.CONFLICT, "M-Pesa could not start this payment. Nothing was charged. Please try again later.")
        }
        tx.executeWithoutResult { invoices.setCheckout(invoice.id, checkout) }
        auditLog.log(
            action = "BILLING_PAYMENT_STARTED", category = "BILLING", userId = actor.id,
            detail = "invoice=${invoice.id} amountKES=${quote.amount} mocked=${gateway.isMock}",
        )
        return invoices.findById(invoice.id).orElseThrow()
    }

    private fun openInvoice(owner: PlanOwner) = when (owner) {
        is PlanOwner.School -> invoices.findFirstByInstitutionIdAndStatusOrderByIssuedAtDesc(owner.id, BillingInvoice.OPEN)
        is PlanOwner.Child -> invoices.findFirstByLearnerIdAndStatusOrderByIssuedAtDesc(owner.id, BillingInvoice.OPEN)
    }

    enum class PaymentProgress { WAITING, CHECKING, PAID, FAILED }

    fun progressOf(invoice: BillingInvoice): PaymentProgress {
        if (invoice.status == BillingInvoice.PAID) return PaymentProgress.PAID
        if (invoice.status == BillingInvoice.VOID) return PaymentProgress.FAILED
        val payment = invoice.checkoutRequestId?.let { transactions.findByCheckoutRequestId(it) }
        return when (payment?.status) {
            MpesaStatus.FAILED -> PaymentProgress.FAILED
            MpesaStatus.AWAITING_VERIFICATION, MpesaStatus.REQUIRES_REVIEW, MpesaStatus.COMPLETED -> PaymentProgress.CHECKING
            else -> PaymentProgress.WAITING
        }
    }

    /**
     * Safaricom has confirmed the money. Runs inside the payment's own
     * transaction, so if adding the time fails, the payment is retried later
     * instead of being lost.
     */
    @Transactional
    override fun onConfirmed(transaction: MpesaTransaction, receipt: String?) {
        val invoice = transaction.reference.removePrefix(SubscriptionPaymentListener.PREFIX).toLongOrNull()
            ?.let { invoices.findById(it).orElse(null) }
        if (invoice == null || invoice.amount.compareTo(BigDecimal.valueOf(transaction.amount)) != 0) {
            forReview(transaction, "SUBSCRIPTION_NOT_MATCHED", "The payment matches no subscription request")
            return
        }
        // Whole seconds: the database keeps fewer decimals than the clock gives.
        val now = Instant.now().truncatedTo(ChronoUnit.SECONDS)
        if (invoices.claimPaid(invoice.id, receipt, now) == 0) {
            forReview(transaction, "SUBSCRIPTION_PAID_TWICE", "invoice=${invoice.id} was already paid")
            return
        }
        val owner = invoice.institutionId?.let { PlanOwner.School(it) } ?: PlanOwner.Child(checkNotNull(invoice.learnerId))
        val planId = checkNotNull(invoice.planId)
        val sub = find(owner)?.let { subscriptions.lock(it.id) } ?: BillingSubscription(
            institutionId = invoice.institutionId, learnerId = invoice.learnerId, planId = planId,
        )
        // Paying early adds to the time that is left.
        val start = sub.currentPeriodEnd?.takeIf { it.isAfter(now) } ?: now
        val end = start.atZone(ZONE).plusMonths(invoice.months.toLong()).toInstant()
        sub.planId = planId
        sub.currentPeriodEnd = end
        sub.lastReminder = null
        sub.updatedAt = now
        val saved = subscriptions.save(sub)

        val paid = invoices.findById(invoice.id).orElseThrow()
        paid.subscriptionId = saved.id
        paid.periodStart = start
        paid.periodEnd = end
        invoices.save(paid)

        invoice.payerId?.let {
            notifications.save(
                Notification(
                    userId = it, type = "SUBSCRIPTION", title = "Payment received",
                    body = "Your Elekeza plan is paid until ${end.atZone(ZONE).toLocalDate()}. Your receipt is on the plan page.",
                    link = linkFor(owner),
                )
            )
        }
        auditLog.log(
            action = "BILLING_PAID", category = "BILLING", userId = invoice.payerId,
            detail = "invoice=${invoice.id} amountKES=${invoice.amount} paidUntil=$end",
        )
    }

    private fun forReview(transaction: MpesaTransaction, reason: String, detail: String) {
        log.error("Subscription payment needs a person: {} {}", reason, transaction.checkoutRequestId)
        val key = "$reason:${transaction.checkoutRequestId}"
        if (reconciliation.findByReferenceKey(key) != null) return
        reconciliation.save(
            PaymentReconciliationEvent(
                referenceKey = key, checkoutRequestId = transaction.checkoutRequestId, amount = transaction.amount,
                accountReference = transaction.reference, reason = reason, detail = detail,
            )
        )
    }

    fun linkFor(owner: PlanOwner) = if (owner is PlanOwner.School) "/school/payment" else "/guardian/plan"

    fun paidInvoices(owner: PlanOwner): List<BillingInvoice> = when (owner) {
        is PlanOwner.School -> invoices.findByInstitutionIdAndStatusOrderByPaidAtDesc(owner.id, BillingInvoice.PAID)
        is PlanOwner.Child -> invoices.findByLearnerIdAndStatusOrderByPaidAtDesc(owner.id, BillingInvoice.PAID)
    }

    fun invoice(id: Long): BillingInvoice? = invoices.findById(id).orElse(null)

    // ── Platform administrator ──────────────────────────────────────────────

    /** For pilots, bank transfers and corrections. [until] is the last day covered. */
    @Transactional
    fun setCoveredUntil(actor: User, institutionId: Long, until: LocalDate, reason: String): Standing {
        if (!institutions.existsById(institutionId)) throw ResponseStatusException(HttpStatus.NOT_FOUND, "School not found")
        if (reason.trim().length < 3) refuse("Say why, for example 'pilot' or 'paid by bank'")
        val owner = PlanOwner.School(institutionId)
        val end = until.plusDays(1).atStartOfDay(ZONE).toInstant()
        val planId = schoolQuote(institutionId)?.plan?.id ?: activePlans().first { it.audience == PlanAudience.SCHOOL }.id
        val sub = find(owner)?.let { subscriptions.lock(it.id) } ?: BillingSubscription(institutionId = institutionId, planId = planId)
        val before = sub.currentPeriodEnd
        sub.currentPeriodEnd = end
        sub.lastReminder = null
        sub.updatedAt = Instant.now()
        subscriptions.save(sub)
        auditLog.log(
            action = "BILLING_COVERED_UNTIL_SET", category = "BILLING", userId = actor.id,
            detail = "institution=$institutionId before=$before after=$end reason=${reason.trim().take(120)}",
        )
        return standing(owner)
    }

    private fun refuse(message: String): Nothing = throw ResponseStatusException(HttpStatus.BAD_REQUEST, message)
}
