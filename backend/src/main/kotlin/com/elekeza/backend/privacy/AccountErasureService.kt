package com.elekeza.backend.privacy

import com.elekeza.backend.auth.PasswordResetTokenRepository
import com.elekeza.backend.auth.RefreshTokenRepository
import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRepository
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.common.AuditLogService
import com.elekeza.backend.institution.GuardianLinkRepository
import org.springframework.http.HttpStatus
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.Instant
import java.util.UUID

/**
 * Account erasure.
 *
 * What "erasure" means here, deliberately:
 *  * **Identifying data is destroyed** — email, name, phone, gender, password —
 *    and the account is deactivated so it can never be logged into again.
 *  * **Access is destroyed** — every guardian link on either side of the
 *    account is revoked, active consents are withdrawn, refresh tokens and
 *    password-reset tokens are deleted.
 *  * **The row itself survives, anonymised**, because school records (attendance,
 *    submissions, deadlines) reference it. Deleting the row would either break
 *    those records or cascade-delete a school's academic history, which is not
 *    what a guardian consenting to erasure is asking for. The school's records
 *    stay; the person becomes unidentifiable.
 *
 *  * **What describes the person is destroyed too** — support needs, preferences,
 *    staff notes, messages and the free text in school records. See
 *    [PersonalDataEraser] for the exact list and what it leaves.
 *
 * This is a defensible technical position, not a legal ruling. A Kenyan
 * data-protection review may require more (e.g. actual deletion of academic
 * rows after a retention window) — see docs/engineering/ENGINEERING.md and
 * docs/product/PRODUCT.md.
 */
@Service
class AccountErasureService(
    private val userRepository: UserRepository,
    private val guardianLinkRepository: GuardianLinkRepository,
    private val refreshTokenRepository: RefreshTokenRepository,
    private val passwordResetTokenRepository: PasswordResetTokenRepository,
    private val consentRepository: ConsentRepository,
    private val erasureLogRepository: ErasureLogRepository,
    private val personalDataEraser: PersonalDataEraser,
    private val passwordEncoder: PasswordEncoder,
    private val auditLogService: AuditLogService
) {
    companion object {
        const val ERASED_EMAIL_PREFIX = "erased-"
        const val ERASED_NAME = "Erased account"
    }

    data class ErasureResult(
        val userId: Long,
        val alreadyErased: Boolean,
        val linksRevoked: Int,
        val consentsWithdrawn: Int,
        /** Refresh tokens deleted. Erasure also deactivates the account, so an
         *  unexpired access cookie stops authenticating on its next request. */
        val refreshTokensDeleted: Int,
        /** Rows deleted or blanked by [PersonalDataEraser]. */
        val personalRecordsRemoved: Int
    )

    @Transactional
    fun erase(target: User, actorId: Long?, reason: String): ErasureResult {
        if (target.email.startsWith(ERASED_EMAIL_PREFIX)) {
            // Idempotent: erasing an already-erased account is not an error and
            // must not overwrite the original evidence row. The personal data is
            // swept again, which also completes erasures made before the sweep existed.
            val removed = personalDataEraser.eraseFor(target.id)
            erasureLogRepository.save(
                ErasureLog(
                    userId = target.id,
                    actorId = actorId,
                    reason = reason.trim().take(255).ifEmpty { "ALREADY_ERASED" },
                    completedAt = Instant.now(),
                    alreadyErased = true,
                    personalRecordsRemoved = removed
                )
            )
            return ErasureResult(target.id, alreadyErased = true, 0, 0, 0, removed)
        }

        val now = Instant.now()

        // 1. Destroy access on both sides of every guardianship.
        val revokedAsGuardian = guardianLinkRepository.revokeAllForGuardian(target.id, now)
        val revokedAsLearner = guardianLinkRepository.revokeAllForLearner(target.id, now)
        val linksRevoked = revokedAsGuardian + revokedAsLearner

        // 2. Withdraw consents (history is kept — it is the proof they existed).
        val consentsWithdrawn = consentRepository.withdrawAllFor(target.id, now)

        // 3. Remove session and reset artefacts.
        val tokensBefore = refreshTokenRepository.countByUser(target)
        refreshTokenRepository.deleteByUser(target)
        passwordResetTokenRepository.deleteByUserId(target.id)

        // 4. Remove what other tables say about this person.
        val personalRecordsRemoved = personalDataEraser.eraseFor(target.id)

        // 5. Scrub identity. A random password is written so even an accidental
        //    reactivation cannot be logged into with a known/blank secret.
        userRepository.anonymize(
            id = target.id,
            email = "$ERASED_EMAIL_PREFIX${target.id}@erased.invalid",
            name = ERASED_NAME,
            password = passwordEncoder.encode(UUID.randomUUID().toString()),
            updatedAt = now
        )

        erasureLogRepository.save(
            ErasureLog(
                userId = target.id,
                actorId = actorId,
                reason = reason.trim().take(255).ifEmpty { "USER_REQUEST" },
                requestedAt = now,
                completedAt = Instant.now(),
                linksRevoked = linksRevoked,
                consentsWithdrawn = consentsWithdrawn,
                personalRecordsRemoved = personalRecordsRemoved
            )
        )

        auditLogService.log(
            action = "ACCOUNT_ERASED",
            category = "PRIVACY",
            userId = actorId,
            detail = "targetUserId=${target.id} linksRevoked=$linksRevoked consentsWithdrawn=$consentsWithdrawn " +
                "refreshTokensRevoked=$tokensBefore personalRecordsRemoved=$personalRecordsRemoved"
        )

        return ErasureResult(
            userId = target.id,
            alreadyErased = false,
            linksRevoked = linksRevoked,
            consentsWithdrawn = consentsWithdrawn,
            refreshTokensDeleted = tokensBefore.toInt(),
            personalRecordsRemoved = personalRecordsRemoved
        )
    }

    /** Self-service erasure. */
    @Transactional
    fun eraseSelf(actor: User, reason: String?): ErasureResult =
        erase(target = actor, actorId = actor.id, reason = reason ?: "USER_REQUEST")

    /**
     * Administrative erasure of another account.
     *
     *  * Platform ADMIN: any other account.
     *  * SCHOOL_ADMIN: a STUDENT, TEACHER or GUARDIAN in its own school only.
     *
     * The school scope is enforced here, not only at the controller, so every
     * caller passes through the same rule.
     */
    @Transactional
    fun eraseByAdmin(actor: User, targetUserId: Long, reason: String?): ErasureResult {
        val target = userRepository.findById(targetUserId).orElseThrow {
            ResponseStatusException(HttpStatus.NOT_FOUND, "User not found")
        }
        if (target.id == actor.id) {
            throw ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Use the self-service erasure endpoint for your own account"
            )
        }
        when (actor.role) {
            UserRole.ADMIN -> Unit
            UserRole.SCHOOL_ADMIN -> {
                val sameSchool = target.institutionId != null && target.institutionId == actor.institutionId
                val managedRole = target.role in setOf(UserRole.STUDENT, UserRole.TEACHER, UserRole.GUARDIAN)
                if (!sameSchool || !managedRole) {
                    throw ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "A school administrator can erase only learner, teacher or guardian accounts in its own school"
                    )
                }
            }
            else -> throw ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Only an administrator can erase another account"
            )
        }
        return erase(target, actor.id, reason ?: "ADMIN_REQUEST")
    }

    /**
     * Erasure evidence for one account. The log stores reasons and counts, never
     * names or contact details, so this is safe to show the account holder.
     */
    fun historyFor(userId: Long): List<Map<String, Any?>> =
        erasureLogRepository.findByUserIdOrderByRequestedAtDesc(userId).map {
            mapOf(
                "id" to it.id,
                "reason" to it.reason,
                "requestedAt" to it.requestedAt,
                "completedAt" to it.completedAt,
                "linksRevoked" to it.linksRevoked,
                "consentsWithdrawn" to it.consentsWithdrawn,
                "alreadyErased" to it.alreadyErased
            )
        }
}
