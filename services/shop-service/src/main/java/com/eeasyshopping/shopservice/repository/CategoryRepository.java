package com.eeasyshopping.shopservice.repository;

import com.eeasyshopping.shopservice.domain.Category;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, String> {

    Optional<Category> findByIdAndDeletedAtIsNull(String id);

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, String id);

    List<Category> findByStatusAndDeletedAtIsNullOrderByNameAsc(String status);

    List<Category> findByIdInAndDeletedAtIsNull(Collection<String> ids);
}
