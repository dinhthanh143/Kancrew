package com.kancrew.project;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.project.dto.ProjectMemberResponse;
import com.kancrew.project.dto.UpdateMemberRoleRequest;
import com.kancrew.security.ProjectAccessGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ProjectMemberService {

    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;
    private final ProjectAccessGuard projectAccessGuard;
    private final LastOwnerGuard lastOwnerGuard;
    private final SecurityAuditService securityAuditService;

    public ProjectMemberService(
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository,
            ProjectAccessGuard projectAccessGuard,
            LastOwnerGuard lastOwnerGuard,
            SecurityAuditService securityAuditService
    ) {
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
        this.projectAccessGuard = projectAccessGuard;
        this.lastOwnerGuard = lastOwnerGuard;
        this.securityAuditService = securityAuditService;
    }

    @Transactional(readOnly = true)
    public List<ProjectMemberResponse> listMembers(UUID projectId) {
        projectAccessGuard.requireMembership(projectId);
        List<ProjectMember> members = projectMemberRepository.findByProjectIdOrderByJoinedAtAsc(projectId);
        if (members.isEmpty()) {
            return List.of();
        }

        List<UUID> userIds = members.stream().map(ProjectMember::getUserId).distinct().toList();
        Map<UUID, User> usersById = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        return members.stream()
                .map(pm -> toResponse(pm, usersById.get(pm.getUserId())))
                .toList();
    }

    @Transactional
    public ProjectMemberResponse updateMemberRole(
            UUID projectId,
            UUID actorUserId,
            UUID targetUserId,
            UpdateMemberRoleRequest request
    ) {
        projectAccessGuard.requireOwner(projectId);
        ProjectMember lockedTarget = lastOwnerGuard.assertCanChangeRole(projectId, targetUserId, request.role());
        ProjectRole previousRole = lockedTarget.getRole();
        lockedTarget.setRole(request.role());
        ProjectMember saved = projectMemberRepository.save(lockedTarget);

        securityAuditService.record(
                actorUserId,
                "PROJECT_MEMBER_ROLE_CHANGED",
                "PROJECT_MEMBER",
                saved.getId() != null ? saved.getId().toString() : targetUserId.toString(),
                Map.of(
                        "projectId", projectId.toString(),
                        "targetUserId", targetUserId.toString(),
                        "fromRole", previousRole.name(),
                        "toRole", request.role().name()
                ),
                null
        );

        User targetUser = userRepository.findById(targetUserId).orElse(null);
        return toResponse(saved, targetUser);
    }

    @Transactional
    public void removeMember(UUID projectId, UUID actorUserId, UUID targetUserId) {
        boolean isSelfLeave = actorUserId.equals(targetUserId);
        if (isSelfLeave) {
            projectAccessGuard.requireMembership(projectId);
        } else {
            projectAccessGuard.requireOwner(projectId);
        }

        ProjectMember lockedTarget = lastOwnerGuard.assertCanRemoveMember(projectId, targetUserId, isSelfLeave);
        projectMemberRepository.delete(lockedTarget);

        securityAuditService.record(
                actorUserId,
                isSelfLeave ? "PROJECT_MEMBER_LEFT" : "PROJECT_MEMBER_REMOVED",
                "PROJECT_MEMBER",
                lockedTarget.getId() != null ? lockedTarget.getId().toString() : targetUserId.toString(),
                Map.of("projectId", projectId.toString(), "targetUserId", targetUserId.toString()),
                null
        );
    }

    private ProjectMemberResponse toResponse(ProjectMember pm, User user) {
        return new ProjectMemberResponse(
                pm.getId(),
                pm.getProjectId(),
                pm.getUserId(),
                user != null ? user.getUsername() : "unknown",
                user != null ? user.getFullName() : "Unknown User",
                user != null ? user.getEmail() : "",
                pm.getRole(),
                pm.getJoinedAt()
        );
    }
}
