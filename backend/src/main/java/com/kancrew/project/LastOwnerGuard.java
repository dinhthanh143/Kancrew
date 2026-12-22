package com.kancrew.project;

import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ConflictException;
import com.kancrew.common.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class LastOwnerGuard {

    private final ProjectMemberRepository projectMemberRepository;

    public LastOwnerGuard(ProjectMemberRepository projectMemberRepository) {
        this.projectMemberRepository = projectMemberRepository;
    }

    @Transactional
    public ProjectMember assertCanChangeRole(UUID projectId, UUID targetUserId, ProjectRole newRole) {
        if (newRole == null) {
            throw new BadRequestException("INVALID_ROLE", "Target project role must not be null");
        }
        LockedMemberContext context = lockAndLoadContext(projectId, targetUserId);
        ProjectMember target = context.target();
        if (target.getRole() == ProjectRole.OWNER && newRole != ProjectRole.OWNER && context.ownerCount() <= 1) {
            throw new ConflictException(
                    "LAST_OWNER_CANNOT_BE_DEMOTED",
                    "Cannot demote the last owner of the project. Assign another owner first."
            );
        }
        return target;
    }

    @Transactional
    public ProjectMember assertCanRemoveMember(UUID projectId, UUID targetUserId) {
        return assertCanRemoveMember(projectId, targetUserId, false);
    }

    @Transactional
    public ProjectMember assertCanRemoveMember(UUID projectId, UUID targetUserId, boolean isSelfLeave) {
        LockedMemberContext context = lockAndLoadContext(projectId, targetUserId);
        ProjectMember target = context.target();
        if (target.getRole() == ProjectRole.OWNER && context.ownerCount() <= 1) {
            String message = isSelfLeave
                    ? "The last owner cannot leave the project. Transfer ownership first or archive the project."
                    : "Cannot remove the last owner of the project. Assign another owner first.";
            throw new ConflictException("LAST_OWNER_CANNOT_BE_REMOVED", message);
        }
        return target;
    }

    private LockedMemberContext lockAndLoadContext(UUID projectId, UUID targetUserId) {
        if (projectId == null || targetUserId == null) {
            throw new BadRequestException("INVALID_MEMBER_REFERENCE", "Project ID and user ID are required");
        }
        List<ProjectMember> lockedMembers = projectMemberRepository.findAllByProjectIdForUpdate(projectId);
        ProjectMember target = lockedMembers.stream()
                .filter(member -> targetUserId.equals(member.getUserId()))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("PROJECT_MEMBER_NOT_FOUND", "Project member not found"));
        long ownerCount = lockedMembers.stream()
                .filter(member -> member.getRole() == ProjectRole.OWNER)
                .count();
        return new LockedMemberContext(target, ownerCount);
    }

    private record LockedMemberContext(ProjectMember target, long ownerCount) {
    }
}
