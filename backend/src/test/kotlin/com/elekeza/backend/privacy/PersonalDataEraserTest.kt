package com.elekeza.backend.privacy

import com.elekeza.backend.accessibility.AccessibilityProfile
import com.elekeza.backend.accessibility.AccessibilityProfileRepository
import com.elekeza.backend.auth.SneType
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.learner.LearnerProfile
import com.elekeza.backend.learner.LearnerProfileRepository
import com.elekeza.backend.notification.Notification
import com.elekeza.backend.notification.NotificationRepository
import com.elekeza.backend.support.SignalType
import com.elekeza.backend.support.SupportFlag
import com.elekeza.backend.support.SupportFlagRepository
import com.elekeza.backend.testutil.ApiTestSupport
import jakarta.persistence.EntityManager
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional

@Transactional
class PersonalDataEraserTest : ApiTestSupport() {

    @Autowired lateinit var erasure: AccountErasureService
    @Autowired lateinit var eraser: PersonalDataEraser
    @Autowired lateinit var erasureLogs: ErasureLogRepository
    @Autowired lateinit var profiles: LearnerProfileRepository
    @Autowired lateinit var accessibility: AccessibilityProfileRepository
    @Autowired lateinit var flags: SupportFlagRepository
    @Autowired lateinit var notifications: NotificationRepository
    @Autowired lateinit var entityManager: EntityManager

    private fun learnerWithData(tag: String) =
        createUser("$tag-${System.nanoTime()}@test.local", "pass1234", "Learner $tag", UserRole.STUDENT, 1).also {
            profiles.save(LearnerProfile(user = it, sneType = SneType.DYSLEXIA))
            accessibility.save(AccessibilityProfile(userId = it.id))
            flags.save(SupportFlag(learnerId = it.id, signalType = SignalType.INACTIVITY, reasons = "Away often"))
            notifications.save(Notification(userId = it.id, type = "TEST", title = "t", body = "b"))
        }

    @Test
    fun `erasing a learner removes support needs, notes and messages, and only theirs`() {
        val erased = learnerWithData("erase")
        val kept = learnerWithData("keep")

        val result = erasure.erase(erased, erased.id, "TEST")
        entityManager.clear()

        assertThat(result.personalRecordsRemoved).isGreaterThanOrEqualTo(4)
        assertThat(profiles.findByUserId(erased.id)).isNull()
        assertThat(accessibility.findByUserId(erased.id)).isNull()
        assertThat(flags.findAll().filter { it.learnerId == erased.id }).isEmpty()
        assertThat(notifications.findByUserIdOrderByCreatedAtDesc(erased.id)).isEmpty()
        assertThat(erasureLogs.findByUserIdOrderByRequestedAtDesc(erased.id).first().personalRecordsRemoved)
            .isEqualTo(result.personalRecordsRemoved)

        assertThat(profiles.findByUserId(kept.id)?.sneType).isEqualTo(SneType.DYSLEXIA)
        assertThat(notifications.findByUserIdOrderByCreatedAtDesc(kept.id)).hasSize(1)
    }

    @Test
    fun `every erasure statement is valid against the current entities`() {
        // Fails when an entity or field is renamed without updating the eraser.
        assertThat(eraser.eraseFor(-1)).isZero()
    }
}
