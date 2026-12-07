package com.eeasyshopping.authservice.repository;

import com.eeasyshopping.authservice.domain.Address;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AddressRepository extends JpaRepository<Address, String> {

    List<Address> findByUserIdAndDeletedAtIsNullOrderByIsDefaultDescCreatedAtDesc(String userId);

    Optional<Address> findByIdAndUserIdAndDeletedAtIsNull(String id, String userId);

    @Modifying
    @Query("UPDATE Address a SET a.isDefault = false WHERE a.userId = :userId AND a.deletedAt IS NULL AND a.isDefault = true")
    void clearDefaultForUser(@Param("userId") String userId);
}
