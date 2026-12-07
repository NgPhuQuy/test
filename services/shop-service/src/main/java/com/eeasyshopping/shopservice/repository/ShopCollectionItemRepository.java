package com.eeasyshopping.shopservice.repository;

import com.eeasyshopping.shopservice.domain.ShopCollectionItem;
import com.eeasyshopping.shopservice.domain.ShopCollectionItemId;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShopCollectionItemRepository extends JpaRepository<ShopCollectionItem, ShopCollectionItemId> {

    List<ShopCollectionItem> findByIdCollectionIdOrderBySortOrderAsc(String collectionId);

    List<ShopCollectionItem> findByIdCollectionIdInOrderBySortOrderAsc(Collection<String> collectionIds);

    void deleteByIdCollectionIdAndIdProductId(String collectionId, String productId);
}
