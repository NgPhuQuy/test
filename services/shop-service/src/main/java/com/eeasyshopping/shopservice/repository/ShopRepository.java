package com.eeasyshopping.shopservice.repository;

import com.eeasyshopping.shopservice.domain.Shop;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShopRepository extends JpaRepository<Shop, String> {

    Optional<Shop> findByIdAndDeletedAtIsNull(String id);

    Optional<Shop> findByIdAndStatusAndDeletedAtIsNull(String id, String status);

    Optional<Shop> findByOwnerIdAndDeletedAtIsNull(String ownerId);

    boolean existsByOwnerIdAndDeletedAtIsNull(String ownerId);

    List<Shop> findByIdInAndDeletedAtIsNull(Collection<String> ids);
}
