package com.elekeza.backend.learner

import com.elekeza.backend.auth.SneType
import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRepository
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.common.AuditLogService
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.LocalDateTime

/**
 * The learner's support need: it selects the AI writing style and the screen's
 * starting settings. Kept in one place (learner_profiles), whoever records it.
 */
@Service
@Transactional
class SupportNeedService(
    private val profiles: LearnerProfileRepository,
    private val users: UserRepository,
    private val auditLogService: AuditLogService,
) {
    companion object {
        /** Null for a name we do not know. Accepts the short name older clients sent. */
        fun parse(raw: String?): SneType? {
            val name = raw?.trim()?.uppercase()?.replace(' ', '_')?.replace('-', '_').orEmpty()
            if (name.isEmpty()) return SneType.NONE
            if (name == "INTELLECTUAL") return SneType.INTELLECTUAL_DISABILITY
            return SneType.entries.firstOrNull { it.name == name }
        }

        /** Neutral style names, as in ai-elewa/utils/style_names.py, so a browser never receives a diagnosis here. */
        fun styleOf(need: SneType?): String = when (need) {
            SneType.DYSLEXIA -> "clear_text"
            SneType.ADHD -> "quick_start"
            SneType.AUTISM -> "literal"
            SneType.INTELLECTUAL_DISABILITY -> "small_steps"
            SneType.DYSCALCULIA -> "worked_steps"
            SneType.NONE, null -> "standard"
        }
    }

    fun parseOrRefuse(raw: String?): SneType =
        parse(raw) ?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown support need")

    fun save(learner: User, need: SneType) {
        val existing = profiles.findByUserId(learner.id)
        when {
            existing != null -> profiles.save(existing.copy(sneType = need, updatedAt = LocalDateTime.now()))
            need != SneType.NONE -> profiles.save(LearnerProfile(user = learner, sneType = need))
        }
    }

    /** What the learner picked during setup. It never replaces what the school recorded. */
    fun saveFromSetup(learner: User, choices: List<String>) {
        val need = choices.firstNotNullOfOrNull { choice -> parse(choice)?.takeIf { it != SneType.NONE } } ?: return
        val recorded = profiles.findByUserId(learner.id)?.sneType
        if (recorded == null || recorded == SneType.NONE) save(learner, need)
    }

    fun saveByStaff(actor: User, learnerId: Long, raw: String?): SneType {
        val need = parseOrRefuse(raw)
        val learner = users.findById(learnerId)
            .orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found") }
        val sameSchool = actor.institutionId != null && actor.institutionId == learner.institutionId
        if (learner.role != UserRole.STUDENT || !(sameSchool || actor.role == UserRole.ADMIN)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Student not in your institution")
        }
        save(learner, need)
        // The need itself is not written to the log.
        auditLogService.log(action = "SUPPORT_NEED_CHANGED", category = "LEARNER", userId = actor.id, detail = "learnerId=$learnerId")
        return need
    }
}
