package com.eeasyshopping.paymentservice.service;

import com.eeasyshopping.paymentservice.domain.ProviderCallbackLog;
import com.eeasyshopping.paymentservice.repository.ProviderCallbackLogRepository;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class CallbackLogService {

    private static final Logger LOG = LoggerFactory.getLogger(CallbackLogService.class);
    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ProviderCallbackLogRepository callbackLogRepository;
    private final ObjectMapper objectMapper;

    public CallbackLogService(
            ProviderCallbackLogRepository callbackLogRepository,
            ObjectMapper objectMapper
    ) {
        this.callbackLogRepository = callbackLogRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logCallback(
            String paymentId,
            String providerCode,
            String callbackType,
            Map<String, String> params,
            boolean signatureValid,
            String processedStatus
    ) {
        ProviderCallbackLog log = ProviderCallbackLog.builder()
                .id(UUID.randomUUID().toString())
                .paymentId(paymentId)
                .providerCode(providerCode)
                .callbackType(callbackType)
                .rawParamsJson(serializeParams(params))
                .signatureValid(signatureValid)
                .processedStatus(processedStatus)
                .receivedAt(LocalDateTime.now(ZONE_VN))
                .build();
        callbackLogRepository.save(log);
    }

    private String serializeParams(Map<String, String> params) {
        if (params == null || params.isEmpty()) {
            return "{}";
        }
        try {
            return objectMapper.writeValueAsString(new TreeMap<>(params));
        } catch (Exception ex) {
            LOG.warn("Failed to serialize callback params", ex);
            return "{}";
        }
    }
}
