package com.eeasyshopping.paymentservice;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.eeasyshopping.paymentservice.common.ApiException;
import com.eeasyshopping.paymentservice.domain.Payment;
import com.eeasyshopping.paymentservice.domain.PaymentStatus;
import com.eeasyshopping.paymentservice.domain.ProviderCallbackLog;
import com.eeasyshopping.paymentservice.gateway.VnPayGateway;
import com.eeasyshopping.paymentservice.repository.PaymentAttemptRepository;
import com.eeasyshopping.paymentservice.repository.PaymentRepository;
import com.eeasyshopping.paymentservice.repository.ProviderCallbackLogRepository;
import com.eeasyshopping.paymentservice.security.JwtAndServiceAuthFilter;
import com.eeasyshopping.paymentservice.service.DownstreamEventPublisher;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentServiceApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private VnPayGateway vnPayGateway;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private PaymentAttemptRepository paymentAttemptRepository;

    @Autowired
    private ProviderCallbackLogRepository callbackLogRepository;

    @MockitoBean
    private DownstreamEventPublisher downstreamEventPublisher;

    @BeforeEach
    void setUp() {
        callbackLogRepository.deleteAll();
        paymentAttemptRepository.deleteAll();
        paymentRepository.deleteAll();
        reset(downstreamEventPublisher);
    }

    @Test
    void contextLoadsAndHealthIsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void createPaymentEnforcesServiceTokenOnlyAndIdempotencyAndOwnership() throws Exception {
        String payload = """
                {
                  "orderId": "11111111-1111-1111-1111-111111111111",
                  "userId": "user-1",
                  "amount": 250000,
                  "idempotencyKey": "idem-order-1"
                }
                """;

        mockMvc.perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));

        mockMvc.perform(post("/api/payments")
                        .with(user("user-1").authorities(
                                new SimpleGrantedAuthority("PAYMENT_CREATE"),
                                new SimpleGrantedAuthority("PAYMENT_READ_SELF")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));

        String firstResponse = mockMvc.perform(post("/api/payments")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value("user-1"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.providerCode").value("VNPAY"))
                .andExpect(jsonPath("$.paymentUrl", containsString("vnp_SecureHash=")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode created = objectMapper.readTree(firstResponse);
        String paymentId = created.get("id").asString();
        String txnRef = created.get("txnRef").asString();

        mockMvc.perform(post("/api/payments")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(paymentId))
                .andExpect(jsonPath("$.txnRef").value(txnRef));

        String conflictingPayload = """
                {
                  "orderId": "11111111-1111-1111-1111-111111111111",
                  "userId": "user-1",
                  "amount": 999999,
                  "idempotencyKey": "idem-order-1"
                }
                """;
        mockMvc.perform(post("/api/payments")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(conflictingPayload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        mockMvc.perform(get("/api/payments/" + paymentId)
                        .with(user("user-1").authorities(new SimpleGrantedAuthority("PAYMENT_READ_SELF"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(paymentId));

        mockMvc.perform(get("/api/payments/" + paymentId)
                        .with(user("other-user").authorities(new SimpleGrantedAuthority("PAYMENT_READ_SELF"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        mockMvc.perform(get("/api/payments/by-order/11111111-1111-1111-1111-111111111111")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(paymentId));

        mockMvc.perform(get("/api/payments/providers")
                        .with(user("user-1").authorities(new SimpleGrantedAuthority("PAYMENT_READ_SELF"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.providers[0]").value("VNPAY"));
    }

    @Test
    void serviceCallerCanCreatePaymentAndHandleValidReturnCallbackIdempotently() throws Exception {
        String payload = """
                {
                  "orderId": "22222222-2222-2222-2222-222222222222",
                  "userId": "user-2",
                  "amount": 100000,
                  "idempotencyKey": "idem-order-2",
                  "providerCode": "VNPAY"
                }
                """;

        String response = mockMvc.perform(post("/api/payments")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value("user-2"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode node = objectMapper.readTree(response);
        String paymentId = node.get("id").asString();
        String txnRef = node.get("txnRef").asString();

        Map<String, String> invalidParams = new TreeMap<>();
        invalidParams.put("vnp_TxnRef", txnRef);
        invalidParams.put("vnp_Amount", "10000000");
        invalidParams.put("vnp_ResponseCode", "00");
        invalidParams.put("vnp_TransactionNo", "14000001");
        invalidParams.put("vnp_SecureHash", "0000invalidhash");

        mockMvc.perform(withParams(get("/api/public/payments/vnpay/return"), invalidParams))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID"));

        List<ProviderCallbackLog> logsAfterInvalid = callbackLogRepository.findAll();
        assertEquals(1, logsAfterInvalid.size());
        assertFalse(logsAfterInvalid.get(0).isSignatureValid());
        assertEquals("INVALID_SIGNATURE", logsAfterInvalid.get(0).getProcessedStatus());

        Map<String, String> mismatchParams = signedCallbackParams(txnRef, "5000000", "00", "14000002");
        mockMvc.perform(withParams(get("/api/public/payments/vnpay/return"), mismatchParams))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID"));

        Map<String, String> validParams = signedCallbackParams(txnRef, "10000000", "00", "14000003");
        mockMvc.perform(withParams(get("/api/public/payments/vnpay/return"), validParams))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentId").value(paymentId))
                .andExpect(jsonPath("$.orderId").value("22222222-2222-2222-2222-222222222222"))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.providerRef").value("14000003"))
                .andExpect(jsonPath("$.responseCode").value("00"));

        Payment updated = paymentRepository.findById(paymentId).orElseThrow();
        assertEquals(PaymentStatus.SUCCEEDED, updated.getStatus());
        assertEquals(2, paymentAttemptRepository.countByPaymentId(paymentId));
        verify(downstreamEventPublisher, times(1)).publishPaymentResult(any(Payment.class));

        mockMvc.perform(withParams(get("/api/public/payments/vnpay/return"), validParams))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));

        verify(downstreamEventPublisher, times(1)).publishPaymentResult(any(Payment.class));
        assertTrue(callbackLogRepository.findAll().stream()
                .anyMatch(log -> "ALREADY_CONFIRMED".equals(log.getProcessedStatus())));
    }

    @Test
    void ipnHandlesInvalidSignatureNotFoundInvalidAmountAndConfirmedIdempotency() throws Exception {
        String payload = """
                {
                  "orderId": "33333333-3333-3333-3333-333333333333",
                  "userId": "user-3",
                  "amount": 50000,
                  "idempotencyKey": "idem-order-3"
                }
                """;

        String response = mockMvc.perform(post("/api/payments")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode node = objectMapper.readTree(response);
        String paymentId = node.get("id").asString();
        String txnRef = node.get("txnRef").asString();

        Map<String, String> badSig = new TreeMap<>();
        badSig.put("vnp_TxnRef", txnRef);
        badSig.put("vnp_Amount", "5000000");
        badSig.put("vnp_ResponseCode", "00");
        badSig.put("vnp_SecureHash", "bad-sig");
        mockMvc.perform(withParams(get("/api/public/payments/vnpay/ipn"), badSig))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("97"));

        Map<String, String> missingOrder = signedCallbackParams("UNKNOWN_TXN", "5000000", "00", "14000010");
        mockMvc.perform(withParams(get("/api/public/payments/vnpay/ipn"), missingOrder))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("01"));

        Map<String, String> badAmount = signedCallbackParams(txnRef, "1000", "00", "14000011");
        mockMvc.perform(withParams(get("/api/public/payments/vnpay/ipn"), badAmount))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("04"));

        Map<String, String> failedIpn = signedCallbackParams(txnRef, "5000000", "24", "14000012");
        mockMvc.perform(withParams(get("/api/public/payments/vnpay/ipn"), failedIpn))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("00"))
                .andExpect(jsonPath("$.Message").value("Confirm Success"));

        Payment failedPayment = paymentRepository.findById(paymentId).orElseThrow();
        assertEquals(PaymentStatus.FAILED, failedPayment.getStatus());
        verify(downstreamEventPublisher, times(1)).publishPaymentResult(any(Payment.class));

        mockMvc.perform(withParams(get("/api/public/payments/vnpay/ipn"), failedIpn))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("02"));
        verify(downstreamEventPublisher, times(1)).publishPaymentResult(any(Payment.class));
    }

    @Test
    void callbackFailsPaymentWhenTransactionStatusIsNot00OrMissing() throws Exception {
        String payload = """
                {
                  "orderId": "44444444-4444-4444-4444-444444444444",
                  "userId": "user-4",
                  "amount": 75000,
                  "idempotencyKey": "idem-order-4"
                }
                """;

        String response = mockMvc.perform(post("/api/payments")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode node = objectMapper.readTree(response);
        String paymentId = node.get("id").asString();
        String txnRef = node.get("txnRef").asString();

        Map<String, String> mismatchStatusParams = signedCallbackParamsWithStatus(
                txnRef, "7500000", "00", "02", "14000020"
        );
        mockMvc.perform(withParams(get("/api/public/payments/vnpay/return"), mismatchStatusParams))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));

        Payment failedPayment = paymentRepository.findById(paymentId).orElseThrow();
        assertEquals(PaymentStatus.FAILED, failedPayment.getStatus());

        String payloadMissingStatus = """
                {
                  "orderId": "55555555-5555-5555-5555-555555555555",
                  "userId": "user-5",
                  "amount": 85000,
                  "idempotencyKey": "idem-order-5"
                }
                """;
        String response2 = mockMvc.perform(post("/api/payments")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadMissingStatus))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode node2 = objectMapper.readTree(response2);
        String paymentId2 = node2.get("id").asString();
        String txnRef2 = node2.get("txnRef").asString();

        Map<String, String> missingStatusParams = signedCallbackParamsWithStatus(
                txnRef2, "8500000", "00", null, "14000021"
        );
        mockMvc.perform(withParams(get("/api/public/payments/vnpay/ipn"), missingStatusParams))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("00"));

        Payment failedPayment2 = paymentRepository.findById(paymentId2).orElseThrow();
        assertEquals(PaymentStatus.FAILED, failedPayment2.getStatus());
    }

    @Test
    void ipnReturns99WhenOrderNotificationFails() throws Exception {
        String payload = """
                {
                  "orderId": "66666666-6666-6666-6666-666666666666",
                  "userId": "user-6",
                  "amount": 120000,
                  "idempotencyKey": "idem-order-6"
                }
                """;

        String response = mockMvc.perform(post("/api/payments")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode node = objectMapper.readTree(response);
        String txnRef = node.get("txnRef").asString();

        doThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE", "order-service down"))
                .when(downstreamEventPublisher).publishPaymentResult(any(Payment.class));

        Map<String, String> validIpn = signedCallbackParams(txnRef, "12000000", "00", "14000030");
        mockMvc.perform(withParams(get("/api/public/payments/vnpay/ipn"), validIpn))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("99"))
                .andExpect(jsonPath("$.Message").value("Order notification failed - retry"));
    }

    private Map<String, String> signedCallbackParams(
            String txnRef,
            String amountMinorUnits,
            String responseCode,
            String transactionNo
    ) {
        return signedCallbackParamsWithStatus(txnRef, amountMinorUnits, responseCode, responseCode, transactionNo);
    }

    private Map<String, String> signedCallbackParamsWithStatus(
            String txnRef,
            String amountMinorUnits,
            String responseCode,
            String transactionStatus,
            String transactionNo
    ) {
        Map<String, String> params = new TreeMap<>();
        params.put("vnp_TmnCode", "TEST_TMN");
        params.put("vnp_TxnRef", txnRef);
        params.put("vnp_Amount", amountMinorUnits);
        params.put("vnp_ResponseCode", responseCode);
        if (transactionStatus != null) {
            params.put("vnp_TransactionStatus", transactionStatus);
        }
        params.put("vnp_TransactionNo", transactionNo);
        params.put("vnp_OrderInfo", "Thanh toan don hang");
        params.put("vnp_PayDate", "20261207153000");
        params.put("vnp_SecureHash", vnPayGateway.signParams(params));
        return params;
    }

    private MockHttpServletRequestBuilder withParams(
            MockHttpServletRequestBuilder builder,
            Map<String, String> params
    ) {
        for (Map.Entry<String, String> entry : params.entrySet()) {
            builder.param(entry.getKey(), entry.getValue());
        }
        return builder;
    }
}
