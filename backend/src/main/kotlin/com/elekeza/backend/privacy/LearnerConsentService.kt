package com.elekeza.backend.privacy

import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRepository
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.common.AuditLogService
import com.elekeza.backend.institution.GuardianLink
import com.elekeza.backend.institution.GuardianLinkRepository
import com.elekeza.backend.notification.Notification
import com.elekeza.backend.notification.NotificationRepository
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.Instant

enum class LearnerConsentStatus { GIVEN, MISSING, WITHDRAWN }

/**
 * Whether a guardian has agreed to a learner's data being processed, and the
 * school's way to record an agreement signed on paper.
 *
 * The rule, using only guardians CURRENTLY linked to the learner:
 *  * one guardian's refusal wins: if any of them withdrew and has not agreed
 *    again, the learner is WITHDRAWN;
 *  * otherwise one active agreement is enough: GIVEN;
 *  * otherwise MISSING.
 * A learner's own agreement never counts, because a child cannot give it.
 *
 * [LearnerConsentInterceptor] applies the result when
 * `app.privacy.learner-consent-required` is true (the production default).
 */
@Service
class LearnerConsentService(
    private val consentRepository: ConsentRepository,
    private val guardianLinkRepository: GuardianLinkRepository,
    private val userRepository: UserRepository,
    private val notificationRepository: NotificationRepository,
    private val auditLogService: AuditLogService,
    @Value("\${app.privacy.learner-consent-required:false}") private val required: Boolean,
) {
    data class GuardianOption(val id: Long, val name: String)

    data class LearnerConsentView(
        val learnerId: Long,
        val learnerName: String,
        val status: LearnerConsentStatus,
        val guardians: List<GuardianOption>,
    )

    companion object {
        const val SOURCE_PAPER = "SCHOOL_PAPER"
        const val MIN_REFERENCE_LENGTH = 3

        fun decide(guardianIds: Set<Long>, records: List<ConsentRecord>): LearnerConsentStatus {
            val byGuardian = records.filter { it.userId in guardianIds }.groupBy { it.userId }
            val agrees = byGuardian.values.map { own -> own.any { it.granted && it.withdrawnAt == null } }
            return when {
                agrees.any { !it } -> LearnerConsentStatus.WITHDRAWN
                agrees.isNotEmpty() -> LearnerConsentStatus.GIVEN
                else -> LearnerConsentStatus.MISSING
            }
        }
    }

    /** True when this account may not use learning features yet. */
    fun isBlocked(user: User): Boolean =
        required && user.role == UserRole.STUDENT && statusOf(user.id) != LearnerConsentStatus.GIVEN

    fun statusOf(learnerId: Long): LearnerConsentStatus =
        decide(activeLinks(guardianLinkRepository.findByLearnerId(learnerId)).map { it.guardianId }.toSet(),
            consentRepository.findByConsentTypeAndSubjectUserIdIn(ConsentType.LEARNER_DATA_PROCESSING, listOf(learnerId)))

    fun listForSchool(actor: User, institutionId: Long): List<LearnerConsentView> {
        requireSchoolAdmin(actor, institutionId)
        val learners = userRepository.findByInstitutionIdAndRole(institutionId, UserRole.STUDENT).filter { it.active }
        if (learners.isEmpty()) return emptyList()
        val ids = learners.map { it.id }
        val links = activeLinks(guardianLinkRepository.findByLearnerIdIn(ids)).groupBy { it.learnerId }
        val records = consentRepository
            .findByConsentTypeAndSubjectUserIdIn(ConsentType.LEARNER_DATA_PROCESSING, ids)
            .groupBy { it.subjectUserId }
        val names = userRepository.findAllById(links.values.flatten().map { it.guardianId }.distinct())
            .associate { it.id to it.name }
        return learners.sortedBy { it.name.lowercase() }.map { learner ->
            val guardianIds = links[learner.id].orEmpty().map { it.guardianId }.distinct()
            LearnerConsentView(
                learnerId = learner.id,
                learnerName = learner.name,
                status = decide(guardianIds.toSet(), records[learner.id].orEmpty()),
                guardians = guardianIds.map { GuardianOption(it, names[it] ?: "Guardian $it") },
            )
        }
    }

    /**
     * Records what a guardian decided on paper. The guardian stays the owner of
     * the record, is told about it in the app, and can withdraw it there.
     */
    @Transactional
    fun recordFromPaper(
        actor: User,
        institutionId: Long,
        learnerId: Long,
        guardianId: Long,
        given: Boolean,
        reference: String?,
    ): LearnerConsentStatus {
        requireSchoolAdmin(actor, institutionId)
        val learner = userRepository.findById(learnerId).orElse(null)
        if (learner == null || learner.institutionId != institutionId || learner.role != UserRole.STUDENT || !learner.active) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Learner not found")
        }
        if (activeLinks(guardianLinkRepository.findByLearnerId(learnerId)).none { it.guardianId == guardianId }) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a guardian who is currently linked to this learner")
        }
        val note = reference?.trim().orEmpty()
        if (note.length < MIN_REFERENCE_LENGTH) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Say where the signed form is kept, for example 'File A, form 14'")
        }

        val now = Instant.now()
        val active = consentRepository
            .findByUserIdAndConsentTypeAndWithdrawnAtIsNull(guardianId, ConsentType.LEARNER_DATA_PROCESSING)
            .filter { it.subjectUserId == learnerId }
        if (given == active.isNotEmpty()) return statusOf(learnerId) // nothing changes

        if (given) {
            consentRepository.save(paperRecord(actor, institutionId, learnerId, guardianId, note))
        } else {
            active.forEach { it.withdrawnAt = now; consentRepository.save(it) }
        }
        auditLogService.log(
            action = if (given) "CONSENT_RECORDED_BY_SCHOOL" else "CONSENT_WITHDRAWN_BY_SCHOOL",
            category = "PRIVACY",
            userId = actor.id,
            detail = "learner=$learnerId guardian=$guardianId reference=${note.take(100)}",
        )
        notificationRepository.save(
            Notification(
                userId = guardianId,
                type = "CONSENT_UPDATED",
                title = if (given) "Your school recorded your consent" else "Your school recorded that you withdrew consent",
                body = "This is about ${learner.name}. If it is wrong, change it under Privacy & data or contact the school.",
                link = "/privacy",
            )
        )
        return statusOf(learnerId)
    }

    private fun paperRecord(actor: User, institutionId: Long, learnerId: Long, guardianId: Long, note: String) =
        ConsentRecord(
            userId = guardianId,
            consentType = ConsentType.LEARNER_DATA_PROCESSING,
            subjectUserId = learnerId,
            institutionId = institutionId,
            policyVersion = ConsentService.POLICY_VERSION,
            source = SOURCE_PAPER,
            note = note.take(255),
            recordedBy = actor.id,
        )

    private fun activeLinks(links: List<GuardianLink>): List<GuardianLink> {
        val now = Instant.now()
        return links.filter { it.currentlyActive(now) }
    }

    private fun requireSchoolAdmin(actor: User, institutionId: Long) {
        if (actor.role != UserRole.SCHOOL_ADMIN || actor.institutionId != institutionId) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Only this school's administrator can manage consent records")
        }
    }
}
