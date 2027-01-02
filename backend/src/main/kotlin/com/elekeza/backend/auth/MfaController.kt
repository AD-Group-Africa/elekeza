package com.elekeza.backend.auth

import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException

/**
 * Turning two-step sign-in on and off. Not under /api/auth/, which is open to
 * signed-out visitors: these all act on the signed-in admin.
 */
@RestController
@RequestMapping("/api/account/two-step")
class MfaController(private val mfaService: MfaService, private val rateLimiter: LoginRateLimiter) {

    data class PasswordRequest(val password: String)
    data class CodeRequest(val code: String)
    data class DisableRequest(val password: String, val code: String)

    @GetMapping
    fun status(@AuthenticationPrincipal user: User): ResponseEntity<Map<String, Any>> =
        ResponseEntity.ok(mapOf("enabled" to user.totpEnabled, "available" to (user.role == UserRole.ADMIN)))

    @PostMapping("/setup")
    fun setup(@AuthenticationPrincipal user: User, @RequestBody req: PasswordRequest): ResponseEntity<MfaService.Setup> {
        limit(user)
        return ResponseEntity.ok(mfaService.begin(user.id, req.password))
    }

    @PostMapping("/enable")
    fun enable(@AuthenticationPrincipal user: User, @RequestBody req: CodeRequest): ResponseEntity<Map<String, List<String>>> {
        limit(user)
        return ResponseEntity.ok(mapOf("recoveryCodes" to mfaService.enable(user.id, req.code)))
    }

    @PostMapping("/disable")
    fun disable(@AuthenticationPrincipal user: User, @RequestBody req: DisableRequest): ResponseEntity<Map<String, Boolean>> {
        limit(user)
        mfaService.disable(user.id, req.password, req.code)
        return ResponseEntity.ok(mapOf("enabled" to false))
    }

    private fun limit(user: User) {
        if (!rateLimiter.tryAcquire("mfa:${user.id}")) {
            throw ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Please try again later.")
        }
    }
}
