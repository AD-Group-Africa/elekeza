package com.elekeza.backend.common.ai

import com.elekeza.backend.aiusage.AiErrorCategory
import com.elekeza.backend.aiusage.AiUsageContext
import com.elekeza.backend.aiusage.AiUsageService
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.http.HttpStatusCode
import org.springframework.stereotype.Service
import org.springframework.web.reactive.function.client.WebClient
import reactor.core.publisher.Mono
import java.time.Duration
import java.util.concurrent.TimeoutException

/**
 * Real AI service client.
 *
 * Every call records persistent usage accounting (latency, success/failure,
 * error classification, token counts only when the AI service reports them).
 * When the AI service is unreachable or fails, the call fails honestly with a
 * classified exception; no token count or cost is invented.
 */
@Service
@ConditionalOnProperty(name = ["ai.client.type"], havingValue = "real", matchIfMissing = false)
class RealAiClient(
    private val objectMapper: ObjectMapper,
    private val aiUsageService: AiUsageService,
    @Value("\${ai.base-url:http://localhost:8000}") private val baseUrl: String,
    @Value("\${ai.internal-secret}") private val internalSecret: String,
    @Value("\${ai.timeout-seconds:60}") private val timeoutSeconds: Long,
    @Value("\${ai.provider-name:}") private val configuredProvider: String,
    @Value("\${ai.model-name:}") private val configuredModel: String
) : AiClient {

    private val log = LoggerFactory.getLogger(javaClass)

    private val webClient: WebClient by lazy {
        WebClient.builder()
            .baseUrl(baseUrl)
            .defaultHeader("X-Internal-Key", internalSecret)
            // A long lesson's embeddings are larger than the 256 KB default.
            .codecs { it.defaultCodecs().maxInMemorySize(8 * 1024 * 1024) }
            .build()
    }

    private data class RawResponse(val body: String, val headers: Map<String, String>)

    override fun simplifyText(request: SimplifyTextRequest): LessonJSON =
        call("/ai/simplify/text", request, LessonJSON::class.java, "CONTENT_ADAPTATION")

    override fun simplifyImage(request: SimplifyImageRequest): LessonJSON =
        call("/ai/simplify/image", request, LessonJSON::class.java, "CONTENT_ADAPTATION")

    override fun generateQuiz(request: GenerateQuizRequest): QuizJSON =
        call("/ai/quiz/generate", request, QuizJSON::class.java, "CONTENT_ADAPTATION")

    override fun adaptiveResponse(request: AdaptiveResponseRequest): AdaptiveResponseJSON =
        call("/ai/quiz/adaptive-response", request, AdaptiveResponseJSON::class.java, "QUIZ_ADAPTIVE")

    override fun wrongAnswerFlow(request: WrongAnswerFlowRequest): WrongAnswerFlowJSON =
        call("/ai/quiz/wrong-answer-flow", request, WrongAnswerFlowJSON::class.java, "QUIZ_ADAPTIVE")

    override fun tutorChat(request: TutorChatRequest): TutorChatResponse =
        call("/ai/tutor/chat", request, TutorChatResponse::class.java, "TUTOR")

    fun embed(texts: List<String>, timeout: Duration): EmbedResponse {
        val out = call("/ai/embed", EmbedRequest(texts), EmbedResponse::class.java, "LESSON_SEARCH", timeout)
        if (out.vectors.size != texts.size) {
            throw AiClientException(502, "Wrong number of embeddings", AiErrorCategory.INVALID_RESPONSE)
        }
        return out
    }

    /** Runs inside our own AI service, so it is not recorded as AI usage. */
    override fun readImage(image: ByteArray, mediaType: String): String? = runCatching {
        webClient.post().uri("/ai/ocr")
            .bodyValue(OcrRequest(java.util.Base64.getEncoder().encodeToString(image), mediaType))
            .retrieve().bodyToMono(OcrResponse::class.java).timeout(Duration.ofSeconds(60)).block()?.text
    }.onFailure { log.warn("Could not read a scanned page: {}", it.javaClass.simpleName) }.getOrNull()

    /** Free check, not recorded as AI usage. Null when the AI service does not answer. */
    fun embedStatus(): EmbedStatus? = runCatching {
        webClient.get().uri("/ai/embed/status").retrieve()
            .bodyToMono(EmbedStatus::class.java).timeout(Duration.ofSeconds(5)).block()
    }.getOrNull()

    private fun <T : Any> call(
        path: String,
        body: Any,
        type: Class<T>,
        defaultModule: String,
        timeout: Duration = Duration.ofSeconds(timeoutSeconds),
    ): T {
        val ctx = AiUsageContext.current()
        val module = ctx.module ?: defaultModule
        val started = System.nanoTime()

        // Quota check before the provider call. Exceeding it is classified and recorded.
        try {
            aiUsageService.assertWithinQuota(ctx.institutionId)
        } catch (e: AiClientException) {
            val category = e.errorCategory ?: AiErrorCategory.QUOTA_EXCEEDED
            record(module, path, false, category, e.statusCode, started, null, null, false, null, null, false)
            log.warn("AI call to {} blocked by quota for institution={}", path, ctx.institutionId)
            throw e
        }

        val response: RawResponse = try {
            log.debug("AI call -> $path")
            webClient.post()
                .uri(path)
                .bodyValue(body)
                .exchangeToMono { resp ->
                    val status = resp.statusCode()
                    val headerMap = extractHeaders(resp.headers().asHttpHeaders())
                    if (status.isError) {
                        resp.bodyToMono(String::class.java).defaultIfEmpty("")
                            .flatMap { detail ->
                                val code = status.value()
                                val category = when (code) {
                                    429 -> AiErrorCategory.RATE_LIMIT
                                    408, 504 -> AiErrorCategory.TIMEOUT
                                    else -> if (code >= 500) AiErrorCategory.PROVIDER_ERROR else AiErrorCategory.INVALID_RESPONSE
                                }
                                Mono.error(AiClientException(code, "AI error on $path: ${detail.take(200)}", category))
                            }
                    } else {
                        resp.bodyToMono(String::class.java).defaultIfEmpty("")
                            .map { text -> RawResponse(text, headerMap) }
                    }
                }
                .timeout(timeout)
                .block()
                ?: throw AiClientException(502, "AI service returned empty response for $path", AiErrorCategory.INVALID_RESPONSE)
        } catch (e: AiClientException) {
            val category = e.errorCategory ?: classifyStatus(e.statusCode)
            record(module, path, false, category, e.statusCode, started, null, null, false, null, null, false)
            throw e
        } catch (e: Exception) {
            val chain = generateSequence<Throwable>(e) { it.cause }.toList()
            val isTimeout = chain.any { it is TimeoutException } ||
                chain.any {
                    val msg = (it.message ?: "").lowercase()
                    msg.contains("timeout") || msg.contains("timed out")
                }
            if (isTimeout) {
                record(module, path, false, AiErrorCategory.TIMEOUT, 504, started, null, null, false, null, null, false)
                throw AiClientException(504, "AI service timed out after ${timeout.toSeconds()}s on $path", AiErrorCategory.TIMEOUT)
            }
            record(module, path, false, AiErrorCategory.UPSTREAM_UNAVAILABLE, 503, started, null, null, false, null, null, false)
            throw AiClientException(503, "AI service unavailable on $path", AiErrorCategory.UPSTREAM_UNAVAILABLE)
        }

        if (response.body.isBlank()) {
            record(module, path, false, AiErrorCategory.INVALID_RESPONSE, 502, started, null, null, false, null, null, false)
            throw AiClientException(502, "AI service returned empty response for $path", AiErrorCategory.INVALID_RESPONSE)
        }

        val result = try {
            objectMapper.readValue(response.body, type)
        } catch (e: Exception) {
            record(module, path, false, AiErrorCategory.INVALID_RESPONSE, 200, started, null, null, false, null, null, false)
            throw AiClientException(502, "Cannot parse AI response from $path", AiErrorCategory.INVALID_RESPONSE)
        }

        val headers = response.headers
        val provider = headers["x-ai-provider"]?.takeIf { it.isNotBlank() }
            ?: configuredProvider.takeIf { it.isNotBlank() } ?: "unknown"
        val model = headers["x-ai-model"]?.takeIf { it.isNotBlank() }
            ?: configuredModel.takeIf { it.isNotBlank() }
        val reported = headers["x-ai-usage-reported"]?.equals("true", ignoreCase = true) == true
        val inputTokens = if (reported) headers["x-ai-input-tokens"]?.toLongOrNull() else null
        val outputTokens = if (reported) headers["x-ai-output-tokens"]?.toLongOrNull() else null
        val fallback = headers["x-ai-fallback"]?.equals("true", ignoreCase = true) == true

        record(module, path, true, AiErrorCategory.NONE, 200, started, provider, model, reported, inputTokens, outputTokens, fallback)
        return result
    }

    private fun extractHeaders(headers: org.springframework.http.HttpHeaders): Map<String, String> {
        val out = mutableMapOf<String, String>()
        listOf(
            "x-ai-provider", "x-ai-model", "x-ai-usage-reported",
            "x-ai-input-tokens", "x-ai-output-tokens", "x-ai-fallback",
        ).forEach { name ->
            headers.getFirst(name)?.let { out[name] = it }
        }
        return out
    }

    private fun record(
        module: String,
        path: String,
        success: Boolean,
        errorCategory: String,
        httpStatus: Int?,
        startedNanos: Long,
        provider: String?,
        model: String?,
        usageReported: Boolean,
        inputTokens: Long?,
        outputTokens: Long?,
        fallback: Boolean,
    ) {
        val latencyMs = (System.nanoTime() - startedNanos) / 1_000_000
        aiUsageService.record(
            module = module,
            provider = provider ?: configuredProvider.ifBlank { "unknown" },
            model = model ?: configuredModel.takeIf { it.isNotBlank() },
            endpoint = path,
            success = success,
            errorCategory = errorCategory,
            httpStatus = httpStatus,
            latencyMs = latencyMs,
            inputTokens = inputTokens,
            outputTokens = outputTokens,
            usageReported = usageReported,
            fallback = fallback,
        )
    }

    private fun classifyStatus(status: Int): String = when {
        status == 429 -> AiErrorCategory.RATE_LIMIT
        status == 408 || status == 504 -> AiErrorCategory.TIMEOUT
        status >= 500 -> AiErrorCategory.PROVIDER_ERROR
        else -> AiErrorCategory.INVALID_RESPONSE
    }
}
