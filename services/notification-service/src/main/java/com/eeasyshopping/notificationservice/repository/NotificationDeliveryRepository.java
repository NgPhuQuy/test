package com.eeasyshopping.notificationservice.repository;

import com.eeasyshopping.notificationservice.domain.NotificationDelivery;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery, String> {

    List<NotificationDelivery> findByNotificationId(String notificationId);

    List<NotificationDelivery> findByNotificationIdIn(Collection<String> notificationIds);
}
