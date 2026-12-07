package com.eeasyshopping.authservice.controller;

import com.eeasyshopping.authservice.common.ApiException;
import com.eeasyshopping.authservice.dto.UpdateProfileRequest;
import com.eeasyshopping.authservice.dto.UpdateUserStatusRequest;
import com.eeasyshopping.authservice.dto.UserRolesResponse;
import com.eeasyshopping.authservice.dto.UserSummaryResponse;
import com.eeasyshopping.authservice.security.AuthenticatedUser;
import com.eeasyshopping.authservice.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    public ResponseEntity<UserSummaryResponse> getMe(Authentication authentication) {
        return ResponseEntity.ok(userService.getMe(requireUserId(authentication)));
    }

    @PatchMapping("/me")
    public ResponseEntity<UserSummaryResponse> updateMe(
            Authentication authentication,
            @Valid @RequestBody UpdateProfileRequest request
    ) {
        return ResponseEntity.ok(userService.updateMe(requireUserId(authentication), request));
    }

    @PostMapping("/{userId}/roles/{roleName}")
    public ResponseEntity<UserRolesResponse> grantRole(
            @PathVariable String userId,
            @PathVariable String roleName,
            Authentication authentication
    ) {
        String actorId = resolveActorId(authentication);
        String actorRole = resolveActorRole(authentication);
        return ResponseEntity.ok(userService.grantRole(userId, roleName, actorId, actorRole));
    }

    @PatchMapping("/{userId}/status")
    public ResponseEntity<UserSummaryResponse> updateStatus(
            @PathVariable String userId,
            @Valid @RequestBody UpdateUserStatusRequest request,
            Authentication authentication
    ) {
        String actorId = resolveActorId(authentication);
        String actorRole = resolveActorRole(authentication);
        return ResponseEntity.ok(userService.updateStatus(userId, request, actorId, actorRole));
    }

    private String requireUserId(Authentication authentication) {
        if (authentication != null) {
            if (authentication.getPrincipal() instanceof AuthenticatedUser au) {
                return au.userId();
            }
            if (authentication.getPrincipal() instanceof UserDetails ud) {
                return ud.getUsername();
            }
        }
        throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Chưa xác thực người dùng.");
    }

    private String resolveActorId(Authentication authentication) {
        if (authentication == null) {
            return "system";
        }
        if (authentication.getPrincipal() instanceof AuthenticatedUser au) {
            return au.userId();
        }
        if (authentication.getPrincipal() instanceof UserDetails ud) {
            return ud.getUsername();
        }
        return "internal-service";
    }

    private String resolveActorRole(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser au) {
            return au.roles().isEmpty() ? "USER" : String.join(",", au.roles());
        }
        return "SYSTEM";
    }
}
