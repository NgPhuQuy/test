package com.eeasyshopping.apigateway.common;

import java.time.LocalDateTime;

/**
 * Standard error response payload returned by the gateway.
 */
public record ApiErrorResponse(
        int status,
        String error,
        String message,
        LocalDateTime timestamp
) {
}
