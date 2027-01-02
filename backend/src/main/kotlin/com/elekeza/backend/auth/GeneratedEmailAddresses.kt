package com.elekeza.backend.auth

/**
 * Login names Elekeza invents for people without an email address. They look
 * like addresses but have no mailbox we control, so nothing may ever be mailed
 * to them: a password reset link sent there could reach a stranger.
 */
object GeneratedEmailAddresses {
    const val LEARNER_DOMAIN = "elekeza.school"
    const val GUARDIAN_DOMAIN = "placeholder.elekeza.app"
    private const val ERASED_DOMAIN = "erased.invalid"

    private val DOMAINS = setOf(LEARNER_DOMAIN, GUARDIAN_DOMAIN, ERASED_DOMAIN)

    fun isGenerated(email: String): Boolean =
        email.trim().lowercase().substringAfterLast('@', "") in DOMAINS
}
