package com.elekeza.backend.platform

import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.common.MockSmsProvider
import com.elekeza.backend.common.SmsDeliveryRepository
import com.elekeza.backend.common.SmsDeliveryStatus
import com.elekeza.backend.common.SmsService
import com.elekeza.backend.institution.Institution
import com.elekeza.backend.institution.InstitutionRepository
import com.elekeza.backend.testutil.ApiTestSupport
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import java.util.UUID

/**
 * Platform-admin operational APIs: school approval lifecycle, user
 * administration, deliveries, AI usage, reconciliation queue visibility,
 * integrations, backups and storage orphans. Also verifies admin-only access
 * and that recipient phone numbers are never exposed in admin views.
 */
class PlatformAdminApiTest : ApiTestSupport() {

    @Autowired lateinit var institutionRepo: InstitutionRepository
    @Autowired lateinit var deliveryRepo: SmsDeliveryRepository
    @Autowired lateinit var smsService: SmsService
    @Autowired lateinit var smsProvider: com.elekeza.backend.common.SmsProvider

    private val random = UUID.randomUUID().toString().take(8)

    private fun adminSession(): jakarta.servlet.http.Cookie {
        val email = "platformadmin-$random@example.com"
        createUser(email, "AdminPass123", "Platform Admin", UserRole.ADMIN)
        return login(email, "AdminPass123")
    }

    @Test
    fun `non-admin users and anonymous callers are denied platform admin APIs`() {
        val teacher = login("teacher@elekeza.app", "teacher123")
        assertThat(get("/api/admin/platform/institutions", null).status).isEqualTo(401)
        assertThat(get("/api/admin/platform/institutions", teacher).status).isEqualTo(403)
        assertThat(get("/api/admin/platform/users", teacher).status).isEqualTo(403)
        assertThat(get("/api/admin/ai-usage", teacher).status).isEqualTo(403)
    }

    @Test
    fun `school registration approval lifecycle blocks and restores school admin login`() {
        val inst = institutionRepo.save(Institution(name = "Pending School $random", contactEmail = "pending-$random@example.com"))
        inst.status = "PENDING_APPROVAL"
        institutionRepo.save(inst)
        val adminEmail = "schooladmin-$random@example.com"
        createUser(adminEmail, "SchoolPass123", "School Admin", UserRole.SCHOOL_ADMIN, inst.id)

        // Pending school admin cannot sign in.
        val failedLogin = mockMvc.perform(
            MockMvcRequestBuilders.post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"$adminEmail","password":"SchoolPass123"}""")
        ).andReturn()
        assertThat(failedLogin.response.status).isEqualTo(403)

        val session = adminSession()
        val approve = postJson("/api/admin/platform/institutions/${inst.id}/approve", "{}", session)
        assertThat(approve.status).isEqualTo(200)
        assertThat(institutionRepo.findById(inst.id).get().status).isEqualTo("APPROVED")

        val okLogin = login(adminEmail, "SchoolPass123")
        assertThat(okLogin.value).isNotBlank()

        val suspend = postJson("/api/admin/platform/institutions/${inst.id}/suspend?reason=Review", "{}", session)
        assertThat(suspend.status).isEqualTo(200)
        assertThat(institutionRepo.findById(inst.id).get().status).isEqualTo("SUSPENDED")

        val blockedAgain = mockMvc.perform(
            MockMvcRequestBuilders.post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"$adminEmail","password":"SchoolPass123"}""")
        ).andReturn()
        assertThat(blockedAgain.response.status).isEqualTo(403)

        val reactivate = postJson("/api/admin/platform/institutions/${inst.id}/reactivate", "{}", session)
        assertThat(reactivate.status).isEqualTo(200)
        login(adminEmail, "SchoolPass123")
    }

    @Test
    fun `platform admin can list search and suspend users`() {
        val session = adminSession()
        val email = "useradmin-$random@example.com"
        val target = createUser(email, "UserPass123", "Target User", UserRole.TEACHER)

        val list = get("/api/admin/platform/users?q=$email", session)
        assertThat(list.status).isEqualTo(200)
        val ids = list.body!!["content"].map { it["id"].asLong() }
        assertThat(ids).contains(target.id)

        val csrfPair1 = csrf(session)
        val deactivate = mockMvc.perform(
            MockMvcRequestBuilders.patch("/api/admin/platform/users/${target.id}/active")
                .param("active", "false")
                .cookie(session)
                .cookie(csrfPair1.cookie)
                .header("X-XSRF-TOKEN", csrfPair1.token)
        ).andReturn()
        assertThat(deactivate.response.status).isEqualTo(200)
        assertThat(userRepo.findById(target.id).get().active).isFalse()

        val csrfPair2 = csrf(session)
        val activate = mockMvc.perform(
            MockMvcRequestBuilders.patch("/api/admin/platform/users/${target.id}/active")
                .param("active", "true")
                .cookie(session)
                .cookie(csrfPair2.cookie)
                .header("X-XSRF-TOKEN", csrfPair2.token)
        ).andReturn()
        assertThat(activate.response.status).isEqualTo(200)
        assertThat(userRepo.findById(target.id).get().active).isTrue()
    }

    @Test
    fun `admin delivery view masks recipient and delivery report callback updates state`() {
        val session = adminSession()
        val result = smsService.sendSms("+254722334455", "Quiz result ready", 1L, null, "admin-test-$random")
        assertThat(result).isNotNull
        val messageId = result!!.messageId

        val deliveries = get("/api/admin/platform/deliveries?channel=SMS", session)
        assertThat(deliveries.status).isEqualTo(200)
        val match = deliveries.body!!.firstOrNull { it["providerMessageId"].asText() == messageId }
        assertThat(match).isNotNull
        assertThat(match!!["recipientMasked"].asText()).doesNotContain("722334455")
        assertThat(deliveries.bodyText).doesNotContain("722334455")

        // Provider delivery-report callback is public and updates the stored row.
        val report = postJson(
            "/api/sms/delivery-report",
            """{"messageId":"$messageId","status":"Success"}""",
            null,
            withCsrf = false,
        )
        assertThat(report.status).isEqualTo(200)
        val row = deliveryRepo.findByProviderMessageId(messageId)!!
        assertThat(row.status).isEqualTo(SmsDeliveryStatus.DELIVERED)
    }

    @Test
    fun `admin can read AI usage summary and set quotas`() {
        val session = adminSession()
        val summary = get("/api/admin/ai-usage?module=TUTOR", session)
        assertThat(summary.status).isEqualTo(200)
        assertThat(summary.body!!["totals"]["totalRequests"].asInt()).isGreaterThanOrEqualTo(0)
        assertThat(summary.body!!["totals"]["costsEstimated"].asBoolean()).isTrue()
        assertThat(summary.body!!.has("bySchool")).isTrue()
        assertThat(summary.body!!.has("overTime")).isTrue()

        val setQuota = putJson(
            "/api/admin/ai-usage/quotas/global",
            """{"dailyRequestLimit":500,"monthlyTokenLimit":1000000}""",
            session
        )
        assertThat(setQuota.status).isEqualTo(200)
        assertThat(setQuota.body!!["dailyRequestLimit"].asInt()).isEqualTo(500)

        val quotas = get("/api/admin/ai-usage/quotas", session)
        assertThat(quotas.status).isEqualTo(200)
        assertThat(quotas.bodyText).contains("1000000")
    }

    @Test
    fun `admin sees integrations backup status reconciliation queue and storage orphan scan`() {
        val session = adminSession()
        val integrations = get("/api/admin/platform/integrations", session)
        assertThat(integrations.status).isEqualTo(200)
        val names = integrations.body!!.map { it["name"].asText() }
        assertThat(names).contains("AI service", "SMS (Africa's Talking)", "Email (SMTP)", "Object storage (Cloudflare R2)", "M-Pesa (Daraja)")
        assertThat(integrations.bodyText).doesNotContain("test-key")

        val backups = get("/api/admin/platform/system/backups", session)
        assertThat(backups.status).isEqualTo(200)
        assertThat(backups.body!!["status"].asText()).isIn("OK", "STALE", "OUTDATED", "MISSING")
        assertThat(backups.body!!.has("backups")).isTrue()

        val recon = get("/api/admin/platform/payments/reconciliation", session)
        assertThat(recon.status).isEqualTo(200)
        val failed = get("/api/admin/platform/payments/transactions", session)
        assertThat(failed.status).isEqualTo(200)

        val orphans = get("/api/admin/platform/storage/orphans?dryRun=true", session)
        assertThat(orphans.status).isEqualTo(200)
        assertThat(orphans.body!!["dryRun"].asBoolean()).isTrue()
    }
}
