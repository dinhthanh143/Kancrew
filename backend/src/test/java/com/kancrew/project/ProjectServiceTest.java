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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectServiceTest {

    @Mock private ProjectRepository projectRepository;
    @Mock private ProjectMemberRepository projectMemberRepository;
    @Mock private BoardColumnRepository boardColumnRepository;
    @Mock private ProjectAccessGuard projectAccessGuard;
    @Mock private SecurityAuditService securityAuditService;

    private ProjectService projectService;

    @BeforeEach
    void setUp() {
        projectService = new ProjectService(
                projectRepository,
                projectMemberRepository,
                boardColumnRepository,
                projectAccessGuard,
                securityAuditService
        );
    }

    @Test
    void createProjectNormalizesPrefixAssignsOwnerAndSeedsDefaultColumns() {
        UUID creatorId = UUID.randomUUID();
        when(projectRepository.save(any(Project.class))).thenAnswer(inv -> {
            Project p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });

        ProjectResponse created = projectService.createProject(
                creatorId,
                new CreateProjectRequest("  Kancrew Core  ", "kc", "Main sprint board", true)
        );

        assertThat(created.name()).isEqualTo("Kancrew Core");
        assertThat(created.keyPrefix()).isEqualTo("KC");
        assertThat(created.myRole()).isEqualTo(ProjectRole.OWNER);
        assertThat(created.memberCount()).isEqualTo(1L);
        assertThat(created.status()).isEqualTo(ProjectStatus.ACTIVE);

        ArgumentCaptor<ProjectMember> memberCaptor = ArgumentCaptor.forClass(ProjectMember.class);
        verify(projectMemberRepository).save(memberCaptor.capture());
        assertThat(memberCaptor.getValue().getUserId()).isEqualTo(creatorId);
        assertThat(memberCaptor.getValue().getRole()).isEqualTo(ProjectRole.OWNER);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<BoardColumn>> colsCaptor = ArgumentCaptor.forClass(List.class);
        verify(boardColumnRepository).saveAll(colsCaptor.capture());
        List<BoardColumn> cols = colsCaptor.getValue();
        assertThat(cols).hasSize(5);
        assertThat(cols).extracting(BoardColumn::getName)
                .containsExactly("Backlog", "To Do", "Doing", "Review", "Done");
        assertThat(cols.get(4).isDoneColumn()).isTrue();
        assertThat(cols.get(2).getWipLimit()).isEqualTo(3);
    }

    @Test
    void createProjectRejectsInvalidKeyPrefix() {
        UUID creatorId = UUID.randomUUID();
        assertThatThrownBy(() -> projectService.createProject(
                creatorId,
                new CreateProjectRequest("Valid Name", "bad-!", "desc", true)
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("INVALID_KEY_PREFIX"));
    }

    @Test
    void archiveAndRestoreProjectRequireOwnerAndAuditChanges() {
        UUID ownerId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();

        Project project = new Project();
        project.setId(projectId);
        project.setKeyPrefix("KC");
        project.setName("Board");
        project.setOwnerId(ownerId);
        project.setStatus(ProjectStatus.ACTIVE);

        ProjectMember ownerMember = new ProjectMember();
        ownerMember.setProjectId(projectId);
        ownerMember.setUserId(ownerId);
        ownerMember.setRole(ProjectRole.OWNER);

        when(projectAccessGuard.requireOwner(projectId)).thenReturn(ownerMember);
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(projectRepository.save(any(Project.class))).thenAnswer(inv -> inv.getArgument(0));
        when(projectMemberRepository.countByProjectId(projectId)).thenReturn(2L);

        ProjectResponse archived = projectService.archiveProject(projectId, ownerId);
        assertThat(archived.status()).isEqualTo(ProjectStatus.ARCHIVED);
        verify(securityAuditService).record(eq(ownerId), eq("PROJECT_ARCHIVED"), eq("PROJECT"), eq(projectId.toString()), any(), any());

        ProjectResponse updated = projectService.updateProject(
                projectId,
                new UpdateProjectRequest("Renamed Board", "kb", "New desc", false, false, false)
        );
        assertThat(updated.name()).isEqualTo("Renamed Board");
        assertThat(updated.keyPrefix()).isEqualTo("KB");
        assertThat(updated.aiEnabled()).isFalse();

        ProjectResponse restored = projectService.restoreProject(projectId, ownerId);
        assertThat(restored.status()).isEqualTo(ProjectStatus.ACTIVE);
        verify(securityAuditService).record(eq(ownerId), eq("PROJECT_RESTORED"), eq("PROJECT"), eq(projectId.toString()), any(), any());
    }

    @Test
    void listProjectsForUserFiltersByMembershipAndOptionalStatus() {
        UUID userId = UUID.randomUUID();
        UUID p1Id = UUID.randomUUID();
        UUID p2Id = UUID.randomUUID();

        ProjectMember m1 = new ProjectMember();
        m1.setProjectId(p1Id);
        m1.setUserId(userId);
        m1.setRole(ProjectRole.OWNER);

        ProjectMember m2 = new ProjectMember();
        m2.setProjectId(p2Id);
        m2.setUserId(userId);
        m2.setRole(ProjectRole.VIEWER);

        Project p1 = new Project();
        p1.setId(p1Id);
        p1.setKeyPrefix("KC");
        p1.setName("Active Board");
        p1.setOwnerId(userId);
        p1.setStatus(ProjectStatus.ACTIVE);

        Project p2 = new Project();
        p2.setId(p2Id);
        p2.setKeyPrefix("AR");
        p2.setName("Archived Board");
        p2.setOwnerId(UUID.randomUUID());
        p2.setStatus(ProjectStatus.ARCHIVED);

        when(projectMemberRepository.findByUserId(userId)).thenReturn(List.of(m1, m2));
        when(projectRepository.findAllById(List.of(p1Id, p2Id))).thenReturn(List.of(p1, p2));
        when(projectMemberRepository.countByProjectId(p1Id)).thenReturn(3L);

        List<ProjectResponse> activeOnly = projectService.listMyProjects(userId, ProjectStatus.ACTIVE);
        assertThat(activeOnly).hasSize(1);
        assertThat(activeOnly.get(0).name()).isEqualTo("Active Board");
        assertThat(activeOnly.get(0).myRole()).isEqualTo(ProjectRole.OWNER);
        assertThat(activeOnly.get(0).memberCount()).isEqualTo(3L);
    }

    @Test
    void getProjectThrowsNotFoundWhenProjectMissingAfterMembershipCheck() {
        UUID projectId = UUID.randomUUID();
        ProjectMember pm = new ProjectMember();
        pm.setProjectId(projectId);
        pm.setRole(ProjectRole.VIEWER);

        when(projectAccessGuard.requireMembership(projectId)).thenReturn(pm);
        when(projectRepository.findById(projectId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> projectService.getProject(projectId))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
