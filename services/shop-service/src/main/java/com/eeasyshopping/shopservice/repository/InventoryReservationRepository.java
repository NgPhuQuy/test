package com.eeasyshopping.shopservice.repository;

import com.eeasyshopping.shopservice.domain.InventoryReservation;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventoryReservationRepository extends JpaRepository<InventoryReservation, String> {

    List<InventoryReservation> findByIdempotencyKeyOrderBySkuIdAsc(String idempotencyKey);

    List<InventoryReservation> findByStatusAndExpiresAtBeforeOrderBySkuIdAsc(String status, LocalDateTime expiresAt);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE InventoryReservation r SET r.status = :targetStatus, r.updatedAt = :now "
            + "WHERE r.id = :id AND r.status = :expectedStatus")
    int transitionStatusIfExpected(
            @Param("id") String id,
            @Param("expectedStatus") String expectedStatus,
            @Param("targetStatus") String targetStatus,
            @Param("now") LocalDateTime now
    );
}
