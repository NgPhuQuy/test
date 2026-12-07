package com.eeasyshopping.notificationservice.repository;

import com.eeasyshopping.notificationservice.domain.DeviceToken;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeviceTokenRepository extends JpaRepository<DeviceToken, String> {

    Optional<DeviceToken> findByToken(String token);

    Optional<DeviceToken> findByIdAndUserIdAndDeletedAtIsNull(String id, String userId);
}
