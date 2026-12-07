package com.eeasyshopping.notificationservice.controller;

import com.eeasyshopping.notificationservice.common.ApiException;
import com.eeasyshopping.notificationservice.dto.DeviceTokenRequest;
import com.eeasyshopping.notificationservice.dto.DeviceTokenResponse;
import com.eeasyshopping.notificationservice.dto.NotificationEventRequest;
import com.eeasyshopping.notificationservice.dto.NotificationResponse;
import com.eeasyshopping.notificationservice.security.AuthenticatedUser;
import com.eeasyshopping.notificationservice.service.NotificationService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @PostMapping("/events")
    public ResponseEntity<NotificationResponse> ingestEvent(@Valid @RequestBody NotificationEventRequest request) {
        NotificationResponse response = notificationService.ingestEvent(request);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<NotificationResponse>> getMyNotifications(Authentication authentication) {
        String userId = extractUserId(authentication);
        return ResponseEntity.ok(notificationService.getUserNotifications(userId));
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<NotificationResponse> markAsRead(
            @PathVariable String id,
            Authentication authentication
    ) {
        String userId = extractUserId(authentication);
        return ResponseEntity.ok(notificationService.markAsRead(id, userId));
    }

    @PostMapping("/device-tokens")
    public ResponseEntity<DeviceTokenResponse> registerDeviceToken(
            @Valid @RequestBody DeviceTokenRequest request,
            Authentication authentication
    ) {
        String userId = extractUserId(authentication);
        DeviceTokenResponse response = notificationService.registerDeviceToken(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @DeleteMapping("/device-tokens/{id}")
    public ResponseEntity<Void> deleteDeviceToken(
            @PathVariable String id,
            Authentication authentication
    ) {
        String userId = extractUserId(authentication);
        notificationService.deleteDeviceToken(id, userId);
        return ResponseEntity.noContent().build();
    }

    private String extractUserId(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Chưa xác thực hoặc token không hợp lệ.");
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof AuthenticatedUser authenticatedUser) {
            return authenticatedUser.userId();
        }
        String name = authentication.getName();
        if (name == null || name.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Chưa xác thực hoặc token không hợp lệ.");
        }
        return name;
    }
}
