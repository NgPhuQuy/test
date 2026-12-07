package com.eeasyshopping.paymentservice.gateway;

public record CallbackVerificationResult(
        boolean signatureValid,
        String txnRef,
        String providerRef,
        String rawAmount,
        String responseCode,
        String transactionStatus
) {
}
