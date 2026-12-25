package com.recallbox.repository;

import com.recallbox.entity.Favorite;
import com.recallbox.entity.FavoriteId;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FavoriteRepository extends JpaRepository<Favorite, FavoriteId> {

    @Modifying
    @Query("delete from Favorite f where f.id.userId = :userId and f.id.resourceId = :resourceId")
    int deleteByUserAndResource(@Param("userId") UUID userId, @Param("resourceId") UUID resourceId);

    @Query("select f.id.resourceId from Favorite f where f.id.userId = :userId and f.id.resourceId in :ids")
    List<UUID> findFavoritedIds(@Param("userId") UUID userId, @Param("ids") Collection<UUID> ids);

    long countByIdUserId(UUID userId);
}
