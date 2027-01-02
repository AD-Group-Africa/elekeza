package com.elekeza.backend.config

import com.elekeza.backend.auth.JwtAuthFilter
import com.elekeza.backend.auth.User
import com.elekeza.backend.common.SecurityEvent
import com.elekeza.backend.common.SecurityEvents
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import org.springframework.security.web.csrf.CookieCsrfTokenRepository
import org.springframework.security.web.header.writers.StaticHeadersWriter
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.CorsConfigurationSource
import org.springframework.web.cors.UrlBasedCorsConfigurationSource

@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
class SecurityConfig(private val jwtAuthFilter: JwtAuthFilter) {

    @Autowired
    private lateinit var securityEvents: SecurityEvents

    @Value("\${app.cors.allowed-origins}")
    private lateinit var allowedOriginsRaw: String

    /** Development only: phones on the same Wi-Fi. Empty everywhere else. */
    @Value("\${app.cors.allowed-origin-patterns:}")
    private lateinit var allowedOriginPatternsRaw: String

    // HSTS is opt-in. It is only correct once the origin is a verified HTTPS
    // host, because a browser that receives it will refuse plain HTTP for the
    // whole max-age window. Staging/production set HSTS_ENABLED=true; local
    // and H2 test runs leave it off.
    //
    // Field injection (not a constructor parameter): this @Configuration class
    // is CGLIB-enhanced, and an extra constructor argument breaks instantiation
    // of the generated subclass.
    @Value("\${app.security.hsts-enabled:false}")
    private var hstsEnabled: Boolean = false

    @Bean
    fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder()

    @Bean
    fun authenticationManager(cfg: AuthenticationConfiguration): AuthenticationManager =
        cfg.authenticationManager

    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http
            .cors { it.configurationSource(corsConfigurationSource()) }
            // Baseline security headers: frame-ancestors denies clickjacking,
            // no-referrer keeps tokens/URLs out of referrer headers. The rest
            // of the safe defaults (nosniff, DENY frame options) remain on.
            .headers { headers ->
                headers.contentSecurityPolicy("frame-ancestors 'none'")
                headers.referrerPolicy { referrer -> referrer.policy(org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER) }
                // Not part of Spring's defaults: the API never needs a camera,
                // microphone or location, so deny them outright.
                headers.addHeaderWriter(
                    StaticHeadersWriter("Permissions-Policy", "camera=(), microphone=(), geolocation=()")
                )
                // Default is already nosniff; set it explicitly so the header is
                // guaranteed even if a future Spring default changes.
                headers.addHeaderWriter(StaticHeadersWriter("X-Content-Type-Options", "nosniff"))
                if (hstsEnabled) {
                    // No includeSubDomains/preload: Elekeza does not own every
                    // subdomain of its custom domain, and preload is irreversible
                    // in browsers.
                    // includeSubDomains is explicitly FALSE: the writer's
                    // default is true, which would bind every sibling subdomain
                    // of the deployment domain for a year. preload stays at its
                    // false default (irreversible once browsers ship it).
                    headers.httpStrictTransportSecurity { hsts ->
                        hsts.includeSubDomains(false).maxAgeInSeconds(31_536_000)
                    }
                }
            }
            .csrf {
                it.csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                    // Use the classic (non-XOR) handler so the value in the
                    // XSRF-TOKEN cookie is the literal token the client must
                    // echo back. The frontend's axios sends the raw cookie
                    // value, which Spring Security 6's default
                    // XorCsrfTokenRequestAttributeHandler would reject.
                    .csrfTokenRequestHandler(CsrfTokenRequestAttributeHandler())
                    .ignoringRequestMatchers(
                        "/api/auth/login", "/api/auth/register", "/api/auth/refresh", "/api/auth/csrf", "/api/auth/forgot-password", "/api/auth/reset-password",
                        // Server-to-server provider callback: the caller holds no
                        // browser session and cannot carry a CSRF token. Auth is
                        // already permitAll here, and the handler validates the
                        // payload itself (state machine, amount binding, known ids).
                        "/api/payments/callback",
                        "/api/sms/delivery-report",
                        // USSD gateway callback: server-to-server, authenticated by
                        // X-Ussd-Secret inside the controller (fail-closed), not by a CSRF cookie.
                        "/api/ussd/callback"
                    )
            }
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter::class.java)
            .authorizeHttpRequests { auth ->
                auth.requestMatchers(
                    "/api/auth/**",
                    "/api/institutions/register",
                    "/api/payments/callback",
                    "/api/sms/delivery-report",
                    "/api/waitlist/**",
                    "/actuator/health",
                    "/api/auth/csrf",
                    "/api/ussd/callback"
                ).permitAll()
                auth.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()

                // Analytics: filter-level rules must not shadow the method-level
                // annotations. /student, /guardian and /dashboard are principal-
                // scoped (or role-gated by @PreAuthorize); only the catch-all
                // below is ADMIN-only.
                auth.requestMatchers("/api/analytics/teacher", "/api/analytics/teacher/**").hasAnyRole("TEACHER", "SCHOOL_ADMIN", "ADMIN")
                auth.requestMatchers("/api/analytics/admin", "/api/analytics/admin/overview").hasAnyRole("SCHOOL_ADMIN", "ADMIN")
                auth.requestMatchers("/api/analytics/guardian").hasAnyRole("GUARDIAN", "ADMIN")
                auth.requestMatchers("/api/analytics/student", "/api/analytics/dashboard").authenticated()
                auth.requestMatchers("/api/analytics/**").hasAnyRole("ADMIN")

                auth.requestMatchers("/api/teacher/**").hasAnyRole("TEACHER", "SCHOOL_ADMIN", "ADMIN")
                auth.requestMatchers("/api/guardian/**").hasAnyRole("GUARDIAN", "SCHOOL_ADMIN", "ADMIN")
                auth.requestMatchers("/api/institutions/**").hasAnyRole("SCHOOL_ADMIN", "ADMIN")

                // Newer admin surfaces: filter-level roles must not shadow the
                // method-level @PreAuthorize rules inside these controllers.
                auth.requestMatchers("/api/curriculum/tree", "/api/curriculum/learners/**").authenticated()
                auth.requestMatchers("/api/curriculum/**").hasAnyRole("TEACHER", "SCHOOL_ADMIN", "ADMIN")
                auth.requestMatchers("/api/engagement/**").authenticated()
                auth.requestMatchers("/api/accessibility-profiles/**").authenticated()
                auth.requestMatchers("/api/timetable/**").authenticated()
                // Public read-only catalogs: plan pricing and country
                // configuration are non-sensitive reference data used by the
                // pre-login surfaces. Writes stay SCHOOL_ADMIN/ADMIN below.
                auth.requestMatchers(HttpMethod.GET, "/api/billing/plans").permitAll()
                auth.requestMatchers(HttpMethod.GET, "/api/countries", "/api/countries/*").permitAll()
                auth.requestMatchers("/api/family/**").hasAnyRole("GUARDIAN", "STUDENT", "ADMIN")
                auth.requestMatchers("/api/billing/**").hasAnyRole("SCHOOL_ADMIN", "ADMIN")
                auth.requestMatchers("/api/devices/mine").authenticated()
                auth.requestMatchers("/api/devices/**").hasAnyRole("SCHOOL_ADMIN", "ADMIN")
                auth.anyRequest().authenticated()
            }
            .formLogin { it.disable() }
            .httpBasic { it.disable() }
            // With formLogin/httpBasic disabled, Spring's default entry point
            // answers unauthenticated requests with a bare 403 — which the
            // frontend's session-recovery logic (keyed on 401) can never
            // recognize, so an expired access cookie left dashboards
            // false-empty (audit EL-F-002/006). Emit a real 401 with a JSON
            // body for authentication failures and a structured 403 body for
            // authorization failures; statuses are otherwise unchanged.
            .exceptionHandling { exceptions ->
                exceptions
                    .authenticationEntryPoint { _, response, _ ->
                        response.status = 401
                        response.contentType = "application/json"
                        response.writer.write("{\"error\":\"Unauthorized\",\"code\":\"AUTH_REQUIRED\"}")
                    }
                    .accessDeniedHandler { request, response, _ ->
                        val user = SecurityContextHolder.getContext().authentication?.principal as? User
                        securityEvents.record(SecurityEvent.ACCESS_DENIED, user?.id, request.remoteAddr)
                        response.status = 403
                        response.contentType = "application/json"
                        response.writer.write("{\"error\":\"Forbidden\",\"code\":\"ACCESS_DENIED\"}")
                    }
            }
        return http.build()
    }

    @Bean
    fun corsConfigurationSource(): CorsConfigurationSource {
        val origins = allowedOriginsRaw.split(",").map { it.trim() }.filter { it.isNotBlank() }
        require(origins.none { it == "*" }) { "CORS origins must be explicit when credentials are enabled" }
        val patterns = allowedOriginPatternsRaw.split(";").map { it.trim() }.filter { it.isNotBlank() }
        require(patterns.none { it == "*" }) { "CORS origins must be explicit when credentials are enabled" }
        val config = CorsConfiguration().apply {
            allowedOrigins = origins
            if (patterns.isNotEmpty()) allowedOriginPatterns = patterns
            allowedMethods = listOf("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS")
            allowedHeaders = listOf("*")
            allowCredentials = true
        }
        val source = UrlBasedCorsConfigurationSource()
        source.registerCorsConfiguration("/**", config)
        return source
    }
}