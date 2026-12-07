package com.eeasyshopping.cartservice.repository;

import com.eeasyshopping.cartservice.domain.ProcessedOrderEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedOrderEventRepository extends JpaRepository<ProcessedOrderEvent, String> {
}
