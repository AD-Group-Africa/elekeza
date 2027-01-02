package com.elekeza.backend.billing

import com.elekeza.backend.auth.User
import com.elekeza.backend.finance.MpesaGateway
import com.elekeza.backend.payments.MpesaService
import org.springframework.context.annotation.Profile
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException

/**
 * Stands in for Safaricom on a developer's machine, so the whole payment can
 * be shown without a phone. It does not exist outside the dev profile, and it
 * refuses to act once real M-Pesa keys are in use.
 */
@RestController
@Profile("dev")
@RequestMapping("/api/practice-payments")
class PracticePaymentController(
    private val service: SubscriptionService,
    private val gateway: MpesaGateway,
    private val mpesa: MpesaService,
) {
    @PostMapping("/{id}/confirm")
    fun confirm(@AuthenticationPrincipal actor: User, @PathVariable id: Long) {
        val invoice = service.invoice(id)?.takeIf { gateway.isMock && it.payerId == actor.id }
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found")
        val items = listOf(
            mapOf("Name" to "Amount", "Value" to invoice.amount),
            mapOf("Name" to "MpesaReceiptNumber", "Value" to "PRACTICE$id"),
        )
        mpesa.processCallback(
            mapOf(
                "Body" to mapOf(
                    "stkCallback" to mapOf(
                        "CheckoutRequestID" to invoice.checkoutRequestId.orEmpty(), "ResultCode" to 0, "ResultDesc" to "Practice",
                        "CallbackMetadata" to mapOf("Item" to items),
                    )
                )
            )
        )
    }
}
