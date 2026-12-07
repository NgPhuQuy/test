package com.eeasyshopping.authservice.service;

import com.eeasyshopping.authservice.common.ApiException;
import com.eeasyshopping.authservice.domain.Permission;
import com.eeasyshopping.authservice.domain.Role;
import com.eeasyshopping.authservice.dto.AssignPermissionRequest;
import com.eeasyshopping.authservice.dto.RoleResponse;
import com.eeasyshopping.authservice.repository.PermissionRepository;
import com.eeasyshopping.authservice.repository.RoleRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RoleService {

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;

    public RoleService(RoleRepository roleRepository, PermissionRepository permissionRepository) {
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
    }

    @Transactional(readOnly = true)
    public List<RoleResponse> listRoles() {
        return roleRepository.findAllByOrderByNameAsc().stream()
                .map(AuthMapper::toRoleResponse)
                .toList();
    }

    @Transactional
    public RoleResponse assignPermission(String roleId, AssignPermissionRequest request) {
        Role role = roleRepository.findById(roleId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Không tìm thấy role."));

        Permission permission;
        if (request != null && request.permissionId() != null && !request.permissionId().isBlank()) {
            permission = permissionRepository.findById(request.permissionId().trim())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                            "Không tìm thấy permission."));
        } else if (request != null && request.permissionCode() != null && !request.permissionCode().isBlank()) {
            permission = permissionRepository.findByCode(request.permissionCode().trim())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                            "Không tìm thấy permission."));
        } else {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID",
                    "Phải cung cấp permissionId hoặc permissionCode.");
        }

        if (!role.getPermissions().contains(permission)) {
            role.getPermissions().add(permission);
            role = roleRepository.save(role);
        }
        return AuthMapper.toRoleResponse(role);
    }

    @Transactional
    public void removePermission(String roleId, String permissionId) {
        Role role = roleRepository.findById(roleId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Không tìm thấy role."));
        Permission permission = permissionRepository.findById(permissionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Không tìm thấy permission."));

        if (role.getPermissions().remove(permission)) {
            roleRepository.save(role);
        }
    }
}
