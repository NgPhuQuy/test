package com.eeasyshopping.paymentservice.controller;

import com.eeasyshopping.paymentservice.common.ApiException;
import com.eeasyshopping.paymentservice.dto.CreatePaymentRequest;
import com.eeasyshopping.paymentservice.dto.PaymentCreateResult;
import com.eeasyshopping.paymentservice.dto.PaymentResponse;
import com.eeasyshopping.paymentservice.dto.ProvidersResponse;
import com.eeasyshopping.paymentservice.security.AuthenticatedUser;
import com.eeasyshopping.paymentservice.security.JwtAndServiceAuthFilter;
import com.eeasyshopping.paymentservice.service.PaymentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    public ResponseEntity<PaymentResponse> createPayment(
            @Valid @RequestBody CreatePaymentRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        boolean isSystemCaller = hasSystemAuthority(authentication);
        String effectiveUserId = resolveEffectiveUserIdForCreate(request, authentication, isSystemCaller);
        String clientIp = extractClientIp(httpRequest);

        PaymentCreateResult result = paymentService.createPayment(
                request, effectiveUserId, isSystemCaller, clientIp
        );
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.payment());
    }

    @GetMapping("/providers")
    public ResponseEntity<ProvidersResponse> listProviders() {
        return ResponseEntity.ok(paymentService.listProviders());
    }

    @GetMapping("/by-order/{orderId}")
    public ResponseEntity<PaymentResponse> getPaymentByOrderId(
            @PathVariable String orderId,
            Authentication authentication
    ) {
        boolean isSystemCaller = hasSystemAuthority(authentication);
        String requesterId = extractUserId(authentication);
        return ResponseEntity.ok(paymentService.getPaymentByOrderId(orderId, requesterId, isSystemCaller));
    }

    @GetMapping("/{paymentId}")
    public ResponseEntity<PaymentResponse> getPaymentById(
            @PathVariable String paymentId,
            Authentication authentication
    ) {
        boolean isSystemCaller = hasSystemAuthority(authentication);
        String requesterId = extractUserId(authentication);
        return ResponseEntity.ok(paymentService.getPaymentById(paymentId, requesterId, isSystemCaller));
    }

    private boolean hasSystemAuthority(Authentication authentication) {
        if (authentication == null) {
            return false;
        }
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            if (JwtAndServiceAuthFilter.SYSTEM_EVENT_INGEST.equals(authority.getAuthority())) {
                return true;
            }
        }
        return false;
    }

    private String resolveEffectiveUserIdForCreate(
            CreatePaymentRequest request,
            Authentication authentication,
            boolean isSystemCaller
    ) {
        if (isSystemCaller) {
            if (request.userId() != null && !request.userId().isBlank()) {
                return request.userId().trim();
            }
            String fromAuth = extractUserId(authentication);
            if (fromAuth != null && !"internal-service".equals(fromAuth)) {
                return fromAuth;
            }
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID",
                    "userId không được để trống khi gọi từ dịch vụ nội bộ."
            );
        }
        String jwtUserId = extractUserId(authentication);
        if (jwtUserId == null || jwtUserId.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Không xác định được danh tính người dùng.");
        }
        return jwtUserId;
    }

    private String extractUserId(Authentication authentication) {
        if (authentication == null) {
            return null;
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof AuthenticatedUser user) {
            return user.userId();
        }
        if (principal instanceof UserDetails details) {
            return details.getUsername();
        }
        if (principal instanceof String text) {
            return text;
        }
        return authentication.getName();
    }

    private String extractClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded;
        }
        return request.getRemoteAddr();
    }
}
