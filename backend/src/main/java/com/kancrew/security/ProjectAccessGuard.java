package com.kancrew.security;

import com.kancrew.common.exception.ForbiddenException;
import com.kancrew.common.exception.UnauthorizedException;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRole;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Component("projectAccessGuard")
public class ProjectAccessGuard {

    private final ProjectMemberRepository projectMemberRepository;

    public ProjectAccessGuard(ProjectMemberRepository projectMemberRepository) {
        this.projectMemberRepository = projectMemberRepository;
    }

    @Transactional(readOnly = true)
    public Optional<ProjectMember> findMembership(UUID projectId, UUID userId) {
        if (projectId == null || userId == null) {
            return Optional.empty();
        }
        return projectMemberRepository.findByProjectIdAndUserId(projectId, userId);
    }

    @Transactional(readOnly = true)
    public ProjectMember requireMembership(UUID projectId) {
        AuthenticatedUser principal = currentAuthenticatedUser();
        return requireMembership(projectId, principal.userId());
    }

    @Transactional(readOnly = true)
    public ProjectMember requireMembership(UUID projectId, UUID userId) {
        if (projectId == null || userId == null) {
            throw new ForbiddenException("PROJECT_ACCESS_DENIED", "You do not have access to this project");
        }
        return projectMemberRepository.findByProjectIdAndUserId(projectId, userId)
                .orElseThrow(() -> new ForbiddenException(
                        "PROJECT_ACCESS_DENIED",
                        "You do not have access to this project"
                ));
    }

    @Transactional(readOnly = true)
    public ProjectMember requireRole(UUID projectId, ProjectRole minimumRole) {
        AuthenticatedUser principal = currentAuthenticatedUser();
        return requireRole(projectId, principal.userId(), minimumRole);
    }

    @Transactional(readOnly = true)
    public ProjectMember requireRole(UUID projectId, UUID userId, ProjectRole minimumRole) {
        ProjectMember membership = requireMembership(projectId, userId);
        if (minimumRole != null && (membership.getRole() == null || !membership.getRole().isAtLeast(minimumRole))) {
            throw new ForbiddenException(
                    "INSUFFICIENT_PROJECT_ROLE",
                    "You do not have sufficient project permissions for this action"
            );
        }
        return membership;
    }

    @Transactional(readOnly = true)
    public ProjectMember requireViewer(UUID projectId) {
        return requireRole(projectId, ProjectRole.VIEWER);
    }

    @Transactional(readOnly = true)
    public ProjectMember requireEditor(UUID projectId) {
        return requireRole(projectId, ProjectRole.MEMBER);
    }

    @Transactional(readOnly = true)
    public ProjectMember requireOwner(UUID projectId) {
        return requireRole(projectId, ProjectRole.OWNER);
    }

    // Dual-Scope RBAC: always check project_members; SYSTEM_ADMIN receives no implicit project access.
    @Transactional(readOnly = true)
    public boolean canView(UUID projectId) {
        return hasAtLeastRole(projectId, ProjectRole.VIEWER);
    }

    @Transactional(readOnly = true)
    public boolean canEdit(UUID projectId) {
        return hasAtLeastRole(projectId, ProjectRole.MEMBER);
    }

    @Transactional(readOnly = true)
    public boolean isOwner(UUID projectId) {
        return hasAtLeastRole(projectId, ProjectRole.OWNER);
    }

    @Transactional(readOnly = true)
    public boolean hasRole(UUID projectId, String roleName) {
        if (roleName == null || roleName.isBlank()) {
            return false;
        }
        try {
            ProjectRole required = ProjectRole.valueOf(roleName.trim().toUpperCase(Locale.ROOT));
            return hasAtLeastRole(projectId, required);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private boolean hasAtLeastRole(UUID projectId, ProjectRole minimumRole) {
        Optional<AuthenticatedUser> userOpt = findAuthenticatedUser();
        if (userOpt.isEmpty() || projectId == null || minimumRole == null) {
            return false;
        }
        return projectMemberRepository.findByProjectIdAndUserId(projectId, userOpt.get().userId())
                .map(member -> member.getRole() != null && member.getRole().isAtLeast(minimumRole))
                .orElse(false);
    }

    private AuthenticatedUser currentAuthenticatedUser() {
        return findAuthenticatedUser()
                .orElseThrow(() -> new UnauthorizedException("UNAUTHORIZED", "Authentication required"));
    }

    private Optional<AuthenticatedUser> findAuthenticatedUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return Optional.empty();
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof AuthenticatedUser user && user.userId() != null) {
            return Optional.of(user);
        }
        return Optional.empty();
    }
}
