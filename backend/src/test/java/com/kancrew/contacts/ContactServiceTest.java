package com.kancrew.contacts;

import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.auth.UserStatus;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ConflictException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.contacts.dto.ContactResponse;
import com.kancrew.contacts.dto.CreateContactRequest;
import com.kancrew.contacts.dto.RecentCollaboratorResponse;
import com.kancrew.contacts.dto.UpdateContactRequest;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRole;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContactServiceTest {

    @Mock private UserContactRepository userContactRepository;
    @Mock private ProjectMemberRepository projectMemberRepository;
    @Mock private UserRepository userRepository;

    private ContactService contactService;

    @BeforeEach
    void setUp() {
        contactService = new ContactService(userContactRepository, projectMemberRepository, userRepository);
    }

    @Test
    void createContactNormalizesEmailAndUsernameAndDefaultsRoleToMember() {
        UUID ownerId = UUID.randomUUID();
        when(userContactRepository.existsByOwnerUserIdAndEmailIgnoreCase(ownerId, "anh.nm@kancrew.vn"))
                .thenReturn(false);
        when(userContactRepository.save(any(UserContact.class))).thenAnswer(inv -> {
            UserContact c = inv.getArgument(0);
            c.setId(UUID.randomUUID());
            return c;
        });

        ContactResponse created = contactService.createContact(
                ownerId,
                new CreateContactRequest("  Minh Anh (FE) ", "  ANH.NM@Kancrew.VN ", " @MinhAnh ", null, " Core Dev Crew ")
        );

        assertThat(created.aliasName()).isEqualTo("Minh Anh (FE)");
        assertThat(created.email()).isEqualTo("anh.nm@kancrew.vn");
        assertThat(created.username()).isEqualTo("minhanh");
        assertThat(created.defaultRole()).isEqualTo(ProjectRole.MEMBER);
        assertThat(created.groupName()).isEqualTo("Core Dev Crew");

        ArgumentCaptor<UserContact> captor = ArgumentCaptor.forClass(UserContact.class);
        verify(userContactRepository).save(captor.capture());
        assertThat(captor.getValue().getOwnerUserId()).isEqualTo(ownerId);
    }

    @Test
    void createContactRejectsDuplicateEmailAndInvalidSyntax() {
        UUID ownerId = UUID.randomUUID();
        when(userContactRepository.existsByOwnerUserIdAndEmailIgnoreCase(ownerId, "dup@kancrew.vn"))
                .thenReturn(true);

        assertThatThrownBy(() -> contactService.createContact(
                ownerId,
                new CreateContactRequest("Dup", "dup@kancrew.vn", null, ProjectRole.MEMBER, null)
        ))
                .isInstanceOf(ConflictException.class)
                .satisfies(ex -> assertThat(((ConflictException) ex).getCode()).isEqualTo("CONTACT_ALREADY_EXISTS"));

        assertThatThrownBy(() -> contactService.createContact(
                ownerId,
                new CreateContactRequest("Bad Email", "not-an-email", null, ProjectRole.MEMBER, null)
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("INVALID_EMAIL"));

        assertThatThrownBy(() -> contactService.createContact(
                ownerId,
                new CreateContactRequest("Bad Username", "ok@kancrew.vn", "@a!", ProjectRole.MEMBER, null)
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("INVALID_USERNAME"));
    }

    @Test
    void updateAndDeleteEnforceStrictOwnerScopeAgainstIdor() {
        UUID ownerId = UUID.randomUUID();
        UUID strangerContactId = UUID.randomUUID();
        UUID ownContactId = UUID.randomUUID();

        when(userContactRepository.findByIdAndOwnerUserId(strangerContactId, ownerId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> contactService.updateContact(
                ownerId,
                strangerContactId,
                new UpdateContactRequest("Hijack", null, null, null, null)
        ))
                .isInstanceOf(ResourceNotFoundException.class);

        assertThatThrownBy(() -> contactService.deleteContact(ownerId, strangerContactId))
                .isInstanceOf(ResourceNotFoundException.class);

        UserContact own = new UserContact();
        own.setId(ownContactId);
        own.setOwnerUserId(ownerId);
        own.setAliasName("Old");
        own.setEmail("old@kancrew.vn");
        own.setDefaultRole(ProjectRole.MEMBER);

        when(userContactRepository.findByIdAndOwnerUserId(ownContactId, ownerId)).thenReturn(Optional.of(own));
        when(userContactRepository.save(own)).thenReturn(own);

        ContactResponse updated = contactService.updateContact(
                ownerId,
                ownContactId,
                new UpdateContactRequest("New Alias", null, "@hoangnam", ProjectRole.VIEWER, "QA")
        );
        assertThat(updated.aliasName()).isEqualTo("New Alias");
        assertThat(updated.username()).isEqualTo("hoangnam");
        assertThat(updated.defaultRole()).isEqualTo(ProjectRole.VIEWER);
        assertThat(updated.groupName()).isEqualTo("QA");

        contactService.deleteContact(ownerId, ownContactId);
        verify(userContactRepository).delete(own);
    }

    @Test
    void recentCollaboratorsReturnsOnlyActiveUsersFromSharedProjectsOrderedByCount() {
        UUID meId = UUID.randomUUID();
        UUID col1Id = UUID.randomUUID();
        UUID col2Id = UUID.randomUUID();
        UUID suspendedId = UUID.randomUUID();

        List<Object[]> rows = List.of(
                new Object[]{col1Id, 3L},
                new Object[]{col2Id, 1L},
                new Object[]{suspendedId, 2L}
        );
        when(projectMemberRepository.findRecentCollaboratorCounts(meId)).thenReturn(rows);

        User u1 = user(col1Id, "minhanh", "anh.nm@kancrew.vn", UserStatus.ACTIVE);
        User u2 = user(col2Id, "thuha", "ha.pt@kancrew.vn", UserStatus.ACTIVE);
        User suspended = user(suspendedId, "locked", "locked@kancrew.vn", UserStatus.SUSPENDED);
        when(userRepository.findAllById(List.of(col1Id, col2Id, suspendedId)))
                .thenReturn(List.of(u1, u2, suspended));

        List<RecentCollaboratorResponse> collaborators = contactService.listRecentCollaborators(meId);

        assertThat(collaborators).hasSize(2);
        assertThat(collaborators.get(0).username()).isEqualTo("minhanh");
        assertThat(collaborators.get(0).sharedProjectCount()).isEqualTo(3L);
        assertThat(collaborators.get(1).username()).isEqualTo("thuha");
        assertThat(collaborators.get(1).sharedProjectCount()).isEqualTo(1L);
    }

    private User user(UUID id, String username, String email, UserStatus status) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setEmail(email);
        u.setFullName(username);
        u.setSystemRole(SystemRole.STANDARD_USER);
        u.setStatus(status);
        return u;
    }
}
