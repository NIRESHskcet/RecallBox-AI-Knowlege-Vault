package com.recallbox.repository;

import com.recallbox.entity.ResourceSummary;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SummaryRepository extends JpaRepository<ResourceSummary, UUID> {

    Optional<ResourceSummary> findFirstByResourceIdOrderByCreatedAtDesc(UUID resourceId);

    /** Latest summary for each of the given resources (a resource may appear once; ties are resolved by the caller). */
    @Query("select s from ResourceSummary s where s.resourceId in :ids and s.createdAt = "
            + "(select max(s2.createdAt) from ResourceSummary s2 where s2.resourceId = s.resourceId)")
    List<ResourceSummary> findLatestForResources(@Param("ids") Collection<UUID> ids);
}
