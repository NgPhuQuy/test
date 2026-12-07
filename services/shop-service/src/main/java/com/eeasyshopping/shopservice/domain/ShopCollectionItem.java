package com.eeasyshopping.shopservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "shop_collection_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ShopCollectionItem {

    @EmbeddedId
    private ShopCollectionItemId id;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;
}
