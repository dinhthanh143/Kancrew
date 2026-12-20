package com.kancrew.auth.oauth;

import com.kancrew.auth.AuthSessionResult;
import com.kancrew.auth.IssuedTokens;
import com.kancrew.auth.RefreshTokenService;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.auth.UserStatus;
import com.kancrew.auth.dto.AuthTokenResponse;
import com.kancrew.auth.dto.UserResponse;
import com.kancrew.auth.validation.AuthValidationRules;
import com.kancrew.auth.validation.AuthValidationService;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ConflictException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.common.exception.UnauthorizedException;
import com.kancrew.config.JwtProperties;
import com.kancrew.security.JwtService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class GoogleAuthService {

    private final GoogleTokenVerifier googleTokenVerifier;
    private final OAuthAccountRepository oauthAccountRepository;
    private final UserRepository userRepository;
    private final AuthValidationService authValidationService;
    private final RefreshTokenService refreshTokenService;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;

    public GoogleAuthService(
            GoogleTokenVerifier googleTokenVerifier,
            OAuthAccountRepository oauthAccountRepository,
            UserRepository userRepository,
            AuthValidationService authValidationService,
            RefreshTokenService refreshTokenService,
            JwtService jwtService,
            JwtProperties jwtProperties
    ) {
        this.googleTokenVerifier = googleTokenVerifier;
        this.oauthAccountRepository = oauthAccountRepository;
        this.userRepository = userRepository;
        this.authValidationService = authValidationService;
        this.refreshTokenService = refreshTokenService;
        this.jwtService = jwtService;
        this.jwtProperties = jwtProperties;
    }

    @Transactional
    public AuthSessionResult authenticateWithGoogle(GoogleLoginRequest request, String userAgent, String ipAddress) {
        GoogleUserInfo info = verifyGoogleIdentity(request);
        if (!info.emailVerified()) {
            throw new UnauthorizedException("GOOGLE_EMAIL_UNVERIFIED", "Google email must be verified");
        }

        String normalizedEmail = AuthValidationRules.normalizeEmail(info.email());
        Optional<OAuthAccount> existingLink = oauthAccountRepository
                .findByProviderAndProviderUserId(OAuthProvider.GOOGLE, info.subject());

        User user;
        if (existingLink.isPresent()) {
            OAuthAccount account = existingLink.get();
            user = account.getUser();
            if (user.getStatus() == UserStatus.SUSPENDED) {
                throw new UnauthorizedException("ACCOUNT_SUSPENDED", "Account is suspended");
            }
            if (!normalizedEmail.equals(account.getProviderEmail())) {
                account.setProviderEmail(normalizedEmail);
                oauthAccountRepository.save(account);
            }
        } else {
            user = resolveOrCreateUserAndLink(info, normalizedEmail);
        }

        IssuedTokens tokens = refreshTokenService.issueSessionTokens(user, userAgent, ipAddress);
        return toSessionResult(user, tokens);
    }

    @Transactional
    public AuthTokenResponse completeOnboarding(UUID userId, GoogleOnboardingRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (user.isOnboardingCompleted()) {
            throw new BadRequestException("ONBOARDING_ALREADY_COMPLETED", "Account onboarding is already completed");
        }

        String normalizedUsername = AuthValidationRules.normalizeUsername(request.username());
        authValidationService.assertValidAndAvailableUsername(normalizedUsername);

        user.setUsername(normalizedUsername);
        user.setOnboardingCompleted(true);
        User saved = userRepository.save(user);

        String freshAccessToken = jwtService.issueAccessToken(saved);
        long expiresInSeconds = Math.max(1L, jwtProperties.getAccessExpirationMs() / 1000L);
        return new AuthTokenResponse(freshAccessToken, expiresInSeconds, UserResponse.from(saved));
    }

    private GoogleUserInfo verifyGoogleIdentity(GoogleLoginRequest request) {
        if (request.idToken() != null && !request.idToken().isBlank()) {
            return googleTokenVerifier.verifyIdToken(request.idToken());
        }
        if (request.code() != null && !request.code().isBlank()) {
            return googleTokenVerifier.exchangeCodeAndVerify(request.code(), request.redirectUri());
        }
        throw new BadRequestException("MISSING_GOOGLE_CREDENTIALS", "Either idToken or code is required");
    }

    private User resolveOrCreateUserAndLink(GoogleUserInfo info, String normalizedEmail) {
        Optional<User> existingByEmail = userRepository.findByEmail(normalizedEmail);
        User user;
        if (existingByEmail.isPresent()) {
            user = existingByEmail.get();
            if (user.getStatus() == UserStatus.SUSPENDED) {
                throw new UnauthorizedException("ACCOUNT_SUSPENDED", "Account is suspended");
            }
            Optional<OAuthAccount> existingProviderLink = oauthAccountRepository
                    .findByUserIdAndProvider(user.getId(), OAuthProvider.GOOGLE);
            if (existingProviderLink.isPresent()
                    && !existingProviderLink.get().getProviderUserId().equals(info.subject())) {
                throw new ConflictException(
                        "OAUTH_ACCOUNT_CONFLICT",
                        "This account is already linked to a different Google profile"
                );
            }
            if (!user.isEmailVerified()) {
                user.setEmailVerified(true);
                user = userRepository.save(user);
            }
        } else {
            user = new User();
            user.setUsername(generateTemporaryUsername());
            user.setEmail(normalizedEmail);
            user.setFullName(resolveFullName(info.fullName()));
            user.setAvatarUrl(truncate(info.avatarUrl(), 500));
            user.setPasswordHash(null);
            user.setSystemRole(SystemRole.STANDARD_USER);
            user.setStatus(UserStatus.ACTIVE);
            user.setEmailVerified(true);
            user.setOnboardingCompleted(false);
            user = userRepository.save(user);
        }

        OAuthAccount link = new OAuthAccount();
        link.setUser(user);
        link.setProvider(OAuthProvider.GOOGLE);
        link.setProviderUserId(info.subject());
        link.setProviderEmail(normalizedEmail);
        oauthAccountRepository.save(link);

        return user;
    }

    private String generateTemporaryUsername() {
        return "g_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    private String resolveFullName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "Kancrew User";
        }
        return truncate(fullName.trim(), 120);
    }

    private AuthSessionResult toSessionResult(User user, IssuedTokens tokens) {
        long expiresInSeconds = Math.max(1L, jwtProperties.getAccessExpirationMs() / 1000L);
        return new AuthSessionResult(
                new AuthTokenResponse(tokens.accessToken(), expiresInSeconds, UserResponse.from(user)),
                tokens.rawRefreshToken()
        );
    }

    private String truncate(String val, int maxLen) {
        if (val == null) return null;
        return val.length() <= maxLen ? val : val.substring(0, maxLen);
    }
}
