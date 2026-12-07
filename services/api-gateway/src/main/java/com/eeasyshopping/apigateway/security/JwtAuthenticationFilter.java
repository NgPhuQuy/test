package com.eeasyshopping.apigateway.security;

import com.eeasyshopping.apigateway.common.ApiErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ServletRequestPathUtils;
import org.springframework.web.util.UriUtils;
import tools.jackson.databind.ObjectMapper;

/**
 * Enforces path canonicalization, JWT authentication on protected routes, and actuator restrictions.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 3)
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtVerifier jwtVerifier;
    private final ObjectMapper objectMapper;

    public JwtAuthenticationFilter(JwtVerifier jwtVerifier, ObjectMapper objectMapper) {
        this.jwtVerifier = jwtVerifier;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (hasSuspiciousPath(request.getRequestURI())) {
            writeError(response, HttpStatus.BAD_REQUEST, "INVALID",
                    "Đường dẫn yêu cầu không hợp lệ.");
            return;
        }

        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = ServletRequestPathUtils.parseAndCache(request).pathWithinApplication().value();
        if ("/actuator/health".equals(path)) {
            filterChain.doFilter(request, response);
            return;
        }
        if ("/actuator".equals(path) || path.startsWith("/actuator/")) {
            writeError(response, HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Truy cập actuator endpoint này bị từ chối.");
            return;
        }
        if ("/api/public".equals(path) || path.startsWith("/api/public/")) {
            filterChain.doFilter(request, response);
            return;
        }

        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || authHeader.length() <= BEARER_PREFIX.length()
                || !authHeader.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            writeError(response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                    "Chưa xác thực hoặc token không hợp lệ.");
            return;
        }
        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        if (jwtVerifier.verify(token).isEmpty()) {
            writeError(response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                    "Chưa xác thực hoặc token không hợp lệ.");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean hasSuspiciousPath(String rawUri) {
        if (rawUri == null || rawUri.isEmpty()) {
            return true;
        }
        if (containsSuspiciousSequence(rawUri)) {
            return true;
        }
        try {
            String decodedOnce = UriUtils.decode(rawUri, StandardCharsets.UTF_8);
            if (containsSuspiciousSequence(decodedOnce)) {
                return true;
            }
            if (decodedOnce.indexOf('%') >= 0) {
                String decodedTwice = UriUtils.decode(decodedOnce, StandardCharsets.UTF_8);
                if (containsSuspiciousSequence(decodedTwice)) {
                    return true;
                }
            }
            return false;
        } catch (IllegalArgumentException ex) {
            return true;
        }
    }

    private boolean containsSuspiciousSequence(String value) {
        return value.contains(";")
                || value.contains("..")
                || value.contains("\\")
                || value.contains("//");
    }

    private void writeError(
            HttpServletResponse response,
            HttpStatus status,
            String error,
            String message
    ) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        ApiErrorResponse body = new ApiErrorResponse(
                status.value(),
                error,
                message,
                LocalDateTime.now(ZONE_VN)
        );
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
