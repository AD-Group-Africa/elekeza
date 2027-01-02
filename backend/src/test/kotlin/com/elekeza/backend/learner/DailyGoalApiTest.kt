package com.elekeza.backend.learner

import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.testutil.ApiTestSupport
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Transactional
class DailyGoalApiTest : ApiTestSupport() {

    @Autowired lateinit var progress: LessonProgressRepository

    @Test
    fun `the daily goal counts today's finished lessons and what is left to do`() {
        val learner = createUser("goal-${System.nanoTime()}@test.local", "pass1234", "Goal", UserRole.STUDENT)
        fun lesson(id: Long, finished: LocalDateTime?) =
            progress.save(LessonProgress(user = learner, contentId = id, completed = finished != null, completedAt = finished))
        lesson(900_001, LocalDateTime.now())
        lesson(900_002, LocalDateTime.now().minusDays(3))
        lesson(900_003, null)

        val body = get("/api/gamification/student", login(learner.email, "pass1234")).body!!
        assertThat(body["completedToday"].asInt()).isEqualTo(1)
        assertThat(body["lessonsToDo"].asInt()).isEqualTo(1)
    }
}
