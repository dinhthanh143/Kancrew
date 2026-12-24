package com.kancrew.project;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.auth.UserStatus;
import com.kancrew.auth.validation.AuthValidationRules;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ForbiddenException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.contacts.UserContact;
import com.kancrew.contacts.UserContactRepository;
import com.kancrew.notifications.email.EmailService;
import com.kancrew.project.dto.CrewPresetInviteRequest;
import com.kancrew.project.dto.InvitationDispatchResponse;
import com.kancrew.project.dto.InvitationPreviewResponse;
import com.kancrew.project.dto.InviteMemberRequest;
import com.kancrew.project.dto.ProjectInvitationSummaryResponse;
import com.kancrew.security.ProjectAccessGuard;
import com.kancrew.security.TokenHashUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ProjectInvitationService {

    private static final Duration INVITATION_TTL = Duration.ofDays(7);
    private static final String UNIFORM_INVITE_MESSAGE =
            "Lời mời đã được ghi nhận và sẽ được gửi nếu tài khoản hoặc email hợp lệ.";

    private final ProjectInvitationRepository projectInvitationRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;
    private final UserContactRepository userContactRepository;
    private final ProjectAccessGuard projectAccessGuard;
    private final SecurityAuditService securityAuditService;
    @Nullable
    private final EmailService emailService;

    public ProjectInvitationService(
            ProjectInvitationRepository projectInvitationRepository,
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository,
            UserContactRepository userContactRepository,
            ProjectAccessGuard projectAccessGuard,
            SecurityAuditService securityAuditService
    ) {
        this(
                projectInvitationRepository,
                projectRepository,
                projectMemberRepository,
                userRepository,
                userContactRepository,
                projectAccessGuard,
                securityAuditService,
                null
        );
    }

    @Autowired
    public ProjectInvitationService(
            ProjectInvitationRepository projectInvitationRepository,
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository,
            UserContactRepository userContactRepository,
            ProjectAccessGuard projectAccessGuard,
            SecurityAuditService securityAuditService,
            @Nullable EmailService emailService
    ) {
        this.projectInvitationRepository = projectInvitationRepository;
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
        this.userContactRepository = userContactRepository;
        this.projectAccessGuard = projectAccessGuard;
        this.securityAuditService = securityAuditService;
        this.emailService = emailService;
    }

    @Transactional
    public InvitationDispatchResponse inviteByIdentifier(
            UUID projectId,
            UUID actorUserId,
            InviteMemberRequest request
    ) {
        projectAccessGuard.requireOwner(projectId);
        String trimmed = request.identifier().trim();
        dispatchSingleInvite(projectId, actorUserId, trimmed, request.role());
        return new InvitationDispatchResponse(1, UNIFORM_INVITE_MESSAGE);
    }

    @Transactional
    public InvitationDispatchResponse inviteCrewPreset(
            UUID projectId,
            UUID actorUserId,
            CrewPresetInviteRequest request
    ) {
        projectAccessGuard.requireOwner(projectId);
        String groupName = request.groupName().trim();
        List<UserContact> contacts = userContactRepository.findByOwnerUserIdAndGroupNameIgnoreCase(actorUserId, groupName);
        if (contacts.isEmpty()) {
            throw new BadRequestException("CREW_PRESET_EMPTY", "No contacts found in crew preset: " + groupName);
        }

        for (UserContact contact : contacts) {
            String targetIdentifier = (contact.getUsername() != null && !contact.getUsername().isBlank())
                    ? "@" + contact.getUsername().trim()
                    : contact.getEmail();
            ProjectRole role = contact.getDefaultRole() != null ? contact.getDefaultRole() : ProjectRole.MEMBER;
            dispatchSingleInvite(projectId, actorUserId, targetIdentifier, role);
        }
        return new InvitationDispatchResponse(contacts.size(), UNIFORM_INVITE_MESSAGE);
    }

    @Transactional
    public List<ProjectInvitationSummaryResponse> listProjectInvitations(UUID projectId) {
        projectAccessGuard.requireOwner(projectId);
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("PROJECT_NOT_FOUND", "Project not found"));
        List<ProjectInvitation> invitations = projectInvitationRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        Instant now = Instant.now();
        for (ProjectInvitation invite : invitations) {
            expireIfPastDeadline(invite, now);
        }

        Set<UUID> inviterIds = invitations.stream().map(ProjectInvitation::getInvitedBy).collect(Collectors.toSet());
        Map<UUID, String> usernames = userRepository.findAllById(inviterIds).stream()
                .collect(Collectors.toMap(User::getId, User::getUsername));

        return invitations.stream()
                .map(invite -> toSummary(invite, project.getName(), usernames.getOrDefault(invite.getInvitedBy(), "unknown")))
                .toList();
    }

    @Transactional
    public void revokeInvitation(UUID projectId, UUID actorUserId, UUID invitationId) {
        projectAccessGuard.requireOwner(projectId);
        ProjectInvitation invite = projectInvitationRepository.findById(invitationId)
                .filter(inv -> projectId.equals(inv.getProjectId()))
                .orElseThrow(() -> new ResourceNotFoundException("INVITATION_NOT_FOUND", "Invitation not found"));

        if (invite.getStatus() == InvitationStatus.PENDING) {
            invite.setStatus(InvitationStatus.REVOKED);
            projectInvitationRepository.save(invite);
            securityAuditService.record(
                    actorUserId,
                    "PROJECT_INVITATION_REVOKED",
                    "PROJECT_INVITATION",
                    invitationId.toString(),
                    Map.of("projectId", projectId.toString()),
                    null
            );
        }
    }

    @Transactional(readOnly = true)
    public List<ProjectInvitationSummaryResponse> listMyPendingInvitations(UUID currentUserId) {
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));
        List<ProjectInvitation> pending = projectInvitationRepository.findActivePendingForRecipient(
                currentUser.getEmail(),
                currentUser.getUsername(),
                Instant.now()
        );
        if (pending.isEmpty()) {
            return List.of();
        }

        Set<UUID> projectIds = pending.stream().map(ProjectInvitation::getProjectId).collect(Collectors.toSet());
        Map<UUID, Project> projects = projectRepository.findAllById(projectIds).stream()
                .collect(Collectors.toMap(Project::getId, Function.identity()));
        Set<UUID> inviterIds = pending.stream().map(ProjectInvitation::getInvitedBy).collect(Collectors.toSet());
        Map<UUID, User> inviters = userRepository.findAllById(inviterIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        return pending.stream()
                .map(inv -> toSummary(
                        inv,
                        projects.containsKey(inv.getProjectId()) ? projects.get(inv.getProjectId()).getName() : "Kancrew Project",
                        inviters.containsKey(inv.getInvitedBy()) ? inviters.get(inv.getInvitedBy()).getUsername() : "unknown"
                ))
                .toList();
    }

    @Transactional(noRollbackFor = BadRequestException.class)
    public InvitationPreviewResponse previewByToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new BadRequestException("INVALID_INVITATION_TOKEN", "Invalid invitation token");
        }
        String tokenHash = TokenHashUtil.sha256Hex(rawToken.trim());
        ProjectInvitation invite = projectInvitationRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BadRequestException("INVALID_INVITATION_TOKEN", "Invalid or expired invitation token"));

        Instant now = Instant.now();
        if (expireIfPastDeadline(invite, now) || invite.getStatus() == InvitationStatus.EXPIRED) {
            throw new BadRequestException("INVITATION_EXPIRED", "Invitation has expired");
        }
        if (invite.getStatus() != InvitationStatus.PENDING) {
            throw new BadRequestException("INVALID_INVITATION_TOKEN", "Invitation is no longer active");
        }

        String projectName = projectRepository.findById(invite.getProjectId())
                .map(Project::getName)
                .orElse("Kancrew Project");
        String inviterUsername = userRepository.findById(invite.getInvitedBy())
                .map(User::getUsername)
                .orElse("unknown");

        return new InvitationPreviewResponse(
                invite.getId(),
                invite.getProjectId(),
                projectName,
                inviterUsername,
                invite.getTargetEmail(),
                invite.getTargetUsername(),
                invite.getRole(),
                invite.getStatus(),
                invite.getExpiresAt()
        );
    }

    @Transactional(noRollbackFor = BadRequestException.class)
    public void acceptByToken(UUID currentUserId, String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new BadRequestException("INVALID_INVITATION_TOKEN", "Invalid invitation token");
        }
        String tokenHash = TokenHashUtil.sha256Hex(rawToken.trim());
        ProjectInvitation invite = projectInvitationRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BadRequestException("INVALID_INVITATION_TOKEN", "Invalid or expired invitation token"));
        acceptInvitationEntity(currentUserId, invite);
    }

    @Transactional(noRollbackFor = BadRequestException.class)
    public void acceptById(UUID currentUserId, UUID invitationId) {
        ProjectInvitation invite = projectInvitationRepository.findById(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("INVITATION_NOT_FOUND", "Invitation not found"));
        acceptInvitationEntity(currentUserId, invite);
    }

    private void dispatchSingleInvite(UUID projectId, UUID actorUserId, String rawIdentifier, ProjectRole role) {
        boolean isEmailInput = rawIdentifier.contains("@") && !rawIdentifier.startsWith("@");
        if (isEmailInput) {
            String normalizedEmail = AuthValidationRules.normalizeEmail(rawIdentifier);
            if (!AuthValidationRules.isValidEmail(normalizedEmail)) {
                throw new BadRequestException("INVALID_INVITE_IDENTIFIER", "Invalid email format");
            }
            Optional<User> userOpt = userRepository.findByEmail(normalizedEmail);
            if (userOpt.isPresent()) {
                User target = userOpt.get();
                if (target.getStatus() == UserStatus.SUSPENDED) {
                    return;
                }
                createInviteIfNeeded(projectId, actorUserId, target.getEmail(), target.getUsername(), target.getId(), role);
            } else {
                // External email invite: still issue 7-day hashed invitation without disclosing user existence
                createInviteIfNeeded(projectId, actorUserId, normalizedEmail, null, null, role);
            }
            return;
        }

        String normalizedUsername = AuthValidationRules.normalizeUsername(rawIdentifier);
        if (!AuthValidationRules.isValidUsernameFormat(normalizedUsername)) {
            throw new BadRequestException("INVALID_INVITE_IDENTIFIER", "Invalid @username format");
        }
        Optional<User> userOpt = userRepository.findByUsername(normalizedUsername);
        if (userOpt.isEmpty() || userOpt.get().getStatus() == UserStatus.SUSPENDED) {
            // Anti-enumeration: silently ignore unknown or suspended @username so response remains uniform
            return;
        }
        User target = userOpt.get();
        createInviteIfNeeded(projectId, actorUserId, target.getEmail(), target.getUsername(), target.getId(), role);
    }

    private void createInviteIfNeeded(
            UUID projectId,
            UUID actorUserId,
            String targetEmail,
            String targetUsername,
            UUID knownTargetUserId,
            ProjectRole role
    ) {
        if (knownTargetUserId != null && projectMemberRepository.existsByProjectIdAndUserId(projectId, knownTargetUserId)) {
            return;
        }
        Instant now = Instant.now();
        if (projectInvitationRepository.existsByProjectIdAndTargetEmailIgnoreCaseAndStatusAndExpiresAtAfter(
                projectId, targetEmail, InvitationStatus.PENDING, now)) {
            return;
        }

        String rawToken = TokenHashUtil.generateOpaqueToken();
        ProjectInvitation invitation = new ProjectInvitation();
        invitation.setProjectId(projectId);
        invitation.setInvitedBy(actorUserId);
        invitation.setTargetEmail(targetEmail);
        invitation.setTargetUsername(targetUsername);
        invitation.setRole(role);
        invitation.setTokenHash(TokenHashUtil.sha256Hex(rawToken));
        invitation.setStatus(InvitationStatus.PENDING);
        invitation.setExpiresAt(now.plus(INVITATION_TTL));
        projectInvitationRepository.save(invitation);

        securityAuditService.record(
                actorUserId,
                "PROJECT_INVITATION_CREATED",
                "PROJECT_INVITATION",
                invitation.getId() != null ? invitation.getId().toString() : projectId.toString(),
                Map.of("projectId", projectId.toString(), "role", role.name()),
                null
        );

        if (emailService != null) {
            String projectName = projectRepository.findById(projectId)
                    .map(Project::getName)
                    .orElse("Kancrew Project");
            String inviterUsername = userRepository.findById(actorUserId)
                    .map(User::getUsername)
                    .orElse("kancrew");
            emailService.sendProjectInviteEmail(targetEmail, projectName, inviterUsername, role, rawToken);
        }
    }

    private void acceptInvitationEntity(UUID currentUserId, ProjectInvitation invite) {
        Instant now = Instant.now();
        if (expireIfPastDeadline(invite, now) || invite.getStatus() == InvitationStatus.EXPIRED) {
            throw new BadRequestException("INVITATION_EXPIRED", "Invitation has expired");
        }
        if (invite.getStatus() != InvitationStatus.PENDING) {
            throw new BadRequestException("INVALID_INVITATION_TOKEN", "Invitation is no longer active");
        }

        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));

        boolean emailMatches = invite.getTargetEmail() != null
                && invite.getTargetEmail().equalsIgnoreCase(currentUser.getEmail());
        boolean usernameMatches = invite.getTargetUsername() != null
                && invite.getTargetUsername().equalsIgnoreCase(currentUser.getUsername());
        if (!emailMatches && !usernameMatches) {
            throw new ForbiddenException("INVITATION_TARGET_MISMATCH", "This invitation belongs to another account");
        }

        if (!projectMemberRepository.existsByProjectIdAndUserId(invite.getProjectId(), currentUserId)) {
            ProjectMember member = new ProjectMember();
            member.setProjectId(invite.getProjectId());
            member.setUserId(currentUserId);
            member.setRole(invite.getRole());
            projectMemberRepository.save(member);
        }

        invite.setStatus(InvitationStatus.ACCEPTED);
        projectInvitationRepository.save(invite);

        securityAuditService.record(
                currentUserId,
                "PROJECT_INVITATION_ACCEPTED",
                "PROJECT_INVITATION",
                invite.getId() != null ? invite.getId().toString() : invite.getProjectId().toString(),
                Map.of("projectId", invite.getProjectId().toString(), "role", invite.getRole().name()),
                null
        );
    }

    private boolean expireIfPastDeadline(ProjectInvitation invite, Instant now) {
        if (invite.getStatus() == InvitationStatus.PENDING && !invite.getExpiresAt().isAfter(now)) {
            invite.setStatus(InvitationStatus.EXPIRED);
            projectInvitationRepository.save(invite);
            return true;
        }
        return false;
    }

    private ProjectInvitationSummaryResponse toSummary(
            ProjectInvitation invite,
            String projectName,
            String invitedByUsername
    ) {
        return new ProjectInvitationSummaryResponse(
                invite.getId(),
                invite.getProjectId(),
                projectName,
                invitedByUsername,
                invite.getTargetEmail(),
                invite.getTargetUsername(),
                invite.getRole(),
                invite.getStatus(),
                invite.getExpiresAt(),
                invite.getCreatedAt()
        );
    }
}
