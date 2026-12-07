package com.eeasyshopping.paymentservice.gateway;

import com.eeasyshopping.paymentservice.domain.Payment;
import java.util.Map;

public interface PaymentGateway {

    String providerCode();

    String buildPaymentUrl(Payment payment, String clientIp);

    CallbackVerificationResult verifyCallback(Map<String, String> params);
}
