package com.eeasyshopping.authservice.service;

import com.eeasyshopping.authservice.domain.Address;
import com.eeasyshopping.authservice.domain.Permission;
import com.eeasyshopping.authservice.domain.Role;
import com.eeasyshopping.authservice.domain.User;
import com.eeasyshopping.authservice.dto.AddressResponse;
import com.eeasyshopping.authservice.dto.InternalAddressResponse;
import com.eeasyshopping.authservice.dto.PermissionResponse;
import com.eeasyshopping.authservice.dto.RoleResponse;
import com.eeasyshopping.authservice.dto.UserSummaryResponse;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class AuthMapper {

    private AuthMapper() {
    }

    public static List<String> extractRoles(User user) {
        return user.getRoles().stream()
                .map(Role::getName)
                .distinct()
                .sorted()
                .toList();
    }

    public static List<String> extractPermissions(User user) {
        return user.getRoles().stream()
                .flatMap(role -> role.getPermissions().stream())
                .map(Permission::getCode)
                .distinct()
                .sorted()
                .toList();
    }

    public static UserSummaryResponse toUserSummary(User user) {
        return new UserSummaryResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getPhone(),
                user.isEmailVerified(),
                user.getStatus(),
                extractRoles(user),
                extractPermissions(user)
        );
    }

    public static AddressResponse toAddressResponse(Address address) {
        return new AddressResponse(
                address.getId(),
                address.getUserId(),
                address.getRecipientName(),
                address.getPhone(),
                address.getStreet(),
                address.getWard(),
                address.getDistrict(),
                address.getCity(),
                address.isDefault(),
                formatFullAddress(address),
                address.getCreatedAt(),
                address.getUpdatedAt()
        );
    }

    public static InternalAddressResponse toInternalAddressResponse(Address address) {
        return new InternalAddressResponse(
                address.getId(),
                address.getUserId(),
                address.getRecipientName(),
                address.getPhone(),
                address.getStreet(),
                address.getWard(),
                address.getDistrict(),
                address.getCity(),
                formatFullAddress(address)
        );
    }

    public static RoleResponse toRoleResponse(Role role) {
        List<PermissionResponse> permissions = role.getPermissions().stream()
                .sorted(Comparator.comparing(Permission::getCode))
                .map(p -> new PermissionResponse(p.getId(), p.getCode(), p.getDescription()))
                .toList();
        return new RoleResponse(role.getId(), role.getName(), role.getDescription(), permissions);
    }

    public static String formatFullAddress(Address address) {
        List<String> parts = new ArrayList<>();
        if (address.getStreet() != null && !address.getStreet().isBlank()) {
            parts.add(address.getStreet().trim());
        }
        if (address.getWard() != null && !address.getWard().isBlank()) {
            parts.add(address.getWard().trim());
        }
        if (address.getDistrict() != null && !address.getDistrict().isBlank()) {
            parts.add(address.getDistrict().trim());
        }
        if (address.getCity() != null && !address.getCity().isBlank()) {
            parts.add(address.getCity().trim());
        }
        return String.join(", ", parts);
    }
}
