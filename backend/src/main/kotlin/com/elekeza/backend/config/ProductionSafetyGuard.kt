package com.elekeza.backend.config

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.core.env.Environment
import org.springframework.stereotype.Component

/**
 * Fail-closed guard for the production profile.
 *
 * A production host must never accidentally run with a mock AI client, fake
 * payments, or in-memory notification/storage providers. The development and
 * test profiles remain free to use mocks; only the "prod" profile is checked.
 * The application refuses to finish startup when any selector is unsafe.
 */
@Component
class ProductionSafetyGuard(
    @Value("\${ai.client.type:real}") private val aiClientType: String,
    @Value("\${sms.provider:africa_talking}") private val smsProvider: String,
    @Value("\${email.provider:javamail}") private val emailProvider: String,
    @Value("\${storage.provider:cloudflare_r2}") private val storageProvider: String,
    @Value("\${fees.mpesa-mode:live}") private val mpesaMode: String,
    private val environment: Environment,
) : ApplicationRunner {

    private val log = LoggerFactory.getLogger(ProductionSafetyGuard::class.java)

    override fun run(args: ApplicationArguments) {
        val profiles = environment.activeProfiles.toList()
        if (profiles.none { it.trim().equals("prod", ignoreCase = true) }) return

        val problems = violations(aiClientType, smsProvider, emailProvider, storageProvider, mpesaMode)
        if (problems.isNotEmpty()) {
            throw IllegalStateException(
                "Refusing to start with the prod profile: mock/test providers are not allowed. " +
                    problems.joinToString("; ")
            )
        }
        log.info(
            "Production provider guard passed (AI={}, SMS={}, email={}, storage={}, M-Pesa mode={}).",
            aiClientType, smsProvider, emailProvider, storageProvider, mpesaMode
        )
    }

    companion object {
        /** Pure decision function so every forbidden production selector is unit-tested. */
        fun violations(
            aiClientType: String,
            smsProvider: String,
            emailProvider: String,
            storageProvider: String,
            mpesaMode: String,
        ): List<String> = buildList {
            if (!aiClientType.trim().equals("real", ignoreCase = true)) {
                add("ai.client.type must be 'real' (got '$aiClientType')")
            }
            listOf(
                "sms.provider" to smsProvider,
                "email.provider" to emailProvider,
                "storage.provider" to storageProvider,
            ).forEach { (name, value) ->
                val clean = value.trim().lowercase()
                if (clean.isBlank() || clean == "mock") {
                    add("$name must not be blank or 'mock' (got '$value')")
                }
            }
            if (!mpesaMode.trim().equals("live", ignoreCase = true)) {
                add("fees.mpesa-mode must be 'live' (got '$mpesaMode')")
            }
        }
    }
}
