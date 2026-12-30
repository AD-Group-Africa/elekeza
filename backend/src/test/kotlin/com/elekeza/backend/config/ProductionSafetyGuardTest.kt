package com.elekeza.backend.config

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.boot.DefaultApplicationArguments
import org.springframework.mock.env.MockEnvironment

class ProductionSafetyGuardTest {

    private fun guard(
        ai: String = "real",
        sms: String = "africa_talking",
        email: String = "javamail",
        storage: String = "cloudflare_r2",
        mpesa: String = "live",
        profiles: Array<String> = arrayOf("prod"),
    ): ProductionSafetyGuard {
        val env = MockEnvironment().apply { setActiveProfiles(*profiles) }
        return ProductionSafetyGuard(ai, sms, email, storage, mpesa, env)
    }

    @Test
    fun `safe production defaults have no violations`() {
        assertThat(ProductionSafetyGuard.violations("real", "africa_talking", "javamail", "cloudflare_r2", "live"))
            .isEmpty()
    }

    @Test
    fun `every mock or test selector is rejected in prod`() {
        val issues = ProductionSafetyGuard.violations("mock", "mock", "mock", "mock", "mock")
        assertThat(issues).hasSize(5)
        assertThat(issues.joinToString(" ")).contains("ai.client.type", "sms.provider", "email.provider", "storage.provider", "fees.mpesa-mode")
    }

    @Test
    fun `runner refuses prod with mock providers`() {
        assertThrows(IllegalStateException::class.java) {
            guard(ai = "mock", mpesa = "mock").run(DefaultApplicationArguments())
        }
    }

    @Test
    fun `runner accepts prod with real providers`() {
        guard().run(DefaultApplicationArguments())
    }

    @Test
    fun `runner ignores non-production profiles`() {
        guard(ai = "mock", sms = "mock", email = "mock", storage = "mock", mpesa = "mock", profiles = arrayOf("dev"))
            .run(DefaultApplicationArguments())
    }
}
