package com.recallbox.repository;

import com.recallbox.entity.Resource;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ResourceRepository extends JpaRepository<Resource, UUID>, JpaSpecificationExecutor<Resource> {

    Optional<Resource> findByIdAndUserIdAndDeletedAtIsNull(UUID id, UUID userId);

    Optional<Resource> findFirstByUserIdAndUrlIgnoreCaseAndDeletedAtIsNull(UUID userId, String url);

    List<Resource> findByIdInAndUserIdAndDeletedAtIsNull(Collection<UUID> ids, UUID userId);

    /** Favorites newest-first. */
    @Query(value = "select r from Resource r join Favorite f on f.id.resourceId = r.id "
            + "where f.id.userId = :userId and r.userId = :userId and r.deletedAt is null order by f.createdAt desc",
            countQuery = "select count(r) from Resource r join Favorite f on f.id.resourceId = r.id "
            + "where f.id.userId = :userId and r.userId = :userId and r.deletedAt is null")
    Page<Resource> findFavorites(@Param("userId") UUID userId, Pageable pageable);

    long countByUserIdAndDeletedAtIsNull(UUID userId);
}
