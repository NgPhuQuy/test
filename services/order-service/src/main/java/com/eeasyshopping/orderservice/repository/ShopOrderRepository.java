package com.eeasyshopping.orderservice.repository;

import com.eeasyshopping.orderservice.domain.ShopOrder;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShopOrderRepository extends JpaRepository<ShopOrder, String> {

    @Query("""
            SELECT so FROM ShopOrder so
            JOIN FETCH so.order o
            WHERE so.shopId = :shopId AND o.deletedAt IS NULL
            ORDER BY so.createdAt DESC
            """)
    List<ShopOrder> findByShopIdAndOrderNotDeletedOrderByCreatedAtDesc(@Param("shopId") String shopId);

    @Query("""
            SELECT so FROM ShopOrder so
            JOIN FETCH so.order o
            WHERE so.id = :id AND o.deletedAt IS NULL
            """)
    Optional<ShopOrder> findByIdAndOrderNotDeleted(@Param("id") String id);

    List<ShopOrder> findByOrderId(String orderId);
}
