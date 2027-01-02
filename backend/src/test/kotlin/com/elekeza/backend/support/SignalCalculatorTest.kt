package com.elekeza.backend.support

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant

class SignalCalculatorTest {

    private fun input(
        recentScores: List<Double> = emptyList(),
        daysSinceLastActivity: Long? = null,
        hasAssignments: Boolean = true,
        latestWrongAnswers: Int = 0,
        daysSinceFirstAssigned: Long? = null,
    ) = LearnerSignalInput(
        learnerId = 1L,
        name = "Amina",
        recentScores = recentScores,
        daysSinceLastActivity = daysSinceLastActivity,
        hasAssignments = hasAssignments,
        latestWrongAnswers = latestWrongAnswers,
        daysSinceFirstAssigned = daysSinceFirstAssigned,
    )

    @Test
    fun `flags low performance when most recent scores are below threshold`() {
        val signals = SignalCalculator.computeSignals(input(recentScores = listOf(40.0, 35.0, 90.0)))
        assertThat(signals.map { it.type }).contains(SignalType.LOW_PERFORMANCE)
        assertThat(signals.first { it.type == SignalType.LOW_PERFORMANCE }.reason)
            .contains("below the 50% support threshold")
    }

    @Test
    fun `does not flag low performance for generally good scores`() {
        val signals = SignalCalculator.computeSignals(input(recentScores = listOf(80.0, 90.0, 45.0)))
        assertThat(signals.map { it.type }).doesNotContain(SignalType.LOW_PERFORMANCE)
    }

    @Test
    fun `flags declining performance when the latest score drops sharply`() {
        val signals = SignalCalculator.computeSignals(input(recentScores = listOf(45.0, 80.0)))
        assertThat(signals.map { it.type }).contains(SignalType.DECLINING)
        assertThat(signals.first { it.type == SignalType.DECLINING }.reason)
            .contains("dropped more than 20 points")
    }

    @Test
    fun `does not flag decline when the drop is small or the latest score is healthy`() {
        assertThat(SignalCalculator.computeSignals(input(recentScores = listOf(70.0, 80.0))).map { it.type })
            .doesNotContain(SignalType.DECLINING)
        assertThat(SignalCalculator.computeSignals(input(recentScores = listOf(75.0, 40.0))).map { it.type })
            .doesNotContain(SignalType.DECLINING)
    }

    @Test
    fun `flags repeated failures from the latest attempt`() {
        val signals = SignalCalculator.computeSignals(input(latestWrongAnswers = 4))
        assertThat(signals.map { it.type }).contains(SignalType.REPEATED_FAILURES)
        assertThat(signals.first { it.type == SignalType.REPEATED_FAILURES }.reason).contains("4 questions wrong")
    }

    @Test
    fun `does not flag repeated failures for a strong attempt`() {
        assertThat(SignalCalculator.computeSignals(input(latestWrongAnswers = 1)).map { it.type })
            .doesNotContain(SignalType.REPEATED_FAILURES)
    }

    @Test
    fun `flags inactivity after the threshold with assigned work`() {
        val signals = SignalCalculator.computeSignals(input(daysSinceLastActivity = 20))
        assertThat(signals.map { it.type }).contains(SignalType.INACTIVITY)
        assertThat(signals.first { it.type == SignalType.INACTIVITY }.reason).contains("20 days")
    }

    @Test
    fun `flags never-started learners who have assigned work`() {
        val signals = SignalCalculator.computeSignals(input(daysSinceLastActivity = null, daysSinceFirstAssigned = 14))
        assertThat(signals.map { it.type }).contains(SignalType.INACTIVITY)
    }

    @Test
    fun `a lesson assigned days ago is not yet inactivity`() {
        assertThat(SignalCalculator.computeSignals(input(daysSinceFirstAssigned = 3))).isEmpty()
    }

    @Test
    fun `a signal comes back only on something new`() {
        val now = Instant.now()
        fun daysAgo(days: Long) = now.minus(Duration.ofDays(days))
        fun flag(type: SignalType, status: SignalStatus, reviewedAt: Instant? = null) =
            SupportFlag(learnerId = 1, signalType = type, status = status, reasons = "r", reviewedAt = reviewedAt)
        fun raise(type: SignalType, flags: List<SupportFlag>, evidence: Instant?) =
            SupportService.mayRaise(type, flags, evidence, now)
        val low = SignalType.LOW_PERFORMANCE
        val idle = SignalType.INACTIVITY

        assertThat(raise(low, emptyList(), daysAgo(1))).isTrue()
        assertThat(raise(low, listOf(flag(low, SignalStatus.OPEN)), now)).isFalse()
        assertThat(raise(low, listOf(flag(low, SignalStatus.ACKNOWLEDGED, daysAgo(9))), now)).isFalse()

        val dismissed = listOf(flag(low, SignalStatus.DISMISSED, daysAgo(5)))
        assertThat(raise(low, dismissed, daysAgo(6))).describedAs("same quiz as before").isFalse()
        assertThat(raise(low, dismissed, daysAgo(1))).describedAs("a later quiz").isTrue()

        assertThat(raise(idle, listOf(flag(idle, SignalStatus.DISMISSED, daysAgo(13))), daysAgo(30))).isFalse()
        assertThat(raise(idle, listOf(flag(idle, SignalStatus.DISMISSED, daysAgo(14))), daysAgo(30))).isTrue()
    }

    @Test
    fun `does not flag inactivity when there is no assigned work`() {
        val signals = SignalCalculator.computeSignals(input(daysSinceLastActivity = 30, hasAssignments = false))
        assertThat(signals.map { it.type }).doesNotContain(SignalType.INACTIVITY)
    }

    @Test
    fun `clean learner produces no signals`() {
        val signals = SignalCalculator.computeSignals(input(
            recentScores = listOf(85.0, 92.0, 78.0),
            daysSinceLastActivity = 2,
            hasAssignments = true,
            latestWrongAnswers = 1,
        ))
        assertThat(signals).isEmpty()
    }

    @Test
    fun `every signal carries a human-readable reason`() {
        val signals = SignalCalculator.computeSignals(input(
            recentScores = listOf(35.0, 30.0),
            daysSinceLastActivity = 21,
            latestWrongAnswers = 5,
        ))
        assertThat(signals).isNotEmpty()
        signals.forEach { s ->
            assertThat(s.reason).isNotBlank()
            assertThat(s.reason).startsWith("Amina")
        }
    }
}
