package com.eeasyshopping.shopservice.dto;

import jakarta.validation.constraints.Size;
import java.util.List;

public record UpdateProductRequest(
        @Size(max = 255, message = "name tối đa 255 ký tự")
        String name,

        @Size(max = 10000, message = "description tối đa 10000 ký tự")
        String description,

        @Size(max = 32, message = "status tối đa 32 ký tự")
        String status,

        List<String> categoryIds,

        List<String> imageUrls
) {
}
