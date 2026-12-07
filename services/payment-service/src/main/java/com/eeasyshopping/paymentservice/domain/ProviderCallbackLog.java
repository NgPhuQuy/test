package com.eeasyshopping.paymentservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "provider_callback_logs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProviderCallbackLog {

    @Id
    @Column(name = "id", length = 36, nullable = false, updatable = false)
    private String id;

    @Column(name = "payment_id", length = 36, updatable = false)
    private String paymentId;

    @Column(name = "provider_code", length = 32, nullable = false, updatable = false)
    private String providerCode;

    @Column(name = "callback_type", length = 32, nullable = false, updatable = false)
    private String callbackType;

    @Column(name = "raw_params_json", columnDefinition = "TEXT", nullable = false, updatable = false)
    private String rawParamsJson;

    @Column(name = "signature_valid", nullable = false, updatable = false)
    private boolean signatureValid;

    @Column(name = "processed_status", length = 64, nullable = false, updatable = false)
    private String processedStatus;

    @Column(name = "received_at", nullable = false, updatable = false)
    private LocalDateTime receivedAt;
}
