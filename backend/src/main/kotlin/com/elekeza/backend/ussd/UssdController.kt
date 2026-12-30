package com.elekeza.backend.ussd

import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.security.MessageDigest

/**
 * USSD gateway callback.
 *
 * Fail-closed: the channel answers only when USSD_ENABLED=true and a non-blank
 * USSD_SHARED_SECRET is configured on the host. Until then it returns 503 and
 * no menu or learner data is exposed. The gateway must send the shared secret
 * in X-Ussd-Secret. No real telecom gateway is wired; see
 * docs/engineering/ENGINEERING.md for the integration contract and the
 * provider adapter requirements.
 */
@RestController
@RequestMapping("/api/ussd")
class UssdController(
    private val menuService: UssdMenuService,
    @Value("\${app.ussd.enabled:false}") private val enabled: Boolean,
    @Value("\${app.ussd.shared-secret:}") private val sharedSecret: String
) {
    @PostMapping("/callback", produces = [MediaType.TEXT_PLAIN_VALUE])
    fun callback(
        @RequestHeader(value = "X-Ussd-Secret", required = false) suppliedSecret: String?,
        @RequestBody request: UssdRequest
    ): ResponseEntity<String> {
        if (!enabled || sharedSecret.isBlank()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body("USSD channel is not configured.")
        }
        if (suppliedSecret == null || !constantTimeEquals(suppliedSecret, sharedSecret)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Unauthorized.")
        }
        if (request.sessionId.isBlank() ||
            request.phoneNumber.isBlank() ||
            request.text.length > UssdMenuService.MAX_TEXT_LENGTH
        ) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Invalid USSD request.")
        }
        return ResponseEntity.ok(menuService.handle(request))
    }

    private fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
}
