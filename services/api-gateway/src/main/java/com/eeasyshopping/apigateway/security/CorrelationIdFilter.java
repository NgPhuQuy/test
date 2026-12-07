package com.eeasyshopping.apigateway.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Ensures every request has a correlation ID in MDC, wrapped request headers, and response headers.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class CorrelationIdFilter extends OncePerRequestFilter {

    public static final String MDC_KEY = "correlationId";
    private final String headerName;

    public CorrelationIdFilter(@Value("${app.correlation.header:X-Correlation-Id}") String headerName) {
        this.headerName = headerName;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String correlationId = request.getHeader(headerName);
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = UUID.randomUUID().toString();
        }
        MDC.put(MDC_KEY, correlationId);
        response.setHeader(headerName, correlationId);
        HttpServletRequest wrappedRequest = new CorrelationIdRequestWrapper(request, headerName, correlationId);
        HttpServletResponse wrappedResponse = new CorrelationIdResponseWrapper(response, headerName, correlationId);
        try {
            filterChain.doFilter(wrappedRequest, wrappedResponse);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }

    private static final class CorrelationIdRequestWrapper extends HttpServletRequestWrapper {

        private final String headerName;
        private final String correlationId;

        private CorrelationIdRequestWrapper(
                HttpServletRequest request,
                String headerName,
                String correlationId
        ) {
            super(request);
            this.headerName = headerName;
            this.correlationId = correlationId;
        }

        @Override
        public String getHeader(String name) {
            if (headerName.equalsIgnoreCase(name)) {
                return correlationId;
            }
            return super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            if (headerName.equalsIgnoreCase(name)) {
                return Collections.enumeration(List.of(correlationId));
            }
            return super.getHeaders(name);
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            List<String> names = new ArrayList<>();
            boolean present = false;
            Enumeration<String> existing = super.getHeaderNames();
            if (existing != null) {
                while (existing.hasMoreElements()) {
                    String name = existing.nextElement();
                    if (headerName.equalsIgnoreCase(name)) {
                        present = true;
                    }
                    names.add(name);
                }
            }
            if (!present) {
                names.add(headerName);
            }
            return Collections.enumeration(names);
        }
    }

    private static final class CorrelationIdResponseWrapper extends HttpServletResponseWrapper {

        private final String headerName;
        private final String correlationId;

        private CorrelationIdResponseWrapper(
                HttpServletResponse response,
                String headerName,
                String correlationId
        ) {
            super(response);
            this.headerName = headerName;
            this.correlationId = correlationId;
        }

        @Override
        public void addHeader(String name, String value) {
            if (headerName.equalsIgnoreCase(name)) {
                super.setHeader(headerName, correlationId);
                return;
            }
            super.addHeader(name, value);
        }

        @Override
        public void setHeader(String name, String value) {
            if (headerName.equalsIgnoreCase(name)) {
                super.setHeader(headerName, correlationId);
                return;
            }
            super.setHeader(name, value);
        }
    }
}
