package com.eeasyshopping.notificationservice.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtAndServiceAuthFilter extends OncePerRequestFilter {

    public static final String SERVICE_TOKEN_HEADER = "X-Service-Token";
    public static final String SYSTEM_EVENT_INGEST = "SYSTEM_EVENT_INGEST";

    private final JwtVerifier jwtVerifier;
    private final String expectedServiceToken;

    public JwtAndServiceAuthFilter(
            JwtVerifier jwtVerifier,
            @Value("${app.service-auth.token:}") String expectedServiceToken
    ) {
        this.jwtVerifier = jwtVerifier;
        this.expectedServiceToken = expectedServiceToken;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        List<GrantedAuthority> authorities = new ArrayList<>();
        Object principal = null;

        String serviceToken = request.getHeader(SERVICE_TOKEN_HEADER);
        boolean serviceAuthenticated = isValidServiceToken(serviceToken);
        if (serviceAuthenticated) {
            authorities.add(new SimpleGrantedAuthority(SYSTEM_EVENT_INGEST));
            principal = "internal-service";
        }

        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7).trim();
            Optional<AuthenticatedUser> userOpt = jwtVerifier.verify(token);
            if (userOpt.isPresent()) {
                AuthenticatedUser user = userOpt.get();
                principal = user;
                for (String role : user.roles()) {
                    if (!SYSTEM_EVENT_INGEST.equals(role)) {
                        authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
                    }
                }
                for (String perm : user.permissions()) {
                    if (!SYSTEM_EVENT_INGEST.equals(perm)) {
                        authorities.add(new SimpleGrantedAuthority(perm));
                    }
                }
            } else if (!serviceAuthenticated) {
                SecurityContextHolder.clearContext();
                filterChain.doFilter(request, response);
                return;
            }
        }

        if (principal != null) {
            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                    principal, null, authorities
            );
            SecurityContextHolder.getContext().setAuthentication(auth);
        }

        filterChain.doFilter(request, response);
    }

    private boolean isValidServiceToken(String candidate) {
        if (expectedServiceToken == null || expectedServiceToken.isBlank() || candidate == null) {
            return false;
        }
        return MessageDigest.isEqual(
                expectedServiceToken.getBytes(StandardCharsets.UTF_8),
                candidate.getBytes(StandardCharsets.UTF_8)
        );
    }
}
