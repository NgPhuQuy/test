package com.eeasyshopping.paymentservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.eeasyshopping.paymentservice.common.ApiException;
import com.eeasyshopping.paymentservice.domain.Payment;
import com.eeasyshopping.paymentservice.domain.PaymentStatus;
import com.eeasyshopping.paymentservice.gateway.CallbackVerificationResult;
import com.eeasyshopping.paymentservice.gateway.PaymentGatewayRegistry;
import com.eeasyshopping.paymentservice.gateway.VnPayGateway;
import com.eeasyshopping.paymentservice.gateway.VnPayProperties;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class VnPayGatewayTests {

    @Test
    void propertiesDoNotFallbackSecretsWhenBlank() {
        VnPayProperties props = new VnPayProperties("", "   ", null, "", " ");
        assertEquals("", props.getTmnCode());
        assertEquals("", props.getHashSecret());
        assertEquals(VnPayProperties.DEFAULT_PAY_URL, props.getPayUrl());
        assertEquals(VnPayProperties.DEFAULT_API_URL, props.getApiUrl());
        assertEquals(VnPayProperties.DEFAULT_RETURN_URL, props.getReturnUrl());
    }

    @Test
    void buildPaymentUrlThrows503WhenTmnCodeOrHashSecretBlank() {
        Payment payment = Payment.builder()
                .id("pay-1")
                .orderId("ord-1")
                .userId("user-1")
                .amount(new BigDecimal("150000.00"))
                .currency("VND")
                .providerCode("VNPAY")
                .status(PaymentStatus.PENDING)
                .idempotencyKey("idem-1")
                .txnRef("TXN123456")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        VnPayGateway missingTmn = new VnPayGateway(new VnPayProperties("", "SECRET", "", "", ""));
        ApiException tmnEx = assertThrows(ApiException.class, () -> missingTmn.buildPaymentUrl(payment, "127.0.0.1"));
        assertEquals(503, tmnEx.getStatus().value());
        assertEquals("SERVICE_UNAVAILABLE", tmnEx.getErrorCode());

        VnPayGateway missingSecret = new VnPayGateway(new VnPayProperties("TMN", "  ", "", "", ""));
        ApiException secretEx = assertThrows(
                ApiException.class,
                () -> missingSecret.buildPaymentUrl(payment, "127.0.0.1")
        );
        assertEquals(503, secretEx.getStatus().value());
        assertEquals("SERVICE_UNAVAILABLE", secretEx.getErrorCode());
    }

    @Test
    void verifyCallbackFailsClosedWhenHashSecretBlank() {
        VnPayGateway gateway = new VnPayGateway(new VnPayProperties("TEST_TMN", "", "", "", ""));
        Map<String, String> params = new LinkedHashMap<>();
        params.put("vnp_TxnRef", "TXN123456");
        params.put("vnp_Amount", "15000000");
        params.put("vnp_ResponseCode", "00");
        params.put("vnp_TransactionStatus", "00");
        params.put("vnp_SecureHash", "any-hash");

        CallbackVerificationResult result = gateway.verifyCallback(params);
        assertFalse(result.signatureValid());
        assertEquals("TXN123456", result.txnRef());
    }

    @Test
    void buildPaymentUrlAndVerifySignatureRoundTrip() {
        VnPayProperties props = new VnPayProperties(
                "TEST_TMN",
                "TEST_SECRET_KEY_12345",
                "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html",
                "https://sandbox.vnpayment.vn/merchant_webapi/api/transaction",
                "http://localhost:8080/api/public/payments/vnpay/return"
        );
        VnPayGateway gateway = new VnPayGateway(props);

        Payment payment = Payment.builder()
                .id("pay-1")
                .orderId("ord-1")
                .userId("user-1")
                .amount(new BigDecimal("150000.00"))
                .currency("VND")
                .providerCode("VNPAY")
                .status(PaymentStatus.PENDING)
                .idempotencyKey("idem-1")
                .txnRef("TXN123456")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        String url = gateway.buildPaymentUrl(payment, "10.0.0.5, 192.168.1.1");
        Map<String, String> queryParams = parseQueryParams(url);

        assertEquals("TEST_TMN", queryParams.get("vnp_TmnCode"));
        assertEquals("15000000", queryParams.get("vnp_Amount"));
        assertEquals("TXN123456", queryParams.get("vnp_TxnRef"));
        assertEquals("10.0.0.5", queryParams.get("vnp_IpAddr"));

        CallbackVerificationResult validResult = gateway.verifyCallback(queryParams);
        assertTrue(validResult.signatureValid());
        assertEquals("TXN123456", validResult.txnRef());
        assertEquals("15000000", validResult.rawAmount());

        Map<String, String> withHashType = new LinkedHashMap<>(queryParams);
        withHashType.put("vnp_SecureHashType", "HMACSHA512");
        assertTrue(gateway.verifyCallback(withHashType).signatureValid());

        Map<String, String> tampered = new LinkedHashMap<>(queryParams);
        tampered.put("vnp_Amount", "100");
        assertFalse(gateway.verifyCallback(tampered).signatureValid());
    }

    @Test
    void registryRejectsUnsupportedProvider() {
        VnPayGateway vnPayGateway = new VnPayGateway(new VnPayProperties("", "", "", "", ""));
        PaymentGatewayRegistry registry = new PaymentGatewayRegistry(List.of(vnPayGateway));

        assertEquals("VNPAY", registry.getRequired("vnpay").providerCode());
        assertEquals(List.of("VNPAY"), registry.listProviderCodes());

        ApiException ex = assertThrows(ApiException.class, () -> registry.getRequired("MOMO"));
        assertEquals(400, ex.getStatus().value());
        assertEquals("INVALID", ex.getErrorCode());
    }

    private Map<String, String> parseQueryParams(String url) {
        String query = URI.create(url).getRawQuery();
        Map<String, String> params = new LinkedHashMap<>();
        for (String pair : query.split("&")) {
            int idx = pair.indexOf('=');
            String key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
            String value = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
            params.put(key, value);
        }
        return params;
    }
}
