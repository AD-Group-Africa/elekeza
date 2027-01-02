package com.elekeza.backend.family

import com.elekeza.backend.auth.User
import com.elekeza.backend.billing.PayRequest
import com.elekeza.backend.billing.PaymentView
import com.elekeza.backend.billing.PaymentViews
import com.elekeza.backend.billing.PlanOwner
import com.elekeza.backend.billing.StandingView
import com.elekeza.backend.billing.SubscriptionService
import com.elekeza.backend.billing.toView
import com.elekeza.backend.finance.MpesaGateway
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException

@RestController
@RequestMapping("/api/family")
class FamilyController(
    private val family: FamilyService,
    private val subscriptions: SubscriptionService,
    private val views: PaymentViews,
    private val gateway: MpesaGateway,
) {
    data class ChildView(val id: Long, val name: String, val signInName: String, val standing: StandingView, val payments: List<PaymentView>)
    data class AddChildRequest(val name: String? = null, val password: String? = null, val supportNeed: String? = null, val consent: Boolean = false)
    data class SupportNeedRequest(val sneType: String? = null)
    data class LibraryLesson(val id: Long, val title: String, val opened: Boolean)
    data class LibraryRequest(val included: Boolean)

    private fun view(child: User): ChildView {
        val owner = PlanOwner.Child(child.id)
        return ChildView(
            child.id, child.name, child.email, subscriptions.standing(owner).toView(),
            subscriptions.paidInvoices(owner).map { views.of(it) },
        )
    }

    // ── Parent ──────────────────────────────────────────────────────────────

    @GetMapping
    @PreAuthorize("hasRole('GUARDIAN')")
    fun mine(@AuthenticationPrincipal guardian: User): Map<String, Any?> {
        family.requireEnabled()
        return mapOf(
            "plan" to subscriptions.familyPlan()?.toView(),
            "practiceMode" to gateway.isMock,
            "children" to family.homeChildren(guardian).map { view(it) },
            "coveredBySchool" to family.childrenCoveredBySchool(guardian).map { it.name },
        )
    }

    @PostMapping("/children")
    @PreAuthorize("hasRole('GUARDIAN')")
    fun addChild(@AuthenticationPrincipal guardian: User, @RequestBody r: AddChildRequest): ChildView {
        family.requireEnabled()
        return view(family.addChild(guardian, r.name, r.password, r.supportNeed, r.consent))
    }

    @PutMapping("/children/{id}/support-need")
    @PreAuthorize("hasRole('GUARDIAN')")
    fun changeSupportNeed(@AuthenticationPrincipal guardian: User, @PathVariable id: Long, @RequestBody r: SupportNeedRequest): Map<String, String> {
        // A missing value must not wipe what is recorded.
        val need = r.sneType ?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a support need")
        return mapOf("sneType" to family.changeSupportNeed(guardian, id, need).name)
    }

    @PostMapping("/children/{id}/pay")
    @PreAuthorize("hasRole('GUARDIAN')")
    fun pay(@AuthenticationPrincipal guardian: User, @PathVariable id: Long, @RequestBody r: PayRequest): PaymentView {
        family.requireEnabled()
        val child = family.ownChild(guardian, id)
        val byTerm = when (r.period) {
            "TERM" -> true
            "MONTH" -> false
            else -> throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a month or a term")
        }
        return views.of(subscriptions.payForChild(guardian, child.id, byTerm, r.phone))
    }

    /** Works even if the plan is switched off later, so a payment in progress can still be followed. */
    @GetMapping("/payments/{id}")
    @PreAuthorize("hasRole('GUARDIAN')")
    fun payment(@AuthenticationPrincipal guardian: User, @PathVariable id: Long): PaymentView {
        val invoice = subscriptions.invoice(id) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found")
        val childId = invoice.learnerId ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found")
        family.ownChild(guardian, childId)
        return views.of(invoice)
    }

    // ── Child ───────────────────────────────────────────────────────────────

    /** Empty for a school's learners, whose teacher chooses their lessons. */
    @GetMapping("/library")
    @PreAuthorize("hasRole('STUDENT')")
    fun library(@AuthenticationPrincipal child: User): Map<String, Any> {
        if (!subscriptions.familyEnabled || child.institutionId != null) return mapOf("canStart" to false, "lessons" to emptyList<LibraryLesson>())
        val opened = family.openedBy(child)
        return mapOf(
            "canStart" to subscriptions.childMayStartLessons(child.id),
            "lessons" to family.library().map { LibraryLesson(it.id, it.title ?: "Untitled", it.id in opened) },
        )
    }

    @PostMapping("/library/{id}/start")
    @PreAuthorize("hasRole('STUDENT')")
    fun start(@AuthenticationPrincipal child: User, @PathVariable id: Long): Map<String, Long> {
        family.requireEnabled()
        family.startLesson(child, id)
        return mapOf("lessonId" to id)
    }

    // ── Platform administrator ──────────────────────────────────────────────

    @GetMapping("/admin/library")
    @PreAuthorize("hasRole('ADMIN')")
    fun candidates(): List<Map<String, Any>> =
        family.libraryCandidates().map { mapOf("id" to it.id, "title" to (it.title ?: "Untitled"), "included" to it.familyLibrary, "reviewed" to (it.reviewedAt != null)) }

    @PutMapping("/admin/library/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    fun setInLibrary(@AuthenticationPrincipal actor: User, @PathVariable id: Long, @RequestBody r: LibraryRequest) =
        family.setInLibrary(actor, id, r.included)
}
