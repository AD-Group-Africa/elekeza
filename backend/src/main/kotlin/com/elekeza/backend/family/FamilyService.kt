package com.elekeza.backend.family

import com.elekeza.backend.auth.GeneratedEmailAddresses
import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRepository
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.billing.SubscriptionService
import com.elekeza.backend.common.AuditLogService
import com.elekeza.backend.content.Content
import com.elekeza.backend.content.ContentRepository
import com.elekeza.backend.content.ContentStatus
import com.elekeza.backend.institution.GuardianLink
import com.elekeza.backend.institution.GuardianLinkRepository
import com.elekeza.backend.learner.LessonProgress
import com.elekeza.backend.learner.LessonProgressRepository
import com.elekeza.backend.learner.SupportNeedService
import com.elekeza.backend.privacy.ConsentService
import com.elekeza.backend.privacy.ConsentType
import org.springframework.http.HttpStatus
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.security.SecureRandom
import java.text.Normalizer
import java.time.Instant

/**
 * Children who use Elekeza without a school: their parent adds them, pays for
 * them, and they pick lessons from a library that Elekeza's own team has checked.
 */
@Service
@Transactional
class FamilyService(
    private val users: UserRepository,
    private val links: GuardianLinkRepository,
    private val contents: ContentRepository,
    private val progress: LessonProgressRepository,
    private val supportNeeds: SupportNeedService,
    private val consents: ConsentService,
    private val subscriptions: SubscriptionService,
    private val passwordEncoder: PasswordEncoder,
    private val auditLog: AuditLogService,
) {
    private val random = SecureRandom()

    companion object {
        const val MAX_CHILDREN = 6
    }

    /** Everything here is hidden until the plan is switched on. */
    fun requireEnabled() {
        if (!subscriptions.familyEnabled) throw ResponseStatusException(HttpStatus.NOT_FOUND, "The Family plan is not available yet")
    }

    /** This guardian's children who have no school. A school's learners are covered by the school. */
    fun homeChildren(guardian: User): List<User> {
        val ids = links.findActiveByGuardianId(guardian.id, Instant.now()).map { it.learnerId }.distinct()
        return users.findAllById(ids).filter { it.active && it.institutionId == null && it.role == UserRole.STUDENT }.sortedBy { it.id }
    }

    fun childrenCoveredBySchool(guardian: User): List<User> {
        val ids = links.findActiveByGuardianId(guardian.id, Instant.now()).map { it.learnerId }.distinct()
        return users.findAllById(ids).filter { it.active && it.institutionId != null }.sortedBy { it.id }
    }

    fun ownChild(guardian: User, childId: Long): User =
        homeChildren(guardian).firstOrNull { it.id == childId }
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Child not found")

    /** Creates the child's own sign-in, the link to this parent and the parent's consent, or none of them. */
    fun addChild(guardian: User, name: String?, password: String?, supportNeed: String?, consent: Boolean): User {
        val cleanName = name?.trim()?.replace(Regex("\\s+"), " ").orEmpty()
        if (cleanName.length !in 2..80) refuse("Enter your child's name")
        val secret = password.orEmpty()
        if (secret.length < 8 || secret.none { it.isLetter() } || secret.none { it.isDigit() }) {
            refuse("The password needs at least 8 characters, with a letter and a number")
        }
        if (!consent) refuse("Your child can start only after you agree to how their information is used")
        if (homeChildren(guardian).size >= MAX_CHILDREN) refuse("You can add up to $MAX_CHILDREN children")
        val need = supportNeeds.parseOrRefuse(supportNeed)

        val child = users.save(
            User(email = newSignInName(cleanName), password = passwordEncoder.encode(secret), name = cleanName, role = UserRole.STUDENT)
        )
        links.saveAndFlush(GuardianLink(guardianId = guardian.id, learnerId = child.id, relationship = "PARENT"))
        consents.grant(guardian, ConsentType.LEARNER_DATA_PROCESSING, child.id, source = "ADD_CHILD")
        supportNeeds.save(child, need)
        // Neither the child's name nor the support need is written to the log.
        auditLog.log(action = "FAMILY_CHILD_ADDED", category = "FAMILY", userId = guardian.id, detail = "learnerId=${child.id}")
        return child
    }

    /** Works even while the plan is switched off: the child still learns with this setting. */
    fun changeSupportNeed(guardian: User, childId: Long, need: String?) =
        supportNeeds.saveByParent(guardian, ownChild(guardian, childId), need)

    private fun newSignInName(name: String): String {
        val first = Normalizer.normalize(name.substringBefore(' '), Normalizer.Form.NFD).lowercase().replace(Regex("[^a-z]"), "").ifEmpty { "learner" }
        repeat(20) {
            val candidate = "$first${1000 + random.nextInt(9000)}@${GeneratedEmailAddresses.LEARNER_DOMAIN}"
            if (!users.existsByEmail(candidate)) return candidate
        }
        throw ResponseStatusException(HttpStatus.CONFLICT, "Could not create a sign-in name. Please try again.")
    }

    // ── The lesson library ──────────────────────────────────────────────────

    fun library(): List<Content> = contents.findByFamilyLibraryTrueOrderByTitleAsc().filter { it.status == ContentStatus.READY }

    fun openedBy(child: User): Set<Long> = progress.findByUserIdOrderByCreatedAtDesc(child.id).map { it.contentId }.toSet()

    /** After this the lesson is the child's to keep, whether or not the plan is renewed. */
    fun startLesson(child: User, contentId: Long) {
        if (child.role != UserRole.STUDENT || child.institutionId != null) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Your teacher chooses your lessons")
        }
        val lesson = library().firstOrNull { it.id == contentId }
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Lesson not found")
        if (progress.findByUserIdAndContentId(child.id, lesson.id) != null) return
        if (!subscriptions.childMayStartLessons(child.id)) {
            throw ResponseStatusException(HttpStatus.PAYMENT_REQUIRED, "Ask your parent to renew the Family plan to start new lessons. You can still open the lessons you have.")
        }
        progress.save(LessonProgress(user = child, contentId = lesson.id))
    }

    /** Only lessons written by the platform's own accounts: a school's lessons belong to that school. */
    fun libraryCandidates(): List<Content> {
        val team = users.findByRole(UserRole.ADMIN).map { it.id }
        return contents.findByUserIdInOrderByTitleAsc(team).filter { it.status == ContentStatus.READY }
    }

    fun setInLibrary(actor: User, contentId: Long, included: Boolean) {
        val lesson = libraryCandidates().firstOrNull { it.id == contentId }
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Lesson not found")
        // No teacher stands between these lessons and a child, so the check cannot be skipped.
        if (included && lesson.reviewedAt == null) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Check this lesson and its quiz answers before you add it")
        }
        contents.save(lesson.copy(familyLibrary = included))
        auditLog.log(action = "FAMILY_LIBRARY_CHANGED", category = "FAMILY", userId = actor.id, detail = "content=$contentId included=$included")
    }

    private fun refuse(message: String): Nothing = throw ResponseStatusException(HttpStatus.BAD_REQUEST, message)
}
