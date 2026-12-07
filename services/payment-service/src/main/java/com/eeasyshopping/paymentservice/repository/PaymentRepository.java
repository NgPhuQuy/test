package com.eeasyshopping.paymentservice.repository;

import com.eeasyshopping.paymentservice.domain.Payment;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.id = :id")
    Optional<Payment> findByIdForUpdate(@Param("id") String id);

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    Optional<Payment> findByTxnRef(String txnRef);

    Optional<Payment> findFirstByOrderIdOrderByCreatedAtDesc(String orderId);
}
