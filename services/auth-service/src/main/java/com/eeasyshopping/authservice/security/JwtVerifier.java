package com.eeasyshopping.authservice.security;

import java.nio.charset.StandardCharsets;
import java.security.Signature;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Component
public class JwtVerifier {

    private final ObjectMapper objectMapper;
    private final JwtKeyProvider keyProvider;
    private final String expectedIssuer;

    public JwtVerifier(
            ObjectMapper objectMapper,
            JwtKeyProvider keyProvider,
            @Value("${app.jwt.issuer:eeasyshopping-auth}") String expectedIssuer
    ) {
        this.objectMapper = objectMapper;
        this.keyProvider = keyProvider;
        this.expectedIssuer = expectedIssuer;
    }

    public Optional<AuthenticatedUser> verify(String token) {
        if (keyProvider.getPublicKey() == null || token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                return Optional.empty();
            }
            byte[] headerBytes = Base64.getUrlDecoder().decode(parts[0]);
            Map<String, Object> header = objectMapper.readValue(headerBytes, new TypeReference<>() {
            });
            if (!"RS256".equals(header.get("alg"))) {
                return Optional.empty();
            }
            Signature sig = Signature.getInstance("SHA256withRSA");
            sig.initVerify(keyProvider.getPublicKey());
            sig.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.UTF_8));
            byte[] signatureBytes = Base64.getUrlDecoder().decode(parts[2]);
            if (!sig.verify(signatureBytes)) {
                return Optional.empty();
            }
            byte[] payloadBytes = Base64.getUrlDecoder().decode(parts[1]);
            Map<String, Object> claims = objectMapper.readValue(payloadBytes, new TypeReference<>() {
            });
            Object iss = claims.get("iss");
            if (expectedIssuer != null && !expectedIssuer.isBlank() && !expectedIssuer.equals(iss)) {
                return Optional.empty();
            }
            Number exp = (Number) claims.get("exp");
            if (exp == null || Instant.now().getEpochSecond() >= exp.longValue()) {
                return Optional.empty();
            }
            String sub = asString(claims.get("sub"));
            if (sub == null || sub.isBlank()) {
                return Optional.empty();
            }
            String email = asString(claims.get("email"));
            boolean emailVerified = Boolean.TRUE.equals(claims.get("emailVerified"));
            List<String> roles = asStringList(claims.get("roles"));
            List<String> permissions = asStringList(claims.get("permissions"));
            return Optional.of(new AuthenticatedUser(sub, email, emailVerified, roles, permissions));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    private String asString(Object value) {
        return value == null ? null : value.toString();
    }

    private List<String> asStringList(Object value) {
        List<String> result = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object item : list) {
                if (item != null) {
                    result.add(item.toString());
                }
            }
        }
        return result;
    }
}
