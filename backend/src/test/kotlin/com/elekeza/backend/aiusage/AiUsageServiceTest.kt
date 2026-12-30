package com.elekeza.backend.aiusage

import com.elekeza.backend.common.ai.AiClientException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito
import java.time.Instant
import java.time.temporal.ChronoUnit

class AiUsageServiceTest {

    private val recordRepo = Mockito.mock(AiUsageRecordRepository::class.java)
    private val quotaRepo = Mockito.mock(AiUsageQuotaRepository::class.java)

    private fun anyInstant(): Instant = Mockito.any(Instant::class.java) ?: Instant.EPOCH

    private fun service(pricingJson: String = """{"groq/qwen":{"inputPerMillion":1.0,"outputPerMillion":2.0}}""", quotaEnabled: Boolean = true): AiUsageService {
        Mockito.`when`(quotaRepo.findAll()).thenReturn(emptyList())
        Mockito.`when`(recordRepo.findByCreatedAtAfterOrderByCreatedAtAsc(anyInstant())).thenReturn(emptyList())
        return AiUsageService(recordRepo, quotaRepo, AiPricingService(pricingJson), quotaEnabled)
    }

    @Test
    fun `pricing is configurable and never invents cost when unconfigured`() {
        val pricing = AiPricingService("""{"groq/qwen":{"inputPerMillion":1.0,"outputPerMillion":2.0}}""")
        assertThat(pricing.configured).isTrue()
        assertThat(pricing.estimate("groq", "qwen", 1_000_000, 1_000_000)).isEqualTo(3.0)
        assertThat(pricing.estimate("groq", "qwen", null, null)).isNull()
        assertThat(pricing.estimate("groq", "other", 1000, 1000)).isNull()

        val empty = AiPricingService("")
        assertThat(empty.configured).isFalse()
        assertThat(empty.estimate("groq", "qwen", 1000, 1000)).isNull()
    }

    @Test
    fun `record stores tokens and estimated cost only when provider reported usage`() {
        val svc = service()
        val captor = ArgumentCaptor.forClass(AiUsageRecord::class.java)
        Mockito.`when`(recordRepo.save(captor.capture())).thenAnswer { it.getArgument(0) }

        AiUsageContext.with("TUTOR", userId = 12L, institutionId = 3L) {
            svc.record(
                module = "TUTOR", provider = "groq", model = "qwen", endpoint = "/ai/tutor/chat",
                success = true, errorCategory = AiErrorCategory.NONE, httpStatus = 200, latencyMs = 500,
                inputTokens = 1000, outputTokens = 500, usageReported = true,
            )
        }
        val saved = captor.value
        assertThat(saved.institutionId).isEqualTo(3L)
        assertThat(saved.userId).isEqualTo(12L)
        assertThat(saved.module).isEqualTo("TUTOR")
        assertThat(saved.inputTokens).isEqualTo(1000L)
        assertThat(saved.outputTokens).isEqualTo(500L)
        assertThat(saved.usageReported).isTrue()
        assertThat(saved.estimatedCostUsd).isEqualTo(0.002)

        AiUsageContext.with("TUTOR", userId = 12L, institutionId = 3L) {
            svc.record(
                module = "TUTOR", provider = "groq", model = "qwen", endpoint = "/ai/tutor/chat",
                success = true, errorCategory = AiErrorCategory.NONE, httpStatus = 200, latencyMs = 400,
                inputTokens = 0, outputTokens = 0, usageReported = false,
            )
        }
        val unreported = captor.value
        assertThat(unreported.usageReported).isFalse()
        assertThat(unreported.inputTokens).isNull()
        assertThat(unreported.outputTokens).isNull()
        assertThat(unreported.estimatedCostUsd).isNull()
    }

    @Test
    fun `summary aggregates error classes token usage latency and dimensions`() {
        val svc = service()
        val now = Instant.now()
        val records = listOf(
            AiUsageRecord(
                institutionId = 1L, userId = 10L, module = "TUTOR", provider = "groq", model = "qwen",
                success = true, latencyMs = 100, inputTokens = 1000, outputTokens = 500,
                usageReported = true, estimatedCostUsd = 0.002, createdAt = now.minus(1, ChronoUnit.HOURS),
            ),
            AiUsageRecord(
                institutionId = 1L, userId = 11L, module = "CONTENT_ADAPTATION", provider = "groq", model = "qwen",
                success = false, errorCategory = AiErrorCategory.RATE_LIMIT, latencyMs = 300,
                usageReported = false, createdAt = now.minus(2, ChronoUnit.HOURS),
            ),
            AiUsageRecord(
                institutionId = 2L, userId = 12L, module = "TUTOR", provider = "openai", model = "gpt",
                success = false, errorCategory = AiErrorCategory.TIMEOUT, latencyMs = 500,
                usageReported = true, inputTokens = 200, outputTokens = 100, estimatedCostUsd = null,
                createdAt = now.minus(3, ChronoUnit.HOURS),
            ),
        )

        @Suppress("UNCHECKED_CAST")
        val summary = svc.aggregate(records)

        val totals = summary["totals"] as Map<String, Any?>
        assertThat(totals["totalRequests"]).isEqualTo(3)
        assertThat(totals["successful"]).isEqualTo(1)
        assertThat(totals["failed"]).isEqualTo(2)
        assertThat(totals["timeouts"]).isEqualTo(1)
        assertThat(totals["rateLimits"]).isEqualTo(1)
        assertThat(totals["usageReportedRequests"]).isEqualTo(2)
        assertThat(totals["usageUnreportedRequests"]).isEqualTo(1)
        assertThat(totals["totalTokens"]).isEqualTo(1800L)
        assertThat(totals["estimatedCostUsd"]).isEqualTo(0.002)
        assertThat(totals["costsEstimated"]).isEqualTo(true)
        assertThat(totals["pricingConfigured"]).isEqualTo(true)
        assertThat(totals["unpricedRequests"]).isEqualTo(1)

        val byProvider = summary["byProvider"] as List<Map<String, Any?>>
        assertThat(byProvider.map { it["provider"] }).containsExactlyInAnyOrder("groq", "openai")
        val bySchool = summary["bySchool"] as List<Map<String, Any?>>
        assertThat(bySchool.map { it["institutionId"] }).containsExactlyInAnyOrder(1L, 2L)
        val byModule = summary["byModule"] as List<Map<String, Any?>>
        assertThat(byModule.map { it["module"] }).contains("TUTOR", "CONTENT_ADAPTATION")
        val overTime = summary["overTime"] as List<Map<String, Any?>>
        assertThat(overTime).isNotEmpty()
    }

    @Test
    fun `quota blocks requests when daily or monthly limit is reached`() {
        val svc = service()
        Mockito.`when`(quotaRepo.findByInstitutionId(5L)).thenReturn(
            AiUsageQuota(institutionId = 5L, dailyRequestLimit = 2, monthlyTokenLimit = null)
        )
        Mockito.`when`(recordRepo.countByInstitutionIdAndCreatedAtAfter(Mockito.anyLong(), anyInstant())).thenReturn(1L)
        svc.assertWithinQuota(5L)

        Mockito.`when`(recordRepo.countByInstitutionIdAndCreatedAtAfter(Mockito.anyLong(), anyInstant())).thenReturn(2L)
        assertThatThrownBy { svc.assertWithinQuota(5L) }
            .isInstanceOf(AiClientException::class.java)
            .satisfies({ ex ->
                val aiEx = ex as AiClientException
                assertThat(aiEx.statusCode).isEqualTo(429)
                assertThat(aiEx.errorCategory).isEqualTo(AiErrorCategory.QUOTA_EXCEEDED)
            })
    }

    @Test
    fun `monthly token quota blocks when exhausted`() {
        val svc = service()
        Mockito.`when`(quotaRepo.findByInstitutionId(6L)).thenReturn(
            AiUsageQuota(institutionId = 6L, dailyRequestLimit = null, monthlyTokenLimit = 1000)
        )
        Mockito.`when`(recordRepo.sumTokensSinceForInstitution(Mockito.anyLong(), anyInstant())).thenReturn(1000L)
        assertThatThrownBy { svc.assertWithinQuota(6L) }.isInstanceOf(AiClientException::class.java)
    }

    @Test
    fun `disabled quota enforcement allows requests`() {
        val svc = service(quotaEnabled = false)
        Mockito.`when`(quotaRepo.findFirstByInstitutionIdIsNull()).thenReturn(AiUsageQuota(dailyRequestLimit = 0))
        svc.assertWithinQuota(null)
        Mockito.verify(recordRepo, Mockito.never()).countByCreatedAtAfter(anyInstant())
    }
}
