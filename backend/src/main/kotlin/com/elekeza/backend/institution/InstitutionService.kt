package com.elekeza.backend.institution

import com.elekeza.backend.learner.averageScore
import com.elekeza.backend.auth.GeneratedEmailAddresses
import com.elekeza.backend.auth.TemporaryPasswordService
import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRepository
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.learner.LessonProgress
import com.elekeza.backend.learner.LessonProgressRepository
import com.elekeza.backend.learner.LearnerProfile
import com.elekeza.backend.learner.LearnerProfileRepository
import com.elekeza.backend.auth.SneType
import com.opencsv.CSVReader
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.web.server.ResponseStatusException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile
import java.io.InputStreamReader
import java.time.Instant
import java.time.LocalDateTime

@Service
class InstitutionService(
    private val institutionRepo: InstitutionRepository,
    private val userRepo: UserRepository,
    private val learnerProfileRepo: LearnerProfileRepository,
    private val guardianLinkRepo: GuardianLinkRepository,
    private val lessonProgressRepo: LessonProgressRepository,
    private val passwordEncoder: PasswordEncoder,
    private val temporaryPasswords: TemporaryPasswordService,
    @org.springframework.beans.factory.annotation.Value("\${app.institution.approval-required:false}")
    private val approvalRequired: Boolean = false,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    data class InstitutionRegistrationRequest(
        val name: String,
        val type: String = "SCHOOL",
        val subCounty: String? = null,
        val county: String? = null,
        val adminEmail: String,
        val adminFirstName: String,
        val adminLastName: String,
        val adminPassword: String,
        val contactPhone: String? = null,
    )

    data class ImportResult(
        // Field names match the frontend results panel (/school/import):
        // totalRows / succeededRows / failedRows / errors.
        val totalRows: Int,
        val succeededRows: Int,
        val failedRows: Int,
        val errors: List<ImportRowResult>,
        /** Credentials for guardian accounts created by this import. */
        val guardianCredentials: List<GuardianCredential> = emptyList(),
        /**
         * Credentials for the learner accounts created by this import.
         * Returned once, exactly like guardian credentials, so the school can
         * hand each learner their first login (email delivery is optional/mock).
         * Audit fix: previously the learner password was generated but never
         * returned anywhere — with mock email, imported learners could not log in.
         */
        val studentCredentials: List<StudentCredential> = emptyList(),
    )

    data class ImportRowResult(
        val row: Int,
        val status: String,
        val email: String? = null,
        val password: String? = null,          // NEW: return temp password
        val error: String? = null,
        /** Which column caused a row failure, when a single field is at fault. */
        val field: String? = null,
    )

    companion object {
        /** Header layout of the template downloadable from /school/import. */
        val KNOWN_COLUMNS = listOf(
            "firstName", "lastName", "grade", "sneType",
            "guardianEmail", "guardianPhone", "guardianName", "guardianRelationship",
        )
        val REQUIRED_COLUMNS = listOf("firstName", "lastName")
        const val MAX_IMPORT_ROWS = 1000
        const val MAX_IMPORT_BYTES = 2L * 1024 * 1024
        private val EMAIL_PATTERN = Regex("""^[^@\s]+@[^\s]+\.[^\s]+$""")
        /** Grade 1–12, with or without the word "Grade". PP1/PP2 are handled separately. */
        private val GRADE_PATTERN = Regex("""^(?i)(?:grade\s*)?([1-9]|1[0-2])$""")
    }

    /** Temporary login for a guardian account created during CSV import. */
    data class GuardianCredential(
        val email: String,
        val tempPassword: String,
        val relationship: String,
        val studentEmail: String,
    )

    /** Temporary login for a learner account created during CSV import. */
    data class StudentCredential(
        val email: String,
        val tempPassword: String,
    )

    data class StudentSummary(
        val userId: Long,
        val firstName: String,
        val lastName: String,
        val email: String,
        val sneType: String?,
        val gradeLevel: String?,
        val lessonsCompleted: Int,
        val averageScore: Double?,
        val lastActive: LocalDateTime?,
    )

    @Transactional
    fun registerInstitution(request: InstitutionRegistrationRequest): Institution {
        if (request.adminPassword.length < 8) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "adminPassword must be at least 8 characters")
        }
        // Duplicate admin email must be a clean client error, never a duplicate
        // user row (which would break findByEmail and brick the account's login).
        if (userRepo.findByEmail(request.adminEmail.trim().lowercase()) != null) {
            throw ResponseStatusException(
                HttpStatus.CONFLICT,
                "An account with this email already exists. Sign in instead, or use a different email."
            )
        }
        val institution = institutionRepo.save(Institution(
            name = request.name,
            type = request.type,
            subCounty = request.subCounty,
            county = request.county,
            contactEmail = request.adminEmail,
            contactPhone = request.contactPhone,
            status = if (approvalRequired) "PENDING_APPROVAL" else "APPROVED",
        ))

        userRepo.save(User(
            email = request.adminEmail.trim().lowercase(),
            password = passwordEncoder.encode(request.adminPassword),
            name = "${request.adminFirstName} ${request.adminLastName}",
            role = UserRole.SCHOOL_ADMIN,
            institutionId = institution.id,
        ))

        log.info("Institution registered: name={}, admin={}", institution.name, request.adminEmail)
        return institution    }

    /**
     * Bulk learner import.
     *
     * Integrity contract (Sprint 2, 2026-12-14):
     *  - the whole file is rejected when its header does not match the template,
     *    when it is empty, over 2 MB, or over 1000 data rows;
     *  - every field is validated BEFORE any row is written, so a validation
     *    error cannot leave a half-created learner behind;
     *  - `grade` is normalised and persisted on the learner profile, and
     *    `guardianPhone` is persisted on the guardian account;
     *  - unknown `sneType` values are row errors, not a silent NONE;
     *  - every rejected row names the field and states how to fix it.
     */
    @Transactional
    fun importStudentsFromCsv(institutionId: Long, file: MultipartFile): ImportResult {
        institutionRepo.findById(institutionId)
            .orElseThrow { IllegalArgumentException("Institution not found") }

        if (file.isEmpty) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "The CSV file is empty. Download the template and add at least one learner row.")
        }
        if (file.size > MAX_IMPORT_BYTES) {
            throw ResponseStatusException(
                HttpStatus.PAYLOAD_TOO_LARGE,
                "The CSV file is ${file.size / 1024} KB. The maximum is ${MAX_IMPORT_BYTES / 1024 / 1024} MB."
            )
        }

        val allRows = CSVReader(InputStreamReader(file.inputStream)).use { it.readAll() }
        if (allRows.isEmpty()) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "The CSV file has no header row. Download the template and try again.")
        }

        // Backward compatible header rule: the file must start with the template
        // columns in order, and may stop early (the original 2-column imports
        // are still valid). Unknown or reordered columns are rejected so a
        // mislabelled column can never be read as the wrong field.
        val header = allRows.first().map { it.replace("\uFEFF", "").trim().lowercase() }
        val known = KNOWN_COLUMNS.map { it.lowercase() }
        if (header.isEmpty() || header.size > known.size || header != known.take(header.size)) {
            throw ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "CSV header must start with: ${KNOWN_COLUMNS.joinToString(",")}. Download the template if unsure."
            )
        }

        val rows = allRows.drop(1)
        if (rows.size > MAX_IMPORT_ROWS) {
            throw ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "The CSV has ${rows.size} learner rows. Split it into files of ${MAX_IMPORT_ROWS} rows or fewer."
            )
        }

        val results = mutableListOf<ImportRowResult>()
        val guardianCredentials = mutableListOf<GuardianCredential>()
        val studentCredentials = mutableListOf<StudentCredential>()
        var succeeded = 0
        var failed = 0

        rows.forEachIndexed { index, columns ->
            val rowNum = index + 2
            try {
                // Validate first: no database write happens for an invalid row.
                val row = validateImportRow(columns.toList(), rowNum)

                val studentEmail = generateStudentEmail(row.firstName, row.lastName, institutionId)
                if (userRepo.existsByEmail(studentEmail)) {
                    throw RowValidationException(
                        "firstName",
                        "A learner with the generated login $studentEmail already exists. This row may already have been imported; change the name or remove the row."
                    )
                }

                val learnerPassword = temporaryPasswords.issue()
                val learnerTempPassword = learnerPassword.raw
                val learner = userRepo.save(User(
                    email = studentEmail,
                    password = learnerPassword.hash,
                    mustChangePassword = true,
                    tempPasswordExpiresAt = learnerPassword.expiresAt,
                    name = "${row.firstName} ${row.lastName}",
                    role = UserRole.STUDENT,
                    institutionId = institutionId,
                ))
                studentCredentials.add(StudentCredential(email = studentEmail, tempPassword = learnerTempPassword))

                learnerProfileRepo.save(LearnerProfile(
                    user = learner,
                    sneType = row.sneType,
                    gradeLevel = row.gradeLevel,
                    preferences = emptyMap(),
                    adaptationState = emptyMap()
                ))

                if (row.guardianPhone != null || row.guardianEmail != null) {
                    val guardianEmail = row.guardianEmail
                        ?: "guardian_${row.firstName.lowercase()}_${learner.id}@${GeneratedEmailAddresses.GUARDIAN_DOMAIN}"
                    var guardianTempPassword: String? = null
                    var guardian = userRepo.findByEmail(guardianEmail)
                    if (guardian == null) {
                        val generated = temporaryPasswords.issue()
                        guardianTempPassword = generated.raw
                        guardian = userRepo.save(User(
                            email = guardianEmail,
                            password = generated.hash,
                            mustChangePassword = true,
                            tempPasswordExpiresAt = generated.expiresAt,
                            // Prefer the provided guardian name; fall back to a
                            // respectful generic label when the school didn't supply one.
                            name = row.guardianName ?: "Guardian of ${row.firstName}",
                            role = UserRole.GUARDIAN,
                            institutionId = institutionId,
                            phone = row.guardianPhone,
                        ))
                    } else if (guardian.phone.isNullOrBlank() && row.guardianPhone != null) {
                        // Fill a missing contact number, never overwrite one the
                        // school already trusts.
                        guardian.phone = row.guardianPhone
                        guardian = userRepo.save(guardian)
                    }

                    val alreadyLinked = guardianLinkRepo.findAll().any {
                        it.guardianId == guardian.id && it.learnerId == learner.id
                    }
                    if (!alreadyLinked) {
                        guardianLinkRepo.save(GuardianLink(
                            guardianId = guardian.id,
                            learnerId = learner.id,
                            relationship = row.guardianRelationship,
                        ))
                    }
                    // Return the temp password once so the school can hand the
                    // guardian their login (email delivery is optional/mock).
                    if (guardianTempPassword != null) {
                        guardianCredentials.add(GuardianCredential(
                            email = guardianEmail,
                            tempPassword = guardianTempPassword,
                            relationship = row.guardianRelationship,
                            studentEmail = studentEmail,
                        ))
                    }
                }

                results.add(ImportRowResult(rowNum, "SUCCESS", email = studentEmail, password = learnerTempPassword))
                succeeded++
                log.debug("Imported student: {} {}", row.firstName, row.lastName)
            } catch (e: RowValidationException) {
                results.add(ImportRowResult(rowNum, "FAILED", error = e.message, field = e.field))
                failed++
            } catch (e: Exception) {
                log.warn("Failed to import row {}", rowNum, e)
                results.add(ImportRowResult(rowNum, "FAILED", error = "Could not save this learner. Check the row and try again."))
                failed++
            }
        }

        log.info("CSV import complete: {} succeeded, {} failed out of {}", succeeded, failed, rows.size)
        return ImportResult(
            totalRows = rows.size,
            succeededRows = succeeded,
            failedRows = failed,
            errors = results.filter { it.status == "FAILED" },
            guardianCredentials = guardianCredentials,
            studentCredentials = studentCredentials,
        )
    }

    private data class ValidatedRow(
        val firstName: String,
        val lastName: String,
        val gradeLevel: String?,
        val sneType: SneType,
        val guardianEmail: String?,
        val guardianPhone: String?,
        val guardianName: String?,
        val guardianRelationship: String,
    )

    /** A single-field problem that fails one row, with a message the school can act on. */
    private class RowValidationException(val field: String, message: String) : RuntimeException(message)

    private fun validateImportRow(columns: List<String>, rowNum: Int): ValidatedRow {
        fun cell(i: Int): String = columns.getOrNull(i)?.trim().orEmpty().replace("\uFEFF", "")

        val firstName = cell(0)
        val lastName = cell(1)
        if (firstName.isBlank()) throw RowValidationException("firstName", "firstName is required")
        if (lastName.isBlank()) throw RowValidationException("lastName", "lastName is required")
        if (firstName.length > 100) throw RowValidationException("firstName", "firstName is longer than 100 characters")
        if (lastName.length > 100) throw RowValidationException("lastName", "lastName is longer than 100 characters")

        val gradeLevel = normaliseGrade(cell(2))
        val sneType = parseSneType(cell(3))

        val guardianEmail = cell(4).lowercase().takeIf { it.isNotBlank() }
        if (guardianEmail != null) {
            if (guardianEmail.length > 254 || !EMAIL_PATTERN.matches(guardianEmail)) {
                throw RowValidationException("guardianEmail", "guardianEmail '$guardianEmail' is not a valid email address")
            }
        }

        val rawPhone = cell(5)
        val guardianPhone = rawPhone.takeIf { it.isNotBlank() }?.let { normalisePhone(it) }
        val guardianName = cell(6).takeIf { it.isNotBlank() }?.also {
            if (it.length > 120) throw RowValidationException("guardianName", "guardianName is longer than 120 characters")
        }
        val guardianRelationship = GuardianLink.normalizeRelationship(cell(7))

        // Do not silently drop guardian details that have no destination.
        if (guardianEmail == null && guardianPhone == null && (guardianName != null || cell(7).isNotBlank())) {
            throw RowValidationException(
                "guardianEmail",
                "guardianName and guardianRelationship need a guardianEmail or guardianPhone, otherwise the guardian cannot be contacted or linked"
            )
        }

        return ValidatedRow(
            firstName = firstName,
            lastName = lastName,
            gradeLevel = gradeLevel,
            sneType = sneType,
            guardianEmail = guardianEmail,
            guardianPhone = guardianPhone,
            guardianName = guardianName,
            guardianRelationship = guardianRelationship,
        )
    }

    /** Accepts Grade 1–12, PP1/PP2 and the bare number, and returns the canonical form. */
    private fun normaliseGrade(raw: String): String? {
        val value = raw.trim()
        if (value.isBlank()) return null
        val upper = value.uppercase()
        if (upper == "PP1" || upper == "PP2") return upper
        val match = GRADE_PATTERN.matchEntire(value)
        if (match != null) return "Grade ${match.groupValues[1]}"
        throw RowValidationException(
            "grade",
            "grade '$value' is not recognised. Use Grade 1–12, PP1 or PP2 (for example: Grade 4)."
        )
    }

    /** Case-insensitive SNE type; an unknown value is an error, never a silent NONE. */
    private fun parseSneType(raw: String): SneType {
        val value = raw.trim()
        if (value.isBlank()) return SneType.NONE
        return runCatching {
            SneType.valueOf(value.uppercase().replace(' ', '_').replace('-', '_'))
        }.getOrElse {
            throw RowValidationException(
                "sneType",
                "sneType '$value' is not valid. Use one of: ${SneType.entries.joinToString(", ")}."
            )
        }
    }

    /** Keeps a leading + and digits; rejects anything that cannot be dialled. */
    private fun normalisePhone(raw: String): String {
        val cleaned = raw.replace(Regex("[\\s()-]"), "")
        if (!cleaned.matches(Regex("^\\+?[0-9]{7,15}$"))) {
            throw RowValidationException(
                "guardianPhone",
                "guardianPhone '$raw' is not a valid phone number. Use 7–15 digits, optionally starting with +."
            )
        }
        return cleaned
    }

    fun listInstitutions(): List<Institution> {
        return institutionRepo.findAll().sortedBy { it.name.lowercase() }
    }

    fun getStudents(institutionId: Long): List<StudentSummary> {
        val students = userRepo.findByInstitutionIdAndRole(institutionId, UserRole.STUDENT)
        if (students.isEmpty()) return emptyList()
        val ids = students.map { it.id }
        // Batch lookups instead of per-student N+1 queries.
        val profiles = learnerProfileRepo.findByUserIdIn(ids).associateBy { it.user.id }
        val progressByStudent = lessonProgressRepo.findByUserIdIn(ids).groupBy { it.user.id }
        return students.map { student ->
            val progress = progressByStudent[student.id].orEmpty()
            val completed = progress.filter { it.completed }
            StudentSummary(
                userId = student.id,
                firstName = student.name.split(" ").firstOrNull() ?: student.name,
                lastName = student.name.split(" ").getOrElse(1) { "" },
                email = student.email,
                sneType = profiles[student.id]?.sneType?.name,
                gradeLevel = profiles[student.id]?.gradeLevel,
                lessonsCompleted = completed.size,
                averageScore = completed.averageScore(),
                lastActive = progress.mapNotNull { it.completedAt }.maxOrNull() ?: progress.firstOrNull()?.createdAt,
            )
        }
    }

    private fun generateStudentEmail(firstName: String, lastName: String, institutionId: Long): String {
        val base = "${firstName.lowercase()}.${lastName.lowercase()}".replace(Regex("[^a-z.]"), "")
        return "$base.s${institutionId}@${GeneratedEmailAddresses.LEARNER_DOMAIN}"
    }
}


