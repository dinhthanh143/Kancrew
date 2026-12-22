package com.kancrew.contacts;

import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.common.GlobalExceptionHandler;
import com.kancrew.common.TraceIdFilter;
import com.kancrew.common.exception.ConflictException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.config.SecurityConfig;
import com.kancrew.contacts.dto.ContactResponse;
import com.kancrew.contacts.dto.RecentCollaboratorResponse;
import com.kancrew.project.ProjectRole;
import com.kancrew.security.JwtAuthFilter;
import com.kancrew.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ContactController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        GlobalExceptionHandler.class,
        TraceIdFilter.class
})
class ContactControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;

    @MockitoBean private ContactService contactService;

    @Test
    void requiresAuthenticationOnContactsEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/contacts"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/contacts/recent-collaborators"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void supportsContactCrudAndReturns400And409And404Properly() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID contactId = UUID.randomUUID();
        String token = bearerToken(userId, "dinhthanh");

        ContactResponse response = new ContactResponse(
                contactId, userId, "Minh Anh", "anh.nm@kancrew.vn",
                "minhanh", ProjectRole.MEMBER, "Core Dev Crew", Instant.now()
        );
        when(contactService.createContact(eq(userId), any())).thenReturn(response);
        when(contactService.listContacts(eq(userId), eq(null))).thenReturn(List.of(response));
        when(contactService.listRecentCollaborators(userId)).thenReturn(List.of(
                new RecentCollaboratorResponse(UUID.randomUUID(), "hoangnam", "Hoang Nam", "nam.lh@kancrew.vn", null, 2L)
        ));

        mockMvc.perform(post("/api/v1/contacts")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"aliasName": "Minh Anh", "email": "anh.nm@kancrew.vn", "username": "@minhanh", "groupName": "Core Dev Crew"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.username").value("minhanh"));

        mockMvc.perform(post("/api/v1/contacts")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"aliasName": "", "email": ""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/v1/contacts").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].groupName").value("Core Dev Crew"));

        mockMvc.perform(get("/api/v1/contacts/recent-collaborators").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].sharedProjectCount").value(2));

        when(contactService.createContact(eq(userId), any()))
                .thenThrow(new ConflictException("CONTACT_ALREADY_EXISTS", "Already exists"));
        mockMvc.perform(post("/api/v1/contacts")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"aliasName": "Dup", "email": "dup@kancrew.vn"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONTACT_ALREADY_EXISTS"));

        UUID foreignId = UUID.randomUUID();
        doThrow(new ResourceNotFoundException("CONTACT_NOT_FOUND", "Not found"))
                .when(contactService).deleteContact(userId, foreignId);
        mockMvc.perform(delete("/api/v1/contacts/{contactId}", foreignId)
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("CONTACT_NOT_FOUND"));
    }

    private String bearerToken(UUID userId, String username) {
        User u = new User();
        u.setId(userId);
        u.setUsername(username);
        u.setSystemRole(SystemRole.STANDARD_USER);
        return "Bearer " + jwtService.issueAccessToken(u);
    }
}
