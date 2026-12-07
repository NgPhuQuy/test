package com.eeasyshopping.shopservice.repository;

import com.eeasyshopping.shopservice.domain.Sku;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SkuRepository extends JpaRepository<Sku, String> {

    Optional<Sku> findByIdAndDeletedAtIsNull(String id);

    List<Sku> findByProductIdAndDeletedAtIsNullOrderByCreatedAtAsc(String productId);

    List<Sku> findByProductIdInAndDeletedAtIsNullOrderByCreatedAtAsc(Collection<String> productIds);

    List<Sku> findByIdInAndDeletedAtIsNull(Collection<String> ids);

    boolean existsBySkuCode(String skuCode);

    boolean existsBySkuCodeAndIdNot(String skuCode, String id);
}
