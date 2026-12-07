package com.eeasyshopping.shopservice.repository;

import com.eeasyshopping.shopservice.domain.ShopCollection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShopCollectionRepository extends JpaRepository<ShopCollection, String> {

    Optional<ShopCollection> findByIdAndDeletedAtIsNull(String id);

    List<ShopCollection> findByShopIdAndDeletedAtIsNullOrderByCreatedAtDesc(String shopId);

    List<ShopCollection> findByShopIdAndStatusAndDeletedAtIsNullOrderByCreatedAtDesc(String shopId, String status);
}
