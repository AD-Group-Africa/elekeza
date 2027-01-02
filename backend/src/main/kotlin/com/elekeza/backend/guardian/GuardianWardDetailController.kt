package com.elekeza.backend.guardian

import com.elekeza.backend.learner.newestFirst
import com.elekeza.backend.learner.averageScore
import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRepository
import com.elekeza.backend.learner.LearnerProfileRepository
import com.elekeza.backend.learner.LessonProgressRepository
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/guardian")
class GuardianWardDetailController(
    private val userRepo: UserRepository,
    private val lessonProgressRepo: LessonProgressRepository,
    private val learnerProfileRepo: LearnerProfileRepository,
    private val guardianAccess: GuardianAccessService,
) {

    @GetMapping("/wards/{id}")
    @PreAuthorize("hasAnyRole('GUARDIAN', 'ADMIN')")
    fun getWardDetail(@AuthenticationPrincipal guardian: User, @PathVariable id: Long): ResponseEntity<Map<String, Any>> {
        // R-01: a guardian may only view a ward they are linked to *now*. The
        // authorization decision comes from persisted lifecycle state, never from
        // the (guardianId, learnerId) pair alone and never from the JWT.
        val link = guardianAccess.activeLink(guardian, id)
            ?: return ResponseEntity.status(403).body(mapOf("error" to "Not authorized"))
        val learner = userRepo.findById(id).orElse(null)
            ?: return ResponseEntity.status(404).body(mapOf("error" to "Ward not found"))
        val profile = learnerProfileRepo.findByUserId(learner.id)
        val progress = lessonProgressRepo.findByUserIdOrderByCreatedAtDesc(learner.id)
        val completed = progress.filter { it.completed }
        val avgScore = completed.averageScore() ?: 0.0

        return ResponseEntity.ok(mapOf(
            "id" to learner.id,
            "name" to learner.name,
            // Relationship label for this guardian-learner bond.
            "relationship" to link.relationship,
            "sneType" to (profile?.sneType?.name ?: "NONE"),
            // The parent sets up a child who learns at home; a school sets up its own learners.
            "learnsAtHome" to (learner.institutionId == null),
            "lessonsCompleted" to completed.size,
            "lessonsPending" to (progress.size - completed.size),
            "averageScore" to avgScore,
            // Latest *completed* activity — a pending row has no completedAt.
            "lastActive" to (progress.mapNotNull { it.completedAt }.maxOrNull()?.toString() ?: ""),
            "recentQuizzes" to completed.newestFirst().take(5).map { q ->
                mapOf(
                    "lessonId" to q.contentId,
                    "score" to (q.quizScore ?: 0.0),
                    "date" to (q.completedAt?.toString() ?: "")
                )
            },
            "progressHistory" to completed.sortedBy { it.completedAt }.map { p ->
                mapOf(
                    "date" to (p.completedAt?.toString() ?: ""),
                    "score" to (p.quizScore ?: 0.0)
                )
            }
        ))
    }
}
