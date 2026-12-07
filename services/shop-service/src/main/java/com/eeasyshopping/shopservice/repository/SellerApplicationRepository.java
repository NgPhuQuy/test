package com.eeasyshopping.shopservice.repository;

import com.eeasyshopping.shopservice.domain.SellerApplication;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SellerApplicationRepository extends JpaRepository<SellerApplication, String> {

    Optional<SellerApplication> findByIdAndDeletedAtIsNull(String id);

    boolean existsByUserIdAndStatusInAndDeletedAtIsNull(String userId, Collection<String> statuses);

    List<SellerApplication> findByUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(String userId);

    Page<SellerApplication> findByDeletedAtIsNullOrderByCreatedAtDesc(Pageable pageable);

    Page<SellerApplication> findByStatusAndDeletedAtIsNullOrderByCreatedAtDesc(String status, Pageable pageable);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE SellerApplication a SET a.status = :targetStatus, a.rejectionReason = :reason, "
            + "a.reviewedBy = :reviewerId, a.reviewedAt = :now, a.updatedAt = :now "
            + "WHERE a.id = :id AND a.status = 'UNDER_REVIEW' AND a.deletedAt IS NULL")
    int reviewIfUnderReview(
            @Param("id") String id,
            @Param("targetStatus") String targetStatus,
            @Param("reason") String reason,
            @Param("reviewerId") String reviewerId,
            @Param("now") LocalDateTime now
    );
}
