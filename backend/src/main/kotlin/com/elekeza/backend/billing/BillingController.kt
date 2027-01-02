package com.elekeza.backend.billing

import com.elekeza.backend.auth.User
import com.elekeza.backend.finance.MpesaGateway
import com.elekeza.backend.institution.InstitutionRepository
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException
import java.time.LocalDate

data class PlanView(
    val code: String, val name: String, val audience: String, val maxLearners: Int,
    val priceMonthly: Int, val priceTerm: Int, val extraLearnerPrice: Int,
)

fun BillingPlan.toView() = PlanView(
    code, name, audience.name, maxStudents, priceMonthly.toInt(), priceTerm.toInt(), extraLearnerPrice.toInt(),
)

data class StandingView(val state: String, val endsAt: String?, val blockedFrom: String?)

fun SubscriptionService.Standing.toView() = StandingView(state.name, endsAt?.toString(), blockedFrom?.toString())

data class PaymentView(
    val id: Long, val progress: String, val amount: Int, val planName: String, val learners: Int,
    val receiptNumber: String, val mpesaReceipt: String?, val paidAt: String?, val paidFrom: String?, val paidUntil: String?,
)

/** Turns invoices into what a payer sees. Shared by the school and family screens. */
@org.springframework.stereotype.Component
class PaymentViews(private val service: SubscriptionService, private val plans: BillingPlanRepository) {
    fun of(invoice: BillingInvoice) = PaymentView(
        id = invoice.id,
        progress = service.progressOf(invoice).name,
        amount = invoice.amount.toInt(),
        planName = invoice.planId?.let { plans.findById(it).orElse(null)?.name }.orEmpty(),
        learners = invoice.learnerCount,
        receiptNumber = "EL-%06d".format(invoice.id),
        mpesaReceipt = invoice.mpesaReceipt,
        paidAt = invoice.paidAt?.toString(),
        paidFrom = invoice.periodStart?.toString(),
        paidUntil = invoice.periodEnd?.toString(),
    )
}

data class PayRequest(val phone: String? = null, val period: String? = null)

@RestController
@RequestMapping("/api/billing")
class BillingController(
    private val service: SubscriptionService,
    private val views: PaymentViews,
    private val institutions: InstitutionRepository,
    private val gateway: MpesaGateway,
) {
    /** Public price list. The Family plan is absent until it is switched on. */
    @GetMapping("/plans")
    fun plans(): Map<String, Any> = mapOf(
        "familyEnabled" to service.familyEnabled,
        "plans" to service.activePlans().filter { service.familyEnabled || it.audience == PlanAudience.SCHOOL }.map { it.toView() },
    )

    // ── The administrator's own school ──────────────────────────────────────

    @GetMapping("/school")
    @PreAuthorize("hasRole('SCHOOL_ADMIN')")
    fun school(@AuthenticationPrincipal actor: User): Map<String, Any?> {
        val school = schoolOf(actor)
        val quote = service.schoolQuote(school)
        return mapOf(
            "standing" to service.standing(PlanOwner.School(school)).toView(),
            "learners" to service.learnersIn(school),
            "plan" to quote?.plan?.toView(),
            "amount" to quote?.amount?.toInt(),
            "months" to SubscriptionService.TERM_MONTHS,
            "practiceMode" to gateway.isMock,
            "payments" to service.paidInvoices(PlanOwner.School(school)).map { views.of(it) },
        )
    }

    @PostMapping("/school/pay")
    @PreAuthorize("hasRole('SCHOOL_ADMIN')")
    fun pay(@AuthenticationPrincipal actor: User, @RequestBody request: PayRequest): PaymentView =
        views.of(service.payForSchool(actor, request.phone))

    @GetMapping("/school/payments/{id}")
    @PreAuthorize("hasRole('SCHOOL_ADMIN')")
    fun payment(@AuthenticationPrincipal actor: User, @PathVariable id: Long): PaymentView {
        val school = schoolOf(actor)
        val invoice = service.invoice(id)?.takeIf { it.institutionId == school }
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found")
        return views.of(invoice)
    }

    private fun schoolOf(actor: User): Long =
        actor.institutionId ?: throw ResponseStatusException(HttpStatus.FORBIDDEN, "Your account is not linked to a school")

    // ── Platform administrator ──────────────────────────────────────────────

    data class PriceRequest(val priceMonthly: Int = 0, val priceTerm: Int = 0, val maxLearners: Int = 0, val extraLearnerPrice: Int = 0)
    data class CoverRequest(val until: LocalDate, val reason: String = "")

    @GetMapping("/admin/overview")
    @PreAuthorize("hasRole('ADMIN')")
    fun overview(): Map<String, Any> = mapOf(
        "familyEnabled" to service.familyEnabled,
        "practiceMode" to gateway.isMock,
        "plans" to service.activePlans().map { it.toView() },
        "schools" to institutions.findAll().sortedBy { it.name.lowercase() }.map { school ->
            val quote = service.schoolQuote(school.id)
            mapOf(
                "id" to school.id,
                "name" to school.name,
                "learners" to service.learnersIn(school.id),
                "planName" to quote?.plan?.name,
                "amount" to quote?.amount?.toInt(),
                "standing" to service.standing(PlanOwner.School(school.id)).toView(),
            )
        },
    )

    @PutMapping("/admin/plans/{code}")
    @PreAuthorize("hasRole('ADMIN')")
    fun changePrice(@AuthenticationPrincipal actor: User, @PathVariable code: String, @RequestBody r: PriceRequest): PlanView =
        service.changePrice(actor, code, r.priceMonthly, r.priceTerm, r.maxLearners, r.extraLearnerPrice).toView()

    @PutMapping("/admin/schools/{id}/covered-until")
    @PreAuthorize("hasRole('ADMIN')")
    fun cover(@AuthenticationPrincipal actor: User, @PathVariable id: Long, @RequestBody r: CoverRequest): StandingView =
        service.setCoveredUntil(actor, id, r.until, r.reason).toView()
}
