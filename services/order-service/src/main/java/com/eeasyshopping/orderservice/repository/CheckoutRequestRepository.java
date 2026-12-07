package com.eeasyshopping.orderservice.repository;

import com.eeasyshopping.orderservice.domain.CheckoutRequestEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CheckoutRequestRepository extends JpaRepository<CheckoutRequestEntity, String> {

    Optional<CheckoutRequestEntity> findByIdempotencyKey(String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM CheckoutRequestEntity c WHERE c.idempotencyKey = :key")
    Optional<CheckoutRequestEntity> findByIdempotencyKeyForUpdate(@Param("key") String key);
}
