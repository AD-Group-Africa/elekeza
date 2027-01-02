package com.elekeza.backend.learner

import com.elekeza.backend.auth.SneType
import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRepository
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.common.AuditLogService
import com.elekeza.backend.institution.GuardianLinkRepository
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.LocalDateTime

/**
 * The learner's support need: it selects the AI writing style and the screen's
 * starting settings. Kept in one place (learner_profiles), whoever records it.
 *
 * Who decides: the school for its own learners, the parent for a child who
 * learns at home. A learner may only choose once, during setup, while neither
 * of them has recorded anything.
 */
@Service
@Transactional
class SupportNeedService(
    private val profiles: LearnerProfileRepository,
    private val users: UserRepository,
    private val auditLogService: AuditLogService,
    private val learners: LearnerRepository,
    private val guardianLinks: GuardianLinkRepository,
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

    /** Whether setup should ask the learner at all. */
    fun learnerMayChoose(learner: User): Boolean {
        if (learner.role != UserRole.STUDENT) return false
        val recorded = profiles.findByUserId(learner.id)?.sneType
        if (recorded != null && recorded != SneType.NONE) return false
        // "No support need" is also an answer when a parent looks after the account.
        if (learner.institutionId == null && guardianLinks.findByLearnerId(learner.id).any { it.currentlyActive() }) return false
        return learners.findByEmail(learner.email).map { !it.onboardingComplete }.orElse(true)
    }

    /** What the learner picked during setup. Ignored when it is not theirs to choose. */
    fun saveFromSetup(learner: User, choices: List<String>) {
        val need = choices.firstNotNullOfOrNull { choice -> parse(choice)?.takeIf { it != SneType.NONE } } ?: return
        if (learnerMayChoose(learner)) save(learner, need)
    }

    fun saveByStaff(actor: User, learnerId: Long, raw: String?): SneType {
        val need = parseOrRefuse(raw)
        val learner = users.findById(learnerId)
            .orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found") }
        val sameSchool = actor.institutionId != null && actor.institutionId == learner.institutionId
        if (learner.role != UserRole.STUDENT || !(sameSchool || actor.role == UserRole.ADMIN)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Student not in your institution")
        }
        return change(actor, learner, need)
    }

    /** The caller has already checked that [child] learns at home and is [parent]'s. */
    fun saveByParent(parent: User, child: User, raw: String?): SneType = change(parent, child, parseOrRefuse(raw))

    private fun change(actor: User, learner: User, need: SneType): SneType {
        save(learner, need)
        // The need itself is not written to the log.
        auditLogService.log(action = "SUPPORT_NEED_CHANGED", category = "LEARNER", userId = actor.id, detail = "learnerId=${learner.id}")
        return need
    }
}
