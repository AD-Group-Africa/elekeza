package com.elekeza.backend.institution

import com.elekeza.backend.auth.PasswordResetTokenRepository
import com.elekeza.backend.auth.RefreshTokenRepository
import com.elekeza.backend.auth.SneType
import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.learner.LearnerProfileRepository
import com.elekeza.backend.testutil.ApiTestSupport
import jakarta.servlet.http.Cookie
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.mock.web.MockMultipartFile
import java.util.UUID

/**
 * Sprint 2 (2026-12-14) regression suite for the learner CSV import.
 *
 * Before this change the importer read `grade` and `guardianPhone` and then
 * discarded both, and an unknown `sneType` silently became NONE. These tests
 * pin the corrected contract: valid values are persisted, invalid values fail
 * the row with an actionable field error, and a rejected row creates nothing.
 */
class InstitutionCsvImportTest : ApiTestSupport() {

    @Autowired lateinit var institutionRepo: InstitutionRepository
    @Autowired lateinit var profileRepo: LearnerProfileRepository
    @Autowired lateinit var linkRepo: GuardianLinkRepository
    @Autowired lateinit var refreshTokenRepo: RefreshTokenRepository
    @Autowired lateinit var resetTokenRepo: PasswordResetTokenRepository

    private lateinit var inst: Institution
    private lateinit var admin: User
    private lateinit var session: Cookie

    private val tag: String = UUID.randomUUID().toString().filter { it.isLetter() }.take(8).ifBlank { "tag" }

    @BeforeEach
    fun setUp() {
        inst = institutionRepo.save(
            Institution(
                name = "Import Test School $tag",
                type = "SCHOOL",
                county = "Nairobi",
                plan = "STARTER",
                maxStudents = 100,
                maxTeachers = 10,
                contactEmail = "import-school-$tag@example.com",
                isActive = true,
            )
        )
        admin = createUser("import-admin-$tag@example.com", "ImportPass1", "Import Admin", UserRole.SCHOOL_ADMIN, inst.id)
        session = login(admin.email, "ImportPass1")
    }

    @AfterEach
    fun tearDown() {
        val students = userRepo.findByInstitutionIdAndRole(inst.id, UserRole.STUDENT)
        val guardians = userRepo.findByInstitutionIdAndRole(inst.id, UserRole.GUARDIAN)
        val learnerIds = students.map { it.id }.toSet()
        val guardianIds = guardians.map { it.id }.toSet()
        linkRepo.findAll()
            .filter { it.learnerId in learnerIds || it.guardianId in guardianIds }
            .forEach { linkRepo.delete(it) }
        profileRepo.findByUserIdIn(students.map { it.id }).forEach { profileRepo.delete(it) }
        (students + guardians + listOf(admin)).forEach { user ->
            refreshTokenRepo.deleteByUser(user)
            resetTokenRepo.deleteByUserId(user.id)
            userRepo.delete(user)
        }
        institutionRepo.findById(inst.id).ifPresent { institutionRepo.delete(it) }
    }

    @Test
    fun `valid import persists grade sne type and guardian phone`() {
        val out = upload(
            dataRow("Ami$tag", "Test", "Grade 4", "DYSLEXIA",
                "guardian-$tag@example.com", "+254 712 345 678", "Guardian $tag", "Mother")
        )

        assertThat(out.status).isEqualTo(200)
        assertThat(out.body!!["succeededRows"].asInt()).isEqualTo(1)
        assertThat(out.body!!["failedRows"].asInt()).isEqualTo(0)

        val learner = userRepo.findByEmail(learnerEmail("Ami$tag", "Test"))
        assertThat(learner).isNotNull
        val profile = profileRepo.findByUserId(learner!!.id)
        assertThat(profile).isNotNull
        assertThat(profile!!.gradeLevel).isEqualTo("Grade 4")
        assertThat(profile.sneType).isEqualTo(SneType.DYSLEXIA)

        val guardian = userRepo.findByEmail("guardian-$tag@example.com")
        assertThat(guardian).isNotNull
        assertThat(guardian!!.role).isEqualTo(UserRole.GUARDIAN)
        assertThat(guardian.phone).isEqualTo("+254712345678")
        assertThat(linkRepo.findAll().any { it.guardianId == guardian.id && it.learnerId == learner.id }).isTrue()
    }

    @Test
    fun `imported grade is returned in the school roster`() {
        upload(dataRow("Bora$tag", "Test", "Grade 6", "NONE", "", "", "", ""))

        val roster = get("/api/institutions/${inst.id}/students", session)
        assertThat(roster.status).isEqualTo(200)
        val row = roster.body!!.first { it["email"].asText() == learnerEmail("Bora$tag", "Test") }
        assertThat(row["gradeLevel"].asText()).isEqualTo("Grade 6")
    }

    @Test
    fun `bare grade number and lowercase sne type are normalised`() {
        upload(dataRow("Chiku$tag", "Test", "4", "adhd", "", "", "", ""))

        val learner = userRepo.findByEmail(learnerEmail("Chiku$tag", "Test"))
        val profile = profileRepo.findByUserId(learner!!.id)!!
        assertThat(profile.gradeLevel).isEqualTo("Grade 4")
        assertThat(profile.sneType).isEqualTo(SneType.ADHD)
    }

    @Test
    fun `blank grade and blank sne type stay empty and NONE`() {
        upload(dataRow("Daudi$tag", "Test", "", "", "", "", "", ""))

        val learner = userRepo.findByEmail(learnerEmail("Daudi$tag", "Test"))
        val profile = profileRepo.findByUserId(learner!!.id)!!
        assertThat(profile.gradeLevel).isNull()
        assertThat(profile.sneType).isEqualTo(SneType.NONE)
    }

    @Test
    fun `invalid grade fails the row and creates no learner`() {
        val out = upload(dataRow("Esha$tag", "Test", "Grade 13", "NONE", "", "", "", ""))

        assertThat(out.status).isEqualTo(200)
        assertThat(out.body!!["succeededRows"].asInt()).isEqualTo(0)
        assertThat(out.body!!["failedRows"].asInt()).isEqualTo(1)
        val error = out.body!!["errors"][0]
        assertThat(error["field"].asText()).isEqualTo("grade")
        assertThat(error["error"].asText()).contains("not recognised")
        assertThat(userRepo.findByEmail(learnerEmail("Esha$tag", "Test"))).isNull()
    }

    @Test
    fun `invalid sne type fails instead of silently becoming NONE`() {
        val out = upload(dataRow("Faraja$tag", "Test", "Grade 5", "SUPERPOWER", "", "", "", ""))

        assertThat(out.body!!["failedRows"].asInt()).isEqualTo(1)
        val error = out.body!!["errors"][0]
        assertThat(error["field"].asText()).isEqualTo("sneType")
        assertThat(error["error"].asText()).contains("is not valid")
        assertThat(userRepo.findByEmail(learnerEmail("Faraja$tag", "Test"))).isNull()
    }

    @Test
    fun `invalid guardian email fails the row`() {
        val out = upload(dataRow("Gathoni$tag", "Test", "Grade 4", "NONE",
            "not-an-email", "", "Guardian", "Mother"))

        assertThat(out.body!!["failedRows"].asInt()).isEqualTo(1)
        assertThat(out.body!!["errors"][0]["field"].asText()).isEqualTo("guardianEmail")
        assertThat(userRepo.findByEmail(learnerEmail("Gathoni$tag", "Test"))).isNull()
    }

    @Test
    fun `invalid guardian phone fails the row`() {
        val out = upload(dataRow("Hassan$tag", "Test", "Grade 5", "NONE",
            "", "12ab", "Guardian", "Father"))

        assertThat(out.body!!["failedRows"].asInt()).isEqualTo(1)
        assertThat(out.body!!["errors"][0]["field"].asText()).isEqualTo("guardianPhone")
        assertThat(userRepo.findByEmail(learnerEmail("Hassan$tag", "Test"))).isNull()
    }

    @Test
    fun `guardian name or relationship without a contact fails the row`() {
        val out = upload(dataRow("Imani$tag", "Test", "Grade 6", "NONE", "", "", "Guardian $tag", "Mother"))

        assertThat(out.body!!["failedRows"].asInt()).isEqualTo(1)
        assertThat(out.body!!["errors"][0]["field"].asText()).isEqualTo("guardianEmail")
        assertThat(out.body!!["errors"][0]["error"].asText()).contains("guardianEmail or guardianPhone")
        assertThat(userRepo.findByEmail(learnerEmail("Imani$tag", "Test"))).isNull()
    }

    @Test
    fun `re-importing the same learner gives an actionable duplicate error`() {
        val row = dataRow("Jabari$tag", "Test", "Grade 4", "NONE", "", "", "", "")
        assertThat(upload(row).body!!["succeededRows"].asInt()).isEqualTo(1)

        val second = upload(row)
        assertThat(second.body!!["succeededRows"].asInt()).isEqualTo(0)
        assertThat(second.body!!["failedRows"].asInt()).isEqualTo(1)
        assertThat(second.body!!["errors"][0]["error"].asText()).contains("already exists")
        assertThat(userRepo.findByInstitutionIdAndRole(inst.id, UserRole.STUDENT)).hasSize(1)
    }

    @Test
    fun `a wrong header rejects the whole file before any write`() {
        val out = uploadRaw("name,class\nKesi,Grade 4\n")

        assertThat(out.status).isEqualTo(400)
        assertThat(out.bodyText).contains("header")
        assertThat(userRepo.findByInstitutionIdAndRole(inst.id, UserRole.STUDENT)).isEmpty()
    }

    @Test
    fun `a file over 2 MB is rejected`() {
        val bytes = ByteArray((2 * 1024 * 1024) + 16) { 'a'.code.toByte() }
        val file = MockMultipartFile("file", "large.csv", "text/csv", bytes)
        val out = multipartPost("/api/institutions/${inst.id}/students/import", file, session)

        assertThat(out.status).isEqualTo(413)
        assertThat(out.bodyText).contains("maximum")
    }

    @Test
    fun `more than 1000 data rows is rejected`() {
        val rows = (1..1001).joinToString("\n") { "L$it,Test,Grade 4,NONE,,,," }
        val out = upload(rows)

        assertThat(out.status).isEqualTo(400)
        assertThat(out.bodyText).contains("1001")
        assertThat(userRepo.findByInstitutionIdAndRole(inst.id, UserRole.STUDENT)).isEmpty()
    }

    /** Uploads data rows behind the template header. */
    private fun upload(rows: String) = uploadRaw("$HEADER\n$rows")

    private fun uploadRaw(text: String) =
        multipartPost(
            "/api/institutions/${inst.id}/students/import",
            MockMultipartFile("file", "learners.csv", "text/csv", text.toByteArray()),
            session,
        )

    private fun dataRow(
        first: String, last: String, grade: String, sne: String,
        email: String, phone: String, guardianName: String, relationship: String,
    ) = "$first,$last,$grade,$sne,$email,$phone,$guardianName,$relationship"

    private fun learnerEmail(first: String, last: String) =
        "${first.lowercase()}.${last.lowercase()}.s${inst.id}@elekeza.school"

    private companion object {
        const val HEADER = "firstName,lastName,grade,sneType,guardianEmail,guardianPhone,guardianName,guardianRelationship"
    }
}
