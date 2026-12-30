package com.elekeza.backend.common

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito
import java.time.Instant

/** Bounded retry, idempotency, delivery-report state machine and tenant tagging. */
class SmsDeliveryServiceTest {

    private val repo = Mockito.mock(SmsDeliveryRepository::class.java)
    private val store = mutableListOf<SmsDelivery>()
    private var idSeq = 1L

    @BeforeEach
    fun setUp() {
        store.clear()
        idSeq = 1L
        Mockito.`when`(repo.save(any(SmsDelivery::class.java))).thenAnswer { inv ->
            val d = inv.getArgument<SmsDelivery>(0)
            val copy = if (d.id == 0L) d.copy(id = idSeq++) else d
            store.removeAll { it.id == copy.id }
            store.add(copy)
            copy
        }
        Mockito.`when`(repo.findByIdempotencyKey(anyString())).thenAnswer { inv ->
            store.find { it.idempotencyKey == inv.getArgument<String>(0) }
        }
        Mockito.`when`(repo.findByProviderMessageId(anyString())).thenAnswer { inv ->
            store.find { it.providerMessageId == inv.getArgument<String>(0) }
        }
        Mockito.`when`(repo.findTop50ByStatusAndNextAttemptAtBeforeOrderByNextAttemptAtAsc(anyString(), anyInstant()))
            .thenAnswer { inv ->
                val status = inv.getArgument<String>(0)
                val cutoff = inv.getArgument<Instant>(1)
                store.filter { it.status == status && it.nextAttemptAt != null && it.nextAttemptAt!!.isBefore(cutoff) }
            }
    }

    private fun anyInstant(): Instant = any(Instant::class.java) ?: Instant.EPOCH

    private fun service(provider: SmsProvider, baseBackoff: Long = 30, maxAttempts: Int = 4) =
        SmsDeliveryService(repo, provider, baseBackoff, maxAttempts)

    private class ScriptedProvider(
        private val responses: MutableList<() -> String>,
        private val label: String = "scripted",
    ) : SmsProvider {
        var calls = 0
        override fun providerName(): String = label
        override fun send(recipient: String, message: String): String = sendMessage(recipient, message).messageId
        override fun validateRecipient(recipient: String): String? = null
        override fun sendMessage(recipient: String, message: String): SmsSendOutcome {
            calls++
            val next = if (responses.size > 1) responses.removeAt(0) else responses.first()
            return SmsSendOutcome(next())
        }
    }

    @Test
    fun `successful send records SUBMITTED with tenant and masked recipient`() {
        val provider = ScriptedProvider(mutableListOf({ "ATXid_1" }))
        val service = service(provider)

        val result = service.sendOrQueue(7L, 11L, "+254711223344", "Hello", null)

        assertThat(result).isNotNull
        assertThat(result!!.messageId).isEqualTo("ATXid_1")
        val row = store.single()
        assertThat(row.institutionId).isEqualTo(7L)
        assertThat(row.userId).isEqualTo(11L)
        assertThat(row.status).isEqualTo(SmsDeliveryStatus.SUBMITTED)
        assertThat(row.recipientMasked).isEqualTo(PhoneMask.mask("+254711223344"))
        assertThat(row.recipientMasked).doesNotContain("711223344")
        assertThat(row.providerMessageId).isEqualTo("ATXid_1")
    }

    @Test
    fun `duplicate request with same idempotency key calls provider once`() {
        val provider = ScriptedProvider(mutableListOf({ "ATXid_2" }))
        val service = service(provider)

        val first = service.sendOrQueue(7L, 11L, "+254711223344", "Hello", "key-1")
        val second = service.sendOrQueue(7L, 11L, "+254711223344", "Hello", "key-1")

        assertThat(first).isNotNull
        assertThat(second).isNotNull
        assertThat(provider.calls).isEqualTo(1)
        assertThat(store).hasSize(1)
    }

    @Test
    fun `transient failure queues with backoff then retry succeeds`() {
        val provider = ScriptedProvider(
            mutableListOf(
                { throw SmsProviderException("timeout", permanent = false, category = "TIMEOUT") },
                { "ATXid_3" },
            )
        )
        val service = service(provider, baseBackoff = 30, maxAttempts = 4)

        val first = service.sendOrQueue(7L, null, "+254711223344", "Hello", null)
        assertThat(first).isNull()
        val queued = store.single()
        assertThat(queued.status).isEqualTo(SmsDeliveryStatus.QUEUED)
        assertThat(queued.attempts).isEqualTo(1)
        assertThat(queued.errorCategory).isEqualTo("TIMEOUT")
        assertThat(queued.nextAttemptAt).isAfter(Instant.now().plusSeconds(20))

        // Simulate the backoff elapsing, then run the retry worker.
        queued.nextAttemptAt = Instant.now().minusSeconds(1)
        service.retryDue()

        val row = store.single()
        assertThat(row.status).isEqualTo(SmsDeliveryStatus.SUBMITTED)
        assertThat(row.attempts).isEqualTo(2)
        assertThat(row.errorCategory).isNull()
        assertThat(provider.calls).isEqualTo(2)
    }

    @Test
    fun `retry exhaustion preserves the failure and stops retrying`() {
        val provider = ScriptedProvider(
            mutableListOf({ throw SmsProviderException("503", permanent = false, category = "PROVIDER_ERROR") })
        )
        val service = service(provider, baseBackoff = 1, maxAttempts = 3)

        service.sendOrQueue(7L, null, "+254711223344", "Hello", null)
        repeat(2) {
            store.single().nextAttemptAt = Instant.now().minusSeconds(1)
            service.retryDue()
        }

        val row = store.single()
        assertThat(row.status).isEqualTo(SmsDeliveryStatus.FAILED)
        assertThat(row.attempts).isEqualTo(3)
        assertThat(row.errorCategory).startsWith("RETRY_EXHAUSTED")
        assertThat(row.lastError).contains("503")
        assertThat(row.nextAttemptAt).isNull()

        // No further provider calls once exhausted.
        service.retryDue()
        assertThat(provider.calls).isEqualTo(3)
    }

    @Test
    fun `permanent failure is not retried indefinitely`() {
        val provider = ScriptedProvider(
            mutableListOf({ throw SmsProviderException("invalid number", permanent = true, category = "INVALID_RECIPIENT") })
        )
        val service = service(provider, baseBackoff = 1, maxAttempts = 5)

        service.sendOrQueue(7L, null, "+254711223344", "Hello", null)
        val row = store.single()
        assertThat(row.status).isEqualTo(SmsDeliveryStatus.FAILED)
        assertThat(row.attempts).isEqualTo(1)
        assertThat(row.nextAttemptAt).isNull()
        assertThat(row.errorCategory).isEqualTo("INVALID_RECIPIENT")
        service.retryDue()
        assertThat(provider.calls).isEqualTo(1)
    }

    @Test
    fun `delivery report updates submitted delivery state`() {
        val provider = ScriptedProvider(mutableListOf({ "ATXid_4" }))
        val service = service(provider)
        service.sendOrQueue(7L, null, "+254711223344", "Hello", null)

        assertThat(service.applyDeliveryReport("ATXid_4", "Success", null)).isTrue()
        assertThat(store.single().status).isEqualTo(SmsDeliveryStatus.DELIVERED)
        assertThat(store.single().deliveredAt).isNotNull

        assertThat(service.applyDeliveryReport("unknown-id", "Success", null)).isFalse()
    }

    @Test
    fun `delivery report failure marks delivery failed with reason`() {
        val provider = ScriptedProvider(mutableListOf({ "ATXid_5" }))
        val service = service(provider)
        service.sendOrQueue(7L, null, "+254711223344", "Hello", null)

        assertThat(service.applyDeliveryReport("ATXid_5", "Failed", "AbsentSubscriber")).isTrue()
        val row = store.single()
        assertThat(row.status).isEqualTo(SmsDeliveryStatus.FAILED)
        assertThat(row.errorCategory).isEqualTo("DELIVERY_REPORT_FAILED")
        assertThat(row.lastError).contains("AbsentSubscriber")
    }

    @Test
    fun `SmsService rejects invalid numbers without calling provider`() {
        val provider = Mockito.mock(SmsProvider::class.java)
        Mockito.`when`(provider.validateRecipient("nope")).thenReturn("Invalid phone number format")
        val smsService = SmsService(provider)

        val result = smsService.sendSms("nope", "Hello")

        assertThat(result).isNull()
        Mockito.verify(provider, Mockito.never()).sendMessage(anyString(), anyString())
    }
}
