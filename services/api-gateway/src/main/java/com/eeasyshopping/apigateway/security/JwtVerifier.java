package com.eeasyshopping.apigateway.security;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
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

/**
 * Pure-JDK RS256 JWT verifier that validates signature, issuer, expiration, and subject.
 */
@Component
public class JwtVerifier {

    private final ObjectMapper objectMapper;
    private final String expectedIssuer;
    private final PublicKey publicKey;

    public JwtVerifier(
            ObjectMapper objectMapper,
            @Value("${app.jwt.public-key-base64:}") String publicKeyBase64,
            @Value("${app.jwt.issuer:eeasyshopping-auth}") String expectedIssuer
    ) {
        this.objectMapper = objectMapper;
        this.expectedIssuer = expectedIssuer;
        this.publicKey = parsePublicKey(publicKeyBase64);
    }

    public Optional<AuthenticatedUser> verify(String token) {
        if (publicKey == null || token == null || token.isBlank()) {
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
            sig.initVerify(publicKey);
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
            Object expObj = claims.get("exp");
            if (!(expObj instanceof Number exp) || Instant.now().getEpochSecond() >= exp.longValue()) {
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

    private PublicKey parsePublicKey(String base64) {
        if (base64 == null || base64.isBlank()) {
            return null;
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(base64.trim());
            X509EncodedKeySpec spec = new X509EncodedKeySpec(decoded);
            return KeyFactory.getInstance("RSA").generatePublic(spec);
        } catch (Exception ex) {
            throw new IllegalStateException("Invalid JWT RSA public key configuration", ex);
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
