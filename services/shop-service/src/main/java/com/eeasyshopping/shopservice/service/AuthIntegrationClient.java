package com.eeasyshopping.shopservice.service;

import com.eeasyshopping.shopservice.common.ApiException;
import com.eeasyshopping.shopservice.security.CorrelationIdFilter;
import com.eeasyshopping.shopservice.security.JwtAndServiceAuthFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class AuthIntegrationClient {

    private static final Logger LOG = LoggerFactory.getLogger(AuthIntegrationClient.class);

    private final RestClient restClient;
    private final String authUrl;
    private final String serviceToken;
    private final String correlationHeader;

    public AuthIntegrationClient(
            @Value("${app.services.auth-url:http://localhost:8081}") String authUrl,
            @Value("${app.service-auth.token:}") String serviceToken,
            @Value("${app.correlation.header:X-Correlation-Id}") String correlationHeader
    ) {
        this.restClient = RestClient.builder().build();
        this.authUrl = trimTrailingSlash(authUrl);
        this.serviceToken = serviceToken;
        this.correlationHeader = correlationHeader;
    }

    public void grantSellerRole(String userId) {
        String url = authUrl + "/api/users/" + userId + "/roles/SELLER";
        try {
            RestClient.RequestBodySpec spec = restClient.post()
                    .uri(url)
                    .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, serviceToken);
            String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
            if (correlationId != null && !correlationId.isBlank()) {
                spec.header(correlationHeader, correlationId);
            }
            spec.retrieve().toBodilessEntity();
        } catch (RestClientException ex) {
            LOG.error("Failed to grant SELLER role in auth-service for userId={}", userId, ex);
            throw ApiException.serviceUnavailable("Không thể cấp quyền SELLER từ Auth Service.");
        }
    }

    private String trimTrailingSlash(String value) {
        if (value == null) {
            return "";
        }
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
