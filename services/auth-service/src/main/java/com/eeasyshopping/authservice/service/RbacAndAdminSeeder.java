package com.eeasyshopping.authservice.service;

import com.eeasyshopping.authservice.domain.Permission;
import com.eeasyshopping.authservice.domain.Role;
import com.eeasyshopping.authservice.domain.User;
import com.eeasyshopping.authservice.domain.UserStatus;
import com.eeasyshopping.authservice.repository.PermissionRepository;
import com.eeasyshopping.authservice.repository.RoleRepository;
import com.eeasyshopping.authservice.repository.UserRepository;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class RbacAndAdminSeeder implements ApplicationRunner {

    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private static final List<String> CUSTOMER_PERMISSIONS = List.of(
            "USER_READ_SELF",
            "USER_MANAGE_SELF",
            "ADDRESS_MANAGE_SELF",
            "SELLER_APPLICATION_CREATE",
            "SELLER_APPLICATION_READ_SELF",
            "CART_READ_SELF",
            "CART_MANAGE_SELF",
            "ORDER_CREATE",
            "ORDER_READ_SELF",
            "ORDER_CANCEL_SELF",
            "PAYMENT_CREATE",
            "PAYMENT_READ_SELF",
            "NOTIFICATION_READ_SELF",
            "NOTIFICATION_MANAGE_SELF"
    );

    private static final List<String> SELLER_ONLY_PERMISSIONS = List.of(
            "SHOP_CREATE",
            "SHOP_MANAGE_SELF",
            "SHOP_READ_SELF",
            "PRODUCT_MANAGE_SELF",
            "INVENTORY_MANAGE_SELF",
            "COLLECTION_MANAGE_SELF",
            "SELLER_ORDER_READ_SELF",
            "SELLER_ORDER_MANAGE_SELF"
    );

    private static final List<String> ADMIN_ONLY_PERMISSIONS = List.of(
            "ROLE_MANAGE",
            "USER_MANAGE",
            "USER_ROLE_GRANT",
            "SELLER_APPLICATION_REVIEW",
            "SELLER_APPLICATION_READ_ALL",
            "CATEGORY_MANAGE",
            "PRODUCT_MODERATE",
            "SHOP_MANAGE_ALL",
            "ORDER_READ_ALL",
            "AUDIT_READ"
    );

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public RbacAndAdminSeeder(
            RoleRepository roleRepository,
            PermissionRepository permissionRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Map<String, Permission> permissionsByCode = new LinkedHashMap<>();
        for (String code : CUSTOMER_PERMISSIONS) {
            permissionsByCode.put(code, ensurePermission(code));
        }
        for (String code : SELLER_ONLY_PERMISSIONS) {
            permissionsByCode.put(code, ensurePermission(code));
        }
        for (String code : ADMIN_ONLY_PERMISSIONS) {
            permissionsByCode.put(code, ensurePermission(code));
        }

        Role customerRole = ensureRole("CUSTOMER", "Standard customer role");
        Role sellerRole = ensureRole("SELLER", "Verified seller role");
        Role adminRole = ensureRole("ADMIN", "Platform administrator role");

        addMissingPermissions(customerRole, permissionsByCode, CUSTOMER_PERMISSIONS);
        addMissingPermissions(sellerRole, permissionsByCode, CUSTOMER_PERMISSIONS);
        addMissingPermissions(sellerRole, permissionsByCode, SELLER_ONLY_PERMISSIONS);
        addMissingPermissions(adminRole, permissionsByCode, CUSTOMER_PERMISSIONS);
        addMissingPermissions(adminRole, permissionsByCode, ADMIN_ONLY_PERMISSIONS);

        roleRepository.save(customerRole);
        roleRepository.save(sellerRole);
        roleRepository.save(adminRole);

        seedAdminUser(adminRole, customerRole);
    }

    private Permission ensurePermission(String code) {
        return permissionRepository.findByCode(code)
                .orElseGet(() -> permissionRepository.save(Permission.builder()
                        .id(UUID.randomUUID().toString())
                        .code(code)
                        .description(code)
                        .build()));
    }

    private Role ensureRole(String name, String description) {
        return roleRepository.findByName(name)
                .orElseGet(() -> roleRepository.save(Role.builder()
                        .id(UUID.randomUUID().toString())
                        .name(name)
                        .description(description)
                        .build()));
    }

    private void addMissingPermissions(Role role, Map<String, Permission> byCode, List<String> codes) {
        for (String code : codes) {
            Permission permission = byCode.get(code);
            if (permission != null && !role.getPermissions().contains(permission)) {
                role.getPermissions().add(permission);
            }
        }
    }

    private void seedAdminUser(Role adminRole, Role customerRole) {
        String adminEmail = "admin@eeasyshopping.local";
        User admin = userRepository.findByEmailIgnoreCase(adminEmail).orElse(null);
        LocalDateTime now = LocalDateTime.now(ZONE_VN);
        if (admin == null) {
            admin = User.builder()
                    .id(UUID.randomUUID().toString())
                    .email(adminEmail)
                    .passwordHash(passwordEncoder.encode("Admin@123456"))
                    .fullName("System Administrator")
                    .status(UserStatus.ACTIVE)
                    .emailVerified(true)
                    .createdAt(now)
                    .updatedAt(now)
                    .roles(Set.of(adminRole, customerRole))
                    .build();
            userRepository.save(admin);
            return;
        }
        boolean changed = false;
        if (!admin.getRoles().contains(adminRole)) {
            admin.getRoles().add(adminRole);
            changed = true;
        }
        if (!admin.getRoles().contains(customerRole)) {
            admin.getRoles().add(customerRole);
            changed = true;
        }
        if (changed) {
            admin.setUpdatedAt(now);
            userRepository.save(admin);
        }
    }
}
