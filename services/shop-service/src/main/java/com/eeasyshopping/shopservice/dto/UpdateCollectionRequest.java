package com.eeasyshopping.shopservice.dto;

import jakarta.validation.constraints.Size;

public record UpdateCollectionRequest(
        @Size(max = 150, message = "name tối đa 150 ký tự")
        String name,

        @Size(max = 500, message = "description tối đa 500 ký tự")
        String description,

        @Size(max = 32, message = "status tối đa 32 ký tự")
        String status
) {
}
