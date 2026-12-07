package com.eeasyshopping.authservice.controller;

import com.eeasyshopping.authservice.dto.AuthResponse;
import com.eeasyshopping.authservice.dto.GoogleLoginRequest;
import com.eeasyshopping.authservice.dto.LoginRequest;
import com.eeasyshopping.authservice.dto.MessageResponse;
import com.eeasyshopping.authservice.dto.PasswordResetConfirmRequest;
import com.eeasyshopping.authservice.dto.PasswordResetRequest;
import com.eeasyshopping.authservice.dto.PasswordResetRequestResponse;
import com.eeasyshopping.authservice.dto.RefreshRequest;
import com.eeasyshopping.authservice.dto.RegisterRequest;
import com.eeasyshopping.authservice.dto.RegisterResponse;
import com.eeasyshopping.authservice.dto.VerifyEmailRequest;
import com.eeasyshopping.authservice.dto.VerifyEmailResponse;
import com.eeasyshopping.authservice.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/auth")
public class PublicAuthController {

    private final AuthService authService;

    public PublicAuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<RegisterResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/verify-email")
    public ResponseEntity<VerifyEmailResponse> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        return ResponseEntity.ok(authService.verifyEmail(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/google")
    public ResponseEntity<AuthResponse> loginWithGoogle(@RequestBody GoogleLoginRequest request) {
        return ResponseEntity.ok(authService.loginWithGoogle(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        return ResponseEntity.ok(authService.refresh(request));
    }

    @PostMapping("/password-reset/request")
    public ResponseEntity<PasswordResetRequestResponse> requestPasswordReset(
            @Valid @RequestBody PasswordResetRequest request
    ) {
        return ResponseEntity.ok(authService.requestPasswordReset(request));
    }

    @PostMapping("/password-reset/confirm")
    public ResponseEntity<MessageResponse> confirmPasswordReset(
            @Valid @RequestBody PasswordResetConfirmRequest request
    ) {
        return ResponseEntity.ok(authService.confirmPasswordReset(request));
    }
}
