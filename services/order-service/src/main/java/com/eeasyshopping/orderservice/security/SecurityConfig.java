package com.eeasyshopping.orderservice.security;

import com.eeasyshopping.orderservice.common.ApiErrorResponse;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import tools.jackson.databind.ObjectMapper;

@Configuration
public class SecurityConfig {

    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAndServiceAuthFilter jwtAndServiceAuthFilter,
            ObjectMapper objectMapper
    ) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(eh -> eh
                        .authenticationEntryPoint((req, res, ex) ->
                                writeError(res, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                                        "Chưa xác thực hoặc token không hợp lệ.", objectMapper))
                        .accessDeniedHandler((req, res, ex) ->
                                writeError(res, HttpStatus.FORBIDDEN, "FORBIDDEN",
                                        "Bạn không có quyền thực hiện thao tác này.", objectMapper))
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/orders/checkout")
                        .hasAuthority("ORDER_CREATE")
                        .requestMatchers(HttpMethod.POST, "/api/orders/events/payment-result")
                        .hasAuthority(JwtAndServiceAuthFilter.SYSTEM_EVENT_INGEST)
                        .requestMatchers(HttpMethod.POST, "/api/orders/*/cancel")
                        .hasAuthority("ORDER_CANCEL_SELF")
                        .requestMatchers(HttpMethod.GET, "/api/orders")
                        .hasAuthority("ORDER_READ_SELF")
                        .requestMatchers(HttpMethod.GET, "/api/orders/*")
                        .hasAnyAuthority("ORDER_READ_SELF", "ORDER_READ_ALL")
                        .requestMatchers(HttpMethod.GET, "/api/seller/orders")
                        .hasAuthority("SELLER_ORDER_READ_SELF")
                        .requestMatchers(HttpMethod.PATCH, "/api/seller/orders/*/status")
                        .hasAuthority("SELLER_ORDER_MANAGE_SELF")
                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtAndServiceAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    private void writeError(
            HttpServletResponse response,
            HttpStatus status,
            String error,
            String message,
            ObjectMapper objectMapper
    ) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        ApiErrorResponse body = new ApiErrorResponse(
                status.value(),
                error,
                message,
                LocalDateTime.now(ZONE_VN)
        );
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
