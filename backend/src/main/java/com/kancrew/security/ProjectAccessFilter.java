package com.kancrew.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kancrew.admin.SecurityAuditService;
import com.kancrew.common.ApiError;
import com.kancrew.common.ApiResponse;
import com.kancrew.common.TraceIdFilter;
import com.kancrew.project.ProjectMember;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Slf4j
public class ProjectAccessFilter extends OncePerRequestFilter {

    public static final String REQUEST_MEMBERSHIP_ATTR = ProjectAccessFilter.class.getName() + ".MEMBERSHIP";
    private static final String PROJECTS_PREFIX = "/api/v1/projects/";

    private final ObjectProvider<ProjectAccessGuard> projectAccessGuardProvider;
    private final ObjectProvider<SecurityAuditService> securityAuditServiceProvider;
    private final ObjectMapper objectMapper;

    public ProjectAccessFilter(
            ObjectProvider<ProjectAccessGuard> projectAccessGuardProvider,
            ObjectProvider<SecurityAuditService> securityAuditServiceProvider,
            ObjectMapper objectMapper
    ) {
        this.projectAccessGuardProvider = projectAccessGuardProvider;
        this.securityAuditServiceProvider = securityAuditServiceProvider;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String path = resolvePath(request);
        return !path.startsWith(PROJECTS_PREFIX);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String path = resolvePath(request);
        UUID projectId = extractProjectId(path);
        if (projectId == null) {
            filterChain.doFilter(request, response);
            return;
        }

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof AuthenticatedUser principal)
                || principal.userId() == null) {
            filterChain.doFilter(request, response);
            return;
        }

        ProjectAccessGuard guard = projectAccessGuardProvider.getIfAvailable();
        Optional<ProjectMember> membership = guard != null
                ? guard.findMembership(projectId, principal.userId())
                : Optional.empty();

        if (membership.isEmpty()) {
            recordDeniedAccess(principal.userId(), projectId, request.getMethod(), path, request.getRemoteAddr());
            writeForbidden(request, response);
            return;
        }

        request.setAttribute(REQUEST_MEMBERSHIP_ATTR, membership.get());
        filterChain.doFilter(request, response);
    }

    private UUID extractProjectId(String path) {
        if (path == null || path.length() <= PROJECTS_PREFIX.length()) {
            return null;
        }
        String remainder = path.substring(PROJECTS_PREFIX.length());
        int slashIdx = remainder.indexOf('/');
        String segment = slashIdx >= 0 ? remainder.substring(0, slashIdx) : remainder;
        if (segment.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(segment);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private void recordDeniedAccess(
            UUID actorUserId,
            UUID projectId,
            String method,
            String path,
            String ipAddress
    ) {
        SecurityAuditService auditService = securityAuditServiceProvider.getIfAvailable();
        if (auditService == null) {
            return;
        }
        try {
            auditService.record(
                    actorUserId,
                    "PROJECT_ACCESS_DENIED",
                    "PROJECT",
                    projectId.toString(),
                    Map.of("method", method != null ? method : "", "path", path),
                    ipAddress
            );
        } catch (Exception ex) {
            log.warn("Failed to record PROJECT_ACCESS_DENIED audit log: {}", ex.getClass().getSimpleName());
        }
    }

    private void writeForbidden(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String traceId = resolveTraceId(request, response);
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        ApiResponse<Void> body = ApiResponse.error(
                ApiError.of("PROJECT_ACCESS_DENIED", "You do not have access to this project", traceId)
        );
        objectMapper.writeValue(response.getWriter(), body);
    }

    private String resolveTraceId(HttpServletRequest request, HttpServletResponse response) {
        Object attr = request.getAttribute(TraceIdFilter.TRACE_ID_KEY);
        if (attr != null && !attr.toString().isBlank()) {
            return attr.toString();
        }
        String mdc = MDC.get(TraceIdFilter.TRACE_ID_KEY);
        if (mdc != null && !mdc.isBlank()) {
            return mdc;
        }
        String header = response.getHeader(TraceIdFilter.TRACE_ID_HEADER);
        return (header != null && !header.isBlank()) ? header : UUID.randomUUID().toString();
    }

    private String resolvePath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri != null && uri.startsWith(contextPath)) {
            return uri.substring(contextPath.length());
        }
        return uri != null ? uri : "";
    }
}
