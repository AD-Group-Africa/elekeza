package com.elekeza.backend.learner

import com.elekeza.backend.auth.SneType
import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.institution.Institution
import com.elekeza.backend.institution.InstitutionRepository
import com.elekeza.backend.testutil.ApiTestSupport
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional

@Transactional
class SupportNeedTest : ApiTestSupport() {

    @Autowired lateinit var profiles: LearnerProfileRepository
    @Autowired lateinit var institutions: InstitutionRepository

    private val password = "pass1234"
    private val n = System.nanoTime()
    private lateinit var teacher: User
    private lateinit var learner: User

    @BeforeEach
    fun setup() {
        val school = institutions.save(Institution(name = "Need School $n")).id
        teacher = createUser("need-teacher-$n@test.local", password, "Need Teacher", UserRole.TEACHER, school)
        learner = createUser("need-learner-$n@test.local", password, "Need Learner", UserRole.STUDENT, school)
    }

    private fun needOf(user: User) = profiles.findByUserId(user.id)?.sneType
    private fun styleOf(user: User) =
        get("/api/accessibility-profiles/${user.id}", login(user.email, password)).body!!["supportStyle"].asText()
    private fun setup(profile: String) = postJson(
        "/api/onboarding/profile",
        """{"preferredLanguage":"en","ageGroup":"CHILD","cognitiveProfiles":["$profile"]}""",
        login(learner.email, password)
    )
    private fun change(actor: User, need: String) = putJson(
        "/api/teacher/student/${learner.id}/support-need", """{"sneType":"$need"}""", login(actor.email, password)
    )

    @Test
    fun `the need chosen when a teacher adds a learner is saved`() {
        val email = "need-new-$n@test.local"
        val created = postJson(
            "/api/teacher/student",
            """{"email":"$email","fullName":"New","password":"$password","sneType":"INTELLECTUAL"}""",
            login(teacher.email, password)
        )
        assertThat(created.body!!["sneType"].asText()).isEqualTo("INTELLECTUAL_DISABILITY")
        assertThat(needOf(userRepo.findByEmail(email)!!)).isEqualTo(SneType.INTELLECTUAL_DISABILITY)
    }

    @Test
    fun `an unknown need is refused before the account is made`() {
        val email = "need-bad-$n@test.local"
        val out = postJson(
            "/api/teacher/student",
            """{"email":"$email","fullName":"Bad","password":"$password","sneType":"SOMETHING"}""",
            login(teacher.email, password)
        )
        assertThat(out.status).isEqualTo(400)
        assertThat(userRepo.findByEmail(email)).isNull()
    }

    @Test
    fun `a learner's own setup choice reaches the tutor and the screen, under a neutral name`() {
        assertThat(styleOf(learner)).isEqualTo("standard")
        assertThat(setup("dyslexia").status).isEqualTo(200)
        assertThat(needOf(learner)).isEqualTo(SneType.DYSLEXIA)
        assertThat(styleOf(learner)).isEqualTo("clear_text")
    }

    @Test
    fun `setup does not replace what the school recorded`() {
        assertThat(change(teacher, "AUTISM").status).isEqualTo(200)
        setup("adhd")
        assertThat(needOf(learner)).isEqualTo(SneType.AUTISM)
    }

    private fun mayChoose() =
        get("/api/accessibility-profiles/${learner.id}", login(learner.email, password)).body!!["mayChooseSupport"].asBoolean()

    @Test
    fun `a learner chooses once, during setup`() {
        assertThat(mayChoose()).isTrue()
        setup("none")
        assertThat(postJson("/api/onboarding/complete", "{}", login(learner.email, password)).status).isEqualTo(200)
        assertThat(mayChoose()).isFalse()
        setup("adhd")
        assertThat(needOf(learner)).isNull()
    }

    @Test
    fun `only the learner's own school may change it`() {
        val other = institutions.save(Institution(name = "Other $n")).id
        val outsider = createUser("need-outsider-$n@test.local", password, "Outsider", UserRole.TEACHER, other)
        assertThat(change(outsider, "ADHD").status).isEqualTo(403)
        assertThat(change(learner, "ADHD").status).isEqualTo(403)
        assertThat(needOf(learner)).isNull()
    }

    @Test
    fun `setup finishes without the optional reading check`() {
        setup("none")
        assertThat(postJson("/api/onboarding/complete", "{}", login(learner.email, password)).status).isEqualTo(200)
    }
}
