package com.eeasyshopping.apigateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions;
import org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions;
import org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions;
import org.springframework.cloud.gateway.server.mvc.predicate.GatewayRequestPredicates;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * Programmatic Spring Cloud Gateway Server WebMVC routes to all backend microservices.
 */
@Configuration
public class GatewayRoutesConfig {

    @Bean
    public RouterFunction<ServerResponse> gatewayRoutes(
            @Value("${app.routes.auth-url:http://localhost:8081}") String authUrl,
            @Value("${app.routes.shop-url:http://localhost:8082}") String shopUrl,
            @Value("${app.routes.cart-url:http://localhost:8083}") String cartUrl,
            @Value("${app.routes.order-url:http://localhost:8084}") String orderUrl,
            @Value("${app.routes.payment-url:http://localhost:8085}") String paymentUrl,
            @Value("${app.routes.notification-url:http://localhost:8086}") String notificationUrl,
            @Value("${app.routes.audit-url:http://localhost:8087}") String auditUrl
    ) {
        return routeTo("auth-service", authUrl,
                        "/api/public/auth/**",
                        "/api/auth/**",
                        "/api/users/**",
                        "/api/addresses/**",
                        "/api/roles/**")
                .and(routeTo("shop-service", shopUrl,
                        "/api/public/products/**",
                        "/api/public/shops/**",
                        "/api/public/categories/**",
                        "/api/seller-applications/**",
                        "/api/shops/**",
                        "/api/products/**",
                        "/api/skus/**",
                        "/api/categories/**",
                        "/api/collections/**",
                        "/api/media/**"))
                .and(routeTo("cart-service", cartUrl,
                        "/api/cart",
                        "/api/cart/**"))
                .and(routeTo("order-service", orderUrl,
                        "/api/orders",
                        "/api/orders/**",
                        "/api/seller/orders",
                        "/api/seller/orders/**"))
                .and(routeTo("payment-service", paymentUrl,
                        "/api/public/payments/**",
                        "/api/payments",
                        "/api/payments/**"))
                .and(routeTo("notification-service", notificationUrl,
                        "/api/notifications",
                        "/api/notifications/**"))
                .and(routeTo("audit-service", auditUrl,
                        "/api/audit/**"));
    }

    private RouterFunction<ServerResponse> routeTo(String routeId, String targetUrl, String... paths) {
        return GatewayRouterFunctions.route(routeId)
                .route(GatewayRequestPredicates.path(paths), HandlerFunctions.http())
                .before(BeforeFilterFunctions.uri(targetUrl))
                .build();
    }
}
