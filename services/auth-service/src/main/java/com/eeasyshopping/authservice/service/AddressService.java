package com.eeasyshopping.authservice.service;

import com.eeasyshopping.authservice.common.ApiException;
import com.eeasyshopping.authservice.domain.Address;
import com.eeasyshopping.authservice.dto.AddressRequest;
import com.eeasyshopping.authservice.dto.AddressResponse;
import com.eeasyshopping.authservice.dto.InternalAddressResponse;
import com.eeasyshopping.authservice.dto.UpdateAddressRequest;
import com.eeasyshopping.authservice.repository.AddressRepository;
import com.eeasyshopping.authservice.security.AuthenticatedUser;
import com.eeasyshopping.authservice.security.JwtAndServiceAuthFilter;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AddressService {

    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private final AddressRepository addressRepository;

    public AddressService(AddressRepository addressRepository) {
        this.addressRepository = addressRepository;
    }

    @Transactional(readOnly = true)
    public List<AddressResponse> listMyAddresses(String userId) {
        return addressRepository.findByUserIdAndDeletedAtIsNullOrderByIsDefaultDescCreatedAtDesc(userId)
                .stream()
                .map(AuthMapper::toAddressResponse)
                .toList();
    }

    @Transactional
    public AddressResponse createAddress(String userId, AddressRequest request) {
        LocalDateTime now = LocalDateTime.now(ZONE_VN);
        boolean isDefault = Boolean.TRUE.equals(request.isDefault());
        if (isDefault) {
            addressRepository.clearDefaultForUser(userId);
        }

        Address address = Address.builder()
                .id(UUID.randomUUID().toString())
                .userId(userId)
                .recipientName(request.recipientName().trim())
                .phone(request.phone().trim())
                .street(request.street().trim())
                .ward(trimToNull(request.ward()))
                .district(request.district().trim())
                .city(request.city().trim())
                .isDefault(isDefault)
                .createdAt(now)
                .updatedAt(now)
                .build();

        address = addressRepository.save(address);
        return AuthMapper.toAddressResponse(address);
    }

    @Transactional
    public AddressResponse updateAddress(String userId, String addressId, UpdateAddressRequest request) {
        Address address = addressRepository.findByIdAndUserIdAndDeletedAtIsNull(addressId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Không tìm thấy địa chỉ."));

        if (request.recipientName() != null) {
            address.setRecipientName(requireNonBlank(request.recipientName(), "Tên người nhận"));
        }
        if (request.phone() != null) {
            address.setPhone(requireNonBlank(request.phone(), "Số điện thoại"));
        }
        if (request.street() != null) {
            address.setStreet(requireNonBlank(request.street(), "Địa chỉ đường"));
        }
        if (request.ward() != null) {
            address.setWard(trimToNull(request.ward()));
        }
        if (request.district() != null) {
            address.setDistrict(requireNonBlank(request.district(), "Quận/Huyện"));
        }
        if (request.city() != null) {
            address.setCity(requireNonBlank(request.city(), "Tỉnh/Thành phố"));
        }
        if (Boolean.TRUE.equals(request.isDefault())) {
            addressRepository.clearDefaultForUser(userId);
            address.setDefault(true);
        } else if (Boolean.FALSE.equals(request.isDefault())) {
            address.setDefault(false);
        }

        address.setUpdatedAt(LocalDateTime.now(ZONE_VN));
        address = addressRepository.save(address);
        return AuthMapper.toAddressResponse(address);
    }

    @Transactional
    public void deleteAddress(String userId, String addressId) {
        Address address = addressRepository.findByIdAndUserIdAndDeletedAtIsNull(addressId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Không tìm thấy địa chỉ."));
        LocalDateTime now = LocalDateTime.now(ZONE_VN);
        address.setDefault(false);
        address.setDeletedAt(now);
        address.setUpdatedAt(now);
        addressRepository.save(address);
    }

    @Transactional(readOnly = true)
    public InternalAddressResponse getAddressForUserOrInternal(
            String pathUserId,
            String addressId,
            Authentication authentication
    ) {
        boolean isInternalService = authentication.getAuthorities().stream()
                .anyMatch(a -> JwtAndServiceAuthFilter.SYSTEM_EVENT_INGEST.equals(a.getAuthority()));
        boolean isOwner = (authentication.getPrincipal() instanceof AuthenticatedUser user
                && user.userId().equals(pathUserId))
                || (authentication.getPrincipal() instanceof UserDetails ud
                && ud.getUsername().equals(pathUserId));

        if (!isInternalService && !isOwner) {
            throw new AccessDeniedException("Không có quyền truy cập địa chỉ này.");
        }

        Address address = addressRepository.findByIdAndUserIdAndDeletedAtIsNull(addressId, pathUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Không tìm thấy địa chỉ."));
        return AuthMapper.toInternalAddressResponse(address);
    }

    private String requireNonBlank(String value, String label) {
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID", label + " không được để trống.");
        }
        return trimmed;
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
