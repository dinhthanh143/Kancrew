package com.kancrew.contacts;

import com.kancrew.common.ApiResponse;
import com.kancrew.contacts.dto.ContactResponse;
import com.kancrew.contacts.dto.CreateContactRequest;
import com.kancrew.contacts.dto.RecentCollaboratorResponse;
import com.kancrew.contacts.dto.UpdateContactRequest;
import com.kancrew.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/contacts")
public class ContactController {

    private final ContactService contactService;

    public ContactController(ContactService contactService) {
        this.contactService = contactService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ContactResponse>>> listContacts(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam(required = false) String groupName
    ) {
        return ResponseEntity.ok(ApiResponse.ok(contactService.listContacts(principal.userId(), groupName)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ContactResponse>> createContact(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody CreateContactRequest request
    ) {
        ContactResponse created = contactService.createContact(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
    }

    @PatchMapping("/{contactId}")
    public ResponseEntity<ApiResponse<ContactResponse>> updateContact(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID contactId,
            @Valid @RequestBody UpdateContactRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(contactService.updateContact(principal.userId(), contactId, request)));
    }

    @DeleteMapping("/{contactId}")
    public ResponseEntity<ApiResponse<Void>> deleteContact(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID contactId
    ) {
        contactService.deleteContact(principal.userId(), contactId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @GetMapping("/recent-collaborators")
    public ResponseEntity<ApiResponse<List<RecentCollaboratorResponse>>> listRecentCollaborators(
            @AuthenticationPrincipal AuthenticatedUser principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(contactService.listRecentCollaborators(principal.userId())));
    }
}
