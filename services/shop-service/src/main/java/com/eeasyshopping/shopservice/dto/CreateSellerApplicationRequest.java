package com.eeasyshopping.shopservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateSellerApplicationRequest(
        @NotBlank(message = "shopName không được để trống")
        @Size(max = 150, message = "shopName tối đa 150 ký tự")
        String shopName,

        @Size(max = 100, message = "businessLicense tối đa 100 ký tự")
        String businessLicense,

        @NotBlank(message = "idCardNumber không được để trống")
        @Size(max = 50, message = "idCardNumber tối đa 50 ký tự")
        String idCardNumber,

        @Size(max = 50, message = "taxCode tối đa 50 ký tự")
        String taxCode,

        @NotBlank(message = "contactPhone không được để trống")
        @Size(max = 30, message = "contactPhone tối đa 30 ký tự")
        String contactPhone,

        @NotBlank(message = "address không được để trống")
        @Size(max = 500, message = "address tối đa 500 ký tự")
        String address
) {
}
