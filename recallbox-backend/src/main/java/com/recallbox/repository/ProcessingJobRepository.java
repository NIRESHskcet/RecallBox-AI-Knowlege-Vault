package com.recallbox.repository;

import com.recallbox.entity.JobStatus;
import com.recallbox.entity.JobType;
import com.recallbox.entity.ProcessingJob;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProcessingJobRepository extends JpaRepository<ProcessingJob, UUID> {

    /**
     * Claims runnable jobs. FOR UPDATE SKIP LOCKED lets several workers/instances poll concurrently without
     * blocking or double-claiming. Must run inside a (short) transaction; no external calls may happen while the locks are held.
     */
    @Query(value = "select * from processing_jobs where status = 'QUEUED' and available_at <= now() "
            + "order by created_at limit :limit for update skip locked", nativeQuery = true)
    List<ProcessingJob> claimBatch(@Param("limit") int limit);

    @Query("select j from ProcessingJob j where j.status = com.recallbox.entity.JobStatus.PROCESSING and j.lockedAt < :cutoff")
    List<ProcessingJob> findStaleProcessing(@Param("cutoff") Instant cutoff);

    List<ProcessingJob> findByResourceIdAndStatusIn(UUID resourceId, Collection<JobStatus> statuses);

    Optional<ProcessingJob> findFirstByResourceIdAndJobTypeAndStatusIn(UUID resourceId, JobType type, Collection<JobStatus> statuses);

    Optional<ProcessingJob> findByIdAndUserId(UUID id, UUID userId);
}
