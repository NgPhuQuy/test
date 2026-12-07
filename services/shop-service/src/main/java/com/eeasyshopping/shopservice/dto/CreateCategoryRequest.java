package com.eeasyshopping.shopservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateCategoryRequest(
        @NotBlank(message = "name không được để trống")
        @Size(max = 150, message = "name tối đa 150 ký tự")
        String name,

        @NotBlank(message = "slug không được để trống")
        @Size(max = 180, message = "slug tối đa 180 ký tự")
        String slug,

        @Size(max = 36, message = "parentId tối đa 36 ký tự")
        String parentId,

        @Size(max = 32, message = "status tối đa 32 ký tự")
        String status
) {
}
