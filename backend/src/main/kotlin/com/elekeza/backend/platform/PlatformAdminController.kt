package com.elekeza.backend.platform

import com.elekeza.backend.auth.RefreshTokenRepository
import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRepository
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.common.AuditLogService
import com.elekeza.backend.common.EmailDeliveryRepository
import com.elekeza.backend.common.PhoneMask
import com.elekeza.backend.common.SmsDelivery
import com.elekeza.backend.common.SmsDeliveryRepository
import com.elekeza.backend.common.SmsDeliveryService
import com.elekeza.backend.content.StorageMaintenanceService
import com.elekeza.backend.institution.Institution
import com.elekeza.backend.institution.InstitutionRepository
import com.elekeza.backend.payments.MpesaTransactionRepository
import com.elekeza.backend.payments.PaymentReconciliationEvent
import com.elekeza.backend.payments.PaymentReconciliationEventRepository
import jakarta.persistence.criteria.Predicate
import org.springframework.beans.factory.annotation.Value
import org.springframework.core.env.Environment
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.domain.Specification
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant

/**
 * Platform-admin operational controls: school approval/suspension, user
 * administration, payment reconciliation queue, notification delivery
 * visibility, backup status, integration health and storage orphan cleanup.
 * Secure platform-admin APIs only (`hasRole('ADMIN')`); never returns secrets
 * or full phone numbers.
 */
@RestController
@RequestMapping("/api/admin/platform")
@PreAuthorize("hasRole('ADMIN')")
class PlatformAdminController(
    private val institutionRepo: InstitutionRepository,
    private val userRepo: UserRepository,
    private val refreshTokenRepo: RefreshTokenRepository,
    private val smsDeliveryRepo: SmsDeliveryRepository,
    private val emailDeliveryRepo: EmailDeliveryRepository,
    private val smsDeliveryService: SmsDeliveryService,
    private val reconciliationRepo: PaymentReconciliationEventRepository,
    private val mpesaTransactionRepo: MpesaTransactionRepository,
    private val storageMaintenance: StorageMaintenanceService,
    private val auditLog: AuditLogService,
    private val environment: Environment,
    @Value("\${app.backup-dir:backups/db}") private val backupDirPath: String,
) {

    // ── Schools ──────────────────────────────────────────────────────────────

    @GetMapping("/institutions")
    fun institutions(): List<Map<String, Any?>> {
        val usersByInstitution = userRepo.findAll().filter { it.institutionId != null }.groupBy { it.institutionId!! }
        return institutionRepo.findAll().sortedByDescending { it.createdAt }.map { inst ->
            val members = usersByInstitution[inst.id].orEmpty()
            mapOf(
                "id" to inst.id,
                "name" to inst.name,
                "type" to inst.type,
                "county" to inst.county,
                "subCounty" to inst.subCounty,
                "contactEmail" to inst.contactEmail,
                "isActive" to inst.isActive,
                "status" to inst.status,
                "suspendedReason" to inst.suspendedReason,
                "approvedAt" to inst.approvedAt?.toString(),
                "createdAt" to inst.createdAt.toString(),
                "userCount" to members.size,
                "learnerCount" to members.count { it.role == UserRole.STUDENT },
                "staffCount" to members.count { it.role == UserRole.TEACHER || it.role == UserRole.SCHOOL_ADMIN },
            )
        }
    }

    @PostMapping("/institutions/{id}/approve")
    fun approveInstitution(@PathVariable id: Long, @AuthenticationPrincipal actor: User): Institution {
        val inst = institutionRepo.findById(id).orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "School not found") }
        inst.status = "APPROVED"
        inst.suspendedReason = null
        inst.approvedAt = Instant.now()
        inst.approvedBy = actor.id
        val saved = institutionRepo.save(inst)
        auditLog.log("SCHOOL_APPROVED", "ADMIN", actor.id, "institutionId=$id")
        return saved
    }

    @PostMapping("/institutions/{id}/suspend")
    fun suspendInstitution(
        @PathVariable id: Long,
        @RequestParam(required = false) reason: String?,
        @AuthenticationPrincipal actor: User,
    ): Institution {
        val inst = institutionRepo.findById(id).orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "School not found") }
        inst.status = "SUSPENDED"
        inst.suspendedReason = reason?.take(255) ?: "Suspended by platform administrator"
        val saved = institutionRepo.save(inst)
        // Cut refresh sessions for all members of the suspended school.
        runCatching {
            userRepo.findAll().filter { it.institutionId == id }.forEach { refreshTokenRepo.deleteByUser(it) }
        }
        auditLog.log("SCHOOL_SUSPENDED", "ADMIN", actor.id, "institutionId=$id", success = true)
        return saved
    }

    @PostMapping("/institutions/{id}/reactivate")
    fun reactivateInstitution(@PathVariable id: Long, @AuthenticationPrincipal actor: User): Institution {
        val inst = institutionRepo.findById(id).orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "School not found") }
        inst.status = "APPROVED"
        inst.suspendedReason = null
        val saved = institutionRepo.save(inst)
        auditLog.log("SCHOOL_REACTIVATED", "ADMIN", actor.id, "institutionId=$id")
        return saved
    }

    // ── Users ────────────────────────────────────────────────────────────────

    @GetMapping("/users")
    fun users(
        @RequestParam(required = false) q: String?,
        @RequestParam(required = false) role: String?,
        @RequestParam(required = false) active: Boolean?,
        @RequestParam(required = false) institutionId: Long?,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
    ): Map<String, Any?> {
        val roleFilter = role?.takeIf { it.isNotBlank() }?.let {
            runCatching { UserRole.valueOf(it.trim().uppercase()) }.getOrElse {
                throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown role: $role")
            }
        }
        val spec = Specification<User> { root, _, cb ->
            val predicates = mutableListOf<Predicate>()
            q?.trim()?.takeIf { it.isNotEmpty() }?.let { query ->
                val like = "%${query.lowercase()}%"
                predicates += cb.or(
                    cb.like(cb.lower(root.get<String>("email")), like),
                    cb.like(cb.lower(root.get<String>("name")), like),
                )
            }
            roleFilter?.let { predicates += cb.equal(root.get<UserRole>("role"), it) }
            active?.let { predicates += cb.equal(root.get<Boolean>("active"), it) }
            institutionId?.let { predicates += cb.equal(root.get<Long>("institutionId"), it) }
            cb.and(*predicates.toTypedArray())
        }
        val result = userRepo.findAll(
            spec,
            PageRequest.of(page.coerceAtLeast(0), size.coerceIn(1, 100), Sort.by("id").descending()),
        )
        return mapOf(
            "content" to result.content.map {
                mapOf(
                    "id" to it.id,
                    "email" to it.email,
                    "name" to it.name,
                    "role" to it.role.name,
                    "institutionId" to it.institutionId,
                    "active" to it.active,
                    "createdAt" to it.createdAt.toString(),
                )
            },
            "total" to result.totalElements,
            "page" to result.number,
            "size" to result.size,
        )
    }

    @PatchMapping("/users/{id}/active")
    fun setUserActive(
        @PathVariable id: Long,
        @RequestParam active: Boolean,
        @AuthenticationPrincipal actor: User,
    ): Map<String, Any?> {
        if (id == actor.id && !active) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot suspend your own platform account")
        }
        val user = userRepo.findById(id).orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "User not found") }
        user.active = active
        userRepo.save(user)
        if (!active) {
            runCatching { refreshTokenRepo.deleteByUser(user) }
        }
        auditLog.log(
            action = if (active) "USER_ACTIVATED" else "USER_SUSPENDED",
            category = "ADMIN",
            userId = actor.id,
            detail = "targetUserId=$id role=${user.role.name}",
        )
        return mapOf("id" to user.id, "active" to user.active)
    }

    @PostMapping("/users/{id}/revoke-sessions")
    fun revokeUserSessions(@PathVariable id: Long, @AuthenticationPrincipal actor: User): Map<String, Any> {
        val user = userRepo.findById(id).orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "User not found") }
        refreshTokenRepo.deleteByUser(user)
        auditLog.log("USER_SESSIONS_REVOKED", "ADMIN", actor.id, "targetUserId=$id")
        return mapOf("revoked" to true, "userId" to id)
    }

    // ── Payments: reconciliation queue & failed transactions ────────────────

    @GetMapping("/payments/reconciliation")
    fun reconciliation(@RequestParam(required = false) status: String?): List<Map<String, Any?>> {
        val rows = if (status.isNullOrBlank()) reconciliationRepo.findTop200ByOrderByCreatedAtDesc()
        else reconciliationRepo.findTop200ByStatusOrderByCreatedAtDesc(status.uppercase())
        return rows.map { it.toView() }
    }

    data class ResolveEventRequest(val status: String, val note: String? = null)

    @PostMapping("/payments/reconciliation/{id}/resolve")
    fun resolveReconciliation(
        @PathVariable id: Long,
        @RequestBody req: ResolveEventRequest,
        @AuthenticationPrincipal actor: User,
    ): Map<String, Any?> {
        val target = req.status.trim().uppercase()
        if (target != "RESOLVED" && target != "IGNORED" && target != "OPEN") {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "status must be RESOLVED, IGNORED or OPEN")
        }
        val event = reconciliationRepo.findById(id).orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found") }
        event.status = target
        event.resolutionNote = req.note?.take(500)
        event.resolvedBy = actor.id
        event.resolvedAt = if (target == "OPEN") null else Instant.now()
        val saved = reconciliationRepo.save(event)
        auditLog.log("PAYMENT_RECONCILIATION_${target}", "PAYMENT", actor.id, "eventId=$id")
        return saved.toView()
    }

    @GetMapping("/payments/transactions")
    fun paymentTransactions(@RequestParam(required = false) status: String?): List<Map<String, Any?>> {
        val statuses = if (status.isNullOrBlank()) listOf("FAILED", "REQUIRES_REVIEW", "AWAITING_VERIFICATION")
        else status.split(",").map { it.trim().uppercase() }.filter { it.isNotEmpty() }
        return mpesaTransactionRepo.findByStatusInOrderByCreatedAtDesc(statuses).take(200).map { tx ->
            mapOf(
                "id" to tx.id,
                "checkoutRequestId" to tx.checkoutRequestId,
                "merchantRequestId" to tx.merchantRequestId,
                "phoneMasked" to PhoneMask.mask(tx.phoneNumber),
                "amount" to tx.amount,
                "reference" to tx.reference,
                "status" to tx.status,
                "resultCode" to tx.resultCode,
                "resultDesc" to tx.resultDesc,
                "mpesaReceiptNumber" to tx.mpesaReceiptNumber,
                "verificationAttempts" to tx.verificationAttempts,
                "createdAt" to tx.createdAt.toString(),
                "updatedAt" to tx.updatedAt.toString(),
            )
        }
    }

    // ── Deliveries (SMS + email) ─────────────────────────────────────────────

    @GetMapping("/deliveries")
    fun deliveries(
        @RequestParam(defaultValue = "ALL") channel: String,
        @RequestParam(required = false) status: String?,
        @RequestParam(defaultValue = "100") limit: Int,
    ): List<Map<String, Any?>> {
        val safeLimit = limit.coerceIn(1, 200)
        val wanted = channel.trim().uppercase()
        val statusFilter = status?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        val sms = if (wanted == "ALL" || wanted == "SMS") {
            val rows = if (statusFilter == null) smsDeliveryRepo.findTop200ByOrderByCreatedAtDesc()
            else smsDeliveryRepo.findTop200ByOrderByCreatedAtDesc().filter { it.status == statusFilter }
            rows.map { it.toView() }
        } else emptyList()
        val email = if (wanted == "ALL" || wanted == "EMAIL") {
            val rows = if (statusFilter == null) emailDeliveryRepo.findTop200ByOrderByCreatedAtDesc()
            else emailDeliveryRepo.findTop200ByOrderByCreatedAtDesc().filter { it.status == statusFilter }
            rows.map {
                mapOf(
                    "id" to it.id,
                    "channel" to "EMAIL",
                    "institutionId" to it.institutionId,
                    "userId" to it.userId,
                    "recipientMasked" to it.recipientMasked,
                    "preview" to it.subject,
                    "provider" to it.provider,
                    "status" to it.status,
                    "attempts" to 1,
                    "errorCategory" to if (it.status == "FAILED") "EMAIL_FAILED" else null,
                    "lastError" to it.errorMessage,
                    "createdAt" to it.createdAt.toString(),
                    "updatedAt" to it.createdAt.toString(),
                )
            }
        } else emptyList()
        return (sms + email)
            .sortedByDescending { it["createdAt"].toString() }
            .take(safeLimit)
    }

    @PostMapping("/deliveries/sms/{id}/retry")
    fun retrySms(@PathVariable id: Long, @AuthenticationPrincipal actor: User): Map<String, Any?> {
        val updated = smsDeliveryService.retryNow(id)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "SMS delivery not found")
        auditLog.log("SMS_DELIVERY_MANUAL_RETRY", "ADMIN", actor.id, "deliveryId=$id status=${updated.status}")
        return updated.toView()
    }

    // ── Backup status ────────────────────────────────────────────────────────

    @GetMapping("/system/backups")
    fun backupStatus(): Map<String, Any?> {
        val dir: Path = Paths.get(backupDirPath).toAbsolutePath().normalize()
        val files: List<Path> = if (Files.isDirectory(dir)) {
            Files.list(dir).use { stream ->
                stream.filter { Files.isRegularFile(it) && (it.fileName.toString().endsWith(".dump") || it.fileName.toString().endsWith(".dump.enc")) }
                    .sorted(compareByDescending<Path> { Files.getLastModifiedTime(it).toMillis() })
                    .toList()
            }
        } else emptyList()
        val now = Instant.now()
        val entries = files.take(20).map { file ->
            val modified = Instant.ofEpochMilli(Files.getLastModifiedTime(file).toMillis())
            val sidecar = file.resolveSibling(file.fileName.toString() + ".sha256")
            val hasSidecar = Files.isRegularFile(sidecar)
            val verified: Boolean? = if (hasSidecar) {
                runCatching {
                    val expected = Files.readString(sidecar).trim().split(Regex("\\s+")).first().lowercase()
                    val actual = sha256(file)
                    actual == expected
                }.getOrNull()
            } else null
            mapOf(
                "fileName" to file.fileName.toString(),
                "sizeBytes" to Files.size(file),
                "modifiedAt" to modified.toString(),
                "ageHours" to Duration.between(modified, now).toHours(),
                "checksumFilePresent" to hasSidecar,
                "checksumVerified" to verified,
            )
        }
        val latestAgeHours = entries.firstOrNull()?.get("ageHours") as? Long
        val status = when {
            latestAgeHours == null -> "MISSING"
            latestAgeHours <= 24 -> "OK"
            latestAgeHours <= 168 -> "STALE"
            else -> "OUTDATED"
        }
        return mapOf(
            "configuredDirectory" to backupDirPath,
            "status" to status,
            "latestBackupAt" to entries.firstOrNull()?.get("modifiedAt"),
            "retentionNote" to "Daily dumps recommended: keep 14 daily, 8 weekly, 12 monthly copies; store encrypted offsite.",
            "backups" to entries,
        )
    }

    // ── Integration health ───────────────────────────────────────────────────

    @GetMapping("/integrations")
    fun integrations(): List<Map<String, Any?>> {
        fun present(key: String): Boolean {
            val value = environment.getProperty(key)?.trim().orEmpty()
            return value.isNotEmpty() && value !in setOf("unused", "placeholder", "placeholder@example.com", "change-me")
        }
        fun selector(name: String, default: String) = environment.getProperty(name, default).trim().lowercase()

        val ai = selector("ai.client.type", "mock")
        val sms = selector("sms.provider", "mock")
        val email = selector("email.provider", "mock")
        val storage = selector("storage.provider", "mock")
        val mpesaMode = selector("fees.mpesa-mode", "unknown")

        fun status(selector: String, credentialsPresent: Boolean): String = when {
            selector.isBlank() || selector == "mock" -> "MOCK"
            !credentialsPresent -> "MISSING_CREDENTIALS"
            else -> "CONFIGURED"
        }

        val emailCreds = present("MAIL_HOST") && present("MAIL_USERNAME") && present("MAIL_PASSWORD")
        val r2Creds = present("cloudflare.r2.bucket_name") &&
            (present("cloudflare.r2.account_id") || present("cloudflare.r2.endpoint")) &&
            present("cloudflare.r2.access_key_id") && present("cloudflare.r2.secret_access_key")
        val mpesaCreds = present("mpesa.consumer-key") && present("mpesa.consumer-secret") &&
            present("mpesa.passkey") && present("mpesa.shortcode") && present("mpesa.callback-url")

        return listOf(
            mapOf(
                "name" to "AI service",
                "selector" to ai,
                "configured" to (ai == "real" && present("ai.base-url") && present("ai.internal-secret")),
                "status" to if (ai == "real" && present("ai.internal-secret") && present("ai.base-url")) "CONFIGURED" else "MISSING_CREDENTIALS",
                "notes" to "Provider/model attribution comes from AI service response headers; usage and cost visible in AI usage tab.",
            ),
            mapOf(
                "name" to "SMS (Africa's Talking)",
                "selector" to sms,
                "configured" to (sms == "africa_talking" && present("africa_talking.api_key") && present("africa_talking.username")),
                "status" to status(sms, present("africa_talking.api_key") && present("africa_talking.username")),
                "notes" to "Requires AFRICA_TALKING_API_KEY, AFRICA_TALKING_USERNAME and AFRICA_TALKING_SENDER_ID. Delivery reports at /api/sms/delivery-report.",
            ),
            mapOf(
                "name" to "Email (SMTP)",
                "selector" to email,
                "configured" to (email == "javamail" && emailCreds),
                "status" to status(email, emailCreds),
                "notes" to "Requires MAIL_HOST, MAIL_PORT, MAIL_USERNAME, MAIL_PASSWORD and a verified sender domain.",
            ),
            mapOf(
                "name" to "Object storage (Cloudflare R2)",
                "selector" to storage,
                "configured" to (storage == "cloudflare_r2" && r2Creds),
                "status" to status(storage, r2Creds),
                "notes" to "Requires CLOUDFLARE_R2_ACCOUNT_ID, CLOUDFLARE_R2_BUCKET_NAME, CLOUDFLARE_R2_ACCESS_KEY_ID, CLOUDFLARE_R2_SECRET_ACCESS_KEY, R2_ENDPOINT.",
            ),
            mapOf(
                "name" to "M-Pesa (Daraja)",
                "selector" to "mpesa-mode=$mpesaMode",
                "configured" to mpesaCreds,
                "status" to if (mpesaCreds) "CONFIGURED" else "MISSING_CREDENTIALS",
                "notes" to "Requires MPESA_CONSUMER_KEY, MPESA_CONSUMER_SECRET, MPESA_PASSKEY, MPESA_SHORTCODE, MPESA_CALLBACK_URL, MPESA_ENVIRONMENT.",
            ),
        )
    }

    // ── Storage orphan cleanup ────────────────────────────────────────────────

    @GetMapping("/storage/orphans")
    fun storageOrphans(
        @RequestParam(defaultValue = "true") dryRun: Boolean,
        @RequestParam(defaultValue = "24") olderThanHours: Long,
        @AuthenticationPrincipal actor: User,
    ): StorageMaintenanceService.OrphanReport {
        val report = storageMaintenance.cleanupOrphans(dryRun = dryRun, olderThanHours = olderThanHours)
        if (!dryRun && report.deleted > 0) {
            auditLog.log("STORAGE_ORPHANS_CLEANED", "ADMIN", actor.id, "deleted=${report.deleted}")
        }
        return report
    }

    private fun SmsDelivery.toView(): Map<String, Any?> = mapOf(
        "id" to id,
        "channel" to "SMS",
        "institutionId" to institutionId,
        "userId" to userId,
        "recipientMasked" to recipientMasked,
        "preview" to message.take(120),
        "provider" to provider,
        "status" to status,
        "attempts" to attempts,
        "maxAttempts" to maxAttempts,
        "errorCategory" to errorCategory,
        "lastError" to lastError,
        "providerMessageId" to providerMessageId,
        "nextAttemptAt" to nextAttemptAt?.toString(),
        "createdAt" to createdAt.toString(),
        "updatedAt" to updatedAt.toString(),
    )

    private fun PaymentReconciliationEvent.toView(): Map<String, Any?> = mapOf(
        "id" to id,
        "reason" to reason,
        "checkoutRequestId" to checkoutRequestId,
        "merchantRequestId" to merchantRequestId,
        "phoneMasked" to phoneMasked,
        "amount" to amount,
        "accountReference" to accountReference,
        "detail" to detail,
        "status" to status,
        "resolutionNote" to resolutionNote,
        "resolvedBy" to resolvedBy,
        "createdAt" to createdAt.toString(),
        "resolvedAt" to resolvedAt?.toString(),
    )

    private fun sha256(file: Path): String {
        val digest = MessageDigest.getInstance("SHA-256")
        Files.newInputStream(file).use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
