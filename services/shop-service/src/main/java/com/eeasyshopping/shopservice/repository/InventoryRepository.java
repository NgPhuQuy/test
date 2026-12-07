package com.eeasyshopping.shopservice.repository;

import com.eeasyshopping.shopservice.domain.Inventory;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventoryRepository extends JpaRepository<Inventory, String> {

    List<Inventory> findBySkuIdIn(Collection<String> skuIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Inventory i WHERE i.skuId = :skuId")
    Optional<Inventory> findBySkuIdForUpdate(@Param("skuId") String skuId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Inventory i WHERE i.skuId IN :skuIds ORDER BY i.skuId ASC")
    List<Inventory> findAllBySkuIdInForUpdate(@Param("skuIds") Collection<String> skuIds);
}
