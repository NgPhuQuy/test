package com.eeasyshopping.authservice.controller;

import com.eeasyshopping.authservice.dto.AssignPermissionRequest;
import com.eeasyshopping.authservice.dto.RoleResponse;
import com.eeasyshopping.authservice.service.RoleService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/roles")
public class RoleController {

    private final RoleService roleService;

    public RoleController(RoleService roleService) {
        this.roleService = roleService;
    }

    @GetMapping
    public ResponseEntity<List<RoleResponse>> listRoles() {
        return ResponseEntity.ok(roleService.listRoles());
    }

    @PostMapping("/{roleId}/permissions")
    public ResponseEntity<RoleResponse> assignPermission(
            @PathVariable String roleId,
            @RequestBody AssignPermissionRequest request
    ) {
        return ResponseEntity.ok(roleService.assignPermission(roleId, request));
    }

    @DeleteMapping("/{roleId}/permissions/{permissionId}")
    public ResponseEntity<Void> removePermission(
            @PathVariable String roleId,
            @PathVariable String permissionId
    ) {
        roleService.removePermission(roleId, permissionId);
        return ResponseEntity.noContent().build();
    }
}
