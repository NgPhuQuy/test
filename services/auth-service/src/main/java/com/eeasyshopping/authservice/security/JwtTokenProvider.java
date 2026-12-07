package com.eeasyshopping.authservice.security;

import java.nio.charset.StandardCharsets;
import java.security.Signature;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class JwtTokenProvider {

    private final ObjectMapper objectMapper;
    private final JwtKeyProvider keyProvider;
    private final String issuer;
    private final long accessTokenTtlSeconds;

    public JwtTokenProvider(
            ObjectMapper objectMapper,
            JwtKeyProvider keyProvider,
            @Value("${app.jwt.issuer:eeasyshopping-auth}") String issuer,
            @Value("${app.jwt.access-token-ttl-seconds:900}") long accessTokenTtlSeconds
    ) {
        this.objectMapper = objectMapper;
        this.keyProvider = keyProvider;
        this.issuer = issuer;
        this.accessTokenTtlSeconds = accessTokenTtlSeconds;
    }

    public String createAccessToken(
            String userId,
            String email,
            boolean emailVerified,
            List<String> roles,
            List<String> permissions
    ) {
        try {
            long now = Instant.now().getEpochSecond();
            Map<String, Object> header = new LinkedHashMap<>();
            header.put("alg", "RS256");
            header.put("typ", "JWT");

            Map<String, Object> claims = new LinkedHashMap<>();
            claims.put("sub", userId);
            claims.put("iss", issuer);
            claims.put("iat", now);
            claims.put("exp", now + accessTokenTtlSeconds);
            claims.put("jti", UUID.randomUUID().toString());
            claims.put("email", email);
            claims.put("emailVerified", emailVerified);
            claims.put("roles", roles);
            claims.put("permissions", permissions);

            Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
            String encodedHeader = encoder.encodeToString(objectMapper.writeValueAsBytes(header));
            String encodedPayload = encoder.encodeToString(objectMapper.writeValueAsBytes(claims));
            String signingInput = encodedHeader + "." + encodedPayload;

            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initSign(keyProvider.getPrivateKey());
            signature.update(signingInput.getBytes(StandardCharsets.UTF_8));
            String encodedSignature = encoder.encodeToString(signature.sign());

            return signingInput + "." + encodedSignature;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign RS256 JWT token", ex);
        }
    }

    public long getAccessTokenTtlSeconds() {
        return accessTokenTtlSeconds;
    }
}
