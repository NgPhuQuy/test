package com.eeasyshopping.paymentservice.repository;

import com.eeasyshopping.paymentservice.domain.PaymentAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentAttemptRepository extends JpaRepository<PaymentAttempt, String> {

    int countByPaymentId(String paymentId);
}
