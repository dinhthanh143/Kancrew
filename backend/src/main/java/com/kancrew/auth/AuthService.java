package com.kancrew.auth;

import com.kancrew.auth.dto.ActiveSessionResponse;
import com.kancrew.auth.dto.AuthTokenResponse;
import com.kancrew.auth.dto.LoginRequest;
import com.kancrew.auth.dto.RegisterRequest;
import com.kancrew.auth.dto.ResetPasswordRequest;
import com.kancrew.auth.dto.UserResponse;
import com.kancrew.auth.dto.VerifyEmailRequest;
import com.kancrew.auth.validation.AuthValidationRules;
import com.kancrew.auth.validation.AuthValidationService;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.common.exception.UnauthorizedException;
import com.kancrew.config.JwtProperties;
import com.kancrew.project.InvitationStatus;
import com.kancrew.project.ProjectInvitation;
import com.kancrew.project.ProjectInvitationRepository;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.security.TokenHashUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
public class AuthService {

    private static final Duration PASSWORD_RESET_TTL = Duration.ofMinutes(30);
    private static final Duration EMAIL_VERIFY_TTL = Duration.ofHours(24);

    private final UserRepository userRepository;
    private final AuthValidationService authValidationService;
    private final RefreshTokenService refreshTokenService;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final EmailVerificationTokenRepository emailVerificationTokenRepository;
    private final ProjectInvitationRepository projectInvitationRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProperties jwtProperties;

    public AuthService(
            UserRepository userRepository,
            AuthValidationService authValidationService,
            RefreshTokenService refreshTokenService,
            PasswordResetTokenRepository passwordResetTokenRepository,
            EmailVerificationTokenRepository emailVerificationTokenRepository,
            ProjectInvitationRepository projectInvitationRepository,
            ProjectMemberRepository projectMemberRepository,
            PasswordEncoder passwordEncoder,
            JwtProperties jwtProperties
    ) {
        this.userRepository = userRepository;
        this.authValidationService = authValidationService;
        this.refreshTokenService = refreshTokenService;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.emailVerificationTokenRepository = emailVerificationTokenRepository;
        this.projectInvitationRepository = projectInvitationRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtProperties = jwtProperties;
    }

    @Transactional
    public AuthSessionResult register(RegisterRequest request, String userAgent, String ipAddress) {
        String normalizedUsername = AuthValidationRules.normalizeUsername(request.username());
        String normalizedEmail = AuthValidationRules.normalizeEmail(request.email());

        authValidationService.validateUniqueForRegistration(normalizedUsername, normalizedEmail);

        User user = new User();
        user.setUsername(normalizedUsername);
        user.setEmail(normalizedEmail);
        user.setFullName(request.fullName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setSystemRole(SystemRole.STANDARD_USER);
        user.setStatus(UserStatus.ACTIVE);
        user.setEmailVerified(false);
        user.setOnboardingCompleted(true);

        User savedUser = userRepository.save(user);

        createEmailVerificationToken(savedUser);
        acceptInviteIfValid(request.inviteToken(), savedUser);

        IssuedTokens tokens = refreshTokenService.issueSessionTokens(savedUser, userAgent, ipAddress);
        return toSessionResult(savedUser, tokens);
    }

    @Transactional
    public AuthSessionResult login(LoginRequest request, String userAgent, String ipAddress) {
        User user = findByIdentifier(request.identifier())
                .orElseThrow(() -> new UnauthorizedException("INVALID_CREDENTIALS", "Invalid credentials"));

        if (user.getStatus() == UserStatus.SUSPENDED) {
            throw new UnauthorizedException("ACCOUNT_SUSPENDED", "Account is suspended");
        }

        if (user.getPasswordHash() == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("INVALID_CREDENTIALS", "Invalid credentials");
        }

        if (user.getFailedLoginAttempts() > 0 || user.getLockedUntil() != null) {
            user.setFailedLoginAttempts(0);
            user.setLockedUntil(null);
            userRepository.save(user);
        }

        IssuedTokens tokens = refreshTokenService.issueSessionTokens(user, userAgent, ipAddress);
        return toSessionResult(user, tokens);
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthSessionResult refreshByCookie(String rawRefreshToken, String userAgent, String ipAddress) {
        IssuedTokens rotated = refreshTokenService.rotateRefreshToken(rawRefreshToken, userAgent, ipAddress);
        User user = userRepository.findById(rotated.userId())
                .orElseThrow(() -> new UnauthorizedException("USER_NOT_FOUND", "User no longer exists"));
        return toSessionResult(user, rotated);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokenService.revokeByRawToken(rawRefreshToken, "LOGOUT");
    }

    @Transactional
    public void logoutAll(UUID userId) {
        refreshTokenService.revokeAllForUser(userId, "LOGOUT_ALL");
    }

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return UserResponse.from(user);
    }

    @Transactional(readOnly = true)
    public List<ActiveSessionResponse> listActiveSessions(UUID userId, String currentRawRefreshToken) {
        String currentHash = (currentRawRefreshToken != null && !currentRawRefreshToken.isBlank())
                ? TokenHashUtil.sha256Hex(currentRawRefreshToken)
                : null;
        return refreshTokenService.listActiveSessions(userId).stream()
                .map(rt -> new ActiveSessionResponse(
                        rt.getId(),
                        rt.getUserAgent(),
                        rt.getIpAddress(),
                        rt.getLastUsedAt(),
                        rt.getCreatedAt(),
                        rt.getExpiresAt(),
                        currentHash != null && currentHash.equals(rt.getTokenHash())
                ))
                .toList();
    }

    @Transactional
    public void revokeSession(UUID userId, UUID sessionId) {
        refreshTokenService.revokeSessionById(userId, sessionId);
    }

    @Transactional
    public void requestPasswordReset(String rawEmail, String ipAddress) {
        String normalizedEmail = AuthValidationRules.normalizeEmail(rawEmail);
        Optional<User> userOpt = userRepository.findByEmail(normalizedEmail);
        if (userOpt.isEmpty()) {
            return;
        }
        User user = userOpt.get();
        if (user.getStatus() == UserStatus.SUSPENDED) {
            return;
        }

        Instant now = Instant.now();
        passwordResetTokenRepository.invalidateAllUnusedForUser(user.getId(), now);

        String rawToken = TokenHashUtil.generateOpaqueToken();
        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setUser(user);
        resetToken.setTokenHash(TokenHashUtil.sha256Hex(rawToken));
        resetToken.setExpiresAt(now.plus(PASSWORD_RESET_TTL));
        resetToken.setRequestedIp(truncate(ipAddress, 45));
        passwordResetTokenRepository.save(resetToken);
        log.debug("Password reset token generated for userId={}", user.getId());
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String tokenHash = TokenHashUtil.sha256Hex(request.token().trim());
        PasswordResetToken resetToken = passwordResetTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BadRequestException("INVALID_RESET_TOKEN", "Invalid or expired reset token"));

        Instant now = Instant.now();
        if (resetToken.getUsedAt() != null || !resetToken.getExpiresAt().isAfter(now)) {
            throw new BadRequestException("INVALID_RESET_TOKEN", "Invalid or expired reset token");
        }

        User user = resetToken.getUser();
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        resetToken.setUsedAt(now);
        passwordResetTokenRepository.save(resetToken);

        refreshTokenService.revokeAllForUser(user.getId(), "PASSWORD_RESET");
    }

    @Transactional
    public void verifyEmail(VerifyEmailRequest request) {
        String tokenHash = TokenHashUtil.sha256Hex(request.token().trim());
        EmailVerificationToken verificationToken = emailVerificationTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BadRequestException("INVALID_VERIFY_TOKEN", "Invalid or expired verification token"));

        Instant now = Instant.now();
        if (verificationToken.getVerifiedAt() != null || !verificationToken.getExpiresAt().isAfter(now)) {
            throw new BadRequestException("INVALID_VERIFY_TOKEN", "Invalid or expired verification token");
        }

        User user = verificationToken.getUser();
        user.setEmailVerified(true);
        userRepository.save(user);

        verificationToken.setVerifiedAt(now);
        emailVerificationTokenRepository.save(verificationToken);
    }

    private Optional<User> findByIdentifier(String rawIdentifier) {
        String trimmed = rawIdentifier == null ? "" : rawIdentifier.trim();
        if (trimmed.contains("@") && !trimmed.startsWith("@")) {
            return userRepository.findByEmail(AuthValidationRules.normalizeEmail(trimmed));
        }
        return userRepository.findByUsername(AuthValidationRules.normalizeUsername(trimmed));
    }

    private void createEmailVerificationToken(User user) {
        String rawVerifyToken = TokenHashUtil.generateOpaqueToken();
        EmailVerificationToken token = new EmailVerificationToken();
        token.setUser(user);
        token.setEmail(user.getEmail());
        token.setTokenHash(TokenHashUtil.sha256Hex(rawVerifyToken));
        token.setExpiresAt(Instant.now().plus(EMAIL_VERIFY_TTL));
        emailVerificationTokenRepository.save(token);
    }

    private void acceptInviteIfValid(String inviteToken, User user) {
        if (inviteToken == null || inviteToken.isBlank()) {
            return;
        }
        String tokenHash = TokenHashUtil.sha256Hex(inviteToken.trim());
        Optional<ProjectInvitation> inviteOpt = projectInvitationRepository.findByTokenHash(tokenHash);
        if (inviteOpt.isEmpty()) {
            return;
        }
        ProjectInvitation invite = inviteOpt.get();
        Instant now = Instant.now();
        if (invite.getStatus() != InvitationStatus.PENDING || !invite.getExpiresAt().isAfter(now)) {
            return;
        }
        boolean emailMatches = invite.getTargetEmail() != null
                && invite.getTargetEmail().equalsIgnoreCase(user.getEmail());
        boolean usernameMatches = invite.getTargetUsername() != null
                && invite.getTargetUsername().equalsIgnoreCase(user.getUsername());
        if (!emailMatches && !usernameMatches) {
            return;
        }
        if (!projectMemberRepository.existsByProjectIdAndUserId(invite.getProjectId(), user.getId())) {
            ProjectMember member = new ProjectMember();
            member.setProjectId(invite.getProjectId());
            member.setUserId(user.getId());
            member.setRole(invite.getRole());
            projectMemberRepository.save(member);
        }
        invite.setStatus(InvitationStatus.ACCEPTED);
        projectInvitationRepository.save(invite);
    }

    private AuthSessionResult toSessionResult(User user, IssuedTokens tokens) {
        long expiresInSeconds = Math.max(1L, jwtProperties.getAccessExpirationMs() / 1000L);
        AuthTokenResponse response = new AuthTokenResponse(
                tokens.accessToken(),
                expiresInSeconds,
                UserResponse.from(user)
        );
        return new AuthSessionResult(response, tokens.rawRefreshToken());
    }

    private String truncate(String val, int maxLen) {
        if (val == null) return null;
        return val.length() <= maxLen ? val : val.substring(0, maxLen);
    }
}
