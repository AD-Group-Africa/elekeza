package com.elekeza.backend.support

import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRepository
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.content.ContentRepository
import com.elekeza.backend.learner.LessonProgressRepository
import com.elekeza.backend.quiz.QuizAnswerRepository
import com.elekeza.backend.quiz.QuizAttemptRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@Service
class SupportService(
    private val userRepo: UserRepository,
    private val lessonProgressRepo: LessonProgressRepository,
    private val quizAttemptRepo: QuizAttemptRepository,
    private val quizAnswerRepo: QuizAnswerRepository,
    private val flagRepo: SupportFlagRepository,
    private val interventionRepo: InterventionRepository,
    private val contentRepo: ContentRepository,
    private val notificationService: com.elekeza.backend.notification.NotificationService,
) {

    data class SignalView(
        val id: Long,
        val learnerId: Long,
        val learnerName: String,
        val signalType: String,
        val status: String,
        val reasons: List<String>,
        val createdAt: String,
    )

    /** The open and acknowledged signals for the teacher's school, worked out afresh. */
    @Transactional
    fun refreshSignals(teacher: User): List<SignalView> {
        val learnerIds = evaluate(teacher.institutionId ?: return emptyList())
        return if (learnerIds.isEmpty()) emptyList() else findByLearnerIds(learnerIds, teacher)
    }

    /**
     * Works out the signals for every learner in a school and saves the new ones.
     * Runs daily ([SupportSignalJob]) and when a teacher opens the page.
     * Returns the ids of the school's learners.
     */
    @Transactional
    fun evaluate(institutionId: Long): List<Long> {
        val learners = userRepo.findByInstitutionIdAndRole(institutionId, UserRole.STUDENT)
        val learnerIds = learners.map { it.id }
        if (learnerIds.isEmpty()) return emptyList()

        val attemptsByUser = quizAttemptRepo.findByUserIdIn(learnerIds).filter { it.completed }.groupBy { it.userId }
        val flagsByLearner = flagRepo.findByLearnerIdIn(learnerIds).groupBy { it.learnerId }

        learners.forEach { learner ->
            // Scores come from completed quiz attempts (each completion is its
            // own scored row), most recent first.
            val attempts = (attemptsByUser[learner.id] ?: emptyList())
                .sortedByDescending { it.completedAt ?: it.createdAt }
            val latestAttempt = attempts.firstOrNull()
            val progress = lessonProgressRepo.findByUserIdOrderByCreatedAtDesc(learner.id)
            val lastActivity = progress.filter { it.completed }.mapNotNull { it.completedAt }.maxOrNull()

            val input = LearnerSignalInput(
                learnerId = learner.id,
                name = learner.name,
                recentScores = attempts.mapNotNull { it.score }.take(5),
                daysSinceLastActivity = lastActivity?.let { daysSince(it) },
                hasAssignments = progress.isNotEmpty(),
                latestWrongAnswers = latestAttempt?.let { attempt ->
                    quizAnswerRepo.findByAttemptId(attempt.id).count { !it.isCorrect }
                } ?: 0,
                daysSinceFirstAssigned = progress.minOfOrNull { it.createdAt }?.let { daysSince(it) },
            )
            val latestEvidence = latestAttempt?.let { instantOf(it.completedAt ?: it.createdAt) }
            // Classes do not record their teacher, so tell whoever set this learner's lessons.
            val teacherIds by lazy { lessonOwners(progress.map { it.contentId }, institutionId) }

            SignalCalculator.computeSignals(input).forEach { computed ->
                val earlier = flagsByLearner[learner.id].orEmpty().filter { it.signalType == computed.type }
                if (!mayRaise(computed.type, earlier, latestEvidence, Instant.now())) return@forEach
                flagRepo.save(SupportFlag(
                    learnerId = learner.id,
                    teacherId = teacherIds.firstOrNull(),
                    signalType = computed.type,
                    status = SignalStatus.OPEN,
                    reasons = computed.reason,
                ))
                teacherIds.forEach { notificationService.notifyTeacherOnSupportFlag(it, learner.name, computed.type.name) }
            }
        }
        return learnerIds
    }

    private fun lessonOwners(contentIds: List<Long>, institutionId: Long): List<Long> {
        val ownerIds = contentRepo.findAllById(contentIds.toSet()).map { it.userId }.toSet()
        return userRepo.findAllById(ownerIds)
            .filter { it.institutionId == institutionId && it.role == UserRole.TEACHER && it.active }
            .map { it.id }
    }

    private fun instantOf(time: LocalDateTime): Instant = time.atZone(ZoneId.systemDefault()).toInstant()

    private fun daysSince(time: LocalDateTime): Long = Duration.between(instantOf(time), Instant.now()).toDays()

    companion object {
        /**
         * A signal a teacher is already handling is not raised twice. One they dismissed
         * comes back only on something new: a later quiz, or another two weeks of inactivity.
         */
        fun mayRaise(type: SignalType, earlier: List<SupportFlag>, latestEvidence: Instant?, now: Instant): Boolean {
            if (earlier.any { it.status != SignalStatus.DISMISSED }) return false
            val dismissedAt = earlier.maxOfOrNull { it.reviewedAt ?: it.createdAt } ?: return true
            return if (type == SignalType.INACTIVITY) {
                !now.isBefore(dismissedAt.plus(Duration.ofDays(SignalCalculator.INACTIVITY_DAYS)))
            } else {
                latestEvidence != null && latestEvidence.isAfter(dismissedAt)
            }
        }
    }

    fun findByLearnerIds(learnerIds: Collection<Long>, teacher: User): List<SignalView> {
        val flags = flagRepo.findByLearnerIdInAndStatusOrderByCreatedAtDesc(learnerIds, SignalStatus.OPEN) +
            flagRepo.findByLearnerIdInAndStatusOrderByCreatedAtDesc(learnerIds, SignalStatus.ACKNOWLEDGED)
        val names = userRepo.findAllById(flags.map { it.learnerId }.toSet()).associate { it.id to it.name }
        return flags.sortedByDescending { it.createdAt }.map { f ->
            SignalView(
                id = f.id,
                learnerId = f.learnerId,
                learnerName = names[f.learnerId] ?: "Unknown",
                signalType = f.signalType.name,
                status = f.status.name,
                reasons = f.reasons.lines().filter { it.isNotBlank() },
                createdAt = f.createdAt.toString(),
            )
        }
    }

    /** Learners in the teacher's own institution — the only learners a teacher may act on. */
    private fun institutionLearnerIds(teacher: User): Set<Long> {
        val institutionId = teacher.institutionId ?: return emptySet()
        return userRepo.findByInstitutionIdAndRole(institutionId, UserRole.STUDENT).map { it.id }.toSet()
    }

    @Transactional
    fun acknowledge(flagId: Long, teacher: User): Boolean {
        val flag = flagRepo.findById(flagId).orElse(null) ?: return false
        if (flag.status != SignalStatus.OPEN) return false
        // Institution boundary: a teacher may only act on their own learners' flags.
        if (flag.learnerId !in institutionLearnerIds(teacher)) return false
        flagRepo.save(flag.copy(status = SignalStatus.ACKNOWLEDGED, reviewedAt = Instant.now()))
        return true
    }

    @Transactional
    fun dismiss(flagId: Long, teacher: User): Boolean {
        val flag = flagRepo.findById(flagId).orElse(null) ?: return false
        // Institution boundary: a teacher may only act on their own learners' flags.
        if (flag.learnerId !in institutionLearnerIds(teacher)) return false
        flagRepo.save(flag.copy(status = SignalStatus.DISMISSED, reviewedAt = Instant.now()))
        return true
    }

    // ── Interventions ─────────────────────────────────────────────────────────

    @Transactional
    fun createIntervention(
        teacher: User,
        learnerId: Long,
        signalId: Long?,
        type: InterventionType,
        target: String,
        startDate: LocalDate,
        reviewDate: LocalDate?,
    ): Intervention {
        // Institution boundary: interventions may only target the teacher's own learners.
        if (learnerId !in institutionLearnerIds(teacher)) {
            throw org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.NOT_FOUND,
                "Learner not found in your institution"
            )
        }
        return interventionRepo.save(Intervention(
            learnerId = learnerId,
            teacherId = teacher.id,
            signalId = signalId,
            type = type,
            target = target,
            startDate = startDate,
            reviewDate = reviewDate,
        ))
    }

    fun listInterventions(teacher: User, learnerId: Long?): List<Intervention> {
        val learnerIds = institutionLearnerIds(teacher)
        if (learnerIds.isEmpty()) return emptyList()
        return if (learnerId != null) {
            // Institution boundary: learnerId outside the teacher's institution returns nothing.
            if (learnerId !in learnerIds) emptyList()
            else interventionRepo.findByLearnerIdOrderByCreatedAtDesc(learnerId)
        } else {
            interventionRepo.findByLearnerIdInOrderByCreatedAtDesc(learnerIds)
        }
    }

    @Transactional
    fun updateOutcome(teacher: User, interventionId: Long, status: InterventionStatus, outcome: String?): Intervention? {
        val intervention = interventionRepo.findById(interventionId).orElse(null) ?: return null
        // Institution boundary: a teacher may only update their own learners' interventions.
        if (intervention.learnerId !in institutionLearnerIds(teacher)) return null
        return interventionRepo.save(intervention.copy(
            status = status,
            outcome = outcome,
            updatedAt = Instant.now(),
        ))
    }
}
