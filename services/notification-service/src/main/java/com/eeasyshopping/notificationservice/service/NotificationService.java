package com.eeasyshopping.notificationservice.service;

import com.eeasyshopping.notificationservice.common.ApiException;
import com.eeasyshopping.notificationservice.domain.DeviceToken;
import com.eeasyshopping.notificationservice.domain.Notification;
import com.eeasyshopping.notificationservice.domain.NotificationDelivery;
import com.eeasyshopping.notificationservice.dto.DeviceTokenRequest;
import com.eeasyshopping.notificationservice.dto.DeviceTokenResponse;
import com.eeasyshopping.notificationservice.dto.NotificationEventRequest;
import com.eeasyshopping.notificationservice.dto.NotificationResponse;
import com.eeasyshopping.notificationservice.repository.DeviceTokenRepository;
import com.eeasyshopping.notificationservice.repository.NotificationDeliveryRepository;
import com.eeasyshopping.notificationservice.repository.NotificationRepository;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String CHANNEL_IN_APP = "IN_APP";
    private static final String CHANNEL_EMAIL = "EMAIL";
    private static final String CHANNEL_FCM = "FCM";
    private static final String STATUS_SENT = "SENT";
    private static final String STATUS_SKIPPED = "SKIPPED";

    private final NotificationRepository notificationRepository;
    private final NotificationDeliveryRepository deliveryRepository;
    private final DeviceTokenRepository deviceTokenRepository;
    private final String mailHost;
    private final boolean fcmEnabled;

    public NotificationService(
            NotificationRepository notificationRepository,
            NotificationDeliveryRepository deliveryRepository,
            DeviceTokenRepository deviceTokenRepository,
            @Value("${app.mail.host:}") String mailHost,
            @Value("${app.fcm.enabled:false}") boolean fcmEnabled
    ) {
        this.notificationRepository = notificationRepository;
        this.deliveryRepository = deliveryRepository;
        this.deviceTokenRepository = deviceTokenRepository;
        this.mailHost = mailHost;
        this.fcmEnabled = fcmEnabled;
    }

    @Transactional
    public NotificationResponse ingestEvent(NotificationEventRequest request) {
        LocalDateTime now = LocalDateTime.now(ZONE_VN);
        Notification notification = Notification.builder()
                .id(UUID.randomUUID().toString())
                .userId(request.userId().trim())
                .eventType(request.eventType().trim())
                .title(request.title().trim())
                .content(request.content())
                .read(false)
                .readAt(null)
                .createdAt(now)
                .build();

        Notification saved = notificationRepository.save(notification);

        String emailStatus = hasText(mailHost) ? STATUS_SENT : STATUS_SKIPPED;
        String fcmStatus = fcmEnabled ? STATUS_SENT : STATUS_SKIPPED;

        List<NotificationDelivery> deliveries = List.of(
                buildDelivery(saved.getId(), CHANNEL_IN_APP, saved.getUserId(), STATUS_SENT, now),
                buildDelivery(saved.getId(), CHANNEL_EMAIL, trimOrNull(request.email()), emailStatus, now),
                buildDelivery(saved.getId(), CHANNEL_FCM, saved.getUserId(), fcmStatus, now)
        );
        List<NotificationDelivery> savedDeliveries = deliveryRepository.saveAll(deliveries);

        return NotificationResponse.from(saved, savedDeliveries);
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> getUserNotifications(String userId) {
        List<Notification> notifications = notificationRepository.findByUserIdOrderByCreatedAtDesc(userId);
        if (notifications.isEmpty()) {
            return List.of();
        }
        List<String> ids = notifications.stream().map(Notification::getId).toList();
        Map<String, List<NotificationDelivery>> deliveriesByNotificationId = deliveryRepository
                .findByNotificationIdIn(ids)
                .stream()
                .collect(Collectors.groupingBy(NotificationDelivery::getNotificationId));

        return notifications.stream()
                .map(n -> NotificationResponse.from(n, deliveriesByNotificationId.getOrDefault(n.getId(), List.of())))
                .toList();
    }

    @Transactional
    public NotificationResponse markAsRead(String id, String userId) {
        Notification notification = notificationRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy thông báo."));
        if (!notification.isRead()) {
            notification.setRead(true);
            notification.setReadAt(LocalDateTime.now(ZONE_VN));
            notification = notificationRepository.save(notification);
        }
        List<NotificationDelivery> deliveries = deliveryRepository.findByNotificationId(notification.getId());
        return NotificationResponse.from(notification, deliveries);
    }

    @Transactional
    public DeviceTokenResponse registerDeviceToken(String userId, DeviceTokenRequest request) {
        String normalizedToken = request.token().trim();
        String normalizedPlatform = request.platform().trim();
        LocalDateTime now = LocalDateTime.now(ZONE_VN);

        DeviceToken entity = deviceTokenRepository.findByToken(normalizedToken)
                .map(existing -> {
                    existing.setUserId(userId);
                    existing.setPlatform(normalizedPlatform);
                    existing.setDeletedAt(null);
                    existing.setUpdatedAt(now);
                    return existing;
                })
                .orElseGet(() -> DeviceToken.builder()
                        .id(UUID.randomUUID().toString())
                        .userId(userId)
                        .token(normalizedToken)
                        .platform(normalizedPlatform)
                        .createdAt(now)
                        .updatedAt(now)
                        .deletedAt(null)
                        .build());

        DeviceToken saved = deviceTokenRepository.save(entity);
        return DeviceTokenResponse.from(saved);
    }

    @Transactional
    public void deleteDeviceToken(String id, String userId) {
        DeviceToken entity = deviceTokenRepository.findByIdAndUserIdAndDeletedAtIsNull(id, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy device token."));
        LocalDateTime now = LocalDateTime.now(ZONE_VN);
        entity.setDeletedAt(now);
        entity.setUpdatedAt(now);
        deviceTokenRepository.save(entity);
    }

    private NotificationDelivery buildDelivery(
            String notificationId,
            String channel,
            String recipient,
            String status,
            LocalDateTime sentAt
    ) {
        return NotificationDelivery.builder()
                .id(UUID.randomUUID().toString())
                .notificationId(notificationId)
                .channel(channel)
                .recipient(recipient)
                .status(status)
                .errorMessage(null)
                .sentAt(sentAt)
                .build();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private String trimOrNull(String value) {
        return value == null ? null : value.trim();
    }
}
