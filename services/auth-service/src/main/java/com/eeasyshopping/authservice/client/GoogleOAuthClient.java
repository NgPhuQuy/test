package com.eeasyshopping.authservice.client;

import com.eeasyshopping.authservice.common.ApiException;
import com.eeasyshopping.authservice.dto.GoogleLoginRequest;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Component
public class GoogleOAuthClient {

    public record GoogleProfile(String googleSub, String email, String fullName) {
    }

    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;
    private final String tokenUri;
    private final String tokenInfoUri;
    private final boolean mockEnabled;

    public GoogleOAuthClient(
            ObjectMapper objectMapper,
            @Value("${app.google.client-id:}") String clientId,
            @Value("${app.google.client-secret:}") String clientSecret,
            @Value("${app.google.redirect-uri:}") String redirectUri,
            @Value("${app.google.token-uri:https://oauth2.googleapis.com/token}") String tokenUri,
            @Value("${app.google.token-info-uri:https://oauth2.googleapis.com/tokeninfo}") String tokenInfoUri,
            @Value("${app.google.mock-enabled:false}") boolean mockEnabled
    ) {
        this.objectMapper = objectMapper;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirectUri = redirectUri;
        this.tokenUri = tokenUri;
        this.tokenInfoUri = tokenInfoUri;
        this.mockEnabled = mockEnabled;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.restClient = RestClient.builder()
                .requestFactory(factory)
                .build();
    }

    public GoogleProfile verifyAndExtract(GoogleLoginRequest request) {
        if (request == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID", "Thiếu thông tin đăng nhập Google.");
        }

        if (clientId == null || clientId.isBlank()) {
            if (!mockEnabled) {
                throw new ApiException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "SERVICE_UNAVAILABLE",
                        "Google OAuth chưa được cấu hình."
                );
            }
            return extractFromMockOrJwt(request);
        }

        String idToken = request.idToken();
        if ((idToken == null || idToken.isBlank()) && request.code() != null && !request.code().isBlank()) {
            idToken = exchangeCodeForIdToken(request.code());
        }
        if (idToken == null || idToken.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Không xác thực được Google token.");
        }
        return verifyIdTokenOnline(idToken);
    }

    private GoogleProfile extractFromMockOrJwt(GoogleLoginRequest request) {
        if (request.idToken() != null && !request.idToken().isBlank()) {
            Map<String, Object> claims = decodeJwtPayload(request.idToken());
            String email = asString(claims.get("email"));
            String sub = asString(claims.get("sub"));
            String name = asString(claims.get("name"));
            if (email != null && !email.isBlank()) {
                return new GoogleProfile(
                        isBlank(sub) ? "google-" + email.trim().toLowerCase() : sub,
                        email.trim().toLowerCase(),
                        isBlank(name) ? defaultName(email) : name.trim()
                );
            }
        }
        if (request.email() == null || request.email().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID", "Email Google không được để trống.");
        }
        String normalizedEmail = request.email().trim().toLowerCase();
        String sub = isBlank(request.googleSub()) ? "mock-google-" + normalizedEmail : request.googleSub().trim();
        String fullName = isBlank(request.fullName()) ? defaultName(normalizedEmail) : request.fullName().trim();
        return new GoogleProfile(sub, normalizedEmail, fullName);
    }

    private String exchangeCodeForIdToken(String code) {
        try {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("code", code);
            form.add("client_id", clientId);
            form.add("client_secret", clientSecret);
            form.add("redirect_uri", redirectUri);
            form.add("grant_type", "authorization_code");

            Map<String, Object> response = restClient.post()
                    .uri(tokenUri)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(new org.springframework.core.ParameterizedTypeReference<>() {
                    });
            return response == null ? null : asString(response.get("id_token"));
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Không đổi được mã xác thực Google.");
        }
    }

    private GoogleProfile verifyIdTokenOnline(String idToken) {
        try {
            Map<String, Object> tokenInfo = restClient.get()
                    .uri(tokenInfoUri + "?id_token={idToken}", idToken)
                    .retrieve()
                    .body(new org.springframework.core.ParameterizedTypeReference<>() {
                    });
            if (tokenInfo == null) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Google token không hợp lệ.");
            }
            String aud = asString(tokenInfo.get("aud"));
            if (!clientId.equals(aud)) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Google token không khớp clientId.");
            }
            String iss = asString(tokenInfo.get("iss"));
            if (!"https://accounts.google.com".equals(iss) && !"accounts.google.com".equals(iss)) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Google token issuer không hợp lệ.");
            }
            Object emailVerifiedObj = tokenInfo.get("email_verified");
            boolean emailVerified = Boolean.TRUE.equals(emailVerifiedObj)
                    || (emailVerifiedObj != null && "true".equalsIgnoreCase(emailVerifiedObj.toString()));
            if (!emailVerified) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Email Google chưa được xác thực.");
            }
            String email = asString(tokenInfo.get("email"));
            String sub = asString(tokenInfo.get("sub"));
            String name = asString(tokenInfo.get("name"));
            if (isBlank(email) || isBlank(sub)) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Google token thiếu thông tin người dùng.");
            }
            return new GoogleProfile(sub, email.trim().toLowerCase(), isBlank(name) ? defaultName(email) : name.trim());
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Xác thực Google thất bại.");
        }
    }

    private Map<String, Object> decodeJwtPayload(String jwt) {
        try {
            String[] parts = jwt.split("\\.");
            if (parts.length < 2) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID", "Google idToken không hợp lệ.");
            }
            byte[] decoded = Base64.getUrlDecoder().decode(parts[1]);
            return objectMapper.readValue(decoded, new TypeReference<>() {
            });
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID", "Không giải mã được Google idToken.");
        }
    }

    private String defaultName(String email) {
        int at = email.indexOf('@');
        return at > 0 ? email.substring(0, at) : email;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String asString(Object value) {
        return value == null ? null : value.toString();
    }
}
