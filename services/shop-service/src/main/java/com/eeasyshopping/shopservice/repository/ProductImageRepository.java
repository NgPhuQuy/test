package com.eeasyshopping.shopservice.repository;

import com.eeasyshopping.shopservice.domain.ProductImage;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductImageRepository extends JpaRepository<ProductImage, String> {

    List<ProductImage> findByProductIdOrderBySortOrderAsc(String productId);

    List<ProductImage> findByProductIdInOrderBySortOrderAsc(Collection<String> productIds);

    void deleteByProductId(String productId);
}
