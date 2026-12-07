package com.eeasyshopping.shopservice.dto;

import jakarta.validation.constraints.Size;

public record UpdateShopRequest(
        @Size(max = 150, message = "name tối đa 150 ký tự")
        String name,

        @Size(max = 5000, message = "description tối đa 5000 ký tự")
        String description,

        @Size(max = 500, message = "address tối đa 500 ký tự")
        String address,

        @Size(max = 30, message = "phone tối đa 30 ký tự")
        String phone,

        @Size(max = 1000, message = "logoUrl tối đa 1000 ký tự")
        String logoUrl
) {
}
