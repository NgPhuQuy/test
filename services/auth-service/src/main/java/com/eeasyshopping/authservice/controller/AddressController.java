package com.eeasyshopping.authservice.controller;

import com.eeasyshopping.authservice.common.ApiException;
import com.eeasyshopping.authservice.dto.AddressRequest;
import com.eeasyshopping.authservice.dto.AddressResponse;
import com.eeasyshopping.authservice.dto.InternalAddressResponse;
import com.eeasyshopping.authservice.dto.UpdateAddressRequest;
import com.eeasyshopping.authservice.security.AuthenticatedUser;
import com.eeasyshopping.authservice.service.AddressService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class AddressController {

    private final AddressService addressService;

    public AddressController(AddressService addressService) {
        this.addressService = addressService;
    }

    @GetMapping("/addresses")
    public ResponseEntity<List<AddressResponse>> listMyAddresses(Authentication authentication) {
        return ResponseEntity.ok(addressService.listMyAddresses(requireUserId(authentication)));
    }

    @PostMapping("/addresses")
    public ResponseEntity<AddressResponse> createAddress(
            Authentication authentication,
            @Valid @RequestBody AddressRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(addressService.createAddress(requireUserId(authentication), request));
    }

    @PatchMapping("/addresses/{addressId}")
    public ResponseEntity<AddressResponse> updateAddress(
            Authentication authentication,
            @PathVariable String addressId,
            @Valid @RequestBody UpdateAddressRequest request
    ) {
        return ResponseEntity.ok(addressService.updateAddress(requireUserId(authentication), addressId, request));
    }

    @DeleteMapping("/addresses/{addressId}")
    public ResponseEntity<Void> deleteAddress(
            Authentication authentication,
            @PathVariable String addressId
    ) {
        addressService.deleteAddress(requireUserId(authentication), addressId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/users/{userId}/addresses/{addressId}")
    public ResponseEntity<InternalAddressResponse> getAddressForUserOrInternal(
            @PathVariable String userId,
            @PathVariable String addressId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(addressService.getAddressForUserOrInternal(userId, addressId, authentication));
    }

    private String requireUserId(Authentication authentication) {
        if (authentication != null) {
            if (authentication.getPrincipal() instanceof AuthenticatedUser au) {
                return au.userId();
            }
            if (authentication.getPrincipal() instanceof UserDetails ud) {
                return ud.getUsername();
            }
        }
        throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Chưa xác thực người dùng.");
    }
}
