package com.elekeza.backend.guardian

import com.elekeza.backend.auth.User
import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.institution.GuardianLink
import com.elekeza.backend.institution.GuardianLinkRepository
import com.elekeza.backend.testutil.ApiTestSupport
import jakarta.servlet.http.Cookie
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.temporal.ChronoUnit

/** R-01 regression suite: guardian ward authorization must reflect *current
 * persisted* guardian_links state on every request.
 *
 * The vulnerability (SEC-01): three endpoints resolved the guardian's link with
 * `guardianLinkRepo.findAll().firstOrNull { guardianId == id && learnerId == id }`
 * — matching only the two IDs, never `isActive`, `revokedAt` or `expiresAt`. A
 * school revoking a guardian therefore removed the ward from GET /api/guardian/wards
 * while `/wards/{id}`, `/reports` and `/wards/{id}/learning-support` kept serving
 * that learner's name, scores and progress. Because the check never consulted the
 * database's lifecycle columns, no JWT renewal or logout was involved either way.
 *
 * Every test drives revocation through the real admin HTTP endpoint so the
 * evidence is persisted state, not an in-memory stub, and then reuses the SAME
 * access cookie — proving revocation takes effect without a fresh login.
 */
@Transactional
class GuardianRevocationAuthorizationTest : ApiTestSupport() {

    @Autowired lateinit var guardianLinkRepository: GuardianLinkRepository

    // ── fixtures ────────────────────────────────────────────────────────────

    private data class Scenario(
        val guardian: User,
        val learner: User,
        val guardianSession: Cookie,
        val adminSession: Cookie,
        val tag: Long,
    )

    /** Distinct users per test; institution 1 for admin/learner, as the endpoints expect. */
    private fun scenario(linkIsActive: Boolean = true, expiresAt: Instant? = null): Scenario {
        val tag = System.nanoTime()
        val adminEmail = "r01-admin-$tag@test.local"
        val guardianEmail = "r01-guardian-$tag@test.local"
        val learnerEmail = "r01-learner-$tag@test.local"

        createUser(adminEmail, "adminpass1", "R01 Admin $tag", UserRole.SCHOOL_ADMIN, 1)
        val guardian = createUser(guardianEmail, "guardianpass1", "R01 Guardian $tag", UserRole.GUARDIAN, 1)
        val learner = createUser(learnerEmail, "learnerpass1", "R01 Learner $tag", UserRole.STUDENT, 1)

        guardianLinkRepository.save(
            GuardianLink(
                guardianId = guardian.id,
                learnerId = learner.id,
                relationship = "PARENT",
                isActive = linkIsActive,
                expiresAt = expiresAt,
            )
        )
        return Scenario(
            guardian = guardian,
            learner = learner,
            guardianSession = login(guardianEmail, "guardianpass1"),
            adminSession = login(adminEmail, "adminpass1"),
            tag = tag,
        )
    }

    private fun csrfPost(session: Cookie, url: String): MvcResult {
        val builder = MockMvcRequestBuilders.post(url).cookie(session)
        val pair = csrf(session)
        return mockMvc.perform(builder.cookie(pair.cookie).header("X-XSRF-TOKEN", pair.token)).andReturn()
    }

    private fun linkPath(learnerId: Long, guardianId: Long, action: String) =
        "/api/institutions/1/learners/$learnerId/guardian-links/$guardianId/$action"

    private fun revoke(s: Scenario): Int =
        csrfPost(s.adminSession, linkPath(s.learner.id, s.guardian.id, "revoke")).response.status

    private fun restore(s: Scenario): Int =
        csrfPost(s.adminSession, linkPath(s.learner.id, s.guardian.id, "restore")).response.status

    /** Every endpoint the audit flagged, plus the endpoints that were already correct. */
    private fun auditedEndpoints(s: Scenario): List<String> = listOf(
        "/api/guardian/wards/${s.learner.id}",
        "/api/guardian/reports",
        "/api/guardian/wards/${s.learner.id}/learning-support",
    )

    private fun controlEndpoints(s: Scenario): List<String> = listOf(
        "/api/guardian/wards/${s.learner.id}/progress",
        "/api/guardian/wards/${s.learner.id}/digest",
    )

    private fun assertNoLeak(s: Scenario, bodyText: String, endpoint: String) {
        assertThat(bodyText)
            .describedAs("denied response from $endpoint must not leak the learner's identity")
            .doesNotContain(s.learner.name)
            .doesNotContain(s.learner.email)
    }

    // ── 1. legitimate access still works ────────────────────────────────────

    @Test
    fun `active guardian keeps full access to every audited endpoint`() {
        val s = scenario()
        auditedEndpoints(s).forEach { endpoint ->
            val out = get(endpoint, s.guardianSession)
            assertThat(out.status).describedAs("active guardian GET $endpoint").isEqualTo(200)
            assertThat(out.bodyText).describedAs("active guardian GET $endpoint body").contains(s.learner.name)
        }
        val analytics = get("/api/analytics/guardian", s.guardianSession)
        assertThat(analytics.status).isEqualTo(200)
        assertThat(analytics.bodyText).contains(s.learner.name)
    }

    // ── 2. the vulnerability: revocation must close all three ───────────────

    @Test
    fun `revoked guardian is denied all three audited endpoints with the same token`() {
        val s = scenario()
        // Baseline over the very same cookie before revocation.
        assertThat(get("/api/guardian/wards/${s.learner.id}", s.guardianSession).status).isEqualTo(200)
        assertThat(get("/api/guardian/reports", s.guardianSession).bodyText).contains(s.learner.name)
        assertThat(get("/api/guardian/wards/${s.learner.id}/learning-support", s.guardianSession).status).isEqualTo(200)

        assertThat(revoke(s)).describedAs("admin revoke").isEqualTo(200)

        // No logout, no re-login: same access cookie.
        val detail = get("/api/guardian/wards/${s.learner.id}", s.guardianSession)
        assertThat(detail.status).describedAs("revoked guardian GET /wards/{id}").isEqualTo(403)
        assertNoLeak(s, detail.bodyText, "/wards/{id}")

        val reports = get("/api/guardian/reports", s.guardianSession)
        assertThat(reports.status).isEqualTo(200)
        assertThat(reports.bodyText).describedAs("revoked guardian reports list").doesNotContain(s.learner.name)

        val support = get("/api/guardian/wards/${s.learner.id}/learning-support", s.guardianSession)
        assertThat(support.status).describedAs("revoked guardian GET /learning-support").isEqualTo(403)
        assertNoLeak(s, support.bodyText, "/learning-support")
    }

    @Test
    fun `revocation also closes the analytics ward feed`() {
        val s = scenario()
        assertThat(get("/api/analytics/guardian", s.guardianSession).bodyText).contains(s.learner.name)
        assertThat(revoke(s)).isEqualTo(200)
        val after = get("/api/analytics/guardian", s.guardianSession)
        assertThat(after.status).isEqualTo(200)
        assertThat(after.bodyText).describedAs("revoked guardian analytics").doesNotContain(s.learner.name)
    }

    // ── 3. lifecycle states that must also fail closed ──────────────────────

    @Test
    fun `expired temporary link grants no ward access`() {
        val s = scenario(expiresAt = Instant.now().minus(1, ChronoUnit.HOURS))
        auditedEndpoints(s).forEach { endpoint ->
            val out = get(endpoint, s.guardianSession)
            if (endpoint.endsWith("/reports")) {
                assertThat(out.bodyText).doesNotContain(s.learner.name)
            } else {
                assertThat(out.status).describedAs("expired link GET $endpoint").isEqualTo(403)
            }
            assertNoLeak(s, out.bodyText, endpoint)
        }
    }

    @Test
    fun `deactivated link (isActive false, never revoked) grants no ward access`() {
        val s = scenario(linkIsActive = false)
        auditedEndpoints(s).forEach { endpoint ->
            val out = get(endpoint, s.guardianSession)
            if (endpoint.endsWith("/reports")) {
                assertThat(out.bodyText).doesNotContain(s.learner.name)
            } else {
                assertThat(out.status).describedAs("inactive link GET $endpoint").isEqualTo(403)
            }
            assertNoLeak(s, out.bodyText, endpoint)
        }
    }

    @Test
    fun `guardian with no link at all is denied and sees nothing`() {
        val s = scenario()
        guardianLinkRepository.findByGuardianId(s.guardian.id).forEach { guardianLinkRepository.delete(it) }
        auditedEndpoints(s).forEach { endpoint ->
            val out = get(endpoint, s.guardianSession)
            if (endpoint.endsWith("/reports")) {
                assertThat(out.bodyText).doesNotContain(s.learner.name)
            } else {
                assertThat(out.status).describedAs("no-link GET $endpoint").isEqualTo(403)
            }
            assertNoLeak(s, out.bodyText, endpoint)
        }
    }

    // ── 4. client-supplied IDs never establish authorization ────────────────

    @Test
    fun `a client-supplied ward id belonging to another guardian is denied`() {
        val mine = scenario()
        val other = scenario() // separate family
        // Guardian from family A probes family B's learner id.
        val detail = get("/api/guardian/wards/${other.learner.id}", mine.guardianSession)
        assertThat(detail.status).isEqualTo(403)
        assertNoLeak(other, detail.bodyText, "/wards/{id} cross-family")

        val support = get("/api/guardian/wards/${other.learner.id}/learning-support", mine.guardianSession)
        assertThat(support.status).isEqualTo(403)
        assertNoLeak(other, support.bodyText, "/learning-support cross-family")

        val reports = get("/api/guardian/reports", mine.guardianSession)
        assertThat(reports.bodyText).doesNotContain(other.learner.name)
    }

    @Test
    fun `a revoked guardian cannot regain access by supplying the ward id`() {
        val s = scenario()
        assertThat(revoke(s)).isEqualTo(200)
        // Same cookie, explicit ward id — the id alone must never re-authorize.
        assertThat(get("/api/guardian/wards/${s.learner.id}", s.guardianSession).status).isEqualTo(403)
        assertThat(get("/api/guardian/wards/${s.learner.id}/learning-support", s.guardianSession).status).isEqualTo(403)
        // And no other ward became visible in compensation.
        val wards = get("/api/guardian/wards", s.guardianSession)
        assertThat(wards.bodyText).isEqualTo("[]")
    }

    // ── 5. non-guardian principals cannot use the guardian surface ──────────

    @Test
    fun `a learner cannot reach guardian ward endpoints even for their own id`() {
        val s = scenario()
        val learnerSession = login(s.learner.email, "learnerpass1")
        auditedEndpoints(s).forEach { endpoint ->
            val out = get(endpoint, learnerSession)
            assertThat(out.status).describedAs("student GET $endpoint").isIn(401, 403)
            assertNoLeak(s, out.bodyText, endpoint)
        }
    }

    @Test
    fun `an admin without a guardian link is still denied ward detail`() {
        val s = scenario()
        // No role bypass: authorization is the persisted relationship, not the role name.
        val detail = get("/api/guardian/wards/${s.learner.id}", s.adminSession)
        assertThat(detail.status).isIn(401, 403)
        assertNoLeak(s, detail.bodyText, "/wards/{id} admin-without-link")
    }

    // ── 6. restore is the only way back ─────────────────────────────────────

    @Test
    fun `restoring the link re-grants access without a new login`() {
        val s = scenario()
        assertThat(revoke(s)).isEqualTo(200)
        assertThat(get("/api/guardian/wards/${s.learner.id}", s.guardianSession).status).isEqualTo(403)

        assertThat(restore(s)).isEqualTo(200)

        val detail = get("/api/guardian/wards/${s.learner.id}", s.guardianSession)
        assertThat(detail.status).isEqualTo(200)
        assertThat(detail.bodyText).contains(s.learner.name)

        val reports = get("/api/guardian/reports", s.guardianSession)
        assertThat(reports.bodyText).contains(s.learner.name)

        val support = get("/api/guardian/wards/${s.learner.id}/learning-support", s.guardianSession)
        assertThat(support.status).isEqualTo(200)
        assertThat(support.bodyText).contains(s.learner.name)
    }

    // ── 7. re-linking after revocation ──────────────────────────────────────

    private fun pairLinks(s: Scenario) =
        guardianLinkRepository.findByGuardianId(s.guardian.id).filter { it.learnerId == s.learner.id }

    @Test
    fun `re-linking a revoked guardian reuses the row instead of creating a duplicate`() {
        val s = scenario()
        createUser("r01-teacher-${s.tag}@test.local", "teacherpass1", "R01 Teacher ${s.tag}", UserRole.TEACHER, 1)
        val teacherSession = login("r01-teacher-${s.tag}@test.local", "teacherpass1")
        val relink = """{"studentId":${s.learner.id},"guardianEmail":"${s.guardian.email}","relationship":"PARENT"}"""

        // The link already exists and is live: no second row.
        assertThat(postJson("/api/teacher/guardian-link", relink, teacherSession).status).isEqualTo(200)
        assertThat(pairLinks(s)).hasSize(1)

        assertThat(revoke(s)).isEqualTo(200)
        assertThat(postJson("/api/teacher/guardian-link", relink, teacherSession).status).isEqualTo(200)
        assertThat(pairLinks(s))
            .describedAs("re-linking must reuse the existing guardian_links row")
            .hasSize(1)

        // Two rows with is_active = true make the single-result lifecycle query
        // throw, turning the guardian's own consent request into a 500.
        val consent = postJson(
            "/api/privacy/consent",
            """{"type":"LEARNER_DATA_PROCESSING","subjectUserId":${s.learner.id}}""",
            s.guardianSession
        )
        assertThat(consent.status).describedAs("restored guardian consent: ${consent.bodyText}").isEqualTo(201)
        assertThat(get("/api/guardian/wards/${s.learner.id}", s.guardianSession).status).isEqualTo(200)
    }

    // ── 8. control: endpoints that were already lifecycle-aware ─────────────

    @Test
    fun `control endpoints deny a revoked guardian both before and after remediation`() {
        val s = scenario()
        assertThat(revoke(s)).isEqualTo(200)
        controlEndpoints(s).forEach { endpoint ->
            val out = get(endpoint, s.guardianSession)
            assertThat(out.status).describedAs("revoked guardian GET $endpoint").isEqualTo(403)
            assertNoLeak(s, out.bodyText, endpoint)
        }
    }
}