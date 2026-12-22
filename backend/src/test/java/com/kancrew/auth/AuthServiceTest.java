package com.kancrew.auth;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.auth.dto.AuthTokenResponse;
import com.kancrew.auth.dto.LoginRequest;
import com.kancrew.auth.dto.RegisterRequest;
import com.kancrew.auth.dto.ResetPasswordRequest;
import com.kancrew.auth.dto.VerifyEmailRequest;
import com.kancrew.auth.validation.AuthValidationService;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.TooManyRequestsException;
import com.kancrew.common.exception.UnauthorizedException;
import com.kancrew.config.AuthRateLimitProperties;
import com.kancrew.config.JwtProperties;
import com.kancrew.project.InvitationStatus;
import com.kancrew.project.ProjectInvitation;
import com.kancrew.project.ProjectInvitationRepository;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRole;
import com.kancrew.security.TokenHashUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private AuthValidationService authValidationService;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock private EmailVerificationTokenRepository emailVerificationTokenRepository;
    @Mock private ProjectInvitationRepository projectInvitationRepository;
    @Mock private ProjectMemberRepository projectMemberRepository;
    @Mock private SecurityAuditService securityAuditService;

    private PasswordEncoder passwordEncoder;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(4); // Fast strength in unit test
        JwtProperties jwtProperties = new JwtProperties();
        jwtProperties.setAccessExpirationMs(900_000L);
        AuthRateLimitProperties rateLimitProperties = new AuthRateLimitProperties();
        rateLimitProperties.setMaxFailedLoginsBeforeLock(5);
        rateLimitProperties.setLockoutMinutes(15);
        authService = new AuthService(
                userRepository,
                authValidationService,
                refreshTokenService,
                passwordResetTokenRepository,
                emailVerificationTokenRepository,
                projectInvitationRepository,
                projectMemberRepository,
                passwordEncoder,
                jwtProperties,
                rateLimitProperties,
                securityAuditService
        );
    }

    @Test
    void registerCreatesNormalizedUserHashesPasswordAcceptsInviteAndIssuesTokens() {
        String inviteRaw = "invite-secret-token";
        UUID projectId = UUID.randomUUID();
        ProjectInvitation invite = new ProjectInvitation();
        invite.setId(UUID.randomUUID());
        invite.setProjectId(projectId);
        invite.setTargetEmail("thanh.dd@kancrew.vn");
        invite.setRole(ProjectRole.MEMBER);
        invite.setStatus(InvitationStatus.PENDING);
        invite.setExpiresAt(Instant.now().plusSeconds(3600));

        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });
        when(projectInvitationRepository.findByTokenHash(TokenHashUtil.sha256Hex(inviteRaw)))
                .thenReturn(Optional.of(invite));
        when(projectMemberRepository.existsByProjectIdAndUserId(eq(projectId), any(UUID.class)))
                .thenReturn(false);
        when(refreshTokenService.issueSessionTokens(any(User.class), eq("Chrome"), eq("127.0.0.1")))
                .thenReturn(new IssuedTokens("jwt-access", "raw-refresh", UUID.randomUUID(), UUID.randomUUID()));

        AuthSessionResult result = authService.register(
                new RegisterRequest("dinhthanh", "Đinh Đình Thành", "  THANH.DD@Kancrew.VN ", "Password123!", inviteRaw),
                "Chrome",
                "127.0.0.1"
        );

        assertThat(result.response().accessToken()).isEqualTo("jwt-access");
        assertThat(result.response().user().email()).isEqualTo("thanh.dd@kancrew.vn");
        assertThat(result.rawRefreshToken()).isEqualTo("raw-refresh");
        assertThat(invite.getStatus()).isEqualTo(InvitationStatus.ACCEPTED);

        verify(projectMemberRepository).save(any(ProjectMember.class));
        verify(emailVerificationTokenRepository).save(any(EmailVerificationToken.class));
    }

    @Test
    void loginSupportsEmailOrAtUsernameAndRejectsInvalidCredentialsUniformly() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername("dinhthanh");
        user.setEmail("thanh.dd@kancrew.vn");
        user.setPasswordHash(passwordEncoder.encode("Password123!"));
        user.setSystemRole(SystemRole.STANDARD_USER);
        user.setStatus(UserStatus.ACTIVE);

        when(userRepository.findByUsername("dinhthanh")).thenReturn(Optional.of(user));
        when(refreshTokenService.issueSessionTokens(eq(user), eq("Firefox"), eq("10.0.0.1")))
                .thenReturn(new IssuedTokens("jwt-1", "refresh-1", UUID.randomUUID(), UUID.randomUUID()));

        AuthSessionResult ok = authService.login(new LoginRequest("@DinhThanh", "Password123!"), "Firefox", "10.0.0.1");
        assertThat(ok.response().accessToken()).isEqualTo("jwt-1");

        // Wrong password vs unknown user both return exact same error code (anti-enumeration)
        assertThatThrownBy(() -> authService.login(new LoginRequest("@dinhthanh", "WrongPass1!"), "Firefox", "10.0.0.1"))
                .isInstanceOf(UnauthorizedException.class)
                .satisfies(ex -> assertThat(((UnauthorizedException) ex).getCode()).isEqualTo("INVALID_CREDENTIALS"));

        when(userRepository.findByEmail("nobody@kancrew.vn")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> authService.login(new LoginRequest("nobody@kancrew.vn", "Password123!"), "Firefox", "10.0.0.1"))
                .isInstanceOf(UnauthorizedException.class)
                .satisfies(ex -> assertThat(((UnauthorizedException) ex).getCode()).isEqualTo("INVALID_CREDENTIALS"));
    }

    @Test
    void forgotPasswordDoesNotRevealUnknownEmailAndStoresHashedTokenWhenFound() {
        when(userRepository.findByEmail("unknown@kancrew.vn")).thenReturn(Optional.empty());
        authService.requestPasswordReset("unknown@kancrew.vn", "127.0.0.1");
        verify(passwordResetTokenRepository, never()).save(any());

        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("thanh.dd@kancrew.vn");
        user.setStatus(UserStatus.ACTIVE);
        when(userRepository.findByEmail("thanh.dd@kancrew.vn")).thenReturn(Optional.of(user));

        authService.requestPasswordReset("  THANH.DD@Kancrew.VN ", "127.0.0.1");
        verify(passwordResetTokenRepository).invalidateAllUnusedForUser(eq(user.getId()), any(Instant.class));
        ArgumentCaptor<PasswordResetToken> captor = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(passwordResetTokenRepository).save(captor.capture());
        assertThat(captor.getValue().getTokenHash()).hasSize(64);
        assertThat(captor.getValue().getExpiresAt()).isAfter(Instant.now().plusSeconds(25 * 60));
    }

    @Test
    void resetPasswordConsumesOneTimeTokenUpdatesHashAndRevokesAllSessions() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setPasswordHash(passwordEncoder.encode("OldPass123!"));

        String rawToken = "reset-token-abc";
        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setId(UUID.randomUUID());
        resetToken.setUser(user);
        resetToken.setTokenHash(TokenHashUtil.sha256Hex(rawToken));
        resetToken.setExpiresAt(Instant.now().plusSeconds(600));

        when(passwordResetTokenRepository.findByTokenHash(resetToken.getTokenHash()))
                .thenReturn(Optional.of(resetToken));

        authService.resetPassword(new ResetPasswordRequest(rawToken, "NewPass123!"));

        assertThat(resetToken.getUsedAt()).isNotNull();
        assertThat(passwordEncoder.matches("NewPass123!", user.getPasswordHash())).isTrue();
        verify(refreshTokenService).revokeAllForUser(user.getId(), "PASSWORD_RESET");

        // Reusing already-used reset token fails
        assertThatThrownBy(() -> authService.resetPassword(new ResetPasswordRequest(rawToken, "Another123!")))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void verifyEmailMarksUserVerifiedAndRejectsReuse() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("minh@kancrew.vn");
        user.setEmailVerified(false);

        String raw = "verify-token-xyz";
        EmailVerificationToken token = new EmailVerificationToken();
        token.setId(UUID.randomUUID());
        token.setUser(user);
        token.setEmail("minh@kancrew.vn");
        token.setTokenHash(TokenHashUtil.sha256Hex(raw));
        token.setExpiresAt(Instant.now().plusSeconds(3600));

        when(emailVerificationTokenRepository.findByTokenHash(token.getTokenHash()))
                .thenReturn(Optional.of(token));

        authService.verifyEmail(new VerifyEmailRequest(raw));

        assertThat(user.isEmailVerified()).isTrue();
        assertThat(token.getVerifiedAt()).isNotNull();

        assertThatThrownBy(() -> authService.verifyEmail(new VerifyEmailRequest(raw)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void refreshDelegatesToRefreshTokenServiceAndReturnsAuthResponse() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername("dinhthanh");
        user.setEmail("thanh.dd@kancrew.vn");
        user.setFullName("Đinh Đình Thành");
        user.setSystemRole(SystemRole.STANDARD_USER);
        user.setStatus(UserStatus.ACTIVE);

        when(refreshTokenService.rotateRefreshToken("old-raw", "Chrome", "127.0.0.1"))
                .thenReturn(new IssuedTokens("new-jwt", "new-raw", UUID.randomUUID(), UUID.randomUUID(), user.getId()));
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        AuthSessionResult result = authService.refreshByCookie("old-raw", "Chrome", "127.0.0.1");
        AuthTokenResponse body = result.response();
        assertThat(body.accessToken()).isEqualTo("new-jwt");
        assertThat(result.rawRefreshToken()).isEqualTo("new-raw");
    }

    @Test
    void locksAccountAfterFiveFailedLoginsAndAuditsSecurityEvents() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername("dinhthanh");
        user.setEmail("thanh.dd@kancrew.vn");
        user.setPasswordHash(passwordEncoder.encode("Password123!"));
        user.setSystemRole(SystemRole.STANDARD_USER);
        user.setStatus(UserStatus.ACTIVE);
        user.setFailedLoginAttempts(0);

        when(userRepository.findByUsername("dinhthanh")).thenReturn(Optional.of(user));

        // Attempts 1..4 fail with INVALID_CREDENTIALS and increment counter
        for (int attempt = 1; attempt <= 4; attempt++) {
            assertThatThrownBy(() -> authService.login(new LoginRequest("@dinhthanh", "WrongPass!"), "Chrome", "10.0.0.9"))
                    .isInstanceOf(UnauthorizedException.class)
                    .satisfies(ex -> assertThat(((UnauthorizedException) ex).getCode()).isEqualTo("INVALID_CREDENTIALS"));
            assertThat(user.getFailedLoginAttempts()).isEqualTo(attempt);
            assertThat(user.getLockedUntil()).isNull();
        }

        // 5th attempt triggers temporary brute-force lockout
        assertThatThrownBy(() -> authService.login(new LoginRequest("@dinhthanh", "WrongPass!"), "Chrome", "10.0.0.9"))
                .isInstanceOf(TooManyRequestsException.class)
                .satisfies(ex -> assertThat(((TooManyRequestsException) ex).getCode()).isEqualTo("ACCOUNT_TEMPORARILY_LOCKED"));
        assertThat(user.getFailedLoginAttempts()).isEqualTo(5);
        assertThat(user.getLockedUntil()).isAfter(Instant.now());

        // Subsequent attempt even with correct password is blocked while locked
        assertThatThrownBy(() -> authService.login(new LoginRequest("@dinhthanh", "Password123!"), "Chrome", "10.0.0.9"))
                .isInstanceOf(TooManyRequestsException.class)
                .satisfies(ex -> assertThat(((TooManyRequestsException) ex).getCode()).isEqualTo("ACCOUNT_TEMPORARILY_LOCKED"));

        verify(securityAuditService).record(
                eq(user.getId()),
                eq("ACCOUNT_LOCKED_BRUTE_FORCE"),
                eq("USER"),
                eq(user.getId().toString()),
                any(),
                eq("10.0.0.9")
        );
        verify(securityAuditService).record(
                eq(user.getId()),
                eq("LOGIN_BLOCKED_LOCKOUT"),
                eq("USER"),
                eq(user.getId().toString()),
                any(),
                eq("10.0.0.9")
        );
    }
}
