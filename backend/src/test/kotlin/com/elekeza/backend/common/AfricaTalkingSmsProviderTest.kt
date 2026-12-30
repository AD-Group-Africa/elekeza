package com.elekeza.backend.common

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.boot.web.client.RestTemplateBuilder
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.mock.env.MockEnvironment
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.ResponseCreator
import org.springframework.test.web.client.match.MockRestRequestMatchers.content
import org.springframework.test.web.client.match.MockRestRequestMatchers.header
import org.springframework.test.web.client.match.MockRestRequestMatchers.method
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withStatus
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import java.net.SocketTimeoutException

/**
 * Africa's Talking provider contract tests against a mocked HTTP transport:
 * real form-encoded API payload, username, response parsing, no fabricated
 * message ids, permanent vs transient failure classification, timeout handling.
 */
class AfricaTalkingSmsProviderTest {

    private val baseUrl = "https://api.africastalking.com/version1/messaging"

    private fun provider(profile: String = "prod"): AfricaTalkingSmsProvider =
        AfricaTalkingSmsProvider(
            apiKey = "test-key",
            username = "elekeza",
            senderId = "Elekeza",
            baseUrl = baseUrl,
            connectTimeoutMs = 5000,
            readTimeoutMs = 10000,
            allowLiveInDev = false,
            restTemplateBuilder = RestTemplateBuilder(),
            environment = MockEnvironment().apply { setActiveProfiles(profile) },
        )

    @Test
    fun `sends form-encoded payload with username and parses provider message id`() {
        val provider = provider()
        val server = MockRestServiceServer.bindTo(provider.restTemplate).build()
        server.expect(requestTo(baseUrl))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header("apiKey", "test-key"))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("username=elekeza")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("to=%2B254711223344")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("message=Hello+learner")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("from=Elekeza")))
            .andRespond(
                withSuccess(
                    """{"SMSMessageData":{"Message":"Sent to 1/1 Total Cost: KES 0.8000","Recipients":[{"statusCode":101,"number":"+254711223344","cost":"KES 0.8000","status":"Success","messageId":"ATXid_123456"}]}}""",
                    MediaType.APPLICATION_JSON
                )
            )

        val outcome = provider.sendMessage("+254711223344", "Hello learner")
        assertThat(outcome.messageId).isEqualTo("ATXid_123456")
        assertThat(outcome.providerStatus).isEqualTo(SmsDeliveryStatus.SUBMITTED)
    }

    @Test
    fun `empty provider response never fabricates a mock message id`() {
        val provider = provider()
        val server = MockRestServiceServer.bindTo(provider.restTemplate).build()
        server.expect(requestTo(baseUrl)).andRespond(withSuccess("", MediaType.APPLICATION_JSON))

        val ex = assertThrows(SmsProviderException::class.java) {
            provider.send("+254711223344", "Hello")
        }
        assertThat(ex.category).isEqualTo("INVALID_PROVIDER_RESPONSE")
        assertThat(ex.permanent).isFalse()
        assertThat(ex.message).doesNotContain("mock-msg")
    }

    @Test
    fun `accepted response without message id fails instead of inventing one`() {
        val provider = provider()
        val server = MockRestServiceServer.bindTo(provider.restTemplate).build()
        server.expect(requestTo(baseUrl)).andRespond(
            withSuccess(
                """{"SMSMessageData":{"Recipients":[{"statusCode":101,"status":"Success","messageId":""}]}}""",
                MediaType.APPLICATION_JSON
            )
        )
        val ex = assertThrows(SmsProviderException::class.java) {
            provider.send("+254711223344", "Hello")
        }
        assertThat(ex.category).isEqualTo("INVALID_PROVIDER_RESPONSE")
    }

    @Test
    fun `rejected recipient is classified permanent`() {
        val provider = provider()
        val server = MockRestServiceServer.bindTo(provider.restTemplate).build()
        server.expect(requestTo(baseUrl)).andRespond(
            withSuccess(
                """{"SMSMessageData":{"Recipients":[{"statusCode":403,"status":"InvalidPhoneNumber","number":"+254711223344","messageId":""}]}}""",
                MediaType.APPLICATION_JSON
            )
        )
        val ex = assertThrows(SmsProviderException::class.java) {
            provider.send("+254711223344", "Hello")
        }
        assertThat(ex.permanent).isTrue()
        assertThat(ex.category).isEqualTo("INVALID_RECIPIENT")
    }

    @Test
    fun `provider 500 is transient and 400 is permanent`() {
        val provider = provider()
        val server = MockRestServiceServer.bindTo(provider.restTemplate).build()
        server.expect(requestTo(baseUrl)).andRespond(withStatus(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR))
        val transientEx = assertThrows(SmsProviderException::class.java) { provider.send("+254711223344", "Hi") }
        assertThat(transientEx.permanent).isFalse()
        assertThat(transientEx.category).isEqualTo("PROVIDER_ERROR")

        server.reset()
        server.expect(requestTo(baseUrl)).andRespond(withStatus(org.springframework.http.HttpStatus.BAD_REQUEST))
        val permanentEx = assertThrows(SmsProviderException::class.java) { provider.send("+254711223344", "Hi") }
        assertThat(permanentEx.permanent).isTrue()
        assertThat(permanentEx.category).isEqualTo("PROVIDER_REJECTED")
    }

    @Test
    fun `read timeout is classified as a transient timeout`() {
        val provider = provider()
        val server = MockRestServiceServer.bindTo(provider.restTemplate).build()
        server.expect(requestTo(baseUrl)).andRespond(ResponseCreator {
            throw SocketTimeoutException("Read timed out")
        })
        val ex = assertThrows(SmsProviderException::class.java) { provider.send("+254711223344", "Hi") }
        assertThat(ex.permanent).isFalse()
        assertThat(ex.category).isEqualTo("TIMEOUT")
    }

    @Test
    fun `phone masking never reveals the full number`() {
        val masked = PhoneMask.mask("+254711223344")
        assertThat(masked).doesNotContain("711223344")
        assertThat(masked).startsWith("+25")
        assertThat(masked).endsWith("344")
        assertThat(PhoneMask.hash("+254711223344")).isEqualTo(PhoneMask.hash("254711223344"))
    }
}
