package com.kancrew.auth.oauth;

import com.kancrew.auth.AuthSessionResult;
import com.kancrew.auth.IssuedTokens;
import com.kancrew.auth.RefreshTokenService;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.auth.UserStatus;
import com.kancrew.auth.dto.AuthTokenResponse;
import com.kancrew.auth.validation.AuthValidationService;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ConflictException;
import com.kancrew.common.exception.UnauthorizedException;
import com.kancrew.config.JwtProperties;
import com.kancrew.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GoogleAuthServiceTest {

    @Mock private GoogleTokenVerifier googleTokenVerifier;
    @Mock private OAuthAccountRepository oauthAccountRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuthValidationService authValidationService;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private JwtService jwtService;

    private GoogleAuthService googleAuthService;

    @BeforeEach
    void setUp() {
        JwtProperties jwtProperties = new JwtProperties();
        jwtProperties.setAccessExpirationMs(900_000L);
        googleAuthService = new GoogleAuthService(
                googleTokenVerifier,
                oauthAccountRepository,
                userRepository,
                authValidationService,
                refreshTokenService,
                jwtService,
                jwtProperties
        );
    }

    @Test
    void newGoogleUserCreatesAccountWithOnboardingRequiredAndPlaceholderUsername() {
        GoogleUserInfo info = new GoogleUserInfo(
                "google-sub-123",
                "NewUser@Kancrew.vn",
                true,
                "Nguyễn Văn A",
                "https://lh3.googleusercontent.com/avatar"
        );
        when(googleTokenVerifier.verifyIdToken("valid-id-token")).thenReturn(info);
        when(oauthAccountRepository.findByProviderAndProviderUserId(OAuthProvider.GOOGLE, "google-sub-123"))
                .thenReturn(Optional.empty());
        when(userRepository.findByEmail("newuser@kancrew.vn")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) u.setId(UUID.randomUUID());
            return u;
        });
        when(refreshTokenService.issueSessionTokens(any(User.class), eq("Chrome"), eq("127.0.0.1")))
                .thenReturn(new IssuedTokens("jwt-1", "refresh-1", UUID.randomUUID(), UUID.randomUUID()));

        AuthSessionResult result = googleAuthService.authenticateWithGoogle(
                new GoogleLoginRequest("valid-id-token", null, null),
                "Chrome",
                "127.0.0.1"
        );

        assertThat(result.response().accessToken()).isEqualTo("jwt-1");
        assertThat(result.response().user().onboardingCompleted()).isFalse();
        assertThat(result.response().user().emailVerified()).isTrue();
        assertThat(result.response().user().username()).matches("^[a-z0-9._-]{3,30}$");

        ArgumentCaptor<OAuthAccount> accountCaptor = ArgumentCaptor.forClass(OAuthAccount.class);
        verify(oauthAccountRepository).save(accountCaptor.capture());
        assertThat(accountCaptor.getValue().getProvider()).isEqualTo(OAuthProvider.GOOGLE);
        assertThat(accountCaptor.getValue().getProviderUserId()).isEqualTo("google-sub-123");
    }

    @Test
    void existingEmailSafelyLinksGoogleAccountWhenNotYetLinked() {
        User existing = new User();
        existing.setId(UUID.randomUUID());
        existing.setUsername("dinhthanh");
        existing.setEmail("thanh.dd@kancrew.vn");
        existing.setFullName("Đinh Đình Thành");
        existing.setSystemRole(SystemRole.STANDARD_USER);
        existing.setStatus(UserStatus.ACTIVE);
        existing.setEmailVerified(false);
        existing.setOnboardingCompleted(true);

        when(googleTokenVerifier.exchangeCodeAndVerify("auth-code", "http://localhost:5173/auth/google/callback"))
                .thenReturn(new GoogleUserInfo("sub-999", "thanh.dd@kancrew.vn", true, "Đinh Đình Thành", null));
        when(oauthAccountRepository.findByProviderAndProviderUserId(OAuthProvider.GOOGLE, "sub-999"))
                .thenReturn(Optional.empty());
        when(userRepository.findByEmail("thanh.dd@kancrew.vn")).thenReturn(Optional.of(existing));
        when(oauthAccountRepository.findByUserIdAndProvider(existing.getId(), OAuthProvider.GOOGLE))
                .thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refreshTokenService.issueSessionTokens(eq(existing), eq("Chrome"), eq("127.0.0.1")))
                .thenReturn(new IssuedTokens("jwt-2", "refresh-2", UUID.randomUUID(), UUID.randomUUID()));

        AuthSessionResult res = googleAuthService.authenticateWithGoogle(
                new GoogleLoginRequest(null, "auth-code", "http://localhost:5173/auth/google/callback"),
                "Chrome",
                "127.0.0.1"
        );

        assertThat(res.response().user().onboardingCompleted()).isTrue();
        assertThat(existing.isEmailVerified()).isTrue();
        verify(oauthAccountRepository).save(any(OAuthAccount.class));
    }

    @Test
    void rejectsLinkingIfUserAlreadyLinkedToDifferentGoogleSubject() {
        User existing = new User();
        existing.setId(UUID.randomUUID());
        existing.setEmail("thanh.dd@kancrew.vn");
        existing.setStatus(UserStatus.ACTIVE);

        OAuthAccount differentLink = new OAuthAccount();
        differentLink.setProvider(OAuthProvider.GOOGLE);
        differentLink.setProviderUserId("other-sub-111");

        when(googleTokenVerifier.verifyIdToken("id-tok"))
                .thenReturn(new GoogleUserInfo("sub-222", "thanh.dd@kancrew.vn", true, "Thành", null));
        when(oauthAccountRepository.findByProviderAndProviderUserId(OAuthProvider.GOOGLE, "sub-222"))
                .thenReturn(Optional.empty());
        when(userRepository.findByEmail("thanh.dd@kancrew.vn")).thenReturn(Optional.of(existing));
        when(oauthAccountRepository.findByUserIdAndProvider(existing.getId(), OAuthProvider.GOOGLE))
                .thenReturn(Optional.of(differentLink));

        assertThatThrownBy(() -> googleAuthService.authenticateWithGoogle(
                new GoogleLoginRequest("id-tok", null, null),
                "Chrome",
                "127.0.0.1"
        )).isInstanceOf(ConflictException.class);
    }

    @Test
    void rejectsUnverifiedGoogleEmail() {
        when(googleTokenVerifier.verifyIdToken("unverified-tok"))
                .thenReturn(new GoogleUserInfo("sub-1", "test@kancrew.vn", false, "Test", null));

        assertThatThrownBy(() -> googleAuthService.authenticateWithGoogle(
                new GoogleLoginRequest("unverified-tok", null, null),
                "Chrome",
                "127.0.0.1"
        )).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void completeOnboardingSetsNormalizedUsernameAndIssuesFreshJwt() {
        UUID userId = UUID.randomUUID();
        User user = new User();
        user.setId(userId);
        user.setUsername("g_placeholder123");
        user.setEmail("new@kancrew.vn");
        user.setFullName("New User");
        user.setSystemRole(SystemRole.STANDARD_USER);
        user.setStatus(UserStatus.ACTIVE);
        user.setOnboardingCompleted(false);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jwtService.issueAccessToken(user)).thenReturn("fresh-jwt-with-username");

        AuthTokenResponse res = googleAuthService.completeOnboarding(
                userId,
                new GoogleOnboardingRequest("  Minh.Anh ")
        );

        verify(authValidationService).assertValidAndAvailableUsername("minh.anh");
        assertThat(res.accessToken()).isEqualTo("fresh-jwt-with-username");
        assertThat(res.user().username()).isEqualTo("minh.anh");
        assertThat(res.user().onboardingCompleted()).isTrue();
    }

    @Test
    void completeOnboardingRejectsIfAlreadyCompleted() {
        UUID userId = UUID.randomUUID();
        User user = new User();
        user.setId(userId);
        user.setOnboardingCompleted(true);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> googleAuthService.completeOnboarding(
                userId,
                new GoogleOnboardingRequest("newname")
        )).isInstanceOf(BadRequestException.class);
    }
}
