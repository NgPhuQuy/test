package com.eeasyshopping.paymentservice.gateway;

import com.eeasyshopping.paymentservice.common.ApiException;
import com.eeasyshopping.paymentservice.domain.Payment;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class VnPayGateway implements PaymentGateway {

    public static final String PROVIDER_CODE = "VNPAY";
    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter VNPAY_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final String HMAC_SHA512 = "HmacSHA512";

    private final VnPayProperties properties;

    public VnPayGateway(VnPayProperties properties) {
        this.properties = properties;
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    @Override
    public String buildPaymentUrl(Payment payment, String clientIp) {
        if (isBlank(properties.getTmnCode()) || isBlank(properties.getHashSecret())) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "SERVICE_UNAVAILABLE",
                    "Cấu hình cổng thanh toán VNPay chưa sẵn sàng."
            );
        }
        LocalDateTime now = LocalDateTime.now(ZONE_VN);
        String amountMinorUnits = payment.getAmount()
                .multiply(BigDecimal.valueOf(100L))
                .setScale(0, RoundingMode.HALF_UP)
                .toPlainString();

        Map<String, String> params = new TreeMap<>();
        params.put("vnp_Version", "2.1.0");
        params.put("vnp_Command", "pay");
        params.put("vnp_TmnCode", properties.getTmnCode());
        params.put("vnp_Amount", amountMinorUnits);
        params.put("vnp_CurrCode", blankToDefault(payment.getCurrency(), "VND"));
        params.put("vnp_TxnRef", payment.getTxnRef());
        params.put("vnp_OrderInfo", "Thanh toan don hang " + payment.getOrderId());
        params.put("vnp_OrderType", "other");
        params.put("vnp_Locale", "vn");
        params.put("vnp_ReturnUrl", properties.getReturnUrl());
        params.put("vnp_IpAddr", normalizeClientIp(clientIp));
        params.put("vnp_CreateDate", now.format(VNPAY_DATE_FORMAT));
        params.put("vnp_ExpireDate", now.plusMinutes(15L).format(VNPAY_DATE_FORMAT));

        String query = buildCanonicalQuery(params);
        String secureHash = hmacSha512(properties.getHashSecret(), query);
        return properties.getPayUrl() + "?" + query + "&vnp_SecureHash=" + secureHash;
    }

    @Override
    public CallbackVerificationResult verifyCallback(Map<String, String> params) {
        if (params == null || params.isEmpty()) {
            return new CallbackVerificationResult(false, null, null, null, null, null);
        }
        String hashSecret = properties.getHashSecret();
        if (isBlank(hashSecret)) {
            return new CallbackVerificationResult(
                    false,
                    blankToNull(params.get("vnp_TxnRef")),
                    blankToNull(params.get("vnp_TransactionNo")),
                    blankToNull(params.get("vnp_Amount")),
                    blankToNull(params.get("vnp_ResponseCode")),
                    blankToNull(params.get("vnp_TransactionStatus"))
            );
        }
        String receivedHash = params.get("vnp_SecureHash");
        String canonicalData = buildCanonicalQuery(params);
        String expectedHash = hmacSha512(hashSecret, canonicalData);

        boolean signatureValid = receivedHash != null
                && !receivedHash.isBlank()
                && MessageDigest.isEqual(
                        expectedHash.getBytes(StandardCharsets.UTF_8),
                        receivedHash.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8)
                );

        return new CallbackVerificationResult(
                signatureValid,
                blankToNull(params.get("vnp_TxnRef")),
                blankToNull(params.get("vnp_TransactionNo")),
                blankToNull(params.get("vnp_Amount")),
                blankToNull(params.get("vnp_ResponseCode")),
                blankToNull(params.get("vnp_TransactionStatus"))
        );
    }

    public String signParams(Map<String, String> params) {
        if (isBlank(properties.getHashSecret())) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "SERVICE_UNAVAILABLE",
                    "Cấu hình cổng thanh toán VNPay chưa sẵn sàng."
            );
        }
        return hmacSha512(properties.getHashSecret(), buildCanonicalQuery(params));
    }

    public String buildCanonicalQuery(Map<String, String> params) {
        TreeMap<String, String> sorted = new TreeMap<>();
        for (Map.Entry<String, String> entry : params.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (key == null || value == null || value.isEmpty()) {
                continue;
            }
            if ("vnp_SecureHash".equals(key) || "vnp_SecureHashType".equals(key)) {
                continue;
            }
            sorted.put(key, value);
        }

        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : sorted.entrySet()) {
            if (sb.length() > 0) {
                sb.append('&');
            }
            sb.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8));
            sb.append('=');
            sb.append(URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8));
        }
        return sb.toString();
    }

    public static String hmacSha512(String secret, String data) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA512);
            SecretKeySpec keySpec = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA512);
            mac.init(keySpec);
            byte[] rawHmac = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(rawHmac.length * 2);
            for (byte b : rawHmac) {
                hex.append(String.format("%02x", b & 0xff));
            }
            return hex.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute VNPay HMAC-SHA512 signature", ex);
        }
    }

    private String normalizeClientIp(String clientIp) {
        if (clientIp == null || clientIp.isBlank()) {
            return "127.0.0.1";
        }
        int commaIndex = clientIp.indexOf(',');
        String primary = commaIndex >= 0 ? clientIp.substring(0, commaIndex) : clientIp;
        String trimmed = primary.trim();
        return trimmed.isEmpty() ? "127.0.0.1" : trimmed;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String blankToNull(String value) {
        return isBlank(value) ? null : value.trim();
    }

    private String blankToDefault(String value, String fallback) {
        return isBlank(value) ? fallback : value.trim();
    }
}
