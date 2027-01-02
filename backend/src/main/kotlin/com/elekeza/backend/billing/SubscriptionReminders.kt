package com.elekeza.backend.billing

import com.elekeza.backend.auth.GeneratedEmailAddresses
import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRepository
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.common.EmailProvider
import com.elekeza.backend.institution.GuardianLinkRepository
import com.elekeza.backend.notification.Notification
import com.elekeza.backend.notification.NotificationRepository
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Tells the people who pay before a plan ends, when it ends, and when new lessons stop. */
@Service
class SubscriptionReminders(
    private val subscriptions: BillingSubscriptionRepository,
    private val users: UserRepository,
    private val links: GuardianLinkRepository,
    private val notifications: NotificationRepository,
    private val email: EmailProvider,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    enum class Stage { SOON, VERY_SOON, GRACE, LAST_WEEK, ENDED }

    companion object {
        private val DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)

        /** Null when nothing needs saying. A monthly plan skips the two-week notice. */
        fun stageAt(end: Instant, now: Instant, school: Boolean): Stage? {
            val left = Duration.between(now, end)
            return when {
                left > Duration.ofDays(14) -> null
                left > Duration.ofDays(3) -> if (school) Stage.SOON else null
                left > Duration.ZERO -> Stage.VERY_SOON
                left > Duration.ofDays(-7) -> Stage.GRACE
                left > SubscriptionService.GRACE.negated() -> Stage.LAST_WEEK
                else -> Stage.ENDED
            }
        }
    }

    @Scheduled(cron = "0 0 8 * * *", zone = "Africa/Nairobi")
    fun sendDue() {
        val sent = run(Instant.now())
        if (sent > 0) log.info("Sent {} subscription reminders", sent)
    }

    /** Returns how many subscriptions were reminded. */
    fun run(now: Instant): Int =
        subscriptions.findByStatusNotAndCurrentPeriodEndBefore("CANCELLED", now.plus(Duration.ofDays(14)))
            .count { sub ->
                runCatching { remind(sub, now) }
                    .onFailure { log.warn("Subscription reminder {} failed: {}", sub.id, it.javaClass.simpleName) }
                    .getOrDefault(false)
            }

    private fun remind(sub: BillingSubscription, now: Instant): Boolean {
        val end = sub.currentPeriodEnd ?: return false
        val stage = stageAt(end, now, sub.institutionId != null) ?: return false
        val mark = "$stage:${end.epochSecond}"
        if (sub.lastReminder == mark) return false

        // Saved first: a mail server that fails must not cause the same message every day.
        sub.lastReminder = mark
        subscriptions.save(sub)
        val (title, body) = wording(stage, end)
        val link = if (sub.institutionId != null) "/school/payment" else "/guardian/plan"
        payers(sub).forEach { person ->
            notifications.save(Notification(userId = person.id, type = "SUBSCRIPTION", title = title, body = body, link = link))
            if (!GeneratedEmailAddresses.isGenerated(person.email)) runCatching { email.send(person.email, title, body) }
        }
        return true
    }

    private fun payers(sub: BillingSubscription): List<User> {
        val school = sub.institutionId
        if (school != null) return users.findByInstitutionIdAndRole(school, UserRole.SCHOOL_ADMIN).filter { it.active }
        val guardians = links.findByLearnerId(checkNotNull(sub.learnerId)).filter { it.currentlyActive() }.map { it.guardianId }
        return users.findAllById(guardians).filter { it.active }
    }

    private fun wording(stage: Stage, end: Instant): Pair<String, String> {
        val ends = end.atZone(SubscriptionService.ZONE).format(DAY)
        val stops = end.plus(SubscriptionService.GRACE).atZone(SubscriptionService.ZONE).format(DAY)
        val nothingLost = "Existing lessons, progress and records stay open."
        return when (stage) {
            Stage.SOON, Stage.VERY_SOON ->
                "Your Elekeza plan ends on $ends" to "Renew with M-Pesa on the plan page. Paying early adds to the time you have left."
            Stage.GRACE, Stage.LAST_WEEK ->
                "Your Elekeza plan has ended" to "Everything still works until $stops. After that, new lessons cannot be added. $nothingLost"
            Stage.ENDED ->
                "New lessons are paused" to "Your Elekeza plan ended on $ends. Renew to add new lessons. $nothingLost"
        }
    }
}
