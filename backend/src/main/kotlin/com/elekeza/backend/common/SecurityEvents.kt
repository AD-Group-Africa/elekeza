package com.elekeza.backend.common

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service
import java.time.Duration
import java.time.Instant

/** [alertAt]: how many within [SecurityEvents.WINDOW] mean someone should look. */
enum class SecurityEvent(val alertAt: Int, val meaning: String) {
    LOGIN_FAILED(30, "failed sign-ins"),
    RATE_LIMITED(10, "sign-in attempts blocked by the rate limit"),
    MFA_FAILED(5, "wrong two-step codes after a correct password"),
    ACCESS_DENIED(40, "requests for pages or data the account may not use"),
}

/**
 * One structured log line per security event (logger name `security`), and one
 * email when a kind of event spikes. Counts are per server process, which fits
 * the single-instance pilot. Never pass an email address, name or secret here.
 */
@Service
class SecurityEvents(private val mailer: SecurityAlertMailer) {
    private val log = LoggerFactory.getLogger("security")
    private val recent = SecurityEvent.entries.associateWith { ArrayDeque<Instant>() }
    private val lastAlert = mutableMapOf<SecurityEvent, Instant>()

    companion object {
        val WINDOW: Duration = Duration.ofMinutes(10)
        val COOLDOWN: Duration = Duration.ofHours(1)
    }

    fun record(event: SecurityEvent, userId: Long? = null, ip: String? = null, now: Instant = Instant.now()) {
        log.warn("event={} userId={} ip={}", event.name, userId ?: "-", ip ?: "-")
        val count = countIfAlertDue(event, now) ?: return
        log.error("alert={} count={} windowMinutes={}", event.name, count, WINDOW.toMinutes())
        mailer.send(event, count)
    }

    @Synchronized
    private fun countIfAlertDue(event: SecurityEvent, now: Instant): Int? {
        val times = recent.getValue(event)
        times.addLast(now)
        while (times.first().isBefore(now.minus(WINDOW)) || times.size > event.alertAt * 10) times.removeFirst()
        val quietUntil = lastAlert[event]?.plus(COOLDOWN)
        if (times.size < event.alertAt || (quietUntil != null && now.isBefore(quietUntil))) return null
        lastAlert[event] = now
        return times.size
    }
}

/** Separate bean so the email is sent off the request thread. */
@Component
class SecurityAlertMailer(
    private val emailProvider: EmailProvider,
    @Value("\${app.security.alert-email:}") private val alertEmail: String,
) {
    @Async
    fun send(event: SecurityEvent, count: Int) {
        if (alertEmail.isBlank()) return
        emailProvider.send(
            alertEmail.trim(),
            "Elekeza security alert: ${event.name}",
            "There were $count ${event.meaning} in the last ${SecurityEvents.WINDOW.toMinutes()} minutes. " +
                "Check the server log for lines from the 'security' logger. " +
                "You will not get another alert of this kind for ${SecurityEvents.COOLDOWN.toMinutes()} minutes."
        )
    }
}
