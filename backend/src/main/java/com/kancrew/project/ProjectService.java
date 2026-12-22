package com.kancrew.project;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.board.BoardColumn;
import com.kancrew.board.BoardColumnRepository;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.project.dto.CreateProjectRequest;
import com.kancrew.project.dto.ProjectResponse;
import com.kancrew.project.dto.UpdateProjectRequest;
import com.kancrew.security.ProjectAccessGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class ProjectService {

    private static final Pattern KEY_PREFIX_PATTERN = Pattern.compile("^[A-Z0-9]{2,10}$");

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final BoardColumnRepository boardColumnRepository;
    private final ProjectAccessGuard projectAccessGuard;
    private final SecurityAuditService securityAuditService;

    public ProjectService(
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            BoardColumnRepository boardColumnRepository,
            ProjectAccessGuard projectAccessGuard,
            SecurityAuditService securityAuditService
    ) {
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.boardColumnRepository = boardColumnRepository;
        this.projectAccessGuard = projectAccessGuard;
        this.securityAuditService = securityAuditService;
    }

    @Transactional
    public ProjectResponse createProject(UUID creatorUserId, CreateProjectRequest request) {
        String keyPrefix = normalizeAndValidateKeyPrefix(request.keyPrefix(), "KC");

        Project project = new Project();
        project.setName(request.name().trim());
        project.setKeyPrefix(keyPrefix);
        project.setDescription(request.description() != null ? request.description().trim() : null);
        project.setOwnerId(creatorUserId);
        project.setStatus(ProjectStatus.ACTIVE);
        Project saved = projectRepository.save(project);

        ProjectMember ownerMember = new ProjectMember();
        ownerMember.setProjectId(saved.getId());
        ownerMember.setUserId(creatorUserId);
        ownerMember.setRole(ProjectRole.OWNER);
        projectMemberRepository.save(ownerMember);

        if (request.createDefaultColumns() == null || Boolean.TRUE.equals(request.createDefaultColumns())) {
            seedDefaultColumns(saved.getId());
        }

        securityAuditService.record(
                creatorUserId,
                "PROJECT_CREATED",
                "PROJECT",
                saved.getId().toString(),
                Map.of("keyPrefix", saved.getKeyPrefix()),
                null
        );

        return ProjectResponse.from(saved, ProjectRole.OWNER, 1L);
    }

    @Transactional(readOnly = true)
    public List<ProjectResponse> listMyProjects(UUID userId, ProjectStatus statusFilter) {
        List<ProjectMember> memberships = projectMemberRepository.findByUserId(userId);
        if (memberships.isEmpty()) {
            return List.of();
        }

        Map<UUID, ProjectRole> roleByProject = new java.util.LinkedHashMap<>();
        for (ProjectMember pm : memberships) {
            roleByProject.put(pm.getProjectId(), pm.getRole());
        }

        List<UUID> projectIds = new java.util.ArrayList<>(roleByProject.keySet());
        return projectRepository.findAllById(projectIds).stream()
                .filter(project -> statusFilter == null || project.getStatus() == statusFilter)
                .sorted(Comparator.comparing(Project::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(project -> ProjectResponse.from(
                        project,
                        roleByProject.get(project.getId()),
                        projectMemberRepository.countByProjectId(project.getId())
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public ProjectResponse getProject(UUID projectId) {
        ProjectMember membership = projectAccessGuard.requireMembership(projectId);
        Project project = findProjectOrThrow(projectId);
        return ProjectResponse.from(
                project,
                membership.getRole(),
                projectMemberRepository.countByProjectId(projectId)
        );
    }

    @Transactional
    public ProjectResponse updateProject(UUID projectId, UpdateProjectRequest request) {
        ProjectMember ownerMembership = projectAccessGuard.requireOwner(projectId);
        Project project = findProjectOrThrow(projectId);

        if (request.name() != null) {
            String trimmedName = request.name().trim();
            if (trimmedName.isEmpty()) {
                throw new BadRequestException("INVALID_PROJECT_NAME", "Project name must not be blank");
            }
            project.setName(trimmedName);
        }
        if (request.keyPrefix() != null) {
            project.setKeyPrefix(normalizeAndValidateKeyPrefix(request.keyPrefix(), null));
        }
        if (request.description() != null) {
            project.setDescription(request.description().trim());
        }
        if (request.aiEnabled() != null) {
            project.setAiEnabled(request.aiEnabled());
        }
        if (request.allowMemberAi() != null) {
            project.setAllowMemberAi(request.allowMemberAi());
        }
        if (request.emailNotify() != null) {
            project.setEmailNotify(request.emailNotify());
        }

        Project saved = projectRepository.save(project);
        return ProjectResponse.from(
                saved,
                ownerMembership.getRole(),
                projectMemberRepository.countByProjectId(projectId)
        );
    }

    @Transactional
    public ProjectResponse archiveProject(UUID projectId, UUID actorUserId) {
        return updateProjectStatus(projectId, actorUserId, ProjectStatus.ARCHIVED, "PROJECT_ARCHIVED");
    }

    @Transactional
    public ProjectResponse restoreProject(UUID projectId, UUID actorUserId) {
        return updateProjectStatus(projectId, actorUserId, ProjectStatus.ACTIVE, "PROJECT_RESTORED");
    }

    private ProjectResponse updateProjectStatus(
            UUID projectId,
            UUID actorUserId,
            ProjectStatus nextStatus,
            String auditAction
    ) {
        ProjectMember ownerMembership = projectAccessGuard.requireOwner(projectId);
        Project project = findProjectOrThrow(projectId);
        project.setStatus(nextStatus);
        Project saved = projectRepository.save(project);

        securityAuditService.record(
                actorUserId,
                auditAction,
                "PROJECT",
                projectId.toString(),
                Map.of("status", nextStatus.name()),
                null
        );

        return ProjectResponse.from(
                saved,
                ownerMembership.getRole(),
                projectMemberRepository.countByProjectId(projectId)
        );
    }

    private Project findProjectOrThrow(UUID projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("PROJECT_NOT_FOUND", "Project not found"));
    }

    private String normalizeAndValidateKeyPrefix(String rawPrefix, String defaultPrefix) {
        if (rawPrefix == null || rawPrefix.isBlank()) {
            if (defaultPrefix != null) {
                return defaultPrefix;
            }
            throw new BadRequestException("INVALID_KEY_PREFIX", "Key prefix must be 2-10 uppercase alphanumeric characters");
        }
        String normalized = rawPrefix.trim().toUpperCase(Locale.ROOT);
        if (!KEY_PREFIX_PATTERN.matcher(normalized).matches()) {
            throw new BadRequestException(
                    "INVALID_KEY_PREFIX",
                    "Key prefix must be 2-10 uppercase alphanumeric characters"
            );
        }
        return normalized;
    }

    private void seedDefaultColumns(UUID projectId) {
        List<BoardColumn> defaults = List.of(
                createColumn(projectId, "Backlog", 0, null, false),
                createColumn(projectId, "To Do", 1, 5, false),
                createColumn(projectId, "Doing", 2, 3, false),
                createColumn(projectId, "Review", 3, 3, false),
                createColumn(projectId, "Done", 4, null, true)
        );
        boardColumnRepository.saveAll(defaults);
    }

    private BoardColumn createColumn(
            UUID projectId,
            String name,
            int position,
            Integer wipLimit,
            boolean doneColumn
    ) {
        BoardColumn col = new BoardColumn();
        col.setProjectId(projectId);
        col.setName(name);
        col.setPosition(position);
        col.setWipLimit(wipLimit);
        col.setDoneColumn(doneColumn);
        return col;
    }
}
