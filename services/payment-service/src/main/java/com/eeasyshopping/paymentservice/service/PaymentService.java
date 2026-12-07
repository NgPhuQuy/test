package com.eeasyshopping.paymentservice.service;

import com.eeasyshopping.paymentservice.common.ApiException;
import com.eeasyshopping.paymentservice.domain.Payment;
import com.eeasyshopping.paymentservice.domain.PaymentAttempt;
import com.eeasyshopping.paymentservice.domain.PaymentStatus;
import com.eeasyshopping.paymentservice.dto.CreatePaymentRequest;
import com.eeasyshopping.paymentservice.dto.PaymentCreateResult;
import com.eeasyshopping.paymentservice.dto.PaymentResponse;
import com.eeasyshopping.paymentservice.dto.ProvidersResponse;
import com.eeasyshopping.paymentservice.dto.VnPayIpnResponse;
import com.eeasyshopping.paymentservice.dto.VnPayReturnResponse;
import com.eeasyshopping.paymentservice.gateway.CallbackVerificationResult;
import com.eeasyshopping.paymentservice.gateway.PaymentGateway;
import com.eeasyshopping.paymentservice.gateway.PaymentGatewayRegistry;
import com.eeasyshopping.paymentservice.gateway.VnPayGateway;
import com.eeasyshopping.paymentservice.repository.PaymentAttemptRepository;
import com.eeasyshopping.paymentservice.repository.PaymentRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PaymentService {

    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private final PaymentRepository paymentRepository;
    private final PaymentAttemptRepository paymentAttemptRepository;
    private final PaymentGatewayRegistry paymentGatewayRegistry;
    private final CallbackLogService callbackLogService;
    private final DownstreamEventPublisher downstreamEventPublisher;
    private final TransactionTemplate transactionTemplate;

    public PaymentService(
            PaymentRepository paymentRepository,
            PaymentAttemptRepository paymentAttemptRepository,
            PaymentGatewayRegistry paymentGatewayRegistry,
            CallbackLogService callbackLogService,
            DownstreamEventPublisher downstreamEventPublisher,
            TransactionTemplate transactionTemplate
    ) {
        this.paymentRepository = paymentRepository;
        this.paymentAttemptRepository = paymentAttemptRepository;
        this.paymentGatewayRegistry = paymentGatewayRegistry;
        this.callbackLogService = callbackLogService;
        this.downstreamEventPublisher = downstreamEventPublisher;
        this.transactionTemplate = transactionTemplate;
    }

    public PaymentCreateResult createPayment(
            CreatePaymentRequest request,
            String effectiveUserId,
            boolean isSystemCaller,
            String clientIp
    ) {
        Optional<Payment> existingOpt = paymentRepository.findByIdempotencyKey(request.idempotencyKey().trim());
        if (existingOpt.isPresent()) {
            return handleExistingIdempotentPayment(existingOpt.get(), request, effectiveUserId, isSystemCaller);
        }

        String requestedProvider = request.providerCode();
        String providerCode = (requestedProvider == null || requestedProvider.isBlank())
                ? VnPayGateway.PROVIDER_CODE
                : requestedProvider.trim().toUpperCase(Locale.ROOT);
        PaymentGateway gateway = paymentGatewayRegistry.getRequired(providerCode);

        LocalDateTime now = LocalDateTime.now(ZONE_VN);
        Payment payment = Payment.builder()
                .id(UUID.randomUUID().toString())
                .orderId(request.orderId().trim())
                .userId(effectiveUserId)
                .amount(request.amount())
                .currency("VND")
                .providerCode(gateway.providerCode())
                .status(PaymentStatus.PENDING)
                .idempotencyKey(request.idempotencyKey().trim())
                .txnRef(UUID.randomUUID().toString().replace("-", ""))
                .createdAt(now)
                .updatedAt(now)
                .build();

        String paymentUrl = gateway.buildPaymentUrl(payment, clientIp);
        payment.setPaymentUrl(paymentUrl);

        try {
            Payment saved = transactionTemplate.execute(status -> {
                Payment persisted = paymentRepository.save(payment);
                PaymentAttempt attempt = PaymentAttempt.builder()
                        .id(UUID.randomUUID().toString())
                        .paymentId(persisted.getId())
                        .providerCode(persisted.getProviderCode())
                        .attemptNo(1)
                        .status("INITIATED")
                        .requestUrl(paymentUrl)
                        .createdAt(now)
                        .build();
                paymentAttemptRepository.save(attempt);
                return persisted;
            });
            downstreamEventPublisher.publishPaymentInitiatedAudit(saved);
            return new PaymentCreateResult(PaymentResponse.from(saved), true);
        } catch (DataIntegrityViolationException ex) {
            Optional<Payment> raced = paymentRepository.findByIdempotencyKey(request.idempotencyKey().trim());
            if (raced.isPresent()) {
                return handleExistingIdempotentPayment(raced.get(), request, effectiveUserId, isSystemCaller);
            }
            throw ex;
        }
    }

    public PaymentResponse getPaymentById(String paymentId, String requesterUserId, boolean isSystemCaller) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Không tìm thấy giao dịch thanh toán."));
        enforceOwnership(payment, requesterUserId, isSystemCaller);
        return PaymentResponse.from(payment);
    }

    public PaymentResponse getPaymentByOrderId(String orderId, String requesterUserId, boolean isSystemCaller) {
        Payment payment = paymentRepository.findFirstByOrderIdOrderByCreatedAtDesc(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Không tìm thấy giao dịch thanh toán cho đơn hàng."));
        enforceOwnership(payment, requesterUserId, isSystemCaller);
        return PaymentResponse.from(payment);
    }

    public ProvidersResponse listProviders() {
        return new ProvidersResponse(paymentGatewayRegistry.listProviderCodes());
    }

    public VnPayReturnResponse handleVnPayReturn(Map<String, String> params) {
        PaymentGateway gateway = paymentGatewayRegistry.getRequired(VnPayGateway.PROVIDER_CODE);
        CallbackVerificationResult verification = gateway.verifyCallback(params);
        Payment payment = lookupByTxnRef(verification.txnRef());

        if (!verification.signatureValid()) {
            callbackLogService.logCallback(
                    payment != null ? payment.getId() : null,
                    VnPayGateway.PROVIDER_CODE,
                    "RETURN",
                    params,
                    false,
                    "INVALID_SIGNATURE"
            );
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID", "Chữ ký VNPay không hợp lệ.");
        }

        if (payment == null) {
            callbackLogService.logCallback(
                    null,
                    VnPayGateway.PROVIDER_CODE,
                    "RETURN",
                    params,
                    true,
                    "PAYMENT_NOT_FOUND"
            );
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy giao dịch thanh toán.");
        }

        if (!isAmountMatching(payment, verification.rawAmount())) {
            callbackLogService.logCallback(
                    payment.getId(),
                    VnPayGateway.PROVIDER_CODE,
                    "RETURN",
                    params,
                    true,
                    "INVALID_AMOUNT"
            );
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID", "Số tiền thanh toán không khớp.");
        }

        TransitionOutcome outcome = applyTransitionIfPending(payment.getId(), verification, "RETURN", params);
        if (outcome.transitioned()) {
            downstreamEventPublisher.publishPaymentResult(outcome.payment());
        }

        return new VnPayReturnResponse(
                outcome.payment().getId(),
                outcome.payment().getOrderId(),
                outcome.payment().getStatus().name(),
                outcome.payment().getProviderRef(),
                verification.responseCode()
        );
    }

    public VnPayIpnResponse handleVnPayIpn(Map<String, String> params) {
        PaymentGateway gateway = paymentGatewayRegistry.getRequired(VnPayGateway.PROVIDER_CODE);
        CallbackVerificationResult verification = gateway.verifyCallback(params);
        Payment payment = lookupByTxnRef(verification.txnRef());

        if (!verification.signatureValid()) {
            callbackLogService.logCallback(
                    payment != null ? payment.getId() : null,
                    VnPayGateway.PROVIDER_CODE,
                    "IPN",
                    params,
                    false,
                    "INVALID_SIGNATURE"
            );
            return new VnPayIpnResponse("97", "Invalid Signature");
        }

        if (payment == null) {
            callbackLogService.logCallback(
                    null,
                    VnPayGateway.PROVIDER_CODE,
                    "IPN",
                    params,
                    true,
                    "PAYMENT_NOT_FOUND"
            );
            return new VnPayIpnResponse("01", "Order not Found");
        }

        if (!isAmountMatching(payment, verification.rawAmount())) {
            callbackLogService.logCallback(
                    payment.getId(),
                    VnPayGateway.PROVIDER_CODE,
                    "IPN",
                    params,
                    true,
                    "INVALID_AMOUNT"
            );
            return new VnPayIpnResponse("04", "Invalid Amount");
        }

        TransitionOutcome outcome = applyTransitionIfPending(payment.getId(), verification, "IPN", params);
        if (!outcome.transitioned()) {
            return new VnPayIpnResponse("02", "Order already confirmed");
        }

        try {
            downstreamEventPublisher.publishPaymentResult(outcome.payment());
        } catch (ApiException ex) {
            return new VnPayIpnResponse("99", "Order notification failed - retry");
        }
        return new VnPayIpnResponse("00", "Confirm Success");
    }

    private PaymentCreateResult handleExistingIdempotentPayment(
            Payment existing,
            CreatePaymentRequest request,
            String effectiveUserId,
            boolean isSystemCaller
    ) {
        boolean sameOrder = existing.getOrderId().equals(request.orderId().trim());
        boolean sameAmount = existing.getAmount().compareTo(request.amount()) == 0;
        boolean sameOwner = isSystemCaller || existing.getUserId().equals(effectiveUserId);
        if (!sameOrder || !sameAmount || !sameOwner) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "CONFLICT",
                    "idempotencyKey đã được sử dụng cho giao dịch khác."
            );
        }
        return new PaymentCreateResult(PaymentResponse.from(existing), false);
    }

    private void enforceOwnership(Payment payment, String requesterUserId, boolean isSystemCaller) {
        if (!isSystemCaller && !payment.getUserId().equals(requesterUserId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy giao dịch thanh toán.");
        }
    }

    private Payment lookupByTxnRef(String txnRef) {
        if (txnRef == null || txnRef.isBlank()) {
            return null;
        }
        return paymentRepository.findByTxnRef(txnRef.trim()).orElse(null);
    }

    private boolean isAmountMatching(Payment payment, String rawAmount) {
        if (rawAmount == null || rawAmount.isBlank()) {
            return false;
        }
        try {
            BigDecimal callbackAmount = new BigDecimal(rawAmount.trim());
            BigDecimal expectedAmount = payment.getAmount().multiply(BigDecimal.valueOf(100L));
            return callbackAmount.compareTo(expectedAmount) == 0;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private TransitionOutcome applyTransitionIfPending(
            String paymentId,
            CallbackVerificationResult verification,
            String callbackType,
            Map<String, String> params
    ) {
        TransitionOutcome outcome = transactionTemplate.execute(status -> {
            Payment current = paymentRepository.findByIdForUpdate(paymentId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                            "Không tìm thấy giao dịch thanh toán."));

            if (current.getStatus() != PaymentStatus.PENDING) {
                return new TransitionOutcome(current, false);
            }

            boolean succeeded = "00".equals(verification.responseCode())
                    && "00".equals(verification.transactionStatus());
            PaymentStatus targetStatus = succeeded
                    ? PaymentStatus.SUCCEEDED
                    : PaymentStatus.FAILED;
            LocalDateTime now = LocalDateTime.now(ZONE_VN);
            current.setStatus(targetStatus);
            if (verification.providerRef() != null && !verification.providerRef().isBlank()) {
                current.setProviderRef(verification.providerRef().trim());
            }
            current.setUpdatedAt(now);
            Payment saved = paymentRepository.save(current);

            int nextAttemptNo = paymentAttemptRepository.countByPaymentId(saved.getId()) + 1;
            PaymentAttempt attempt = PaymentAttempt.builder()
                    .id(UUID.randomUUID().toString())
                    .paymentId(saved.getId())
                    .providerCode(saved.getProviderCode())
                    .attemptNo(nextAttemptNo)
                    .status(targetStatus.name())
                    .responseCode(verification.responseCode())
                    .createdAt(now)
                    .build();
            paymentAttemptRepository.save(attempt);
            return new TransitionOutcome(saved, true);
        });

        String processedStatus = outcome.transitioned()
                ? outcome.payment().getStatus().name()
                : "ALREADY_CONFIRMED";
        callbackLogService.logCallback(
                outcome.payment().getId(),
                VnPayGateway.PROVIDER_CODE,
                callbackType,
                params,
                true,
                processedStatus
        );
        return outcome;
    }

    private record TransitionOutcome(Payment payment, boolean transitioned) {
    }
}
