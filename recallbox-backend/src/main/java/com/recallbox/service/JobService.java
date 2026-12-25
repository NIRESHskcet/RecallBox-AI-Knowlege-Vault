package com.recallbox.service;

import com.recallbox.config.AppProperties;
import com.recallbox.entity.JobStatus;
import com.recallbox.entity.JobType;
import com.recallbox.entity.ProcessingJob;
import com.recallbox.repository.ProcessingJobRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Durable job queue operations. Every method is a short transaction; no external calls happen here. */
@Service
public class JobService {

    public static final Set<JobStatus> ACTIVE = EnumSet.of(JobStatus.QUEUED, JobStatus.PROCESSING);

    private final ProcessingJobRepository jobs;
    private final AppProperties props;

    public JobService(ProcessingJobRepository jobs, AppProperties props) {
        this.jobs = jobs;
        this.props = props;
    }

    /** Idempotent: returns the existing active job of the same type for the resource instead of creating a duplicate. */
    @Transactional
    public ProcessingJob enqueue(UUID userId, UUID resourceId, JobType type) {
        Optional<ProcessingJob> existing = jobs.findFirstByResourceIdAndJobTypeAndStatusIn(resourceId, type, ACTIVE);
        if (existing.isPresent()) return existing.get();
        ProcessingJob j = new ProcessingJob();
        j.setUserId(userId);
        j.setResourceId(resourceId);
        j.setJobType(type);
        j.setMaxAttempts(props.getProcessing().getMaxAttempts());
        return jobs.save(j);
    }

    @Transactional(readOnly = true)
    public List<ProcessingJob> activeJobs(UUID resourceId) {
        return jobs.findByResourceIdAndStatusIn(resourceId, ACTIVE);
    }

    /** Claims up to {@code limit} runnable jobs (FOR UPDATE SKIP LOCKED) and marks them PROCESSING for this worker. */
    @Transactional
    public List<ProcessingJob> claim(int limit, String workerId) {
        List<ProcessingJob> claimed = jobs.claimBatch(limit);
        Instant now = Instant.now();
        for (ProcessingJob j : claimed) {
            j.setStatus(JobStatus.PROCESSING);
            j.setAttemptCount(j.getAttemptCount() + 1);
            j.setLockedAt(now);
            j.setLockedBy(workerId);
            j.setStartedAt(now);
        }
        return jobs.saveAll(claimed);
    }

    @Transactional
    public void markSucceeded(UUID jobId) {
        jobs.findById(jobId).ifPresent(j -> {
            j.setStatus(JobStatus.SUCCEEDED);
            j.setCompletedAt(Instant.now());
            j.setLockedBy(null);
            j.setLastError(null);
            jobs.save(j);
        });
    }

    /** @param countAttempt false for provider rate limiting: waiting for quota should not exhaust the attempt budget */
    @Transactional
    public void scheduleRetry(UUID jobId, Duration delay, String error, boolean countAttempt) {
        jobs.findById(jobId).ifPresent(j -> {
            j.setStatus(JobStatus.QUEUED);
            j.setAvailableAt(Instant.now().plus(delay));
            j.setLockedAt(null);
            j.setLockedBy(null);
            j.setLastError(truncate(error));
            if (!countAttempt && j.getAttemptCount() > 0) j.setAttemptCount(j.getAttemptCount() - 1);
            jobs.save(j);
        });
    }

    @Transactional
    public void markFailed(UUID jobId, String error) {
        jobs.findById(jobId).ifPresent(j -> {
            j.setStatus(JobStatus.FAILED);
            j.setCompletedAt(Instant.now());
            j.setLockedBy(null);
            j.setLastError(truncate(error));
            jobs.save(j);
        });
    }

    @Transactional(readOnly = true)
    public List<ProcessingJob> findStale() {
        return jobs.findStaleProcessing(Instant.now().minus(props.getProcessing().getLockTimeout()));
    }

    /** Exponential backoff: base * 2^(attempt-1), capped. */
    public Duration backoff(int attempt) {
        long baseMs = props.getProcessing().getBackoffBase().toMillis();
        long maxMs = props.getProcessing().getBackoffMax().toMillis();
        long factor = 1L << Math.min(Math.max(attempt - 1, 0), 20);
        return Duration.ofMillis(Math.min(maxMs, baseMs * factor));
    }

    /** Short, stack-free text safe to expose through the jobs API. */
    static String truncate(String s) {
        if (s == null) return null;
        String oneLine = s.replaceAll("\\s+", " ").trim();
        return oneLine.length() > 500 ? oneLine.substring(0, 500) : oneLine;
    }
}
