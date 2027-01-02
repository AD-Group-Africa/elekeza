package com.elekeza.backend.accessibility

import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRepository
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.learner.LearnerProfileRepository
import com.elekeza.backend.learner.SupportNeedService
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException

/**
 * Accessibility profile service. Everyone controls all of their own settings.
 * Staff of a learner's school, and the parent of a child who learns at home,
 * may change only [AccessibilityProfile.HELPER_KEYS] for that learner.
 * Guardians of a school's learner may read the settings. Settings are validated
 * against [AccessibilityProfile.ALLOWED_KEYS] — unknown keys are rejected.
 */
@Service
@Transactional
class AccessibilityProfileService(
    private val profileRepository: AccessibilityProfileRepository,
    private val userRepository: UserRepository,
    private val guardianLinkRepository: com.elekeza.backend.institution.GuardianLinkRepository,
    private val objectMapper: ObjectMapper,
    private val learnerProfiles: LearnerProfileRepository,
    private val supportNeeds: SupportNeedService,
) {
    data class SettingsRequest(val settings: Map<String, Any>)

    fun getProfile(actor: User, userId: Long): Map<String, Any> {
        requireReadAccess(actor, userId)
        val profile = profileRepository.findByUserId(userId)
        val settings: JsonNode = profile?.let { objectMapper.readTree(it.settings) } ?: objectMapper.createObjectNode()
        return mapOf(
            "userId" to userId,
            // Only what someone chose. The starting settings follow from supportStyle.
            "settings" to settings,
            "supportStyle" to SupportNeedService.styleOf(learnerProfiles.findByUserId(userId)?.sneType),
            // True only for a learner who is still setting up and whom nobody has set up yet.
            "mayChooseSupport" to (actor.id == userId && supportNeeds.learnerMayChoose(actor)),
        )
    }

    fun updateProfile(actor: User, userId: Long, req: SettingsRequest): Map<String, Any> {
        requireWriteAccess(actor, userId, req.settings.keys)
        // Validate the whole map before persisting anything.
        req.settings.forEach { (key, value) ->
            val spec = AccessibilityProfile.ALLOWED_KEYS[key]
                ?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown accessibility setting: $key")
            val valid = when {
                spec == setOf("boolean") -> value is Boolean
                spec == setOf("number:0.9-2.0") -> value is Number && value.toDouble() in 0.9..2.0
                spec == setOf("number:0.5-2.0") -> value is Number && value.toDouble() in 0.5..2.0
                else -> value is String && value in spec
            }
            if (!valid) {
                throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid value for accessibility setting: $key")
            }
        }
        val existing = profileRepository.findByUserId(userId)
        val merged: String = if (existing == null) {
            objectMapper.writeValueAsString(req.settings)
        } else {
            val node = objectMapper.readTree(existing.settings)
            val mergedNode = objectMapper.createObjectNode()
            node.fieldNames().forEachRemaining { name -> mergedNode.set<JsonNode>(name, node.get(name)) }
            req.settings.forEach { (k, v) ->
                mergedNode.set<JsonNode>(k, objectMapper.valueToTree(v))
            }
            objectMapper.writeValueAsString(mergedNode)
        }
        val saved = profileRepository.save(
            AccessibilityProfile(
                id = existing?.id ?: 0,
                userId = userId,
                settings = merged,
                updatedBy = actor.id,
            )
        )
        return mapOf("userId" to userId, "settings" to objectMapper.readTree(saved.settings))
    }

    private fun targetExists(userId: Long): User? = userRepository.findById(userId).orElse(null)

    private fun requireReadAccess(actor: User, userId: Long) {
        if (actor.id == userId) return
        if (targetExists(userId) == null) throw ResponseStatusException(HttpStatus.NOT_FOUND, "User not found")
        when (actor.role) {
            UserRole.ADMIN -> return
            UserRole.TEACHER, UserRole.SCHOOL_ADMIN -> {
                val target = targetExists(userId)!!
                if (actor.institutionId != null && actor.institutionId == target.institutionId) return
            }
            UserRole.GUARDIAN -> {
                if (guardianLinkRepository.findByGuardianId(actor.id)
                        .any { it.learnerId == userId && it.currentlyActive() }
                ) return
            }
            else -> {}
        }
        throw ResponseStatusException(HttpStatus.FORBIDDEN, "Not authorized to view this accessibility profile")
    }

    private fun requireWriteAccess(actor: User, userId: Long, keys: Set<String>) {
        if (actor.id == userId) return
        val target = targetExists(userId) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "User not found")
        if (actor.role == UserRole.ADMIN) return
        val helps = target.role == UserRole.STUDENT && when (actor.role) {
            UserRole.TEACHER, UserRole.SCHOOL_ADMIN -> actor.institutionId != null && actor.institutionId == target.institutionId
            UserRole.GUARDIAN -> target.institutionId == null &&
                guardianLinkRepository.findByGuardianId(actor.id).any { it.learnerId == userId && it.currentlyActive() }
            else -> false
        }
        if (!helps) throw ResponseStatusException(HttpStatus.FORBIDDEN, "Not authorized to change this accessibility profile")
        if (!AccessibilityProfile.HELPER_KEYS.containsAll(keys)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You can change only the font and the text spacing. The learner chooses the rest.")
        }
    }
}

@RestController
@RequestMapping("/api/accessibility-profiles")
class AccessibilityProfileController(
    private val service: AccessibilityProfileService,
) {
    @GetMapping("/{userId}")
    fun get(@AuthenticationPrincipal actor: User, @PathVariable userId: Long) =
        ResponseEntity.ok(service.getProfile(actor, userId))

    @PutMapping("/{userId}")
    fun update(
        @AuthenticationPrincipal actor: User,
        @PathVariable userId: Long,
        @RequestBody req: AccessibilityProfileService.SettingsRequest,
    ) = ResponseEntity.ok(service.updateProfile(actor, userId, req))
}
