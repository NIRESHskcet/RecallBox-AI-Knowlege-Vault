package com.recallbox.processing;

import com.recallbox.ai.AiProviderException;
import com.recallbox.config.AppProperties;
import com.recallbox.entity.JobStatus;
import com.recallbox.entity.ProcessingJob;
import com.recallbox.extraction.ExtractionException;
import com.recallbox.service.JobService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.net.InetAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Polls the durable job table, claims runnable jobs (FOR UPDATE SKIP LOCKED, so several instances can run safely) and executes them on a
 * bounded worker pool. Retries use exponential backoff; provider rate limiting honours Retry-After and does not burn attempts.
 */
@Component
public class JobWorker {

    private static final Logger log = LoggerFactory.getLogger(JobWorker.class);

    private final JobService jobs;
    private final ProcessingPipeline pipeline;
    private final AppProperties.Processing cfg;
    private final AtomicInteger inFlight = new AtomicInteger();
    private final String workerId;
    private ExecutorService pool;

    public JobWorker(JobService jobs, ProcessingPipeline pipeline, AppProperties props) {
        this.jobs = jobs;
        this.pipeline = pipeline;
        this.cfg = props.getProcessing();
        this.workerId = hostName() + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    @PostConstruct
    void start() {
        if (!cfg.isEnabled()) {
            log.info("Background processing is disabled (recallbox.processing.enabled=false)");
            return;
        }
        pool = Executors.newFixedThreadPool(Math.max(1, cfg.getWorkerThreads()), r -> {
            Thread t = new Thread(r, "recallbox-job-" + System.nanoTime() % 10_000);
            t.setDaemon(true);
            return t;
        });
        log.info("Job worker {} started with {} threads", workerId, cfg.getWorkerThreads());
    }

    @PreDestroy
    void stop() {
        if (pool != null) {
            pool.shutdown();
            try {
                pool.awaitTermination(15, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Scheduled(fixedDelayString = "${recallbox.processing.poll-interval}")
    public void poll() {
        if (pool == null) return;
        try {
            recoverStale();
            int free = Math.max(1, cfg.getWorkerThreads()) - inFlight.get();
            if (free <= 0) return;
            List<ProcessingJob> claimed = jobs.claim(Math.min(free, cfg.getClaimBatchSize()), workerId);
            for (ProcessingJob job : claimed) {
                inFlight.incrementAndGet();
                pool.execute(() -> {
                    try {
                        execute(job);
                    } finally {
                        inFlight.decrementAndGet();
                    }
                });
            }
        } catch (RuntimeException e) {
            log.error("Job polling failed", e);
        }
    }

    /** Jobs whose worker died while PROCESSING are re-queued (or failed once attempts are exhausted). */
    void recoverStale() {
        for (ProcessingJob j : jobs.findStale()) {
            if (j.getAttemptCount() < j.getMaxAttempts()) {
                log.warn("Re-queueing stale job {} (locked by {})", j.getId(), j.getLockedBy());
                jobs.scheduleRetry(j.getId(), Duration.ZERO, "Worker lock expired", true);
            } else {
                jobs.markFailed(j.getId(), "Worker lock expired after the final attempt");
                pipeline.onPermanentFailure(j, new IllegalStateException("Worker lock expired"));
            }
        }
    }

    void execute(ProcessingJob job) {
        MDC.put("traceId", "job-" + job.getId());
        try {
            pipeline.run(job);
            jobs.markSucceeded(job.getId());
        } catch (Throwable t) {
            handleFailure(job, t);
        } finally {
            MDC.remove("traceId");
        }
    }

    private void handleFailure(ProcessingJob job, Throwable t) {
        boolean rateLimited = t instanceof AiProviderException a && a.getKind() == AiProviderException.Kind.RATE_LIMITED;
        boolean retryable = rateLimited
                || (t instanceof AiProviderException a2 && a2.isRetryable())
                || (t instanceof ExtractionException e && e.isRetryable())
                || t instanceof TransientDataAccessException;
        String message = ProcessingPipeline.describe(t);
        boolean tooOld = job.getCreatedAt() != null && job.getCreatedAt().isBefore(Instant.now().minus(Duration.ofHours(24)));
        boolean attemptsLeft = job.getAttemptCount() < job.getMaxAttempts() || (rateLimited && !tooOld);

        if (retryable && attemptsLeft) {
            Duration delay = jobs.backoff(job.getAttemptCount());
            if (t instanceof AiProviderException a && a.getRetryAfter() != null) delay = a.getRetryAfter().plusSeconds(2);
            log.warn("Job {} ({}) will retry in {}s: {}", job.getId(), job.getJobType(), delay.toSeconds(), message);
            jobs.scheduleRetry(job.getId(), delay, message, !rateLimited);
            return;
        }
        log.warn("Job {} ({}) failed permanently: {}", job.getId(), job.getJobType(), message);
        if (!(t instanceof ExtractionException) && !(t instanceof AiProviderException)) log.error("Unexpected failure in job {}", job.getId(), t);
        jobs.markFailed(job.getId(), message);
        pipeline.onPermanentFailure(job, t);
    }

    private static String hostName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "worker";
        }
    }

    /** Visible for tests. */
    int inFlight() { return inFlight.get(); }

    static boolean isTerminal(JobStatus s) { return s == JobStatus.SUCCEEDED || s == JobStatus.FAILED || s == JobStatus.CANCELLED; }
}
