package com.elekeza.backend.privacy

import com.elekeza.backend.auth.User
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.*

/** A school admin's view of learner consent, and entry of signed paper forms. */
@RestController
@RequestMapping("/api/institutions/{institutionId}/learner-consents")
@PreAuthorize("hasRole('SCHOOL_ADMIN')")
class LearnerConsentController(private val learnerConsentService: LearnerConsentService) {

    data class PaperConsentRequest(
        val guardianId: Long,
        /** true: the guardian signed. false: the guardian withdrew. */
        val given: Boolean,
        /** Where the signed form is kept. */
        val reference: String? = null,
    )

    @GetMapping
    fun list(
        @PathVariable institutionId: Long,
        @AuthenticationPrincipal actor: User,
    ): ResponseEntity<List<LearnerConsentService.LearnerConsentView>> =
        ResponseEntity.ok(learnerConsentService.listForSchool(actor, institutionId))

    @PostMapping("/{learnerId}")
    fun record(
        @PathVariable institutionId: Long,
        @PathVariable learnerId: Long,
        @RequestBody request: PaperConsentRequest,
        @AuthenticationPrincipal actor: User,
    ): ResponseEntity<Map<String, String>> {
        val status = learnerConsentService.recordFromPaper(
            actor, institutionId, learnerId, request.guardianId, request.given, request.reference
        )
        return ResponseEntity.ok(mapOf("status" to status.name))
    }
}
