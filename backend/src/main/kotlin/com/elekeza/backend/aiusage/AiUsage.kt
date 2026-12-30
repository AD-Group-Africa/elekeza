package com.elekeza.backend.aiusage

import com.elekeza.backend.auth.User
import com.elekeza.backend.common.AuditLogService
import com.elekeza.backend.common.ai.AiClientException
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.Table
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.domain.Specification
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Repository
import org.springframework.stereotype.Service
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit

// ── Entity ────────────────────────────────────────────────────────────────────

object AiErrorCategory {
    const val NONE = "NONE"
    const val TIMEOUT = "TIMEOUT"
    const val RATE_LIMIT = "RATE_LIMIT"
    const val PROVIDER_ERROR = "PROVIDER_ERROR"
    const val UPSTREAM_UNAVAILABLE = "UPSTREAM_UNAVAILABLE"
    const val INVALID_RESPONSE = "INVALID_RESPONSE"
    const val QUOTA_EXCEEDED = "QUOTA_EXCEEDED"
}

@Entity
@Table(
    name = "ai_usage_records",
    indexes = [
        Index(name = "idx_ai_usage_created", columnList = "created_at"),
        Index(name = "idx_ai_usage_institution", columnList = "institution_id, created_at"),
        Index(name = "idx_ai_usage_user", columnList = "user_id, created_at"),
        Index(name = "idx_ai_usage_provider_model", columnList = "provider, model"),
        Index(name = "idx_ai_usage_module", columnList = "module"),
    ],
)
data class AiUsageRecord(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,
    @Column(name = "institution_id") val institutionId: Long? = null,
    @Column(name = "user_id") val userId: Long? = null,
    @Column(length = 60, nullable = false) val module: String = "AI",
    @Column(length = 40, nullable = false) val provider: String,
    @Column(length = 120) val model: String? = null,
    @Column(length = 120) val endpoint: String? = null,
    @Column(nullable = false) val success: Boolean = true,
    @Column(name = "error_category", length = 40, nullable = false) val errorCategory: String = AiErrorCategory.NONE,
    @Column(name = "http_status") val httpStatus: Int? = null,
    @Column(name = "latency_ms", nullable = false) val latencyMs: Long = 0,
    @Column(name = "input_tokens") val inputTokens: Long? = null,
    @Column(name = "output_tokens") val outputTokens: Long? = null,
    @Column(name = "usage_reported", nullable = false) val usageReported: Boolean = false,
    @Column(name = "estimated_cost_usd") val estimatedCostUsd: Double? = null,
    @Column(nullable = false) val fallback: Boolean = false,
    @Column(name = "created_at") val createdAt: Instant = Instant.now(),
)

@Entity
@Table(name = "ai_usage_quotas")
data class AiUsageQuota(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,
    @Column(name = "institution_id", unique = true) val institutionId: Long? = null,
    @Column(name = "daily_request_limit") var dailyRequestLimit: Int? = null,
    @Column(name = "monthly_token_limit") var monthlyTokenLimit: Long? = null,
    @Column(name = "updated_at") var updatedAt: Instant = Instant.now(),
    @Column(name = "updated_by") var updatedBy: Long? = null,
)

@Repository
interface AiUsageRecordRepository : JpaRepository<AiUsageRecord, Long>, JpaSpecificationExecutor<AiUsageRecord> {
    fun countByCreatedAtAfter(createdAt: Instant): Long
    fun countByInstitutionIdAndCreatedAtAfter(institutionId: Long, createdAt: Instant): Long
    fun findByCreatedAtAfterOrderByCreatedAtAsc(createdAt: Instant): List<AiUsageRecord>

    @Query("SELECT COALESCE(SUM(COALESCE(r.inputTokens, 0) + COALESCE(r.outputTokens, 0)), 0) FROM AiUsageRecord r WHERE r.createdAt >= :since")
    fun sumTokensSince(@Param("since") since: Instant): Long

    @Query("SELECT COALESCE(SUM(COALESCE(r.inputTokens, 0) + COALESCE(r.outputTokens, 0)), 0) FROM AiUsageRecord r WHERE r.institutionId = :institutionId AND r.createdAt >= :since")
    fun sumTokensSinceForInstitution(@Param("institutionId") institutionId: Long, @Param("since") since: Instant): Long
}

@Repository
interface AiUsageQuotaRepository : JpaRepository<AiUsageQuota, Long> {
    fun findByInstitutionId(institutionId: Long): AiUsageQuota?
    fun findFirstByInstitutionIdIsNull(): AiUsageQuota?
}

// ── Request context passed to the AI client ──────────────────────────────────

/** Carries module/user/school attribution for AI calls without changing the AiClient API. */
object AiUsageContext {
    data class Context(val module: String? = null, val userId: Long? = null, val institutionId: Long? = null)

    private val holder = ThreadLocal<Context>()

    fun <T> with(module: String, userId: Long?, institutionId: Long?, block: () -> T): T {
        val previous = holder.get()
        holder.set(Context(module, userId, institutionId))
        try {
            return block()
        } finally {
            if (previous == null) holder.remove() else holder.set(previous)
        }
    }

    fun current(): Context {
        holder.get()?.let { return it }
        val principal = SecurityContextHolder.getContext().authentication?.principal as? User
        return Context(module = null, userId = principal?.id, institutionId = principal?.institutionId)
    }
}

// ── Pricing ───────────────────────────────────────────────────────────────────

/**
 * Configurable provider pricing. Supplied as JSON in `AI_PRICING_JSON`, e.g.
 * {"groq/qwen/qwen3.8-27b":{"inputPerMillion":0.29,"outputPerMillion":0.59}}
 * or {"groq":{"inputPerMillion":...}}. Without pricing, cost is null (never
 * invented) and the dashboard reports that pricing is not configured.
 */
@Service
class AiPricingService(
    @Value("\${ai.pricing-json:}") private val pricingJson: String,
) {
    data class ModelPrice(val inputPerMillion: Double? = null, val outputPerMillion: Double? = null)

    private val mapper = ObjectMapper()
    val prices: Map<String, ModelPrice> by lazy { parse(pricingJson) }
    val configured: Boolean get() = prices.isNotEmpty()

    private fun parse(json: String): Map<String, ModelPrice> {
        if (json.isBlank()) return emptyMap()
        return runCatching {
            val root: JsonNode = mapper.readTree(json)
            if (!root.isObject) return emptyMap()
            val result = mutableMapOf<String, ModelPrice>()
            root.fields().forEach { (key, node) ->
                if (node.isObject) {
                    val input = node.get("inputPerMillion")?.takeIf { it.isNumber }?.asDouble()
                    val output = node.get("outputPerMillion")?.takeIf { it.isNumber }?.asDouble()
                    result[key] = ModelPrice(input, output)
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    fun estimate(provider: String, model: String?, inputTokens: Long?, outputTokens: Long?): Double? {
        if (inputTokens == null || outputTokens == null) return null
        val price = (model?.let { prices["$provider/$it"] }) ?: prices[provider] ?: return null
        val inputRate = price.inputPerMillion ?: return null
        val outputRate = price.outputPerMillion ?: return null
        return ((inputTokens * inputRate) + (outputTokens * outputRate)) / 1_000_000.0
    }
}

// ── Service ───────────────────────────────────────────────────────────────────

data class AiUsageFilters(
    val from: Instant,
    val to: Instant,
    val institutionId: Long? = null,
    val provider: String? = null,
    val model: String? = null,
    val module: String? = null,
)

@Service
class AiUsageService(
    private val recordRepo: AiUsageRecordRepository,
    private val quotaRepo: AiUsageQuotaRepository,
    private val pricing: AiPricingService,
    @Value("\${ai.usage.quota.enabled:true}") private val quotaEnabled: Boolean,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    /** Best-effort persistent usage record. Never breaks the AI request path. */
    fun record(
        module: String,
        provider: String,
        model: String?,
        endpoint: String?,
        success: Boolean,
        errorCategory: String,
        httpStatus: Int?,
        latencyMs: Long,
        inputTokens: Long?,
        outputTokens: Long?,
        usageReported: Boolean,
        fallback: Boolean = false,
    ) {
        runCatching {
            val ctx = AiUsageContext.current()
            val safeProvider = provider.ifBlank { "unknown" }
            val safeModel = model?.takeIf { it.isNotBlank() }
            val reported = usageReported && (inputTokens != null || outputTokens != null)
            val estimated = if (reported) {
                pricing.estimate(safeProvider, safeModel, inputTokens, outputTokens)
            } else null
            recordRepo.save(
                AiUsageRecord(
                    institutionId = ctx.institutionId,
                    userId = ctx.userId,
                    module = module.take(60),
                    provider = safeProvider.take(40),
                    model = safeModel?.take(120),
                    endpoint = endpoint?.take(120),
                    success = success,
                    errorCategory = errorCategory,
                    httpStatus = httpStatus,
                    latencyMs = latencyMs.coerceAtLeast(0),
                    inputTokens = if (reported) inputTokens else null,
                    outputTokens = if (reported) outputTokens else null,
                    usageReported = reported,
                    estimatedCostUsd = estimated,
                    fallback = fallback,
                )
            )
        }.onFailure { log.warn("AI usage accounting write failed (non-fatal): {}", it.message) }
    }

    /** Throws AiClientException(429) when the school (or global) quota is exhausted. */
    fun assertWithinQuota(institutionId: Long?) {
        if (!quotaEnabled) return
        val quota = (institutionId?.let { quotaRepo.findByInstitutionId(it) })
            ?: quotaRepo.findFirstByInstitutionIdIsNull()
            ?: return
        val dayStart = LocalDate.now(ZoneOffset.UTC).atStartOfDay(ZoneOffset.UTC).toInstant()
        val monthStart = LocalDate.now(ZoneOffset.UTC).withDayOfMonth(1).atStartOfDay(ZoneOffset.UTC).toInstant()
        quota.dailyRequestLimit?.let { limit ->
            if (limit <= 0) return@let
            val count = if (institutionId != null) {
                recordRepo.countByInstitutionIdAndCreatedAtAfter(institutionId, dayStart)
            } else {
                recordRepo.countByCreatedAtAfter(dayStart)
            }
            if (count >= limit) {
                throw AiClientException(429, "Daily AI usage quota exceeded", AiErrorCategory.QUOTA_EXCEEDED)
            }
        }
        quota.monthlyTokenLimit?.let { limit ->
            if (limit <= 0) return@let
            val tokens = if (institutionId != null) {
                recordRepo.sumTokensSinceForInstitution(institutionId, monthStart)
            } else {
                recordRepo.sumTokensSince(monthStart)
            }
            if (tokens >= limit) {
                throw AiClientException(429, "Monthly AI token quota exceeded", AiErrorCategory.QUOTA_EXCEEDED)
            }
        }
    }

    fun summary(filters: AiUsageFilters): Map<String, Any?> {
        val spec = buildSpec(filters)
        val records = recordRepo.findAll(spec, Sort.by(Sort.Direction.DESC, "createdAt"))
        return aggregate(records)
    }

    internal fun aggregate(records: List<AiUsageRecord>): Map<String, Any?> {
        val reported = records.filter { it.usageReported }
        val totalInput = reported.sumOf { it.inputTokens ?: 0L }
        val totalOutput = reported.sumOf { it.outputTokens ?: 0L }
        val costs = records.mapNotNull { it.estimatedCostUsd }
        val latencies = records.map { it.latencyMs }.sorted()
        val p95 = if (latencies.isEmpty()) 0L else latencies[((latencies.size - 1) * 0.95).toInt()]
        val unpriced = records.count { it.usageReported && it.estimatedCostUsd == null }

        fun tokensOrNull(list: List<AiUsageRecord>, selector: (AiUsageRecord) -> Long?): Long? {
            val withUsage = list.filter { it.usageReported }
            return if (withUsage.isEmpty()) null else withUsage.sumOf { selector(it) ?: 0L }
        }

        val byProvider = records.groupBy { it.provider }.map { (key, list) ->
            mapOf(
                "provider" to key,
                "requests" to list.size,
                "successful" to list.count { it.success },
                "failed" to list.count { !it.success },
                "inputTokens" to tokensOrNull(list) { it.inputTokens },
                "outputTokens" to tokensOrNull(list) { it.outputTokens },
                "estimatedCostUsd" to list.mapNotNull { it.estimatedCostUsd }.takeIf { it.isNotEmpty() }?.sum(),
                "avgLatencyMs" to list.map { it.latencyMs }.average().takeIf { !it.isNaN() }?.toLong(),
            )
        }.sortedByDescending { (it["requests"] as Int) }

        val byModel = records.groupBy { (it.provider to (it.model ?: "unknown")) }.map { (key, list) ->
            mapOf(
                "provider" to key.first,
                "model" to key.second,
                "requests" to list.size,
                "successful" to list.count { it.success },
                "failed" to list.count { !it.success },
                "inputTokens" to tokensOrNull(list) { it.inputTokens },
                "outputTokens" to tokensOrNull(list) { it.outputTokens },
                "estimatedCostUsd" to list.mapNotNull { it.estimatedCostUsd }.takeIf { it.isNotEmpty() }?.sum(),
                "avgLatencyMs" to list.map { it.latencyMs }.average().takeIf { !it.isNaN() }?.toLong(),
            )
        }.sortedByDescending { (it["requests"] as Int) }

        val byModule = records.groupBy { it.module }.map { (key, list) ->
            mapOf(
                "module" to key,
                "requests" to list.size,
                "failed" to list.count { !it.success },
                "inputTokens" to tokensOrNull(list) { it.inputTokens },
                "outputTokens" to tokensOrNull(list) { it.outputTokens },
                "estimatedCostUsd" to list.mapNotNull { it.estimatedCostUsd }.takeIf { it.isNotEmpty() }?.sum(),
                "avgLatencyMs" to list.map { it.latencyMs }.average().takeIf { !it.isNaN() }?.toLong(),
            )
        }.sortedByDescending { (it["requests"] as Int) }

        val bySchool = records.groupBy { it.institutionId }.map { (key, list) ->
            mapOf(
                "institutionId" to key,
                "requests" to list.size,
                "successful" to list.count { it.success },
                "failed" to list.count { !it.success },
                "inputTokens" to tokensOrNull(list) { it.inputTokens },
                "outputTokens" to tokensOrNull(list) { it.outputTokens },
                "estimatedCostUsd" to list.mapNotNull { it.estimatedCostUsd }.takeIf { it.isNotEmpty() }?.sum(),
                "unpricedRequests" to list.count { it.usageReported && it.estimatedCostUsd == null },
                "avgLatencyMs" to list.map { it.latencyMs }.average().takeIf { !it.isNaN() }?.toLong(),
            )
        }.sortedByDescending { (it["requests"] as Int) }

        val byUser = records.groupBy { it.userId }.map { (key, list) ->
            mapOf(
                "userId" to key,
                "requests" to list.size,
                "failed" to list.count { !it.success },
                "inputTokens" to tokensOrNull(list) { it.inputTokens },
                "outputTokens" to tokensOrNull(list) { it.outputTokens },
                "estimatedCostUsd" to list.mapNotNull { it.estimatedCostUsd }.takeIf { it.isNotEmpty() }?.sum(),
            )
        }.sortedByDescending { (it["requests"] as Int) }.take(100)

        val overTime = records.groupBy { it.createdAt.atZone(ZoneOffset.UTC).toLocalDate().toString() }
            .toSortedMap()
            .map { (date, list) ->
                mapOf(
                    "date" to date,
                    "requests" to list.size,
                    "failed" to list.count { !it.success },
                    "inputTokens" to tokensOrNull(list) { it.inputTokens },
                    "outputTokens" to tokensOrNull(list) { it.outputTokens },
                    "estimatedCostUsd" to list.mapNotNull { it.estimatedCostUsd }.takeIf { it.isNotEmpty() }?.sum(),
                    "avgLatencyMs" to list.map { it.latencyMs }.average().takeIf { !it.isNaN() }?.toLong(),
                )
            }

        return mapOf(
            "generatedAt" to Instant.now().toString(),
            "totals" to mapOf(
                "totalRequests" to records.size,
                "successful" to records.count { it.success },
                "failed" to records.count { !it.success },
                "timeouts" to records.count { it.errorCategory == AiErrorCategory.TIMEOUT },
                "rateLimits" to records.count { it.errorCategory == AiErrorCategory.RATE_LIMIT },
                "providerErrors" to records.count { it.errorCategory == AiErrorCategory.PROVIDER_ERROR },
                "upstreamUnavailable" to records.count { it.errorCategory == AiErrorCategory.UPSTREAM_UNAVAILABLE },
                "invalidResponses" to records.count { it.errorCategory == AiErrorCategory.INVALID_RESPONSE },
                "quotaExceeded" to records.count { it.errorCategory == AiErrorCategory.QUOTA_EXCEEDED },
                "fallbackResponses" to records.count { it.fallback },
                "inputTokens" to totalInput.takeIf { reported.isNotEmpty() },
                "outputTokens" to totalOutput.takeIf { reported.isNotEmpty() },
                "totalTokens" to (totalInput + totalOutput).takeIf { reported.isNotEmpty() },
                "usageReportedRequests" to reported.size,
                "usageUnreportedRequests" to records.size - reported.size,
                "avgLatencyMs" to latencies.takeIf { it.isNotEmpty() }?.average()?.toLong(),
                "p95LatencyMs" to p95.takeIf { latencies.isNotEmpty() },
                "estimatedCostUsd" to costs.takeIf { it.isNotEmpty() }?.sum(),
                "costsEstimated" to true,
                "pricingConfigured" to pricing.configured,
                "unpricedRequests" to unpriced,
            ),
            "byProvider" to byProvider,
            "byModel" to byModel,
            "byModule" to byModule,
            "bySchool" to bySchool,
            "byUser" to byUser,
            "overTime" to overTime,
            "unusualConsumption" to detectUnusualConsumption(),
            "quotas" to quotaRepo.findAll().map { it.toMap() },
        )
    }

    /** Simple anomaly heuristics over the last 14 days; these are indicators, not verdicts. */
    internal fun detectUnusualConsumption(now: Instant = Instant.now()): List<Map<String, Any?>> {
        val since = now.minus(14, ChronoUnit.DAYS)
        val records = recordRepo.findByCreatedAtAfterOrderByCreatedAtAsc(since)
        if (records.isEmpty()) return emptyList()
        val today = now.atZone(ZoneOffset.UTC).toLocalDate()
        val flags = mutableListOf<Map<String, Any?>>()
        records.groupBy { it.institutionId }.forEach { (institutionId, list) ->
            val byDay = list.groupBy { it.createdAt.atZone(ZoneOffset.UTC).toLocalDate() }
            val todayRecords = byDay[today].orEmpty()
            val previousDays = byDay.filterKeys { it.isBefore(today) }.values.filter { it.isNotEmpty() }
            if (previousDays.isNotEmpty()) {
                val avgRequests = previousDays.map { it.size }.average()
                if (todayRecords.size >= 20 && todayRecords.size > 3 * maxOf(1.0, avgRequests)) {
                    flags += mapOf(
                        "institutionId" to institutionId,
                        "metric" to "requests",
                        "today" to todayRecords.size,
                        "baselineAverage" to avgRequests,
                        "reason" to "Today's AI requests exceed 3x the 14-day daily average",
                    )
                }
                val todayTokens = todayRecords.sumOf { (it.inputTokens ?: 0) + (it.outputTokens ?: 0) }
                val avgTokens = previousDays.map { day -> day.sumOf { (it.inputTokens ?: 0) + (it.outputTokens ?: 0) } }.average()
                if (todayTokens >= 50_000 && todayTokens > 3 * maxOf(1.0, avgTokens)) {
                    flags += mapOf(
                        "institutionId" to institutionId,
                        "metric" to "tokens",
                        "today" to todayTokens,
                        "baselineAverage" to avgTokens,
                        "reason" to "Today's AI token use exceeds 3x the 14-day daily average",
                    )
                }
            }
            list.groupBy { it.userId }.forEach { (userId, userRecords) ->
                val userToday = userRecords.count { it.createdAt.atZone(ZoneOffset.UTC).toLocalDate() == today }
                if (userToday >= 200) {
                    flags += mapOf(
                        "institutionId" to institutionId,
                        "userId" to userId,
                        "metric" to "user_requests",
                        "today" to userToday,
                        "reason" to "A single user made 200+ AI requests today",
                    )
                }
            }
        }
        return flags
    }

    fun setQuota(institutionId: Long?, dailyRequestLimit: Int?, monthlyTokenLimit: Long?, updatedBy: Long?): AiUsageQuota {
        val existing = if (institutionId != null) quotaRepo.findByInstitutionId(institutionId)
            else quotaRepo.findFirstByInstitutionIdIsNull()
        val quota = existing?.copy(
            dailyRequestLimit = dailyRequestLimit,
            monthlyTokenLimit = monthlyTokenLimit,
            updatedAt = Instant.now(),
            updatedBy = updatedBy,
        ) ?: AiUsageQuota(
            institutionId = institutionId,
            dailyRequestLimit = dailyRequestLimit,
            monthlyTokenLimit = monthlyTokenLimit,
            updatedBy = updatedBy,
        )
        return quotaRepo.save(quota)
    }

    private fun buildSpec(filters: AiUsageFilters): Specification<AiUsageRecord> =
        Specification { root, _, cb ->
            val predicates = mutableListOf(
                cb.greaterThanOrEqualTo(root.get<Instant>("createdAt"), filters.from),
                cb.lessThanOrEqualTo(root.get<Instant>("createdAt"), filters.to),
            )
            filters.institutionId?.let { predicates += cb.equal(root.get<Long>("institutionId"), it) }
            filters.provider?.takeIf { it.isNotBlank() }?.let { predicates += cb.equal(root.get<String>("provider"), it) }
            filters.model?.takeIf { it.isNotBlank() }?.let { predicates += cb.equal(root.get<String>("model"), it) }
            filters.module?.takeIf { it.isNotBlank() }?.let { predicates += cb.equal(root.get<String>("module"), it) }
            cb.and(*predicates.toTypedArray())
        }

    private fun AiUsageQuota.toMap(): Map<String, Any?> = mapOf(
        "institutionId" to institutionId,
        "dailyRequestLimit" to dailyRequestLimit,
        "monthlyTokenLimit" to monthlyTokenLimit,
        "updatedAt" to updatedAt.toString(),
    )
}

// ── Admin API ─────────────────────────────────────────────────────────────────

@RestController
@RequestMapping("/api/admin/ai-usage")
@PreAuthorize("hasRole('ADMIN')")
class AiUsageAdminController(
    private val service: AiUsageService,
    private val auditLog: AuditLogService,
) {

    @GetMapping
    fun summary(
        @RequestParam(required = false) from: String?,
        @RequestParam(required = false) to: String?,
        @RequestParam(required = false) institutionId: Long?,
        @RequestParam(required = false) provider: String?,
        @RequestParam(required = false) model: String?,
        @RequestParam(required = false) module: String?,
    ): Map<String, Any?> {
        val now = Instant.now()
        val fromInstant = parseFrom(from) ?: now.minus(30, ChronoUnit.DAYS)
        val toInstant = parseTo(to) ?: now
        if (fromInstant.isAfter(toInstant)) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "from must be before to")
        }
        return service.summary(AiUsageFilters(fromInstant, toInstant, institutionId, provider, model, module))
    }

    @GetMapping("/quotas")
    fun quotas(): List<Map<String, Any?>> =
        service.summary(AiUsageFilters(Instant.EPOCH, Instant.EPOCH))["quotas"].let { raw ->
            @Suppress("UNCHECKED_CAST")
            (raw as? List<Map<String, Any?>>) ?: emptyList()
        }

    data class QuotaRequest(val dailyRequestLimit: Int? = null, val monthlyTokenLimit: Long? = null)

    @PutMapping("/quotas/{institutionId}")
    fun setQuota(
        @PathVariable institutionId: String,
        @RequestBody req: QuotaRequest,
        @AuthenticationPrincipal actor: User,
    ): Map<String, Any?> {
        val id = if (institutionId.equals("global", ignoreCase = true)) null
        else institutionId.toLongOrNull() ?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "institutionId must be numeric or 'global'")
        if ((req.dailyRequestLimit ?: 0) < 0 || (req.monthlyTokenLimit ?: 0) < 0) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Quota values must not be negative")
        }
        val saved = service.setQuota(id, req.dailyRequestLimit, req.monthlyTokenLimit, actor.id)
        auditLog.log(
            action = "AI_QUOTA_UPDATED",
            category = "ADMIN",
            userId = actor.id,
            detail = "institutionId=$institutionId daily=${req.dailyRequestLimit} monthlyTokens=${req.monthlyTokenLimit}",
        )
        return mapOf(
            "institutionId" to saved.institutionId,
            "dailyRequestLimit" to saved.dailyRequestLimit,
            "monthlyTokenLimit" to saved.monthlyTokenLimit,
            "updatedAt" to saved.updatedAt.toString(),
        )
    }

    private fun parseFrom(value: String?): Instant? = parseDate(value, endOfDay = false)
    private fun parseTo(value: String?): Instant? = parseDate(value, endOfDay = true)

    private fun parseDate(value: String?, endOfDay: Boolean): Instant? {
        val raw = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return try {
            if (raw.length == 10) {
                val date = LocalDate.parse(raw)
                val instant = if (endOfDay) date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().minusMillis(1)
                else date.atStartOfDay(ZoneOffset.UTC).toInstant()
                instant
            } else {
                Instant.parse(raw)
            }
        } catch (e: DateTimeParseException) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid date filter: $raw")
        }
    }
}
