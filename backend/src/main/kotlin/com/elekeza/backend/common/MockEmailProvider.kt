package com.elekeza.backend.common

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Service
import java.util.concurrent.CopyOnWriteArrayList

@Service
@ConditionalOnProperty(name = ["email.provider"], havingValue = "mock", matchIfMissing = false)
class MockEmailProvider : EmailProvider {

    private val log = LoggerFactory.getLogger(javaClass)
    private val sentEmails = CopyOnWriteArrayList<MockEmailRecord>()

    @Autowired(required = false)
    private var emailDeliveryRepository: EmailDeliveryRepository? = null

    private fun safe(address: String): String {
        val at = address.indexOf('@')
        if (at <= 0) return "<invalid>"
        val local = address.take(at)
        val shown = if (local.length <= 3) "*".repeat(local.length) else local.take(2) + "***"
        return "$shown${address.substring(at)}"
    }

    data class MockEmailRecord(
        val to: String,
        val subject: String,
        val body: String,
        val sentAt: Long = System.currentTimeMillis()
    )

    override fun send(to: String, subject: String, body: String): Boolean {
        sentEmails.add(MockEmailRecord(to = to, subject = subject, body = body))
        runCatching {
            emailDeliveryRepository?.save(
                EmailDelivery(
                    recipientMasked = safe(to),
                    subject = subject.take(255),
                    provider = "mock",
                    status = "SENT",
                )
            )
        }
        // Mask the recipient in logs (same PII rule as the live provider).
        log.info("MOCK: Email recorded recipient={} subject='{}'", safe(to), subject)
        return true
    }

    override fun validate(address: String): String? {
        if (address.isBlank()) return "Email address is required"
        if (!address.contains("@")) return "Invalid email address format"
        return null
    }

    override fun sendVerification(email: String, code: String, verificationUrl: String): Boolean {
        val body = "Your verification code is: $code. Please verify your account at $verificationUrl"
        return send(email, "Verify your account", body)
    }

    override fun sendPasswordReset(email: String, resetUrl: String): Boolean {
        val body = "You are receiving this because you (or someone else) have requested password reset. Click here to reset: $resetUrl"
        return send(email, "Password Reset", body)
    }

    override fun sendSchoolInvitation(inviteeEmail: String, inviterName: String, schoolName: String, acceptUrl: String): Boolean {
        val body = "$inviterName has invited you to join $schoolName. Accept the invitation at: $acceptUrl"
        return send(inviteeEmail, "Invitation to $schoolName", body)
    }

    override fun sendGuardianNotification(guardianEmail: String, studentName: String, message: String): Boolean {
        val body = "Notification about $studentName: $message"
        return send(guardianEmail, "Student Notification", body)
    }

    override fun sendPaymentReceipt(customerEmail: String, amount: Double, reference: String, transactionDate: String): Boolean {
        val body = "Payment receipt of KES $amount for reference $reference on $transactionDate"
        return send(customerEmail, "Payment Receipt", body)
    }

    /** Returns the list of sent emails for test verification. */
    fun getSentEmails(): List<MockEmailRecord> = sentEmails
}