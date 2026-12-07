package com.eeasyshopping.notificationservice.security;

import com.eeasyshopping.notificationservice.common.ApiErrorResponse;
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
    private static final String NOTIFICATION_READ_SELF = "NOTIFICATION_READ_SELF";
    private static final String NOTIFICATION_MANAGE_SELF = "NOTIFICATION_MANAGE_SELF";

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
                        .requestMatchers(HttpMethod.POST, "/api/notifications/events")
                        .hasAuthority(JwtAndServiceAuthFilter.SYSTEM_EVENT_INGEST)
                        .requestMatchers(HttpMethod.GET, "/api/notifications")
                        .hasAuthority(NOTIFICATION_READ_SELF)
                        .requestMatchers(HttpMethod.PATCH, "/api/notifications/*/read")
                        .hasAuthority(NOTIFICATION_MANAGE_SELF)
                        .requestMatchers(HttpMethod.POST, "/api/notifications/device-tokens")
                        .hasAuthority(NOTIFICATION_MANAGE_SELF)
                        .requestMatchers(HttpMethod.DELETE, "/api/notifications/device-tokens/*")
                        .hasAuthority(NOTIFICATION_MANAGE_SELF)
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
