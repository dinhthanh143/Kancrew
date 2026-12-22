package com.kancrew.contacts;

import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.auth.UserStatus;
import com.kancrew.auth.validation.AuthValidationRules;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ConflictException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.contacts.dto.ContactResponse;
import com.kancrew.contacts.dto.CreateContactRequest;
import com.kancrew.contacts.dto.RecentCollaboratorResponse;
import com.kancrew.contacts.dto.UpdateContactRequest;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRole;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ContactService {

    private final UserContactRepository userContactRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;

    public ContactService(
            UserContactRepository userContactRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository
    ) {
        this.userContactRepository = userContactRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<ContactResponse> listContacts(UUID ownerUserId, String groupNameFilter) {
        List<UserContact> contacts;
        if (groupNameFilter != null && !groupNameFilter.isBlank()) {
            contacts = userContactRepository.findByOwnerUserIdAndGroupNameIgnoreCase(ownerUserId, groupNameFilter.trim());
        } else {
            contacts = userContactRepository.findByOwnerUserIdOrderByGroupNameAscAliasNameAsc(ownerUserId);
        }
        return contacts.stream().map(ContactResponse::from).toList();
    }

    @Transactional
    public ContactResponse createContact(UUID ownerUserId, CreateContactRequest request) {
        String aliasName = request.aliasName().trim();
        if (aliasName.isEmpty()) {
            throw new BadRequestException("INVALID_ALIAS_NAME", "Alias name must not be blank");
        }
        String normalizedEmail = normalizeAndValidateEmail(request.email());
        if (userContactRepository.existsByOwnerUserIdAndEmailIgnoreCase(ownerUserId, normalizedEmail)) {
            throw new ConflictException("CONTACT_ALREADY_EXISTS", "A contact with this email already exists");
        }

        String normalizedUsername = normalizeAndValidateOptionalUsername(request.username());
        String groupName = normalizeOptionalText(request.groupName());
        ProjectRole defaultRole = request.defaultRole() != null ? request.defaultRole() : ProjectRole.MEMBER;

        UserContact contact = new UserContact();
        contact.setOwnerUserId(ownerUserId);
        contact.setAliasName(aliasName);
        contact.setEmail(normalizedEmail);
        contact.setUsername(normalizedUsername);
        contact.setDefaultRole(defaultRole);
        contact.setGroupName(groupName);
        // Silent link only when user exists; response never leaks account existence
        userRepository.findByEmail(normalizedEmail)
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .ifPresent(u -> contact.setContactUserId(u.getId()));

        return ContactResponse.from(userContactRepository.save(contact));
    }

    @Transactional
    public ContactResponse updateContact(UUID ownerUserId, UUID contactId, UpdateContactRequest request) {
        UserContact contact = findOwnedContactOrThrow(ownerUserId, contactId);

        if (request.aliasName() != null) {
            String trimmedAlias = request.aliasName().trim();
            if (trimmedAlias.isEmpty()) {
                throw new BadRequestException("INVALID_ALIAS_NAME", "Alias name must not be blank");
            }
            contact.setAliasName(trimmedAlias);
        }
        if (request.email() != null) {
            String normalizedEmail = normalizeAndValidateEmail(request.email());
            if (!normalizedEmail.equalsIgnoreCase(contact.getEmail())
                    && userContactRepository.existsByOwnerUserIdAndEmailIgnoreCase(ownerUserId, normalizedEmail)) {
                throw new ConflictException("CONTACT_ALREADY_EXISTS", "A contact with this email already exists");
            }
            contact.setEmail(normalizedEmail);
            contact.setContactUserId(
                    userRepository.findByEmail(normalizedEmail)
                            .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                            .map(User::getId)
                            .orElse(null)
            );
        }
        if (request.username() != null) {
            contact.setUsername(normalizeAndValidateOptionalUsername(request.username()));
        }
        if (request.defaultRole() != null) {
            contact.setDefaultRole(request.defaultRole());
        }
        if (request.groupName() != null) {
            contact.setGroupName(normalizeOptionalText(request.groupName()));
        }

        return ContactResponse.from(userContactRepository.save(contact));
    }

    @Transactional
    public void deleteContact(UUID ownerUserId, UUID contactId) {
        UserContact contact = findOwnedContactOrThrow(ownerUserId, contactId);
        userContactRepository.delete(contact);
    }

    @Transactional(readOnly = true)
    public List<RecentCollaboratorResponse> listRecentCollaborators(UUID currentUserId) {
        List<Object[]> rows = projectMemberRepository.findRecentCollaboratorCounts(currentUserId);
        if (rows.isEmpty()) {
            return List.of();
        }

        Map<UUID, Long> sharedCountsByUserId = new LinkedHashMap<>();
        for (Object[] row : rows) {
            if (row != null && row.length >= 2 && row[0] instanceof UUID uid && row[1] instanceof Number count) {
                sharedCountsByUserId.put(uid, count.longValue());
            }
        }
        if (sharedCountsByUserId.isEmpty()) {
            return List.of();
        }

        List<UUID> collaboratorIds = new ArrayList<>(sharedCountsByUserId.keySet());
        Map<UUID, User> usersById = userRepository.findAllById(collaboratorIds).stream()
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .collect(Collectors.toMap(User::getId, Function.identity()));

        List<RecentCollaboratorResponse> result = new ArrayList<>();
        for (Map.Entry<UUID, Long> entry : sharedCountsByUserId.entrySet()) {
            User user = usersById.get(entry.getKey());
            if (user != null) {
                result.add(new RecentCollaboratorResponse(
                        user.getId(),
                        user.getUsername(),
                        user.getFullName(),
                        user.getEmail(),
                        user.getAvatarUrl(),
                        entry.getValue()
                ));
            }
        }
        return result;
    }

    private UserContact findOwnedContactOrThrow(UUID ownerUserId, UUID contactId) {
        return userContactRepository.findByIdAndOwnerUserId(contactId, ownerUserId)
                .orElseThrow(() -> new ResourceNotFoundException("CONTACT_NOT_FOUND", "Contact not found"));
    }

    private String normalizeAndValidateEmail(String rawEmail) {
        String normalized = AuthValidationRules.normalizeEmail(rawEmail);
        if (!AuthValidationRules.isValidEmail(normalized)) {
            throw new BadRequestException("INVALID_EMAIL", "Invalid email format");
        }
        return normalized;
    }

    private String normalizeAndValidateOptionalUsername(String rawUsername) {
        if (rawUsername == null || rawUsername.isBlank()) {
            return null;
        }
        String normalized = AuthValidationRules.normalizeUsername(rawUsername);
        if (!AuthValidationRules.isValidUsernameFormat(normalized)) {
            throw new BadRequestException("INVALID_USERNAME", "Invalid username format");
        }
        return normalized;
    }

    private String normalizeOptionalText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
