package com.eeasyshopping.shopservice.repository;

import com.eeasyshopping.shopservice.domain.MediaFile;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MediaFileRepository extends JpaRepository<MediaFile, String> {

    Optional<MediaFile> findByIdAndDeletedAtIsNull(String id);
}
