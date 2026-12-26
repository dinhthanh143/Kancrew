package com.kancrew.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kancrew.common.ApiError;
import com.kancrew.common.ApiResponse;
import com.kancrew.common.TraceIdFilter;
import com.kancrew.admin.SecurityAuditService;
import com.kancrew.security.AuthRateLimitFilter;
import com.kancrew.security.AuthRateLimiter;
import com.kancrew.security.JwtAuthFilter;
import com.kancrew.security.ProjectAccessFilter;
import com.kancrew.security.ProjectAccessGuard;
import org.springframework.beans.factory.ObjectProvider;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.io.IOException;
import java.util.UUID;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@EnableConfigurationProperties({
    JwtProperties.class,
    GoogleOAuthProperties.class,
    AuthRateLimitProperties.class,
    AiProperties.class,
    EmailProperties.class,
    WebhookProperties.class
})
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final ObjectMapper objectMapper;

    public SecurityConfig(JwtAuthFilter jwtAuthFilter, ObjectMapper objectMapper) {
        this.jwtAuthFilter = jwtAuthFilter;
        this.objectMapper = objectMapper;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            AuthRateLimitFilter authRateLimitFilter,
            ObjectProvider<ProjectAccessGuard> projectAccessGuardProvider,
            ObjectProvider<SecurityAuditService> securityAuditServiceProvider
    ) throws Exception {
        ProjectAccessFilter projectAccessFilter = new ProjectAccessFilter(
                projectAccessGuardProvider,
                securityAuditServiceProvider,
                objectMapper
        );
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, res, authEx) ->
                                writeErrorResponse(res, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required"))
                        .accessDeniedHandler((req, res, accessEx) ->
                                writeErrorResponse(res, HttpStatus.FORBIDDEN, "FORBIDDEN", "Access denied"))
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/api/v1/health",
                                "/actuator/health",
                                "/actuator/health/**",
                                "/api/v1/auth/check-username",
                                "/api/v1/auth/validate-registration",
                                "/api/v1/auth/register",
                                "/api/v1/auth/login",
                                "/api/v1/auth/refresh",
                                "/api/v1/auth/logout",
                                "/api/v1/auth/forgot-password",
                                "/api/v1/auth/reset-password",
                                "/api/v1/auth/verify-email",
                                "/api/v1/auth/google",
                                "/api/v1/invitations/preview"
                        ).permitAll()
                        .requestMatchers("/actuator/**", "/api/v1/admin/**").hasRole("SYSTEM_ADMIN")
                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(authRateLimitFilter, JwtAuthFilter.class)
                .addFilterAfter(projectAccessFilter, JwtAuthFilter.class)
                .build();
    }

    @Bean
    public AuthRateLimiter authRateLimiter(AuthRateLimitProperties properties) {
        return new AuthRateLimiter(properties);
    }

    @Bean
    public AuthRateLimitFilter authRateLimitFilter(
            AuthRateLimiter authRateLimiter,
            ObjectProvider<SecurityAuditService> securityAuditServiceProvider
    ) {
        return new AuthRateLimitFilter(authRateLimiter, securityAuditServiceProvider, objectMapper);
    }

    private void writeErrorResponse(
            HttpServletResponse response,
            HttpStatus status,
            String code,
            String message
    ) throws IOException {
        String traceId = MDC.get(TraceIdFilter.TRACE_ID_KEY);
        if (traceId == null || traceId.isBlank()) {
            traceId = UUID.randomUUID().toString();
        }
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        ApiResponse<Void> body = ApiResponse.error(ApiError.of(code, message, traceId));
        objectMapper.writeValue(response.getWriter(), body);
    }
}
