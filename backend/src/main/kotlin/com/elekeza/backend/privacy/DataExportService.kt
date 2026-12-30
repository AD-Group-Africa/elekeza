package com.elekeza.backend.privacy

import com.elekeza.backend.accessibility.AccessibilityProfileRepository
import com.elekeza.backend.assignments.AssignmentSubmissionRepository
import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRepository
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.common.AuditLogService
import com.elekeza.backend.institution.GuardianLinkRepository
import com.elekeza.backend.learner.LearnerProfileRepository
import com.elekeza.backend.learner.LessonProgressRepository
import com.elekeza.backend.notification.NotificationRepository
import com.elekeza.backend.quiz.QuizAttemptRepository
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.web.server.ResponseStatusException
import java.time.Instant

/**
 * Personal-data export (data portability).
 *
 * Who may export:
 *  * any signed-in account for itself;
 *  * a platform ADMIN for any account;
 *  * a SCHOOL_ADMIN for a STUDENT, TEACHER or GUARDIAN in its own school.
 *
 * What is included is stated in the `scope` field of every export. Every export
 * is recorded in the audit log. Passwords, password-reset tokens and refresh
 * tokens are never included.
 */
@Service
class DataExportService(
    private val userRepository: UserRepository,
    private val learnerProfileRepository: LearnerProfileRepository,
    private val accessibilityProfileRepository: AccessibilityProfileRepository,
    private val consentRepository: ConsentRepository,
    private val guardianLinkRepository: GuardianLinkRepository,
    private val lessonProgressRepository: LessonProgressRepository,
    private val quizAttemptRepository: QuizAttemptRepository,
    private val assignmentSubmissionRepository: AssignmentSubmissionRepository,
    private val notificationRepository: NotificationRepository,
    private val erasureLogRepository: ErasureLogRepository,
    private val auditLogService: AuditLogService,
    private val objectMapper: ObjectMapper
) {
    companion object {
        const val FORMAT_VERSION = "1.0"
        val SCHOOL_EXPORTABLE_ROLES = setOf(UserRole.STUDENT, UserRole.TEACHER, UserRole.GUARDIAN)
    }

    fun exportFor(actor: User, requestedUserId: Long?): Map<String, Any?> {
        val target = resolveTarget(actor, requestedUserId)
        val now = Instant.now()
        val learnerProfile = learnerProfileRepository.findByUserId(target.id)
        val accessibility = accessibilityProfileRepository.findByUserId(target.id)
        val links = (guardianLinkRepository.findByGuardianId(target.id) +
            guardianLinkRepository.findByLearnerId(target.id)).distinctBy { it.id }

        val export: Map<String, Any?> = mapOf(
            "formatVersion" to FORMAT_VERSION,
            "exportedAt" to now.toString(),
            "scope" to "Account details, learner and accessibility profiles, consents, guardian links, " +
                "lesson progress, quiz attempts, assignment submissions, in-app notifications and " +
                "erasure history held by Elekeza at export time.",
            "subject" to mapOf(
                "id" to target.id,
                "email" to target.email,
                "name" to target.name,
                "role" to target.role.name,
                "phone" to target.phone,
                "gender" to target.gender,
                "institutionId" to target.institutionId,
                "active" to target.active,
                "createdAt" to target.createdAt.toString(),
                "updatedAt" to target.updatedAt.toString()
            ),
            "learnerProfile" to learnerProfile?.let {
                mapOf(
                    "sneType" to it.sneType?.name,
                    "gradeLevel" to it.gradeLevel,
                    "preferences" to it.preferences,
                    "createdAt" to it.createdAt.toString()
                )
            },
            "accessibilityProfile" to accessibility?.let {
                mapOf(
                    "settings" to runCatching { objectMapper.readTree(it.settings) }.getOrNull(),
                    "updatedAt" to it.updatedAt.toString()
                )
            },
            "consents" to consentRepository.findByUserIdOrderByGrantedAtDesc(target.id).map { c ->
                mapOf(
                    "id" to c.id,
                    "type" to c.consentType.name,
                    "subjectUserId" to c.subjectUserId,
                    "policyVersion" to c.policyVersion,
                    "granted" to c.granted,
                    "grantedAt" to c.grantedAt.toString(),
                    "withdrawnAt" to c.withdrawnAt?.toString(),
                    "source" to c.source,
                    "note" to c.note
                )
            },
            "guardianLinks" to links.map { l ->
                mapOf(
                    "id" to l.id,
                    "guardianId" to l.guardianId,
                    "learnerId" to l.learnerId,
                    "relationship" to l.relationship,
                    "active" to l.currentlyActive(now),
                    "expiresAt" to l.expiresAt?.toString(),
                    "revokedAt" to l.revokedAt?.toString(),
                    "createdAt" to l.createdAt.toString()
                )
            },
            "lessonProgress" to lessonProgressRepository.findByUserIdOrderByCreatedAtDesc(target.id).map { p ->
                mapOf(
                    "contentId" to p.contentId,
                    "completed" to p.completed,
                    "quizScore" to p.quizScore,
                    "completedAt" to p.completedAt?.toString(),
                    "createdAt" to p.createdAt.toString()
                )
            },
            "quizAttempts" to quizAttemptRepository.findByUserIdOrderByCreatedAtDesc(target.id).map { a ->
                mapOf(
                    "quizId" to a.quizId,
                    "score" to a.score,
                    "totalQuestions" to a.totalQuestions,
                    "completed" to a.completed,
                    "createdAt" to a.createdAt.toString(),
                    "completedAt" to a.completedAt?.toString()
                )
            },
            "assignmentSubmissions" to assignmentSubmissionRepository
                .findByLearnerIdOrderBySubmittedAtDesc(target.id).map { s ->
                    mapOf(
                        "assignmentId" to s.assignmentId,
                        "content" to s.content,
                        "submittedAt" to s.submittedAt.toString(),
                        "score" to s.score,
                        "feedback" to s.feedback,
                        "gradedAt" to s.gradedAt?.toString()
                    )
                },
            "notifications" to notificationRepository.findByUserIdOrderByCreatedAtDesc(target.id).map { n ->
                mapOf(
                    "id" to n.id,
                    "type" to n.type,
                    "title" to n.title,
                    "body" to n.body,
                    "read" to n.read,
                    "createdAt" to n.createdAt.toString()
                )
            },
            "erasureHistory" to erasureLogRepository.findByUserIdOrderByRequestedAtDesc(target.id).map { e ->
                mapOf(
                    "reason" to e.reason,
                    "requestedAt" to e.requestedAt.toString(),
                    "completedAt" to e.completedAt?.toString(),
                    "alreadyErased" to e.alreadyErased
                )
            }
        )

        auditLogService.log(
            action = "DATA_EXPORTED",
            category = "PRIVACY",
            userId = actor.id,
            detail = "subjectUserId=${target.id} self=${actor.id == target.id}"
        )
        return export
    }

    private fun resolveTarget(actor: User, requestedUserId: Long?): User {
        if (requestedUserId == null || requestedUserId == actor.id) return actor
        val target = userRepository.findById(requestedUserId).orElseThrow {
            ResponseStatusException(HttpStatus.NOT_FOUND, "User not found")
        }
        if (actor.role == UserRole.ADMIN) return target
        if (actor.role == UserRole.SCHOOL_ADMIN &&
            target.institutionId != null &&
            target.institutionId == actor.institutionId &&
            target.role in SCHOOL_EXPORTABLE_ROLES
        ) return target
        throw ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot export data for this account")
    }
}
