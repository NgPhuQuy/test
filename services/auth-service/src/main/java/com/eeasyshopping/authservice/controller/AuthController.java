package com.eeasyshopping.authservice.controller;

import com.eeasyshopping.authservice.common.ApiException;
import com.eeasyshopping.authservice.dto.LogoutRequest;
import com.eeasyshopping.authservice.security.AuthenticatedUser;
import com.eeasyshopping.authservice.service.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            Authentication authentication,
            @RequestBody(required = false) LogoutRequest request
    ) {
        String userId = requireUserId(authentication);
        authService.logout(userId, request);
        return ResponseEntity.noContent().build();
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
}
