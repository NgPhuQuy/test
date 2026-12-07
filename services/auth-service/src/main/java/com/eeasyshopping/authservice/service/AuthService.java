package com.eeasyshopping.authservice.service;

import com.eeasyshopping.authservice.client.AuditEventClient;
import com.eeasyshopping.authservice.client.GoogleOAuthClient;
import com.eeasyshopping.authservice.client.NotificationEventClient;
import com.eeasyshopping.authservice.common.ApiException;
import com.eeasyshopping.authservice.domain.RefreshSession;
import com.eeasyshopping.authservice.domain.Role;
import com.eeasyshopping.authservice.domain.User;
import com.eeasyshopping.authservice.domain.UserStatus;
import com.eeasyshopping.authservice.dto.AuthResponse;
import com.eeasyshopping.authservice.dto.GoogleLoginRequest;
import com.eeasyshopping.authservice.dto.LoginRequest;
import com.eeasyshopping.authservice.dto.LogoutRequest;
import com.eeasyshopping.authservice.dto.MessageResponse;
import com.eeasyshopping.authservice.dto.PasswordResetConfirmRequest;
import com.eeasyshopping.authservice.dto.PasswordResetRequest;
import com.eeasyshopping.authservice.dto.PasswordResetRequestResponse;
import com.eeasyshopping.authservice.dto.RefreshRequest;
import com.eeasyshopping.authservice.dto.RegisterRequest;
import com.eeasyshopping.authservice.dto.RegisterResponse;
import com.eeasyshopping.authservice.dto.VerifyEmailRequest;
import com.eeasyshopping.authservice.dto.VerifyEmailResponse;
import com.eeasyshopping.authservice.repository.RefreshSessionRepository;
import com.eeasyshopping.authservice.repository.RoleRepository;
import com.eeasyshopping.authservice.repository.UserRepository;
import com.eeasyshopping.authservice.security.JwtTokenProvider;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshSessionRepository refreshSessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final GoogleOAuthClient googleOAuthClient;
    private final AuditEventClient auditEventClient;
    private final NotificationEventClient notificationEventClient;
    private final long refreshTokenTtlSeconds;
    private final boolean exposeDevTokens;

    public AuthService(
            UserRepository userRepository,
            RoleRepository roleRepository,
            RefreshSessionRepository refreshSessionRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenProvider jwtTokenProvider,
            GoogleOAuthClient googleOAuthClient,
            AuditEventClient auditEventClient,
            NotificationEventClient notificationEventClient,
            @Value("${app.jwt.refresh-token-ttl-seconds:604800}") long refreshTokenTtlSeconds,
            @Value("${app.auth.expose-dev-tokens:false}") boolean exposeDevTokens
    ) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.refreshSessionRepository = refreshSessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.googleOAuthClient = googleOAuthClient;
        this.auditEventClient = auditEventClient;
        this.notificationEventClient = notificationEventClient;
        this.refreshTokenTtlSeconds = refreshTokenTtlSeconds;
        this.exposeDevTokens = exposeDevTokens;
    }

    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT", "Email đã được đăng ký.");
        }

        Role customerRole = roleRepository.findByName("CUSTOMER")
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "INTERNAL_SERVER_ERROR", "Chưa khởi tạo role CUSTOMER."));

        LocalDateTime now = LocalDateTime.now(ZONE_VN);
        String verificationToken = generateRandomToken();
        Set<Role> roles = new HashSet<>();
        roles.add(customerRole);

        User user = User.builder()
                .id(UUID.randomUUID().toString())
                .email(email)
                .passwordHash(passwordEncoder.encode(request.password()))
                .fullName(request.fullName().trim())
                .phone(trimToNull(request.phone()))
                .status(UserStatus.ACTIVE)
                .emailVerified(false)
                .verificationToken(sha256Hex(verificationToken))
                .createdAt(now)
                .updatedAt(now)
                .roles(roles)
                .build();

        userRepository.save(user);
        return new RegisterResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.isEmailVerified(),
                exposeDevTokens ? verificationToken : null
        );
    }

    @Transactional
    public VerifyEmailResponse verifyEmail(VerifyEmailRequest request) {
        String tokenHash = sha256Hex(request.token().trim());
        User user = userRepository.findByVerificationTokenAndDeletedAtIsNull(tokenHash)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID",
                        "Token xác thực email không hợp lệ."));

        user.setEmailVerified(true);
        user.setVerificationToken(null);
        user.setUpdatedAt(LocalDateTime.now(ZONE_VN));
        userRepository.save(user);

        return new VerifyEmailResponse(true, user.getId(), user.getEmail());
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        User user = userRepository.findByEmailIgnoreCase(email).orElse(null);
        if (user == null || user.getPasswordHash() == null
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            auditEventClient.emit(
                    "LoginFailed",
                    user != null ? user.getId() : null,
                    null,
                    "LOGIN",
                    "USER",
                    user != null ? user.getId() : email,
                    "FAILURE",
                    Map.of("email", email, "reason", "INVALID_CREDENTIALS")
            );
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Email hoặc mật khẩu không đúng.");
        }

        if (user.getDeletedAt() != null || user.getStatus() == UserStatus.SUSPENDED) {
            auditEventClient.emit(
                    "LoginFailed",
                    user.getId(),
                    null,
                    "LOGIN",
                    "USER",
                    user.getId(),
                    "DENIED",
                    Map.of("email", email, "reason", "ACCOUNT_DISABLED")
            );
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Tài khoản đã bị khóa hoặc xóa.");
        }

        return issueTokens(user);
    }

    @Transactional
    public AuthResponse loginWithGoogle(GoogleLoginRequest request) {
        GoogleOAuthClient.GoogleProfile profile = googleOAuthClient.verifyAndExtract(request);
        LocalDateTime now = LocalDateTime.now(ZONE_VN);

        User user = userRepository.findByGoogleSubAndDeletedAtIsNull(profile.googleSub())
                .orElseGet(() -> userRepository.findByEmailIgnoreCase(profile.email()).orElse(null));

        if (user == null) {
            Role customerRole = roleRepository.findByName("CUSTOMER")
                    .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                            "INTERNAL_SERVER_ERROR", "Chưa khởi tạo role CUSTOMER."));
            Set<Role> roles = new HashSet<>();
            roles.add(customerRole);

            user = User.builder()
                    .id(UUID.randomUUID().toString())
                    .email(profile.email())
                    .fullName(profile.fullName())
                    .status(UserStatus.ACTIVE)
                    .emailVerified(true)
                    .googleSub(profile.googleSub())
                    .createdAt(now)
                    .updatedAt(now)
                    .roles(roles)
                    .build();
            user = userRepository.save(user);
        } else {
            if (user.getDeletedAt() != null || user.getStatus() == UserStatus.SUSPENDED) {
                throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Tài khoản đã bị khóa hoặc xóa.");
            }
            if (user.getGoogleSub() == null) {
                boolean isAdmin = user.getRoles().stream()
                        .anyMatch(role -> "ADMIN".equalsIgnoreCase(role.getName()));
                if (isAdmin) {
                    throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                            "Không thể tự động liên kết Google cho tài khoản ADMIN.");
                }
                user.setGoogleSub(profile.googleSub());
            }
            if (!user.isEmailVerified()) {
                user.setEmailVerified(true);
                user.setVerificationToken(null);
            }
            user.setUpdatedAt(now);
            user = userRepository.save(user);
        }

        return issueTokens(user);
    }

    @Transactional
    public AuthResponse refresh(RefreshRequest request) {
        String tokenHash = sha256Hex(request.refreshToken().trim());
        RefreshSession session = refreshSessionRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                        "Refresh token không hợp lệ."));

        LocalDateTime now = LocalDateTime.now(ZONE_VN);
        if (session.getRevokedAt() != null || session.getExpiresAt().isBefore(now)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                    "Refresh token đã hết hạn hoặc bị thu hồi.");
        }

        User user = userRepository.findById(session.getUserId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                        "Người dùng không tồn tại."));

        if (user.getDeletedAt() != null || user.getStatus() == UserStatus.SUSPENDED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Tài khoản đã bị khóa hoặc xóa.");
        }

        session.setRevokedAt(now);
        refreshSessionRepository.save(session);

        return issueTokens(user);
    }

    @Transactional
    public void logout(String userId, LogoutRequest request) {
        LocalDateTime now = LocalDateTime.now(ZONE_VN);
        if (request != null && request.refreshToken() != null && !request.refreshToken().isBlank()) {
            String tokenHash = sha256Hex(request.refreshToken().trim());
            refreshSessionRepository.findByTokenHash(tokenHash).ifPresent(session -> {
                if (session.getUserId().equals(userId) && session.getRevokedAt() == null) {
                    session.setRevokedAt(now);
                    refreshSessionRepository.save(session);
                }
            });
            return;
        }
        refreshSessionRepository.revokeAllActiveForUser(userId, now);
    }

    @Transactional
    public PasswordResetRequestResponse requestPasswordReset(PasswordResetRequest request) {
        String email = normalizeEmail(request.email());
        User user = userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(email).orElse(null);
        if (user == null) {
            return new PasswordResetRequestResponse(
                    "Nếu email tồn tại, hướng dẫn đặt lại mật khẩu đã được gửi.",
                    null
            );
        }

        LocalDateTime now = LocalDateTime.now(ZONE_VN);
        String resetToken = generateRandomToken();
        user.setPasswordResetToken(sha256Hex(resetToken));
        user.setPasswordResetExpiresAt(now.plusMinutes(30));
        user.setUpdatedAt(now);
        userRepository.save(user);

        notificationEventClient.emitPasswordResetRequested(
                user.getId(),
                user.getEmail(),
                user.getFullName()
        );

        return new PasswordResetRequestResponse(
                "Nếu email tồn tại, hướng dẫn đặt lại mật khẩu đã được gửi.",
                exposeDevTokens ? resetToken : null
        );
    }

    @Transactional
    public MessageResponse confirmPasswordReset(PasswordResetConfirmRequest request) {
        String tokenHash = sha256Hex(request.token().trim());
        User user = userRepository.findByPasswordResetTokenAndDeletedAtIsNull(tokenHash)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID",
                        "Token đặt lại mật khẩu không hợp lệ."));

        LocalDateTime now = LocalDateTime.now(ZONE_VN);
        if (user.getPasswordResetExpiresAt() == null || user.getPasswordResetExpiresAt().isBefore(now)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID",
                    "Token đặt lại mật khẩu đã hết hạn.");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setPasswordResetToken(null);
        user.setPasswordResetExpiresAt(null);
        user.setUpdatedAt(now);
        userRepository.save(user);

        refreshSessionRepository.revokeAllActiveForUser(user.getId(), now);
        return new MessageResponse("Đặt lại mật khẩu thành công.");
    }

    private AuthResponse issueTokens(User user) {
        List<String> roles = AuthMapper.extractRoles(user);
        List<String> permissions = AuthMapper.extractPermissions(user);

        String accessToken = jwtTokenProvider.createAccessToken(
                user.getId(),
                user.getEmail(),
                user.isEmailVerified(),
                roles,
                permissions
        );

        String rawRefreshToken = generateRandomToken();
        LocalDateTime now = LocalDateTime.now(ZONE_VN);
        RefreshSession session = RefreshSession.builder()
                .id(UUID.randomUUID().toString())
                .userId(user.getId())
                .tokenHash(sha256Hex(rawRefreshToken))
                .expiresAt(now.plusSeconds(refreshTokenTtlSeconds))
                .createdAt(now)
                .build();
        refreshSessionRepository.save(session);

        return new AuthResponse(
                accessToken,
                rawRefreshToken,
                "Bearer",
                jwtTokenProvider.getAccessTokenTtlSeconds(),
                AuthMapper.toUserSummary(user)
        );
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private String generateRandomToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 hashing failed", ex);
        }
    }
}
