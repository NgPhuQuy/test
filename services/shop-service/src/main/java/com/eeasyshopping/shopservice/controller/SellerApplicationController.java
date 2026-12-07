package com.eeasyshopping.shopservice.controller;

import com.eeasyshopping.shopservice.dto.CreateSellerApplicationRequest;
import com.eeasyshopping.shopservice.dto.RejectSellerApplicationRequest;
import com.eeasyshopping.shopservice.dto.SellerApplicationResponse;
import com.eeasyshopping.shopservice.security.AuthenticatedUser;
import com.eeasyshopping.shopservice.security.SecurityUtils;
import com.eeasyshopping.shopservice.service.SellerApplicationService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/seller-applications")
public class SellerApplicationController {

    private final SellerApplicationService service;

    public SellerApplicationController(SellerApplicationService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<SellerApplicationResponse> create(
            Authentication authentication,
            @Valid @RequestBody CreateSellerApplicationRequest request
    ) {
        AuthenticatedUser user = SecurityUtils.requireVerifiedUser(authentication);
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(user, request));
    }

    @GetMapping("/me")
    public ResponseEntity<List<SellerApplicationResponse>> getMyApplications(Authentication authentication) {
        AuthenticatedUser user = SecurityUtils.requireUser(authentication);
        return ResponseEntity.ok(service.getMyApplications(user.userId()));
    }

    @GetMapping
    public ResponseEntity<Page<SellerApplicationResponse>> listAll(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(service.listAll(status, page, size));
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<SellerApplicationResponse> approve(
            Authentication authentication,
            @PathVariable String id
    ) {
        AuthenticatedUser reviewer = SecurityUtils.requireUser(authentication);
        return ResponseEntity.ok(service.approve(id, reviewer));
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<SellerApplicationResponse> reject(
            Authentication authentication,
            @PathVariable String id,
            @Valid @RequestBody RejectSellerApplicationRequest request
    ) {
        AuthenticatedUser reviewer = SecurityUtils.requireUser(authentication);
        return ResponseEntity.ok(service.reject(id, request, reviewer));
    }
}
