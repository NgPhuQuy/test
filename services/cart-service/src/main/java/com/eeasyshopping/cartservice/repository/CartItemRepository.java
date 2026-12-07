package com.eeasyshopping.cartservice.repository;

import com.eeasyshopping.cartservice.domain.CartItem;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CartItemRepository extends JpaRepository<CartItem, String> {

    List<CartItem> findByCartIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(String cartId);

    @Query("SELECT ci FROM CartItem ci WHERE ci.cart.id = :cartId AND ci.skuId = :skuId AND ci.deletedAt IS NULL")
    Optional<CartItem> findActiveByCartIdAndSkuId(@Param("cartId") String cartId, @Param("skuId") String skuId);

    @Query("SELECT ci FROM CartItem ci JOIN FETCH ci.cart c "
            + "WHERE ci.id = :itemId AND c.ownerId = :ownerId AND ci.deletedAt IS NULL")
    Optional<CartItem> findActiveByIdAndOwnerId(@Param("itemId") String itemId, @Param("ownerId") String ownerId);

    @Query("SELECT ci FROM CartItem ci JOIN FETCH ci.cart c WHERE ci.id = :itemId AND c.ownerId = :ownerId")
    Optional<CartItem> findByIdAndOwnerId(@Param("itemId") String itemId, @Param("ownerId") String ownerId);

    @Query("SELECT ci FROM CartItem ci JOIN ci.cart c "
            + "WHERE ci.id IN :itemIds AND c.ownerId = :ownerId AND ci.deletedAt IS NULL "
            + "ORDER BY ci.createdAt ASC, ci.id ASC")
    List<CartItem> findActiveByIdsAndOwnerId(
            @Param("itemIds") Collection<String> itemIds,
            @Param("ownerId") String ownerId
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE CartItem ci SET ci.quantity = ci.quantity + :delta, "
            + "ci.version = ci.version + 1, ci.updatedAt = :now "
            + "WHERE ci.id = :itemId AND ci.deletedAt IS NULL AND ci.quantity + :delta <= 100")
    int addQuantityAtomically(
            @Param("itemId") String itemId,
            @Param("delta") int delta,
            @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE CartItem ci SET ci.quantity = :quantity, "
            + "ci.version = ci.version + 1, ci.updatedAt = :now "
            + "WHERE ci.id = :itemId AND ci.cart.id = :cartId AND ci.deletedAt IS NULL AND ci.version = :expectedVersion")
    int updateQuantityWithCas(
            @Param("itemId") String itemId,
            @Param("cartId") String cartId,
            @Param("quantity") int quantity,
            @Param("expectedVersion") long expectedVersion,
            @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE CartItem ci SET ci.deletedAt = :now, ci.updatedAt = :now, ci.version = ci.version + 1 "
            + "WHERE ci.id = :itemId AND ci.cart.id = :cartId AND ci.deletedAt IS NULL")
    int softDeleteByIdAndCartId(
            @Param("itemId") String itemId,
            @Param("cartId") String cartId,
            @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE CartItem ci SET ci.deletedAt = :now, ci.updatedAt = :now, ci.version = ci.version + 1 "
            + "WHERE ci.cart.id = :cartId AND ci.deletedAt IS NULL")
    int softDeleteAllByCartId(@Param("cartId") String cartId, @Param("now") LocalDateTime now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE CartItem ci SET ci.deletedAt = :now, ci.updatedAt = :now, ci.version = ci.version + 1 "
            + "WHERE ci.id = :itemId AND ci.skuId = :skuId AND ci.version = :version AND ci.deletedAt IS NULL "
            + "AND ci.cart.id IN (SELECT c.id FROM Cart c WHERE c.ownerId = :ownerId)")
    int softDeleteForOrderPlaced(
            @Param("itemId") String itemId,
            @Param("skuId") String skuId,
            @Param("version") long version,
            @Param("ownerId") String ownerId,
            @Param("now") LocalDateTime now
    );
}
