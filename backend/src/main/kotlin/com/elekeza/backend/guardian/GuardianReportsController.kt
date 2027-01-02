package com.elekeza.backend.guardian

import com.elekeza.backend.learner.newestFirst
import com.elekeza.backend.learner.averageScore
import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRepository
import com.elekeza.backend.learner.LessonProgressRepository
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/guardian")
class GuardianReportsController(
    private val userRepo: UserRepository,
    private val lessonProgressRepo: LessonProgressRepository,
    private val guardianAccess: GuardianAccessService,
) {

    /**
     * One progress report per ward, built from real lesson-progress data.
     * The `title`/`date` fields match what the guardian reports page renders.
     */
    @GetMapping("/reports")
    @PreAuthorize("hasAnyRole('GUARDIAN', 'ADMIN')")
    fun getReports(@AuthenticationPrincipal guardian: User): ResponseEntity<List<Map<String, Any>>> {
        // R-01: only currently-active links produce reports, so a revoked or
        // expired relationship disappears from this feed immediately.
        val links = guardianAccess.activeLinks(guardian)
        val reports = links.mapNotNull { link ->
            val learner = userRepo.findById(link.learnerId).orElse(null) ?: return@mapNotNull null
            val progress = lessonProgressRepo.findByUserIdOrderByCreatedAtDesc(learner.id)
            val completed = progress.filter { it.completed }
            val avgScore = completed.averageScore() ?: 0.0
            // the last lesson finished; empty when none is. Never today's date in its place.
            val lastActive = completed.newestFirst().firstOrNull()?.completedAt

            mapOf<String, Any>(
                "id" to learner.id,
                "title" to "Progress report — ${learner.name}",
                "date" to (lastActive?.toLocalDate()?.toString() ?: ""),
                "wardName" to learner.name,
                "lessonsCompleted" to completed.size,
                "lessonsPending" to (progress.size - completed.size),
                "averageScore" to avgScore,
            )
        }
        return ResponseEntity.ok(reports)
    }
}
