package com.kancrew.project;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.auth.UserStatus;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ForbiddenException;
import com.kancrew.contacts.UserContact;
import com.kancrew.contacts.UserContactRepository;
import com.kancrew.project.dto.CrewPresetInviteRequest;
import com.kancrew.project.dto.InvitationDispatchResponse;
import com.kancrew.project.dto.InvitationPreviewResponse;
import com.kancrew.project.dto.InviteMemberRequest;
import com.kancrew.project.dto.ProjectMemberResponse;
import com.kancrew.project.dto.UpdateMemberRoleRequest;
import com.kancrew.security.ProjectAccessGuard;
import com.kancrew.security.TokenHashUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectMemberAndInviteServiceTest {

    @Mock private ProjectMemberRepository projectMemberRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private ProjectInvitationRepository projectInvitationRepository;
    @Mock private UserRepository userRepository;
    @Mock private UserContactRepository userContactRepository;
    @Mock private ProjectAccessGuard projectAccessGuard;
    @Mock private LastOwnerGuard lastOwnerGuard;
    @Mock private SecurityAuditService securityAuditService;

    private ProjectMemberService memberService;
    private ProjectInvitationService invitationService;

    @BeforeEach
    void setUp() {
        memberService = new ProjectMemberService(
                projectMemberRepository,
                userRepository,
                projectAccessGuard,
                lastOwnerGuard,
                securityAuditService
        );
        invitationService = new ProjectInvitationService(
                projectInvitationRepository,
                projectRepository,
                projectMemberRepository,
                userRepository,
                userContactRepository,
                projectAccessGuard,
                securityAuditService
        );
    }

    @Test
    void inviteByEmailCreatesHashedTokenWithSevenDayTtlAndUnknownUsernameIsAntiEnumerated() {
        UUID projectId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();

        ProjectMember ownerMember = member(projectId, ownerId, ProjectRole.OWNER);
        when(projectAccessGuard.requireOwner(projectId)).thenReturn(ownerMember);

        // External email (not registered yet) still generates PENDING hashed token with 7-day TTL
        when(userRepository.findByEmail("newperson@kancrew.vn")).thenReturn(Optional.empty());
        when(projectInvitationRepository.existsByProjectIdAndTargetEmailIgnoreCaseAndStatusAndExpiresAtAfter(
                eq(projectId), eq("newperson@kancrew.vn"), eq(InvitationStatus.PENDING), any(Instant.class)))
                .thenReturn(false);

        InvitationDispatchResponse emailRes = invitationService.inviteByIdentifier(
                projectId,
                ownerId,
                new InviteMemberRequest("  NewPerson@Kancrew.VN ", ProjectRole.MEMBER)
        );
        assertThat(emailRes.processedCount()).isEqualTo(1);

        ArgumentCaptor<ProjectInvitation> invCaptor = ArgumentCaptor.forClass(ProjectInvitation.class);
        verify(projectInvitationRepository).save(invCaptor.capture());
        ProjectInvitation saved = invCaptor.getValue();
        assertThat(saved.getTargetEmail()).isEqualTo("newperson@kancrew.vn");
        assertThat(saved.getTokenHash()).hasSize(64); // SHA-256 hex
        assertThat(saved.getStatus()).isEqualTo(InvitationStatus.PENDING);
        assertThat(saved.getExpiresAt()).isAfter(Instant.now().plus(6, ChronoUnit.DAYS));

        // Unknown @username returns exact same uniform response shape without 404 (Anti-Enumeration)
        when(userRepository.findByUsername("ghost.user")).thenReturn(Optional.empty());
        InvitationDispatchResponse ghostRes = invitationService.inviteByIdentifier(
                projectId,
                ownerId,
                new InviteMemberRequest("@ghost.user", ProjectRole.VIEWER)
        );
        assertThat(ghostRes.message()).isEqualTo(emailRes.message());
        assertThat(ghostRes.processedCount()).isEqualTo(1);
        verify(projectInvitationRepository, times(1)).save(any());
    }

    @Test
    void inviteCrewPresetInvitesAllContactsInGroup() {
        UUID projectId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();

        when(projectAccessGuard.requireOwner(projectId)).thenReturn(member(projectId, ownerId, ProjectRole.OWNER));

        UserContact c1 = new UserContact();
        c1.setOwnerUserId(ownerId);
        c1.setEmail("anh.nm@kancrew.vn");
        c1.setUsername("minhanh");
        c1.setDefaultRole(ProjectRole.MEMBER);
        c1.setGroupName("Core Dev Crew");

        UserContact c2 = new UserContact();
        c2.setOwnerUserId(ownerId);
        c2.setEmail("ha.pt@kancrew.vn");
        c2.setUsername("thuha");
        c2.setDefaultRole(ProjectRole.VIEWER);
        c2.setGroupName("Core Dev Crew");

        when(userContactRepository.findByOwnerUserIdAndGroupNameIgnoreCase(ownerId, "Core Dev Crew"))
                .thenReturn(List.of(c1, c2));
        when(userRepository.findByUsername("minhanh"))
                .thenReturn(Optional.of(user(UUID.randomUUID(), "minhanh", "anh.nm@kancrew.vn")));
        when(userRepository.findByUsername("thuha"))
                .thenReturn(Optional.of(user(UUID.randomUUID(), "thuha", "ha.pt@kancrew.vn")));
        when(projectInvitationRepository.existsByProjectIdAndTargetEmailIgnoreCaseAndStatusAndExpiresAtAfter(
                eq(projectId), any(), eq(InvitationStatus.PENDING), any()))
                .thenReturn(false);

        InvitationDispatchResponse res = invitationService.inviteCrewPreset(
                projectId,
                ownerId,
                new CrewPresetInviteRequest("Core Dev Crew")
        );
        assertThat(res.processedCount()).isEqualTo(2);
        verify(projectInvitationRepository, times(2)).save(any(ProjectInvitation.class));

        when(userContactRepository.findByOwnerUserIdAndGroupNameIgnoreCase(ownerId, "Unknown Group"))
                .thenReturn(List.of());
        assertThatThrownBy(() -> invitationService.inviteCrewPreset(
                projectId, ownerId, new CrewPresetInviteRequest("Unknown Group")
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("CREW_PRESET_EMPTY"));
    }

    @Test
    void acceptByTokenAddsProjectMemberAndRejectsWrongRecipientOrExpiredToken() {
        UUID projectId = UUID.randomUUID();
        UUID inviterId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();
        UUID strangerId = UUID.randomUUID();

        User recipient = user(recipientId, "minhanh", "anh.nm@kancrew.vn");
        User stranger = user(strangerId, "stranger", "stranger@kancrew.vn");
        User inviter = user(inviterId, "dinhthanh", "thanh.dd@kancrew.vn");

        Project project = new Project();
        project.setId(projectId);
        project.setName("Kancrew Release");

        String rawToken = "secret-invite-token-123";
        ProjectInvitation invite = new ProjectInvitation();
        invite.setId(UUID.randomUUID());
        invite.setProjectId(projectId);
        invite.setInvitedBy(inviterId);
        invite.setTargetEmail("anh.nm@kancrew.vn");
        invite.setTargetUsername("minhanh");
        invite.setRole(ProjectRole.MEMBER);
        invite.setTokenHash(TokenHashUtil.sha256Hex(rawToken));
        invite.setStatus(InvitationStatus.PENDING);
        invite.setExpiresAt(Instant.now().plus(2, ChronoUnit.DAYS));

        when(projectInvitationRepository.findByTokenHash(TokenHashUtil.sha256Hex(rawToken)))
                .thenReturn(Optional.of(invite));
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(userRepository.findById(inviterId)).thenReturn(Optional.of(inviter));

        InvitationPreviewResponse preview = invitationService.previewByToken(rawToken);
        assertThat(preview.projectName()).isEqualTo("Kancrew Release");
        assertThat(preview.invitedByUsername()).isEqualTo("dinhthanh");

        when(userRepository.findById(strangerId)).thenReturn(Optional.of(stranger));
        assertThatThrownBy(() -> invitationService.acceptByToken(strangerId, rawToken))
                .isInstanceOf(ForbiddenException.class)
                .satisfies(ex -> assertThat(((ForbiddenException) ex).getCode()).isEqualTo("INVITATION_TARGET_MISMATCH"));

        when(userRepository.findById(recipientId)).thenReturn(Optional.of(recipient));
        when(projectMemberRepository.existsByProjectIdAndUserId(projectId, recipientId)).thenReturn(false);

        invitationService.acceptByToken(recipientId, rawToken);

        assertThat(invite.getStatus()).isEqualTo(InvitationStatus.ACCEPTED);
        verify(projectMemberRepository).save(any(ProjectMember.class));
        verify(securityAuditService).record(eq(recipientId), eq("PROJECT_INVITATION_ACCEPTED"), eq("PROJECT_INVITATION"), eq(invite.getId().toString()), any(), any());

        // Expired token transitions PENDING -> EXPIRED and throws 400
        String expiredRaw = "expired-token";
        ProjectInvitation expired = new ProjectInvitation();
        expired.setId(UUID.randomUUID());
        expired.setProjectId(projectId);
        expired.setTargetEmail("anh.nm@kancrew.vn");
        expired.setTokenHash(TokenHashUtil.sha256Hex(expiredRaw));
        expired.setStatus(InvitationStatus.PENDING);
        expired.setExpiresAt(Instant.now().minusSeconds(60));
        when(projectInvitationRepository.findByTokenHash(TokenHashUtil.sha256Hex(expiredRaw)))
                .thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> invitationService.acceptByToken(recipientId, expiredRaw))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("INVITATION_EXPIRED"));
        assertThat(expired.getStatus()).isEqualTo(InvitationStatus.EXPIRED);
    }

    @Test
    void memberServiceDelegatesRoleChangeAndRemovalToLastOwnerGuard() {
        UUID projectId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();

        ProjectMember target = member(projectId, memberId, ProjectRole.MEMBER);
        User memberUser = user(memberId, "hoangnam", "nam.lh@kancrew.vn");

        when(projectAccessGuard.requireOwner(projectId)).thenReturn(member(projectId, ownerId, ProjectRole.OWNER));
        when(lastOwnerGuard.assertCanChangeRole(projectId, memberId, ProjectRole.OWNER)).thenReturn(target);
        when(projectMemberRepository.save(target)).thenReturn(target);
        when(userRepository.findById(memberId)).thenReturn(Optional.of(memberUser));

        ProjectMemberResponse updated = memberService.updateMemberRole(
                projectId, ownerId, memberId, new UpdateMemberRoleRequest(ProjectRole.OWNER)
        );
        assertThat(updated.role()).isEqualTo(ProjectRole.OWNER);
        assertThat(updated.username()).isEqualTo("hoangnam");

        // Self-leave checks membership + LastOwnerGuard(isSelfLeave=true), not requireOwner
        when(projectAccessGuard.requireMembership(projectId)).thenReturn(target);
        when(lastOwnerGuard.assertCanRemoveMember(projectId, memberId, true)).thenReturn(target);

        memberService.removeMember(projectId, memberId, memberId);
        verify(projectMemberRepository).delete(target);
        verify(projectAccessGuard, never()).requireOwner(eq(memberId));
    }

    private ProjectMember member(UUID projectId, UUID userId, ProjectRole role) {
        ProjectMember pm = new ProjectMember();
        pm.setId(UUID.randomUUID());
        pm.setProjectId(projectId);
        pm.setUserId(userId);
        pm.setRole(role);
        return pm;
    }

    private User user(UUID id, String username, String email) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setEmail(email);
        u.setFullName(username);
        u.setSystemRole(SystemRole.STANDARD_USER);
        u.setStatus(UserStatus.ACTIVE);
        return u;
    }
}
