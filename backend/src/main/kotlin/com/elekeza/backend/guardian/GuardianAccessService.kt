package com.elekeza.backend.guardian

import com.elekeza.backend.auth.User
import com.elekeza.backend.institution.GuardianLink
import com.elekeza.backend.institution.GuardianLinkRepository
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.Instant

/**
 * R-01 — the single server-side authority for "may this adult see this learner?".
 *
 * The SEC-01 defect was three endpoints resolving a guardian link with
 * `findAll().firstOrNull { guardianId == id && learnerId == id }`: matching only
 * the two IDs, so a revoked, deactivated or expired relationship still
 * authorized. Authorization must be derived from **current persisted state** on
 * every request — not from the JWT, which is issued once and stays valid for its
 * whole lifetime.
 *
 * Three rules make the failure mode closed:
 *
 *  1. The predicate is evaluated in SQL (see [GuardianLinkRepository]) against
 *     `is_active`, `revoked_at` and `expires_at`, so a revocation committed by a
 *     school is visible to the very next request with no session refresh.
 *  2. The returned row is re-checked in memory with
 *     [GuardianLink.currentlyActive] — a second, redundant gate in case a future
 *     query drifts from the canonical predicate.
 *  3. Absence of a row is denial. There is no role bypass: an ADMIN token without
 *     a persisted link is refused exactly like any other adult, and a
 *     client-supplied `learnerId` can only ever *select* among the caller's own
 *     active links, never establish one.
 */
@Service
@Transactional(readOnly = true)
class GuardianAccessService(
    private val guardianLinkRepo: GuardianLinkRepository,
) {

    /** Every learner this guardian may currently see, from persisted links only. */
    fun activeLinks(guardian: User, now: Instant = Instant.now()): List<GuardianLink> =
        guardianLinkRepo.findActiveByGuardianId(guardian.id, now)
            .filter { it.currentlyActive(now) }

    /** Learner ids scoped to the caller's currently-active relationships. */
    fun activeWardIds(guardian: User, now: Instant = Instant.now()): Set<Long> =
        activeLinks(guardian, now).map { it.learnerId }.toSet()

    /**
     * The caller's active link to [learnerId], or null. Null means "denied";
     * callers must never treat it as "look the learner up anyway".
     */
    fun activeLink(guardian: User, learnerId: Long, now: Instant = Instant.now()): GuardianLink? =
        guardianLinkRepo.findActiveByGuardianIdAndLearnerId(guardian.id, learnerId, now)
            .firstOrNull { it.currentlyActive(now) }

    /** Fail-closed variant: throws 403 when no currently-active link exists. */
    fun requireActiveLink(guardian: User, learnerId: Long): GuardianLink =
        activeLink(guardian, learnerId)
            ?: throw ResponseStatusException(HttpStatus.FORBIDDEN, "Not authorized for this learner")

    fun isActiveGuardianOf(guardian: User, learnerId: Long): Boolean =
        activeLink(guardian, learnerId) != null
}
