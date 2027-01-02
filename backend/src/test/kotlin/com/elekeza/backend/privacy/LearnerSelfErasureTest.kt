package com.elekeza.backend.privacy

import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.testutil.ApiTestSupport
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.transaction.annotation.Transactional

@Transactional
class LearnerSelfErasureTest : ApiTestSupport() {

    @Test
    fun `a learner cannot erase their own account`() {
        val learner = createUser("self-erase-${System.nanoTime()}@test.local", "pass1234", "Learner", UserRole.STUDENT)
        val out = postJson("/api/privacy/erasure", """{}""", login(learner.email, "pass1234"))
        assertThat(out.status).isEqualTo(403)
        assertThat(out.bodyText).contains("Ask your parent")
        assertThat(userRepo.findById(learner.id).get().active).isTrue()
    }
}
