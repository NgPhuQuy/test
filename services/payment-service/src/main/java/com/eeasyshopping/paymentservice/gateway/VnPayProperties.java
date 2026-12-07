package com.eeasyshopping.paymentservice.gateway;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class VnPayProperties {

    public static final String DEFAULT_PAY_URL = "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html";
    public static final String DEFAULT_API_URL = "https://sandbox.vnpayment.vn/merchant_webapi/api/transaction";
    public static final String DEFAULT_RETURN_URL = "http://localhost:8080/api/public/payments/vnpay/return";

    private final String tmnCode;
    private final String hashSecret;
    private final String payUrl;
    private final String apiUrl;
    private final String returnUrl;

    public VnPayProperties(
            @Value("${app.vnpay.tmn-code:}") String tmnCode,
            @Value("${app.vnpay.hash-secret:}") String hashSecret,
            @Value("${app.vnpay.pay-url:https://sandbox.vnpayment.vn/paymentv2/vpcpay.html}") String payUrl,
            @Value("${app.vnpay.api-url:https://sandbox.vnpayment.vn/merchant_webapi/api/transaction}") String apiUrl,
            @Value("${app.vnpay.return-url:http://localhost:8080/api/public/payments/vnpay/return}") String returnUrl
    ) {
        this.tmnCode = trimToEmpty(tmnCode);
        this.hashSecret = trimToEmpty(hashSecret);
        this.payUrl = fallbackIfBlank(payUrl, DEFAULT_PAY_URL);
        this.apiUrl = fallbackIfBlank(apiUrl, DEFAULT_API_URL);
        this.returnUrl = fallbackIfBlank(returnUrl, DEFAULT_RETURN_URL);
    }

    public String getTmnCode() {
        return tmnCode;
    }

    public String getHashSecret() {
        return hashSecret;
    }

    public String getPayUrl() {
        return payUrl;
    }

    public String getApiUrl() {
        return apiUrl;
    }

    public String getReturnUrl() {
        return returnUrl;
    }

    private String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private String fallbackIfBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
