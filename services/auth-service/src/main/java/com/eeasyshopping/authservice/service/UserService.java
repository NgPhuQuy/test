package com.eeasyshopping.authservice.service;

import com.eeasyshopping.authservice.client.AuditEventClient;
import com.eeasyshopping.authservice.common.ApiException;
import com.eeasyshopping.authservice.domain.Role;
import com.eeasyshopping.authservice.domain.User;
import com.eeasyshopping.authservice.domain.UserStatus;
import com.eeasyshopping.authservice.dto.UpdateProfileRequest;
import com.eeasyshopping.authservice.dto.UpdateUserStatusRequest;
import com.eeasyshopping.authservice.dto.UserRolesResponse;
import com.eeasyshopping.authservice.dto.UserSummaryResponse;
import com.eeasyshopping.authservice.repository.RefreshSessionRepository;
import com.eeasyshopping.authservice.repository.RoleRepository;
import com.eeasyshopping.authservice.repository.UserRepository;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshSessionRepository refreshSessionRepository;
    private final AuditEventClient auditEventClient;

    public UserService(
            UserRepository userRepository,
            RoleRepository roleRepository,
            RefreshSessionRepository refreshSessionRepository,
            AuditEventClient auditEventClient
    ) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.refreshSessionRepository = refreshSessionRepository;
        this.auditEventClient = auditEventClient;
    }

    @Transactional(readOnly = true)
    public UserSummaryResponse getMe(String userId) {
        User user = findActiveUser(userId);
        return AuthMapper.toUserSummary(user);
    }

    @Transactional
    public UserSummaryResponse updateMe(String userId, UpdateProfileRequest request) {
        User user = findActiveUser(userId);
        if (request.fullName() != null) {
            String trimmed = request.fullName().trim();
            if (trimmed.isEmpty()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID", "Họ tên không được để trống.");
            }
            user.setFullName(trimmed);
        }
        if (request.phone() != null) {
            user.setPhone(request.phone().isBlank() ? null : request.phone().trim());
        }
        user.setUpdatedAt(LocalDateTime.now(ZONE_VN));
        user = userRepository.save(user);
        return AuthMapper.toUserSummary(user);
    }

    @Transactional
    public UserRolesResponse grantRole(String userId, String roleName, String actorId, String actorRole) {
        User user = findActiveUser(userId);
        String normalizedRole = roleName.trim().toUpperCase(Locale.ROOT);
        Role role = roleRepository.findByName(normalizedRole)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Không tìm thấy role: " + normalizedRole));

        if (!user.getRoles().contains(role)) {
            user.getRoles().add(role);
            user.setUpdatedAt(LocalDateTime.now(ZONE_VN));
            user = userRepository.save(user);
        }

        auditEventClient.emit(
                "UserRoleChanged",
                actorId,
                actorRole,
                "GRANT_ROLE",
                "USER",
                user.getId(),
                "SUCCESS",
                Map.of("role", normalizedRole)
        );

        return new UserRolesResponse(user.getId(), AuthMapper.extractRoles(user));
    }

    @Transactional
    public UserSummaryResponse updateStatus(
            String userId,
            UpdateUserStatusRequest request,
            String actorId,
            String actorRole
    ) {
        User user = findActiveUser(userId);
        UserStatus previousStatus = user.getStatus();
        UserStatus newStatus = request.status();
        LocalDateTime now = LocalDateTime.now(ZONE_VN);

        user.setStatus(newStatus);
        user.setUpdatedAt(now);
        user = userRepository.save(user);

        if (newStatus == UserStatus.SUSPENDED) {
            refreshSessionRepository.revokeAllActiveForUser(user.getId(), now);
        }

        auditEventClient.emit(
                "UserStatusChanged",
                actorId,
                actorRole,
                "UPDATE_STATUS",
                "USER",
                user.getId(),
                "SUCCESS",
                Map.of("previousStatus", previousStatus.name(), "newStatus", newStatus.name())
        );

        return AuthMapper.toUserSummary(user);
    }

    private User findActiveUser(String userId) {
        return userRepository.findByIdAndDeletedAtIsNull(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Không tìm thấy người dùng."));
    }
}
