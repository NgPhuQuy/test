package com.eeasyshopping.shopservice.repository;

import com.eeasyshopping.shopservice.domain.Product;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, String> {

    Optional<Product> findByIdAndDeletedAtIsNull(String id);

    Page<Product> findByShopIdAndDeletedAtIsNullOrderByCreatedAtDesc(String shopId, Pageable pageable);

    List<Product> findByIdInAndDeletedAtIsNull(Collection<String> ids);

    @Query("""
            SELECT DISTINCT p FROM Product p
            JOIN Shop s ON s.id = p.shopId
            LEFT JOIN ProductCategory pc ON pc.id.productId = p.id
            WHERE p.deletedAt IS NULL
              AND p.status = 'ACTIVE'
              AND s.deletedAt IS NULL
              AND s.status = 'ACTIVE'
              AND (:shopId IS NULL OR p.shopId = :shopId)
              AND (:categoryId IS NULL OR pc.id.categoryId = :categoryId)
              AND (:q IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(p.description, '')) LIKE LOWER(CONCAT('%', :q, '%')))
            ORDER BY p.createdAt DESC
            """)
    Page<Product> searchPublicProducts(
            @Param("q") String q,
            @Param("categoryId") String categoryId,
            @Param("shopId") String shopId,
            Pageable pageable
    );
}
