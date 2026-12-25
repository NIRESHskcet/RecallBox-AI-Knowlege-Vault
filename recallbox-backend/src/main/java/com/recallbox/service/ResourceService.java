package com.recallbox.service;

import com.recallbox.config.AppProperties;
import com.recallbox.dto.PageResponse;
import com.recallbox.dto.ResourceDtos.ActiveJobDto;
import com.recallbox.dto.ResourceDtos.CreateResourceRequest;
import com.recallbox.dto.ResourceDtos.QueuedJobResponse;
import com.recallbox.dto.ResourceDtos.ResourceResponse;
import com.recallbox.dto.ResourceDtos.ResourceStatusResponse;
import com.recallbox.dto.ResourceDtos.SummaryDto;
import com.recallbox.dto.ResourceDtos.UpdateResourceRequest;
import com.recallbox.entity.JobType;
import com.recallbox.entity.ProcessingJob;
import com.recallbox.entity.ProcessingStatus;
import com.recallbox.entity.Resource;
import com.recallbox.entity.ResourceSummary;
import com.recallbox.entity.ResourceType;
import com.recallbox.entity.StepStatus;
import com.recallbox.entity.UserCollection;
import com.recallbox.exception.ApiException;
import com.recallbox.extraction.UrlCanonicalizer;
import com.recallbox.repository.CollectionRepository;
import com.recallbox.repository.ResourceContentRepository;
import com.recallbox.repository.ResourceRepository;
import com.recallbox.repository.SummaryRepository;
import com.recallbox.util.Hashing;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ResourceService {

    private final ResourceRepository resources;
    private final CollectionRepository collections;
    private final ResourceContentRepository contents;
    private final SummaryRepository summaries;
    private final ResourceAssembler assembler;
    private final JobService jobs;

    public ResourceService(ResourceRepository resources, CollectionRepository collections, ResourceContentRepository contents,
                           SummaryRepository summaries, ResourceAssembler assembler, JobService jobs, AppProperties props) {
        this.resources = resources;
        this.collections = collections;
        this.contents = contents;
        this.summaries = summaries;
        this.assembler = assembler;
        this.jobs = jobs;
    }

    /** Validates, stores and queues the resource; slow work (extraction, AI) happens later in the background worker. */
    @Transactional
    public ResourceResponse create(UUID userId, CreateResourceRequest req) {
        boolean note = req.resourceType() == ResourceType.NOTE;
        String url = null;
        ResourceType type;
        if (note) {
            if (req.title() == null || req.title().isBlank()) throw ApiException.invalidField("title", "A title is required for notes.");
            if (req.content() == null || req.content().isBlank()) throw ApiException.invalidField("content", "Content is required for notes.");
            type = ResourceType.NOTE;
        } else {
            url = UrlCanonicalizer.canonicalize(req.url());
            type = UrlCanonicalizer.detectType(url, req.resourceType());
            Optional<Resource> dup = resources.findFirstByUserIdAndUrlIgnoreCaseAndDeletedAtIsNull(userId, url);
            if (dup.isPresent()) throw ApiException.duplicateResource(dup.get().getId());
        }
        Set<UserCollection> attach = resolveCollections(userId, req.collectionIds());

        Resource r = new Resource();
        r.setUserId(userId);
        r.setResourceType(type);
        r.setUrl(url);
        String host = url == null ? null : UrlCanonicalizer.hostOf(url);
        r.setSourceDomain(host);
        String title = req.title() == null ? "" : req.title().trim();
        r.setTitle(!title.isEmpty() ? title : host != null ? host : url);         // placeholder; extraction replaces it when the user gave none
        r.setDescription(req.description() == null || req.description().isBlank() ? null : req.description().trim());
        r.setProcessingStatus(ProcessingStatus.QUEUED);
        r.setExtractionStatus(note ? StepStatus.SKIPPED : StepStatus.QUEUED);
        r.setAiStatus(StepStatus.QUEUED);
        r.getCollections().addAll(attach);
        resources.saveAndFlush(r);
        if (note) contents.save(r.getId(), req.content(), Hashing.sha256Hex(req.content()));
        jobs.enqueue(userId, r.getId(), note ? JobType.SUMMARIZE : JobType.EXTRACT);   // same transaction as the insert
        return assembler.toResponse(r);
    }

    @Transactional(readOnly = true)
    public PageResponse<ResourceResponse> list(UUID userId, ResourceSpecifications.Filter filter, Pageable pageable) {
        Page<Resource> page = resources.findAll(ResourceSpecifications.forUser(userId, filter), pageable);
        List<ResourceResponse> items = assembler.toResponses(page.getContent());
        return new PageResponse<>(items, page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages(), page.hasNext());
    }

    @Transactional(readOnly = true)
    public ResourceResponse get(UUID userId, UUID id) {
        return assembler.toResponse(owned(userId, id));
    }

    @Transactional
    public ResourceResponse update(UUID userId, UUID id, UpdateResourceRequest req) {
        Resource r = owned(userId, id);
        if (req.title() != null) {
            if (req.title().isBlank()) throw ApiException.invalidField("title", "Title cannot be blank.");
            r.setTitle(req.title().trim());
        }
        if (req.description() != null) r.setDescription(req.description().isBlank() ? null : req.description().trim());
        resources.save(r);
        return assembler.toResponse(r);
    }

    /** Hard delete: foreign keys cascade to chunks, embeddings, summaries, favorites, jobs and message sources. */
    @Transactional
    public void delete(UUID userId, UUID id) {
        Resource r = owned(userId, id);
        resources.delete(r);
    }

    /** Restarts the pipeline. If work is already queued/running the existing job is returned (idempotent). */
    @Transactional
    public QueuedJobResponse reprocess(UUID userId, UUID id) {
        Resource r = owned(userId, id);
        List<ProcessingJob> active = jobs.activeJobs(id);
        if (!active.isEmpty()) {
            return new QueuedJobResponse(id, active.get(0).getId(), "QUEUED");
        }
        r.setProcessingStatus(ProcessingStatus.QUEUED);
        r.setExtractionStatus(r.getResourceType() == ResourceType.NOTE ? StepStatus.SKIPPED : StepStatus.QUEUED);
        r.setAiStatus(StepStatus.QUEUED);
        resources.save(r);
        ProcessingJob job = jobs.enqueue(userId, id, JobType.REPROCESS);
        return new QueuedJobResponse(id, job.getId(), "QUEUED");
    }

    @Transactional(readOnly = true)
    public SummaryDto summary(UUID userId, UUID id) {
        owned(userId, id);
        ResourceSummary s = summaries.findFirstByResourceIdOrderByCreatedAtDesc(id)
                .orElseThrow(() -> ApiException.notFound("Summary"));
        return new SummaryDto(s.getSummaryText(), s.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public ResourceStatusResponse status(UUID userId, UUID id) {
        Resource r = owned(userId, id);
        List<ProcessingJob> active = jobs.activeJobs(id);
        ActiveJobDto job = active.isEmpty() ? null : new ActiveJobDto(active.get(0).getId(), active.get(0).getJobType().name(), active.get(0).getAttemptCount());
        return new ResourceStatusResponse(id, r.getProcessingStatus(), r.getExtractionStatus(), r.getAiStatus(), job);
    }

    /** 404 for records that do not exist OR belong to someone else (never reveals other users' data). */
    public Resource owned(UUID userId, UUID id) {
        return resources.findByIdAndUserIdAndDeletedAtIsNull(id, userId).orElseThrow(() -> ApiException.notFound("Resource"));
    }

    private Set<UserCollection> resolveCollections(UUID userId, List<UUID> ids) {
        if (ids == null || ids.isEmpty()) return Set.of();
        Set<UUID> distinct = new HashSet<>(ids);
        List<UserCollection> found = collections.findByIdInAndUserId(distinct, userId);
        if (found.size() != distinct.size()) throw ApiException.invalidField("collectionIds", "One or more collections were not found.");
        return new HashSet<>(found);
    }
}
