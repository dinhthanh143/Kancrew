package com.kancrew.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kancrew.admin.SecurityAuditService;
import com.kancrew.common.ApiError;
import com.kancrew.common.ApiResponse;
import com.kancrew.common.TraceIdFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;

public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final String AUTH_PATH_PREFIX = "/api/v1/auth/";
    private static final String AUTH_PATH_EXACT = "/api/v1/auth";

    private final AuthRateLimiter rateLimiter;
    private final ObjectProvider<SecurityAuditService> securityAuditServiceProvider;
    private final ObjectMapper objectMapper;

    public AuthRateLimitFilter(
            AuthRateLimiter rateLimiter,
            ObjectProvider<SecurityAuditService> securityAuditServiceProvider,
            ObjectMapper objectMapper
    ) {
        this.rateLimiter = rateLimiter;
        this.securityAuditServiceProvider = securityAuditServiceProvider;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String path = resolvePath(request);
        return !path.startsWith(AUTH_PATH_PREFIX) && !path.equals(AUTH_PATH_EXACT);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String path = resolvePath(request);
        // Use socket peer address directly; never trust raw spoofable X-Forwarded-For headers.
        String clientIp = request.getRemoteAddr();
        AuthRateLimiter.RateLimitDecision decision = rateLimiter.tryConsume(path, clientIp);

        if (decision.allowed()) {
            filterChain.doFilter(request, response);
            return;
        }

        SecurityAuditService auditService = securityAuditServiceProvider.getIfAvailable();
        if (auditService != null) {
            auditService.record(
                    null,
                    "AUTH_RATE_LIMITED",
                    "AUTH_ENDPOINT",
                    path,
                    Map.of(
                            "method", request.getMethod(),
                            "retryAfterSeconds", decision.retryAfterSeconds()
                    ),
                    clientIp
            );
        }

        String traceId = (String) request.getAttribute(TraceIdFilter.TRACE_ID_KEY);
        if (traceId == null) {
            Object headerTrace = response.getHeader(TraceIdFilter.TRACE_ID_HEADER);
            traceId = headerTrace != null ? headerTrace.toString() : "";
        }

        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", String.valueOf(decision.retryAfterSeconds()));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        ApiResponse<Void> body = ApiResponse.error(
                ApiError.of("RATE_LIMITED", "Too many authentication requests. Please try again later.", traceId)
        );
        objectMapper.writeValue(response.getWriter(), body);
    }

    private String resolvePath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            return uri.substring(contextPath.length());
        }
        return uri != null ? uri : "";
    }
}
