package com.elekeza.backend.common

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import java.time.Instant

class SecurityEventsTest {
    private val mailer = mock(SecurityAlertMailer::class.java)
    private val events = SecurityEvents(mailer)
    private val start = Instant.parse("2027-01-05T08:00:00Z")
    private val threshold = SecurityEvent.MFA_FAILED.alertAt

    private fun fail(times: Int, at: Instant) = repeat(times) { events.record(SecurityEvent.MFA_FAILED, 1, "10.0.0.1", at) }
    private fun alerts() = mockingDetails(mailer).invocations.size

    @Test
    fun `alerts once at the threshold, then stays quiet for the cooldown`() {
        fail(threshold - 1, start)
        assertThat(alerts()).isZero()
        fail(1, start)
        assertThat(alerts()).isEqualTo(1)
        fail(threshold * 3, start.plusSeconds(60))
        assertThat(alerts()).isEqualTo(1)
        fail(threshold, start.plus(SecurityEvents.COOLDOWN))
        assertThat(alerts()).isEqualTo(2)
    }

    @Test
    fun `slow trickles do not add up`() {
        repeat(threshold * 3) { i -> fail(1, start.plus(SecurityEvents.WINDOW.plusSeconds(1).multipliedBy(i.toLong()))) }
        assertThat(alerts()).isZero()
    }
}
