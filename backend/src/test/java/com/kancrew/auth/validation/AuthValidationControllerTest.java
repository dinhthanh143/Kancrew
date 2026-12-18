package com.kancrew.auth.validation;

import com.kancrew.common.GlobalExceptionHandler;
import com.kancrew.common.TraceIdFilter;
import com.kancrew.config.JwtProperties;
import com.kancrew.config.SecurityConfig;
import com.kancrew.security.JwtAuthFilter;
import com.kancrew.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasItem;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AuthValidationController.class)
@Import({
        GlobalExceptionHandler.class,
        TraceIdFilter.class,
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class
})
class AuthValidationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthValidationService authValidationService;

    @Test
    void checkUsernameEndpointIsPermittedAndReturnsAvailability() throws Exception {
        when(authValidationService.checkUsernameAvailability("minh.anh"))
                .thenReturn(new UsernameAvailabilityResponse("minh.anh", true, null));

        mockMvc.perform(get("/api/v1/auth/check-username").param("username", "minh.anh"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.username").value("minh.anh"))
                .andExpect(jsonPath("$.data.available").value(true));
    }

    @Test
    void validateRegistrationPayloadRejectsReservedUsernameWeakPasswordAndBadEmail() throws Exception {
        mockMvc.perform(post("/api/v1/auth/validate-registration")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "support_01",
                                  "fullName": "A",
                                  "email": "not-an-email",
                                  "password": "weak"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.fieldErrors[*].field", hasItem("username")))
                .andExpect(jsonPath("$.error.fieldErrors[*].field", hasItem("email")))
                .andExpect(jsonPath("$.error.fieldErrors[*].field", hasItem("password")))
                .andExpect(jsonPath("$.error.fieldErrors[*].field", hasItem("fullName")));
    }

    @Test
    void validateRegistrationPayloadAcceptsValidRequest() throws Exception {
        mockMvc.perform(post("/api/v1/auth/validate-registration")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "dinhthanh.dev",
                                  "fullName": "Đinh Đình Thành",
                                  "email": "Thanh.DD@kancrew.vn",
                                  "password": "Password123!"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.available").value(true));
    }
}
