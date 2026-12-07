package com.eeasyshopping.paymentservice.repository;

import com.eeasyshopping.paymentservice.domain.ProviderCallbackLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProviderCallbackLogRepository extends JpaRepository<ProviderCallbackLog, String> {
}
