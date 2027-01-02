package com.elekeza.backend.auth

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter

/**
 * JWT authentication filter.
 *
 * PLACEMENT: This file lives at src/main/kotlin/com/elekeza/backend/security/JwtAuthFilter.kt
 * but its package declaration MUST be com.elekeza.backend.auth to match the import in
 * SecurityConfig. The physical path and the package declaration were mismatched in v6 —
 * this file corrects the package so the project compiles.
 *
 * Copy this file to: backend/src/main/kotlin/com/elekeza/backend/security/JwtAuthFilter.kt
 * (replacing the existing file that declared the wrong package)
 */
@Component
class JwtAuthFilter(
    private val jwtUtil: JwtUtil,
    private val userRepository: UserRepository
) : OncePerRequestFilter() {

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain
    ) {
        var passwordChangeRequired = false
        val token = resolveToken(request)
        if (token != null && jwtUtil.validateToken(token)) {
            runCatching {
                val email = jwtUtil.getEmail(token)
                val user  = userRepository.findByEmail(email)
                // Suspended/deactivated accounts must not keep working with an
                // already-issued unexpired JWT (2026-10-15 governance audit, T10).
                if (user != null && user.active) {
                    val auth = UsernamePasswordAuthenticationToken(
                        user, null,
                        listOf(SimpleGrantedAuthority("ROLE_${user.role.name}"))
                    )
                    SecurityContextHolder.getContext().authentication = auth
                    passwordChangeRequired = user.mustChangePassword
                }
            }
        }
        // A temporary password is known to someone else, so it opens nothing but
        // the auth endpoints until its owner replaces it. Enforced here rather
        // than in the UI so a direct API call cannot skip it.
        if (passwordChangeRequired && isBlockedUntilPasswordChange(request.requestURI)) {
            SecurityContextHolder.clearContext()
            response.status = HttpServletResponse.SC_FORBIDDEN
            response.contentType = "application/json"
            response.writer.write(
                "{\"error\":\"Choose your own password to continue.\",\"code\":\"PASSWORD_CHANGE_REQUIRED\"}"
            )
            return
        }
        chain.doFilter(request, response)
    }

    private fun isBlockedUntilPasswordChange(path: String): Boolean =
        path.startsWith("/api/") && !path.startsWith("/api/auth/")

    private fun resolveToken(request: HttpServletRequest): String? {
        val bearer = request.getHeader("Authorization")
        if (!bearer.isNullOrBlank() && bearer.startsWith("Bearer ")) {
            return bearer.substring(7)
        }
        return request.cookies?.firstOrNull { it.name == "elekeza_access" }?.value
    }
}
