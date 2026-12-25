package com.recallbox.repository;

import com.recallbox.entity.UserCollection;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CollectionRepository extends JpaRepository<UserCollection, UUID> {

    interface CollectionCount {
        UUID getId();
        long getCnt();
    }

    Optional<UserCollection> findByIdAndUserId(UUID id, UUID userId);

    List<UserCollection> findByUserIdOrderByCreatedAtDesc(UUID userId);

    List<UserCollection> findByIdInAndUserId(Collection<UUID> ids, UUID userId);

    boolean existsByUserIdAndNameIgnoreCase(UUID userId, String name);

    Optional<UserCollection> findByUserIdAndNameIgnoreCase(UUID userId, String name);

    @Query("select c.id as id, count(r) as cnt from Resource r join r.collections c "
            + "where c.id in :ids and r.deletedAt is null group by c.id")
    List<CollectionCount> countResources(@Param("ids") Collection<UUID> ids);
}
