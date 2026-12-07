package com.eeasyshopping.shopservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ShopCollectionItemId implements Serializable {

    @Column(name = "collection_id", length = 36, nullable = false)
    private String collectionId;

    @Column(name = "product_id", length = 36, nullable = false)
    private String productId;

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ShopCollectionItemId that)) {
            return false;
        }
        return Objects.equals(collectionId, that.collectionId)
                && Objects.equals(productId, that.productId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(collectionId, productId);
    }
}
