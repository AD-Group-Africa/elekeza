package com.elekeza.backend.privacy

import jakarta.persistence.EntityManager
import org.springframework.stereotype.Component

/**
 * Removes what other tables hold about an erased person.
 *
 * Rule of thumb: delete anything that describes the person (support needs,
 * preferences, notes, messages, contact details); in records the school must
 * keep (attendance, submissions, exams), blank the free text and keep the mark
 * or status. Everything is keyed by user id, so a table with no rows for this
 * role is simply a no-op.
 *
 * Not covered here, deliberately: payment records, audit logs (purged after 90
 * days), messages other people received that mention the person by name, and
 * database backups. docs/operations/OPERATIONS.md lists these for the operator.
 *
 * When a new table stores data about a person, add it here.
 */
@Component
class PersonalDataEraser(private val entityManager: EntityManager) {

    companion object {
        const val ERASED_TEXT = "[erased]"

        /** Every statement takes exactly one parameter, `:id`. */
        val STATEMENTS = listOf(
            // Support needs and preferences
            "DELETE FROM LearnerProfile p WHERE p.user.id = :id",
            "DELETE FROM AccessibilityProfile p WHERE p.userId = :id",
            "DELETE FROM ContentAdaptation a WHERE a.learnerId = :id",
            "DELETE FROM AdaptationEvent e WHERE e.learnerId = :id",
            // Staff notes about the learner (interventions reference flags, so they go first)
            "DELETE FROM Intervention i WHERE i.learnerId = :id",
            "DELETE FROM SupportFlag f WHERE f.learnerId = :id",
            "DELETE FROM Deadline d WHERE d.userId = :id",
            // Messages, contact details and activity
            "DELETE FROM Notification n WHERE n.userId = :id",
            "UPDATE Notification n SET n.senderId = NULL WHERE n.senderId = :id",
            "DELETE FROM SmsDelivery s WHERE s.userId = :id",
            "DELETE FROM EmailDelivery e WHERE e.userId = :id",
            "DELETE FROM EngagementEvent e WHERE e.userId = :id",
            "DELETE FROM MfaRecoveryCode c WHERE c.userId = :id",
            // School records: keep the mark or status, blank the free text
            "UPDATE AttendanceRecord r SET r.note = NULL WHERE r.learnerId = :id AND r.note IS NOT NULL",
            "UPDATE AssignmentSubmission s SET s.content = '$ERASED_TEXT', s.feedback = NULL WHERE s.learnerId = :id",
            "UPDATE ExamAnswer a SET a.answer = NULL, a.feedback = NULL WHERE a.attemptId IN " +
                "(SELECT t.id FROM ExamAttempt t WHERE t.studentId = :id)",
        )
    }

    /** Runs inside the caller's transaction. Returns the number of rows deleted or blanked. */
    fun eraseFor(userId: Long): Int =
        STATEMENTS.sumOf { entityManager.createQuery(it).setParameter("id", userId).executeUpdate() }
}
