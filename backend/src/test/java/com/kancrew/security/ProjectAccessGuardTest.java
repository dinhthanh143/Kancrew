package com.kancrew.security;

import com.kancrew.auth.SystemRole;
import com.kancrew.common.exception.ForbiddenException;
import com.kancrew.common.exception.UnauthorizedException;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectAccessGuardTest {

    @Mock
    private ProjectMemberRepository projectMemberRepository;

    private ProjectAccessGuard guard;

    @BeforeEach
    void setUp() {
        guard = new ProjectAccessGuard(projectMemberRepository);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void projectRoleHierarchyMatchesLeastPrivilegeRules() {
        assertThat(ProjectRole.OWNER.isAtLeast(ProjectRole.OWNER)).isTrue();
        assertThat(ProjectRole.OWNER.isAtLeast(ProjectRole.MEMBER)).isTrue();
        assertThat(ProjectRole.OWNER.isAtLeast(ProjectRole.VIEWER)).isTrue();

        assertThat(ProjectRole.MEMBER.isAtLeast(ProjectRole.OWNER)).isFalse();
        assertThat(ProjectRole.MEMBER.isAtLeast(ProjectRole.MEMBER)).isTrue();
        assertThat(ProjectRole.MEMBER.isAtLeast(ProjectRole.VIEWER)).isTrue();

        assertThat(ProjectRole.VIEWER.isAtLeast(ProjectRole.OWNER)).isFalse();
        assertThat(ProjectRole.VIEWER.isAtLeast(ProjectRole.MEMBER)).isFalse();
        assertThat(ProjectRole.VIEWER.isAtLeast(ProjectRole.VIEWER)).isTrue();
    }

    @Test
    void blocksCrossProjectAccessWhenUserIsNotInProjectMembers() {
        UUID projectId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> guard.requireMembership(projectId, userId))
                .isInstanceOf(ForbiddenException.class)
                .satisfies(ex -> assertThat(((ForbiddenException) ex).getCode()).isEqualTo("PROJECT_ACCESS_DENIED"));
    }

    @Test
    void enforcesMinimumProjectRoleOnRequireRole() {
        UUID projectId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();

        ProjectMember viewer = member(projectId, viewerId, ProjectRole.VIEWER);
        ProjectMember member = member(projectId, memberId, ProjectRole.MEMBER);
        ProjectMember owner = member(projectId, ownerId, ProjectRole.OWNER);

        when(projectMemberRepository.findByProjectIdAndUserId(projectId, viewerId)).thenReturn(Optional.of(viewer));
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, memberId)).thenReturn(Optional.of(member));
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, ownerId)).thenReturn(Optional.of(owner));

        assertThat(guard.requireRole(projectId, viewerId, ProjectRole.VIEWER).getRole()).isEqualTo(ProjectRole.VIEWER);
        assertThatThrownBy(() -> guard.requireRole(projectId, viewerId, ProjectRole.MEMBER))
                .isInstanceOf(ForbiddenException.class)
                .satisfies(ex -> assertThat(((ForbiddenException) ex).getCode()).isEqualTo("INSUFFICIENT_PROJECT_ROLE"));

        assertThat(guard.requireRole(projectId, memberId, ProjectRole.MEMBER).getRole()).isEqualTo(ProjectRole.MEMBER);
        assertThatThrownBy(() -> guard.requireRole(projectId, memberId, ProjectRole.OWNER))
                .isInstanceOf(ForbiddenException.class)
                .satisfies(ex -> assertThat(((ForbiddenException) ex).getCode()).isEqualTo("INSUFFICIENT_PROJECT_ROLE"));

        assertThat(guard.requireRole(projectId, ownerId, ProjectRole.OWNER).getRole()).isEqualTo(ProjectRole.OWNER);
    }

    @Test
    void doesNotBypassProjectMembershipCheckForSystemAdmin() {
        UUID projectId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        authenticate(adminId, "sysadmin", SystemRole.SYSTEM_ADMIN);

        when(projectMemberRepository.findByProjectIdAndUserId(projectId, adminId)).thenReturn(Optional.empty());

        assertThat(guard.canView(projectId)).isFalse();
        assertThat(guard.canEdit(projectId)).isFalse();
        assertThat(guard.isOwner(projectId)).isFalse();
    }

    @Test
    void requiresAuthenticatedPrincipalForContextChecks() {
        UUID projectId = UUID.randomUUID();

        assertThat(guard.canView(projectId)).isFalse();
        assertThatThrownBy(() -> guard.requireMembership(projectId))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void evaluatesSpelRoleHelpersForAuthenticatedMembers() {
        UUID projectId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        authenticate(memberId, "member.user", SystemRole.STANDARD_USER);

        when(projectMemberRepository.findByProjectIdAndUserId(projectId, memberId))
                .thenReturn(Optional.of(member(projectId, memberId, ProjectRole.MEMBER)));

        assertThat(guard.canView(projectId)).isTrue();
        assertThat(guard.canEdit(projectId)).isTrue();
        assertThat(guard.isOwner(projectId)).isFalse();
        assertThat(guard.hasRole(projectId, "MEMBER")).isTrue();
        assertThat(guard.hasRole(projectId, "UNKNOWN_ROLE")).isFalse();
    }

    private ProjectMember member(UUID projectId, UUID userId, ProjectRole role) {
        ProjectMember pm = new ProjectMember();
        pm.setId(UUID.randomUUID());
        pm.setProjectId(projectId);
        pm.setUserId(userId);
        pm.setRole(role);
        return pm;
    }

    private void authenticate(UUID userId, String username, SystemRole role) {
        AuthenticatedUser principal = new AuthenticatedUser(userId, username, role, "jti-1");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of())
        );
    }
}
