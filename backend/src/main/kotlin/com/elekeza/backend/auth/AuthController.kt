package com.elekeza.backend.auth

import com.elekeza.backend.auth.dto.LoginRequest
import com.elekeza.backend.auth.dto.RegisterRequest
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.ResponseCookie
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException
import java.security.MessageDigest
import java.time.OffsetDateTime
import com.elekeza.backend.auth.dto.ChangePasswordRequest
import com.elekeza.backend.common.SecurityEvent
import com.elekeza.backend.common.SecurityEvents
import com.elekeza.backend.privacy.LearnerConsentService
import com.elekeza.backend.auth.dto.ForgotPasswordRequest
import com.elekeza.backend.auth.dto.ResetPasswordRequest

@RestController
@RequestMapping("/api/auth")
class AuthController(
    private val authService: AuthService,
    private val jwtUtil: JwtUtil,
    private val refreshTokenRepository: RefreshTokenRepository,
    private val loginRateLimiter: LoginRateLimiter,
    private val learnerConsentService: LearnerConsentService,
    private val mfaService: MfaService,
    private val securityEvents: SecurityEvents,
    @Value("\${jwt.refresh-expiration:604800000}") private val refreshExpirationMs: Long,
    @Value("\${app.secure-cookies:false}") private val secureCookies: Boolean,
    @Value("\${app.billing.family-enabled:false}") private val familyEnabled: Boolean,
) {

    @PostMapping("/register")
    fun register(@RequestBody req: RegisterRequest, response: HttpServletResponse): ResponseEntity<Map<String, Any>> {
        // Only these two roles can ever come from the public form.
        val parent = req.accountType == "GUARDIAN"
        if (parent && !familyEnabled) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Parents get their account from the school for now")
        }
        val user = authService.register(req, if (parent) UserRole.GUARDIAN else UserRole.STUDENT)
        return issueTokensAndRespond(user, response, HttpStatus.CREATED)
    }

    @PostMapping("/login")
    fun login(
        @RequestBody req: LoginRequest,
        request: HttpServletRequest,
        response: HttpServletResponse
    ): ResponseEntity<Map<String, Any>> {
        // Per-account+IP quota so password spraying cannot exhaust real users'
        // budget and account enumeration stays as hard as guessing. The 429 is
        // returned before any user lookup, so the response never reveals
        // whether the email exists.
        val key = "login:${req.email.lowercase().trim()}:${request.remoteAddr ?: "unknown"}"
        if (!loginRateLimiter.tryAcquire(key)) {
            securityEvents.record(SecurityEvent.RATE_LIMITED, ip = request.remoteAddr)
            throw ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many login attempts. Please try again later.")
        }
        val user = try {
            authService.login(req)
        } catch (e: ResponseStatusException) {
            if (e.statusCode == HttpStatus.UNAUTHORIZED) securityEvents.record(SecurityEvent.LOGIN_FAILED, ip = request.remoteAddr)
            throw e
        }
        secondStepRefusal(user, req.code, request.remoteAddr)?.let { return it }
        return issueTokensAndRespond(user, response, HttpStatus.OK)
    }

    /**
     * Null when sign-in may finish. The `code` field tells the sign-in page to
     * ask for a two-step code. Guesses are limited per account, whatever the IP.
     */
    private fun secondStepRefusal(user: User, code: String?, ip: String?): ResponseEntity<Map<String, Any>>? {
        if (!user.totpEnabled) return null
        if (!code.isNullOrBlank() && !loginRateLimiter.tryAcquire("mfa:${user.id}")) {
            securityEvents.record(SecurityEvent.RATE_LIMITED, user.id, ip)
            throw ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Please try again later.")
        }
        return when (mfaService.check(user.id, code)) {
            MfaService.Check.NOT_NEEDED, MfaService.Check.OK -> null
            MfaService.Check.CODE_MISSING -> refuse("Enter the code from your authenticator app.", "MFA_REQUIRED")
            MfaService.Check.CODE_WRONG -> {
                securityEvents.record(SecurityEvent.MFA_FAILED, user.id, ip)
                refuse("That code is not correct. Wait for a new one and try again.", "MFA_INVALID")
            }
        }
    }

    private fun refuse(message: String, code: String): ResponseEntity<Map<String, Any>> =
        ResponseEntity.status(HttpStatus.FORBIDDEN).body(mapOf<String, Any>("error" to message, "code" to code))

    @PostMapping("/refresh")
    fun refresh(request: HttpServletRequest, response: HttpServletResponse): ResponseEntity<Map<String, Any>> {
        val rawToken = resolveRefreshToken(request)
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "No refresh token provided")
        val hash = sha256(rawToken)
        val stored = refreshTokenRepository.findByTokenHash(hash)
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or expired refresh token")
        if (stored.revoked || stored.expiresAt.isBefore(OffsetDateTime.now())) {
            stored.revoked = true
            refreshTokenRepository.save(stored)
            clearRefreshCookie(response)
            throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token expired or revoked")
        }
        val user = stored.user
        // Suspension must also cut the refresh leg: a deactivated account can
        // no longer mint NEW tokens even though an old access cookie might
        // still be within its validity window (2026-10-15 governance audit).
        if (!user.active) {
            stored.revoked = true
            refreshTokenRepository.save(stored)
            clearRefreshCookie(response)
            throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password")
        }
        stored.revoked = true
        refreshTokenRepository.save(stored)
        return issueTokensAndRespond(user, response, HttpStatus.OK)
    }

    @PostMapping("/forgot-password")
    fun forgotPassword(
        @RequestBody @jakarta.validation.Valid req: ForgotPasswordRequest,
        request: HttpServletRequest
    ): ResponseEntity<Map<String, Any>> {
        // Throttle reset mail/requests per email+IP. The error is returned
        // before account lookup, so it does not reveal whether the email exists.
        val key = "forgot:${req.email.trim().lowercase()}:${request.remoteAddr ?: "unknown"}"
        if (!loginRateLimiter.tryAcquire(key)) {
            throw ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many reset requests. Please try again later.")
        }
        // Issues a single-use reset token for registered accounts and emails
        // it. The response never reveals whether the account exists.
        authService.forgotPassword(req.email.trim())
        return ResponseEntity.ok(mapOf("message" to "If that email is registered, a reset link has been sent."))
    }

    @PostMapping("/reset-password")
    fun resetPassword(
        @RequestBody @jakarta.validation.Valid req: ResetPasswordRequest,
        request: HttpServletRequest,
        response: HttpServletResponse
    ): ResponseEntity<Map<String, Any>> {
        val key = "reset:${request.remoteAddr ?: "unknown"}"
        if (!loginRateLimiter.tryAcquire(key)) {
            throw ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many reset attempts. Please try again later.")
        }
        val user = authService.resetPassword(req.token, req.newPassword)
        // A password reset must end existing sessions, not only change the hash.
        refreshTokenRepository.deleteByUser(user)
        clearRefreshCookie(response)
        return ResponseEntity.ok(mapOf("message" to "Your password has been reset. You can now sign in with your new password."))
    }

    @PostMapping("/change-password")
    fun changePassword(
        @RequestBody req: ChangePasswordRequest,
        @AuthenticationPrincipal principal: User?,
        response: HttpServletResponse
    ): ResponseEntity<Map<String, Any>> {
        val current = principal ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated")
        if (!loginRateLimiter.tryAcquire("change:${current.id}")) {
            throw ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Please try again later.")
        }
        val user = authService.changePassword(current.id, req.currentPassword, req.newPassword)
        // End every other session, then keep this one signed in.
        refreshTokenRepository.deleteByUser(user)
        return issueTokensAndRespond(user, response, HttpStatus.OK)
    }

    @GetMapping("/me")
    fun me(@AuthenticationPrincipal principal: User?): ResponseEntity<Map<String, Any>> {
        val user = principal ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated")
        return ResponseEntity.ok(buildAuthPayload(user))
    }

    @PostMapping("/logout")
    @Transactional
    fun logout(
        request: HttpServletRequest,
        response: HttpServletResponse,
        @AuthenticationPrincipal principal: User?
    ): ResponseEntity<Map<String, String>> {
        resolveRefreshToken(request)?.let { raw ->
            val hash = sha256(raw)
            refreshTokenRepository.findByTokenHash(hash)?.let { stored ->
                stored.revoked = true
                refreshTokenRepository.save(stored)
            }
        }
        principal?.let { refreshTokenRepository.deleteByUser(it) }
        clearRefreshCookie(response)
        return ResponseEntity.ok(mapOf("message" to "Logged out successfully"))
    }

    @GetMapping("/csrf")
    fun csrf(@RequestAttribute("_csrf") csrfToken: CsrfToken): Map<String, String> =
        mapOf("token" to csrfToken.token)

    private fun issueTokensAndRespond(
        user: User,
        response: HttpServletResponse,
        status: HttpStatus
    ): ResponseEntity<Map<String, Any>> {
        val accessToken = jwtUtil.generateAccessToken(user.id.toString(), user.email)
        val refreshToken = java.util.UUID.randomUUID().toString()
        val expiresAt = OffsetDateTime.now().plusSeconds(refreshExpirationMs / 1000)
        val entity = RefreshToken().apply {
            this.user = user
            this.tokenHash = sha256(refreshToken)
            this.expiresAt = expiresAt
        }
        refreshTokenRepository.save(entity)
        setAccessCookie(response, accessToken)
        setRefreshCookie(response, refreshToken)
        return ResponseEntity.status(status).body(buildAuthPayload(user))
    }

    private fun buildAuthPayload(user: User): Map<String, Any> =
        buildMap {
            put("learnerId", user.id)
            put("email", user.email)
            put("name", user.name)
            put("role", user.role.name)
            put("title", user.title)
            put("gender", user.gender ?: "")
            put("mustChangePassword", user.mustChangePassword)
            put("guardianConsentRequired", learnerConsentService.isBlocked(user))
            // Institution context the frontend needs for tenant-scoped calls
            // (e.g. CSV student import). Absent for platform-level admins.
            user.institutionId?.let { put("institutionId", it) }
        }

    private fun setAccessCookie(response: HttpServletResponse, token: String) {
        response.addHeader("Set-Cookie", ResponseCookie.from("elekeza_access", token)
            .httpOnly(true).secure(secureCookies).sameSite("Lax").path("/")
            .maxAge(900).build().toString())
    }

    private fun setRefreshCookie(response: HttpServletResponse, token: String) {
        response.addHeader("Set-Cookie", ResponseCookie.from("elekeza_refresh", token)
            .httpOnly(true).secure(secureCookies).sameSite("Strict").path("/api/auth")
            .maxAge(refreshExpirationMs / 1000).build().toString())
    }

    private fun clearRefreshCookie(response: HttpServletResponse) {
        response.addHeader("Set-Cookie", ResponseCookie.from("elekeza_refresh", "")
            .httpOnly(true).secure(secureCookies).sameSite("Strict").path("/api/auth").maxAge(0).build().toString())
        response.addHeader("Set-Cookie", ResponseCookie.from("elekeza_access", "")
            .httpOnly(true).secure(secureCookies).sameSite("Lax").path("/").maxAge(0).build().toString())
    }

    private fun resolveRefreshToken(request: HttpServletRequest): String? {
        request.cookies?.firstOrNull { it.name == "elekeza_refresh" }?.value?.takeIf { it.isNotBlank() }?.let { return it }
        val authHeader = request.getHeader("X-Refresh-Token")
        if (!authHeader.isNullOrBlank()) return authHeader
        return null
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
