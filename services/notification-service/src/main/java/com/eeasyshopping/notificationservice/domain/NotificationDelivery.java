package com.eeasyshopping.notificationservice.domain;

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
@Table(name = "notification_deliveries")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationDelivery {

    @Id
    @Column(name = "id", length = 36, nullable = false, updatable = false)
    private String id;

    @Column(name = "notification_id", length = 36, nullable = false, updatable = false)
    private String notificationId;

    @Column(name = "channel", length = 32, nullable = false, updatable = false)
    private String channel;

    @Column(name = "recipient", length = 255, updatable = false)
    private String recipient;

    @Column(name = "status", length = 32, nullable = false, updatable = false)
    private String status;

    @Column(name = "error_message", length = 500, updatable = false)
    private String errorMessage;

    @Column(name = "sent_at", nullable = false, updatable = false)
    private LocalDateTime sentAt;
}
