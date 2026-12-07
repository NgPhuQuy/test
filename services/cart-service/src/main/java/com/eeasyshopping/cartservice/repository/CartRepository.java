package com.eeasyshopping.cartservice.repository;

import com.eeasyshopping.cartservice.domain.Cart;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CartRepository extends JpaRepository<Cart, String> {

    Optional<Cart> findByOwnerId(String ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Cart c WHERE c.ownerId = :ownerId")
    Optional<Cart> findByOwnerIdForUpdate(@Param("ownerId") String ownerId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Cart c SET c.updatedAt = :now WHERE c.id = :cartId")
    int touchUpdatedAt(@Param("cartId") String cartId, @Param("now") LocalDateTime now);
}
