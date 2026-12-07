package com.eeasyshopping.shopservice.repository;

import com.eeasyshopping.shopservice.domain.ProductCategory;
import com.eeasyshopping.shopservice.domain.ProductCategoryId;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductCategoryRepository extends JpaRepository<ProductCategory, ProductCategoryId> {

    List<ProductCategory> findByIdProductId(String productId);

    List<ProductCategory> findByIdProductIdIn(Collection<String> productIds);

    void deleteByIdProductId(String productId);
}
