package com.eeasyshopping.shopservice.security;

import com.eeasyshopping.shopservice.common.ApiErrorResponse;
import com.eeasyshopping.shopservice.common.GlobalExceptionHandler;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.LocalDateTime;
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
                        .requestMatchers(HttpMethod.GET, "/api/public/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/media/upload").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/seller-applications")
                        .hasAuthority("SELLER_APPLICATION_CREATE")
                        .requestMatchers(HttpMethod.GET, "/api/seller-applications/me")
                        .hasAuthority("SELLER_APPLICATION_READ_SELF")
                        .requestMatchers(HttpMethod.GET, "/api/seller-applications")
                        .hasAuthority("SELLER_APPLICATION_READ_ALL")
                        .requestMatchers(HttpMethod.POST, "/api/seller-applications/*/approve")
                        .hasAuthority("SELLER_APPLICATION_REVIEW")
                        .requestMatchers(HttpMethod.POST, "/api/seller-applications/*/reject")
                        .hasAuthority("SELLER_APPLICATION_REVIEW")
                        .requestMatchers(HttpMethod.POST, "/api/shops")
                        .hasAuthority("SHOP_CREATE")
                        .requestMatchers(HttpMethod.GET, "/api/shops/me")
                        .hasAuthority("SHOP_READ_SELF")
                        .requestMatchers(HttpMethod.PATCH, "/api/shops/*/status")
                        .hasAuthority("SHOP_MANAGE_ALL")
                        .requestMatchers(HttpMethod.PATCH, "/api/shops/*")
                        .hasAuthority("SHOP_MANAGE_SELF")
                        .requestMatchers(HttpMethod.POST, "/api/categories")
                        .hasAuthority("CATEGORY_MANAGE")
                        .requestMatchers(HttpMethod.PATCH, "/api/categories/*")
                        .hasAuthority("CATEGORY_MANAGE")
                        .requestMatchers(HttpMethod.DELETE, "/api/categories/*")
                        .hasAuthority("CATEGORY_MANAGE")
                        .requestMatchers(HttpMethod.POST, "/api/shops/*/products")
                        .hasAuthority("PRODUCT_MANAGE_SELF")
                        .requestMatchers(HttpMethod.GET, "/api/shops/*/products")
                        .hasAuthority("PRODUCT_MANAGE_SELF")
                        .requestMatchers(HttpMethod.PATCH, "/api/products/*/moderate")
                        .hasAuthority("PRODUCT_MODERATE")
                        .requestMatchers(HttpMethod.PATCH, "/api/products/*")
                        .hasAuthority("PRODUCT_MANAGE_SELF")
                        .requestMatchers(HttpMethod.DELETE, "/api/products/*")
                        .hasAuthority("PRODUCT_MANAGE_SELF")
                        .requestMatchers(HttpMethod.POST, "/api/products/*/skus")
                        .hasAuthority("PRODUCT_MANAGE_SELF")
                        .requestMatchers(HttpMethod.PATCH, "/api/skus/*")
                        .hasAuthority("PRODUCT_MANAGE_SELF")
                        .requestMatchers(HttpMethod.DELETE, "/api/skus/*")
                        .hasAuthority("PRODUCT_MANAGE_SELF")
                        .requestMatchers(HttpMethod.PUT, "/api/skus/*/inventory")
                        .hasAuthority("INVENTORY_MANAGE_SELF")
                        .requestMatchers(HttpMethod.POST, "/api/shops/*/collections")
                        .hasAuthority("COLLECTION_MANAGE_SELF")
                        .requestMatchers(HttpMethod.GET, "/api/shops/*/collections")
                        .hasAuthority("COLLECTION_MANAGE_SELF")
                        .requestMatchers(HttpMethod.PATCH, "/api/collections/*")
                        .hasAuthority("COLLECTION_MANAGE_SELF")
                        .requestMatchers(HttpMethod.DELETE, "/api/collections/*")
                        .hasAuthority("COLLECTION_MANAGE_SELF")
                        .requestMatchers(HttpMethod.POST, "/api/collections/*/products")
                        .hasAuthority("COLLECTION_MANAGE_SELF")
                        .requestMatchers(HttpMethod.DELETE, "/api/collections/*/products/*")
                        .hasAuthority("COLLECTION_MANAGE_SELF")
                        .requestMatchers(HttpMethod.POST, "/api/skus/batch-get")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/inventory/reservations")
                        .hasAuthority(JwtAndServiceAuthFilter.SYSTEM_EVENT_INGEST)
                        .requestMatchers(HttpMethod.POST, "/api/inventory/reservations/*/commit")
                        .hasAuthority(JwtAndServiceAuthFilter.SYSTEM_EVENT_INGEST)
                        .requestMatchers(HttpMethod.POST, "/api/inventory/reservations/*/release")
                        .hasAuthority(JwtAndServiceAuthFilter.SYSTEM_EVENT_INGEST)
                        .requestMatchers(HttpMethod.POST, "/api/inventory/reservations/*/restock")
                        .hasAuthority(JwtAndServiceAuthFilter.SYSTEM_EVENT_INGEST)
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
                LocalDateTime.now(GlobalExceptionHandler.ZONE_VN)
        );
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
