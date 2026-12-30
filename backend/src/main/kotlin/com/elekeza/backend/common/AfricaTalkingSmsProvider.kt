package com.elekeza.backend.common

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.web.client.RestTemplateBuilder
import org.springframework.core.env.Environment
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.stereotype.Service
import org.springframework.util.LinkedMultiValueMap
import org.springframework.util.MultiValueMap
import org.springframework.web.client.HttpStatusCodeException
import org.springframework.web.client.ResourceAccessException
import org.springframework.web.client.RestTemplate
import java.net.SocketTimeoutException
import java.time.Duration

/**
 * Africa's Talking SMS provider — real API contract.
 *
 * Contract (https://developers.africastalking.com/docs/sms/sending):
 *   POST https://api.africastalking.com/version1/messaging
 *   Headers: apiKey: <key>, Accept: application/json
 *   Body: application/x-www-form-urlencoded with username, to, message, from
 *   Response: SMSMessageData.Recipients[0] { statusCode, number, cost, status, messageId }
 *
 * Safety rules:
 *  - Never invents a message id. An empty/unparseable response is a failure.
 *  - Never logs the full recipient phone number (masked only).
 *  - Refuses to run in dev/test profiles unless explicitly allowed, so automated
 *    tests can never send a live SMS.
 *  - Classifies permanent vs transient failures so callers can retry safely.
 */
@Service
@ConditionalOnProperty(name = ["sms.provider"], havingValue = "africa_talking", matchIfMissing = false)
class AfricaTalkingSmsProvider(
    @Value("\${africa_talking.api_key:}") private val apiKey: String,
    @Value("\${africa_talking.username:}") private val username: String,
    @Value("\${africa_talking.sender_id:DefaultSender}") private val senderId: String,
    @Value("\${africa_talking.base_url:https://api.africastalking.com/version1/messaging}") private val baseUrl: String,
    @Value("\${africa_talking.connect_timeout_ms:5000}") private val connectTimeoutMs: Int,
    @Value("\${africa_talking.read_timeout_ms:10000}") private val readTimeoutMs: Int,
    @Value("\${africa_talking.allow-live-in-dev:false}") private val allowLiveInDev: Boolean,
    restTemplateBuilder: RestTemplateBuilder,
    private val environment: Environment,
) : SmsProvider {

    private val log = LoggerFactory.getLogger(javaClass)
    private val mapper = ObjectMapper()
    internal val restTemplate: RestTemplate = restTemplateBuilder
        .setConnectTimeout(Duration.ofMillis(connectTimeoutMs.toLong()))
        .setReadTimeout(Duration.ofMillis(readTimeoutMs.toLong()))
        .build()

    override fun providerName(): String = "africa_talking"

    private fun ensureAllowedToSend() {
        if (apiKey.isBlank() || username.isBlank()) {
            log.error("Africa's Talking SMS provider selected but AFRICA_TALKING_API_KEY/USERNAME is not configured")
            throw IllegalStateException("SMS provider is not configured")
        }
        val profiles = environment.activeProfiles.map { it.trim().lowercase() }
        if (!allowLiveInDev && profiles.any { it == "dev" || it == "test" }) {
            throw IllegalStateException("Live SMS is disabled in dev/test profiles")
        }
    }

    override fun send(recipient: String, message: String): String = sendMessage(recipient, message).messageId

    override fun sendMessage(recipient: String, message: String): SmsSendOutcome {
        ensureAllowedToSend()
        if (message.isBlank()) {
            throw SmsProviderException("SMS message is blank", permanent = true, category = "INVALID_REQUEST")
        }

        val headers = HttpHeaders().apply {
            contentType = MediaType.APPLICATION_FORM_URLENCODED
            set("apiKey", apiKey)
            accept = listOf(MediaType.APPLICATION_JSON)
        }
        val form: MultiValueMap<String, String> = LinkedMultiValueMap<String, String>().apply {
            add("username", username)
            add("to", recipient)
            add("message", message)
            if (senderId.isNotBlank()) add("from", senderId)
        }
        val entity = HttpEntity(form, headers)

        val raw: String = try {
            restTemplate.postForObject(baseUrl, entity, String::class.java) ?: ""
        } catch (e: HttpStatusCodeException) {
            val code = e.rawStatusCode
            val permanent = code in 400..499 && code != 408 && code != 429
            log.warn(
                "Africa's Talking SMS rejected for recipient={} status={} category={}",
                PhoneMask.mask(recipient), code, if (permanent) "PROVIDER_REJECTED" else "PROVIDER_ERROR"
            )
            throw SmsProviderException(
                message = "SMS provider returned HTTP $code",
                permanent = permanent,
                category = if (permanent) "PROVIDER_REJECTED" else if (code == 429) "RATE_LIMIT" else "PROVIDER_ERROR",
                statusCode = code,
                cause = e,
            )
        } catch (e: ResourceAccessException) {
            val isTimeout = e.cause is SocketTimeoutException ||
                (e.message ?: "").lowercase().contains("timed out") ||
                (e.message ?: "").lowercase().contains("timeout")
            val category = if (isTimeout) "TIMEOUT" else "NETWORK"
            log.warn("Africa's Talking SMS transport failure for recipient={} category={}", PhoneMask.mask(recipient), category)
            throw SmsProviderException(
                message = if (isTimeout) "SMS provider timed out" else "SMS provider unreachable",
                permanent = false,
                category = category,
                cause = e,
            )
        }

        val parsed = runCatching { mapper.readTree(raw) }.getOrNull()
            ?: throw SmsProviderException(
                message = "SMS provider returned an unreadable response",
                permanent = false,
                category = "INVALID_PROVIDER_RESPONSE",
            )
        val recipientNode: JsonNode = parsed.path("SMSMessageData").path("Recipients").firstOrNull()
            ?: throw SmsProviderException(
                message = "SMS provider returned no recipient result",
                permanent = false,
                category = "INVALID_PROVIDER_RESPONSE",
            )

        val statusCode = recipientNode.path("statusCode").asInt(-1)
        val statusText = recipientNode.path("status").asText("")
        val messageId = recipientNode.path("messageId").asText("")

        // Africa's Talking status codes: 100 Processed, 101 Sent, 102 Queued.
        // Anything else is a rejected message (402 invalid sender, 403 invalid
        // phone, 405 insufficient balance, 407/408 auth/config, ...).
        val accepted = statusCode in setOf(100, 101, 102) ||
            statusText.equals("Success", true) || statusText.equals("Submitted", true) || statusText.equals("Queued", true)

        if (!accepted) {
            val category = when (statusCode) {
                407, 408 -> "PROVIDER_AUTH"
                403 -> "INVALID_RECIPIENT"
                402 -> "INVALID_SENDER"
                405 -> "INSUFFICIENT_BALANCE"
                else -> "PROVIDER_REJECTED"
            }
            log.warn(
                "Africa's Talking SMS not accepted recipient={} statusCode={} status={}",
                PhoneMask.mask(recipient), statusCode, statusText
            )
            throw SmsProviderException(
                message = "SMS provider rejected message (code $statusCode)",
                permanent = true,
                category = category,
                statusCode = statusCode.takeIf { it > 0 },
            )
        }

        if (messageId.isBlank()) {
            // Accepted status without an id cannot be tracked; do not invent one.
            throw SmsProviderException(
                message = "SMS provider accepted without a message id",
                permanent = false,
                category = "INVALID_PROVIDER_RESPONSE",
            )
        }

        log.info(
            "Africa's Talking SMS accepted recipient={} messageId={} statusCode={}",
            PhoneMask.mask(recipient), messageId, statusCode
        )
        return SmsSendOutcome(messageId = messageId, providerStatus = SmsDeliveryStatus.SUBMITTED)
    }

    override fun validateRecipient(recipient: String): String? {
        if (recipient.isBlank()) return "Recipient phone number is required"
        val trimmed = recipient.trim()
        if (trimmed.startsWith("+")) {
            val digitPart = trimmed.drop(1)
            if (digitPart.length >= 7 && digitPart.length <= 15 && digitPart.all { it.isDigit() }) return null
        } else if (trimmed.length >= 7 && trimmed.length <= 15 && trimmed.all { it.isDigit() }) return null
        return "Invalid phone number format. Use +254712345678 or 254712345678 format"
    }
}
