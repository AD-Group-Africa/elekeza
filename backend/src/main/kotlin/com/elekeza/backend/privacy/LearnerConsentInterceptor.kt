package com.elekeza.backend.privacy

import com.elekeza.backend.auth.User
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.web.servlet.HandlerInterceptor
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

/**
 * Keeps a learner out of every learning feature, and so out of every AI call
 * made for them, until a guardian has consented. Checked on each request, so a
 * withdrawal takes effect at once. The learner can still sign in, sign out and
 * see their own privacy page. Staff keep working with their school's records.
 */
@Component
class LearnerConsentInterceptor(private val learnerConsentService: LearnerConsentService) : HandlerInterceptor {
    override fun preHandle(request: HttpServletRequest, response: HttpServletResponse, handler: Any): Boolean {
        val user = SecurityContextHolder.getContext().authentication?.principal as? User ?: return true
        if (!learnerConsentService.isBlocked(user)) return true
        response.status = HttpServletResponse.SC_FORBIDDEN
        response.contentType = "application/json"
        response.writer.write(
            "{\"error\":\"A parent or guardian needs to give consent first.\",\"code\":\"GUARDIAN_CONSENT_REQUIRED\"}"
        )
        return false
    }
}

@Component
class LearnerConsentWebConfig(private val interceptor: LearnerConsentInterceptor) : WebMvcConfigurer {
    override fun addInterceptors(registry: InterceptorRegistry) {
        registry.addInterceptor(interceptor)
            .addPathPatterns("/api/**")
            .excludePathPatterns("/api/auth/**", "/api/privacy/**")
    }
}
