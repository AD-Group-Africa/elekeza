package com.elekeza.backend.billing

import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.institution.Institution
import com.elekeza.backend.institution.InstitutionRepository
import com.elekeza.backend.notification.NotificationRepository
import com.elekeza.backend.payments.MpesaTransactionRepository
import com.elekeza.backend.payments.PaymentReconciliationEventRepository
import com.elekeza.backend.testutil.ApiTestSupport
import com.fasterxml.jackson.databind.JsonNode
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** A school's plan: only a confirmed payment adds time, and an ended plan never takes lessons away. */
@Transactional
class SubscriptionApiTest : ApiTestSupport() {

    @Autowired lateinit var institutions: InstitutionRepository
    @Autowired lateinit var subscriptions: BillingSubscriptionRepository
    @Autowired lateinit var invoices: BillingInvoiceRepository
    @Autowired lateinit var transactions: MpesaTransactionRepository
    @Autowired lateinit var review: PaymentReconciliationEventRepository
    @Autowired lateinit var notifications: NotificationRepository
    @Autowired lateinit var reminders: SubscriptionReminders

    private val password = "pass1234"
    private val n = System.nanoTime()
    private var school = 0L
    private lateinit var head: User

    @BeforeEach
    fun setup() {
        school = institutions.save(Institution(name = "Plan School $n")).id
        head = createUser("plan-head-$n@test.local", password, "Plan Head", UserRole.SCHOOL_ADMIN, school)
        createUser("plan-learner-$n@test.local", password, "Plan Learner", UserRole.STUDENT, school)
    }

    private fun session(user: User) = login(user.email, password)
    private fun status(): JsonNode = get("/api/billing/school", session(head)).body!!
    private fun pay(user: User = head) = postJson("/api/billing/school/pay", """{"phone":"254712345678"}""", session(user))

    private fun safaricomSays(checkout: String, amount: Int, result: Int = 0) = postJson(
        "/api/payments/callback",
        """{"Body":{"stkCallback":{"CheckoutRequestID":"$checkout","ResultCode":$result,"ResultDesc":"test",
           "CallbackMetadata":{"Item":[{"Name":"Amount","Value":$amount},{"Name":"MpesaReceiptNumber","Value":"RCP$n"}]}}}}""",
        null, withCsrf = false,
    )

    private fun checkoutOf(payment: JsonNode): String = invoices.findById(payment["id"].asLong()).get().checkoutRequestId!!

    private fun endedDaysAgo(days: Long) {
        val sub = subscriptions.findFirstByInstitutionIdAndStatusNot(school, "CANCELLED")
            ?: BillingSubscription(institutionId = school, planId = 1)
        sub.currentPeriodEnd = Instant.now().minus(Duration.ofDays(days))
        subscriptions.saveAndFlush(sub)
    }

    private fun upload(teacher: User) =
        postJson("/api/content/upload/text", """{"title":"Rain","text":"Rain falls from clouds."}""", session(teacher))

    @Test
    fun `the plan starts only when Safaricom confirms, and the receipt shows what was paid`() {
        assertThat(status()["standing"]["state"].asText()).isEqualTo("NONE")
        assertThat(status()["amount"].asInt()).isEqualTo(18000)

        val sent = pay()
        assertThat(sent.status).describedAs(sent.bodyText).isEqualTo(200)
        assertThat(sent.body!!["progress"].asText()).isEqualTo("WAITING")
        assertThat(status()["standing"]["state"].asText()).isEqualTo("NONE")

        safaricomSays(checkoutOf(sent.body!!), 18000)

        val after = status()
        assertThat(after["standing"]["state"].asText()).isEqualTo("ACTIVE")
        val receipt = after["payments"].single()
        assertThat(receipt["amount"].asInt()).isEqualTo(18000)
        assertThat(receipt["mpesaReceipt"].asText()).isEqualTo("RCP$n")
        assertThat(receipt["planName"].asText()).isEqualTo("Small school")
        assertThat(notifications.findByUserIdOrderByCreatedAtDesc(head.id).map { it.title }).contains("Payment received")
    }

    @Test
    fun `the same confirmation twice adds time once, and paying early adds to the time left`() {
        val checkout = checkoutOf(pay().body!!)
        safaricomSays(checkout, 18000)
        val first = Instant.parse(status()["standing"]["endsAt"].asText())
        safaricomSays(checkout, 18000)
        assertThat(Instant.parse(status()["standing"]["endsAt"].asText())).isEqualTo(first)

        safaricomSays(checkoutOf(pay().body!!), 18000)
        val second = Instant.parse(status()["standing"]["endsAt"].asText())
        assertThat(second).isEqualTo(first.atZone(SubscriptionService.ZONE).plusMonths(4).toInstant())
        assertThat(status()["payments"].size()).isEqualTo(2)
    }

    @Test
    fun `a cancelled or wrong payment activates nothing`() {
        val cancelled = pay().body!!
        safaricomSays(checkoutOf(cancelled), 18000, result = 1032)
        assertThat(get("/api/billing/school/payments/${cancelled["id"].asLong()}", session(head)).body!!["progress"].asText()).isEqualTo("FAILED")

        // The money and the request must agree, even if the payment itself was real.
        val checkout = checkoutOf(pay().body!!)
        val payment = transactions.findByCheckoutRequestId(checkout)!!
        transactions.saveAndFlush(payment.copy(amount = 5.0))
        safaricomSays(checkout, 5)
        assertThat(status()["standing"]["state"].asText()).isEqualTo("NONE")
        assertThat(review.findByReferenceKey("SUBSCRIPTION_NOT_MATCHED:$checkout")).isNotNull
    }

    @Test
    fun `a second prompt is refused while the first is waiting, and bad numbers are refused`() {
        assertThat(postJson("/api/billing/school/pay", """{"phone":"0712345678"}""", session(head)).status).isEqualTo(400)
        assertThat(pay().status).isEqualTo(200)
        assertThat(pay().status).isEqualTo(409)
    }

    @Test
    fun `new lessons stop two weeks after the plan ends, and nothing else does`() {
        val teacher = createUser("plan-teacher-$n@test.local", password, "Plan Teacher", UserRole.TEACHER, school)
        val made = upload(teacher)
        assertThat(made.status).describedAs("a pilot school with no plan: ${made.bodyText}").isEqualTo(200)
        val lesson = made.body!!["lessonId"].asLong()

        endedDaysAgo(13)
        assertThat(status()["standing"]["state"].asText()).isEqualTo("GRACE")
        assertThat(upload(teacher).status).isEqualTo(200)

        endedDaysAgo(15)
        val refused = upload(teacher)
        assertThat(refused.status).isEqualTo(402)
        assertThat(refused.bodyText).contains("Existing lessons and records still work")
        assertThat(get("/api/content/lessons/$lesson", session(teacher)).status).isEqualTo(200)
        assertThat(get("/api/teacher/student/progress", session(teacher)).status).isEqualTo(200)

        safaricomSays(checkoutOf(pay().body!!), 18000)
        assertThat(upload(teacher).status).isEqualTo(200)
    }

    @Test
    fun `each reminder goes out once`() {
        endedDaysAgo(-10)
        val now = Instant.now()
        fun titles() = notifications.findByUserIdOrderByCreatedAtDesc(head.id).map { it.title }
        reminders.run(now)
        reminders.run(now)
        assertThat(titles()).hasSize(1)
        assertThat(titles().first()).startsWith("Your Elekeza plan ends on")
        reminders.run(now.plus(Duration.ofDays(11)))
        reminders.run(now.plus(Duration.ofDays(25)))
        assertThat(titles()).hasSize(3).contains("New lessons are paused")
    }

    @Test
    fun `only the school's own administrator pays, and only the platform sets free time and prices`() {
        val other = institutions.save(Institution(name = "Other $n")).id
        val stranger = createUser("plan-other-$n@test.local", password, "Other Head", UserRole.SCHOOL_ADMIN, other)
        val teacher = createUser("plan-t2-$n@test.local", password, "Teacher", UserRole.TEACHER, school)
        val admin = createUser("plan-admin-$n@test.local", password, "Platform", UserRole.ADMIN)
        val payment = pay().body!!["id"].asLong()

        assertThat(get("/api/billing/school/payments/$payment", session(stranger)).status).isEqualTo(404)
        assertThat(pay(teacher).status).isEqualTo(403)
        val free = """{"until":"${LocalDate.now().plusDays(30)}","reason":"pilot"}"""
        assertThat(putJson("/api/billing/admin/schools/$school/covered-until", free, session(head)).status).isEqualTo(403)
        assertThat(putJson("/api/billing/admin/schools/$school/covered-until", free, session(admin)).body!!["state"].asText()).isEqualTo("ACTIVE")

        val price = """{"priceTerm":20000,"maxLearners":60}"""
        assertThat(putJson("/api/billing/admin/plans/SCHOOL_SMALL", price, session(head)).status).isEqualTo(403)
        assertThat(putJson("/api/billing/admin/plans/SCHOOL_SMALL", price, session(admin)).status).isEqualTo(200)
        assertThat(status()["amount"].asInt()).isEqualTo(20000)
        // the old way in, which let a school switch on a plan without paying
        assertThat(postJson("/api/billing/institutions/$school/subscriptions?planCode=SCHOOL_LARGE", "{}", session(head)).status).isIn(404, 405)
    }

    @Test
    fun `the price follows the number of learners`() {
        val plans = listOf(
            BillingPlan(code = "S", maxStudents = 60, priceTerm = BigDecimal(18000)),
            BillingPlan(code = "M", maxStudents = 200, priceTerm = BigDecimal(40000)),
            BillingPlan(code = "L", maxStudents = 500, priceTerm = BigDecimal(80000), extraLearnerPrice = BigDecimal(160)),
        )
        fun price(learners: Int) = SubscriptionService.quoteFor(plans, learners)!!.amount.toInt()
        assertThat(listOf(0, 60, 61, 200, 201, 500, 510).map { price(it) })
            .containsExactly(18000, 18000, 40000, 40000, 80000, 80000, 81600)
        assertThat(SubscriptionService.quoteFor(plans.take(2), 201)).isNull()
    }

    @Test
    fun `the Family plan is hidden until it is switched on`() {
        assertThat(get("/api/billing/plans", null).bodyText).contains("Small school").doesNotContain("FAMILY")
        val signUp = """{"email":"parent-$n@test.local","password":"$password","name":"Parent","termsAccepted":true,"accountType":"GUARDIAN"}"""
        assertThat(postJson("/api/auth/register", signUp, null).status).isEqualTo(403)
    }
}
