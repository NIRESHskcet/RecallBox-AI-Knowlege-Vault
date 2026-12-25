package com.recallbox.processing;

import com.recallbox.ai.AiProviderException;
import com.recallbox.ai.EmbeddingProvider;
import com.recallbox.ai.TextGenerationProvider;
import com.recallbox.entity.JobType;
import com.recallbox.entity.ProcessingJob;
import com.recallbox.entity.ProcessingStatus;
import com.recallbox.entity.Resource;
import com.recallbox.entity.ResourceSummary;
import com.recallbox.entity.ResourceType;
import com.recallbox.entity.StepStatus;
import com.recallbox.entity.Tag;
import com.recallbox.entity.TagOrigin;
import com.recallbox.exception.ApiException;
import com.recallbox.extraction.ContentExtractionService;
import com.recallbox.extraction.ExtractedContent;
import com.recallbox.extraction.ExtractionException;
import com.recallbox.extraction.UrlCanonicalizer;
import com.recallbox.repository.ChunkEmbeddingRepository;
import com.recallbox.repository.ResourceContentRepository;
import com.recallbox.repository.ResourceRepository;
import com.recallbox.repository.SummaryRepository;
import com.recallbox.repository.TagRepository;
import com.recallbox.service.AiSummaryService;
import com.recallbox.service.JobService;
import com.recallbox.service.TagNames;
import com.recallbox.util.Hashing;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The resource pipeline: EXTRACT (or REPROCESS) -> SUMMARIZE (summary + tags) -> EMBED (chunks + vectors).
 * Rule: external calls (HTTP fetches, Gemini) happen OUTSIDE database transactions; each state change is its own short transaction.
 * Every step is idempotent: re-running replaces AI tags, appends a new summary version and atomically replaces chunks/embeddings.
 */
@Service
public class ProcessingPipeline {

    private static final Logger log = LoggerFactory.getLogger(ProcessingPipeline.class);

    private final ResourceRepository resources;
    private final ResourceContentRepository contents;
    private final SummaryRepository summaries;
    private final TagRepository tags;
    private final ChunkEmbeddingRepository chunkRepo;
    private final ContentExtractionService extraction;
    private final AiSummaryService summaryService;
    private final TextGenerationProvider textProvider;
    private final EmbeddingProvider embeddings;
    private final TextChunker chunker;
    private final JobService jobs;
    private final TransactionTemplate tx;

    public ProcessingPipeline(ResourceRepository resources, ResourceContentRepository contents, SummaryRepository summaries,
                              TagRepository tags, ChunkEmbeddingRepository chunkRepo, ContentExtractionService extraction,
                              AiSummaryService summaryService, TextGenerationProvider textProvider, EmbeddingProvider embeddings,
                              TextChunker chunker, JobService jobs, PlatformTransactionManager txManager) {
        this.resources = resources;
        this.contents = contents;
        this.summaries = summaries;
        this.tags = tags;
        this.chunkRepo = chunkRepo;
        this.extraction = extraction;
        this.summaryService = summaryService;
        this.textProvider = textProvider;
        this.embeddings = embeddings;
        this.chunker = chunker;
        this.jobs = jobs;
        this.tx = new TransactionTemplate(txManager);
    }

    public void run(ProcessingJob job) {
        switch (job.getJobType()) {
            case EXTRACT, REPROCESS -> extractStep(job);
            case SUMMARIZE -> summarizeStep(job);
            case EMBED -> embedStep(job);
            case TAG -> log.warn("Job {} has legacy type TAG; tagging is part of SUMMARIZE. Nothing to do.", job.getId());
        }
    }

    // ---------------------------------------------------------------- EXTRACT

    private void extractStep(ProcessingJob job) {
        UUID id = job.getResourceId();
        Resource r = activeResource(id);
        if (r == null) return;                                   // deleted while queued: nothing to do

        if (r.getResourceType() == ResourceType.NOTE) {          // notes have their content already: skip extraction
            tx.executeWithoutResult(s -> {
                Resource n = resources.findById(id).orElse(null);
                if (n == null) return;
                n.setProcessingStatus(ProcessingStatus.PROCESSING);
                n.setExtractionStatus(StepStatus.SKIPPED);
                n.setAiStatus(StepStatus.QUEUED);
                resources.save(n);
                jobs.enqueue(n.getUserId(), id, JobType.SUMMARIZE);
            });
            return;
        }

        tx.executeWithoutResult(s -> resources.findById(id).ifPresent(x -> {
            x.setProcessingStatus(ProcessingStatus.PROCESSING);
            x.setExtractionStatus(StepStatus.PROCESSING);
            resources.save(x);
        }));
        ExtractedContent c = extraction.extract(r.getResourceType(), r.getUrl());     // external, no transaction
        tx.executeWithoutResult(s -> applyExtraction(id, c));
    }

    private void applyExtraction(UUID id, ExtractedContent c) {
        Resource r = resources.findById(id).orElse(null);
        if (r == null) return;
        String placeholder = r.getSourceDomain();
        boolean placeholderTitle = r.getTitle() == null || r.getTitle().equals(placeholder) || r.getTitle().equals(r.getUrl());
        if (c.title() != null && placeholderTitle) r.setTitle(clip(c.title(), 500));
        if ((r.getDescription() == null || r.getDescription().isBlank()) && c.description() != null) r.setDescription(c.description());
        String host = UrlCanonicalizer.hostOf(c.finalUrl());
        if (host != null) r.setSourceDomain(clip(host, 255));
        r.setSourceAuthor(c.author());
        r.setThumbnailUrl(c.thumbnailUrl());
        if (r.getResourceType() == ResourceType.WEBSITE && c.articleLike()) r.setResourceType(ResourceType.ARTICLE);

        // Store the final destination URL (after redirects) unless that would collide with another saved resource of this user.
        if (c.finalUrl() != null && !c.finalUrl().equalsIgnoreCase(r.getUrl())) {
            try {
                String canonical = UrlCanonicalizer.canonicalize(c.finalUrl());
                Optional<Resource> other = resources.findFirstByUserIdAndUrlIgnoreCaseAndDeletedAtIsNull(r.getUserId(), canonical);
                if (other.isEmpty() || other.get().getId().equals(r.getId())) r.setUrl(canonical);
                else log.info("Resource {} redirects to a URL already saved as {}; keeping the original URL", id, other.get().getId());
            } catch (ApiException ignored) {
                // final URL not representable (e.g. credentials): keep the original
            }
        }
        contents.save(id, c.text(), Hashing.sha256Hex(c.text()));
        r.setExtractionStatus(StepStatus.READY);
        r.setProcessingStatus(ProcessingStatus.PROCESSING);
        r.setAiStatus(StepStatus.QUEUED);
        resources.save(r);
        jobs.enqueue(r.getUserId(), id, JobType.SUMMARIZE);
    }

    // ---------------------------------------------------------------- SUMMARIZE (+ tags)

    private void summarizeStep(ProcessingJob job) {
        UUID id = job.getResourceId();
        Resource r = activeResource(id);
        if (r == null) return;
        tx.executeWithoutResult(s -> resources.findById(id).ifPresent(x -> {
            x.setProcessingStatus(ProcessingStatus.PROCESSING);
            x.setAiStatus(StepStatus.PROCESSING);
            resources.save(x);
        }));
        String content = contents.find(id).orElse("");
        if (content.isBlank()) throw new IllegalStateException("The resource has no content to summarize");
        AiSummaryService.Result res = summaryService.summarize(r.getTitle(), r.getUrl(), content);   // Gemini call, no transaction
        tx.executeWithoutResult(s -> {
            Resource x = resources.findById(id).orElse(null);
            if (x == null) return;
            ResourceSummary summary = new ResourceSummary();
            summary.setResourceId(id);
            summary.setSummaryText(res.summaryText());
            summary.setModelName(res.modelName());
            summary.setPromptVersion(AiSummaryService.PROMPT_VERSION);
            summaries.save(summary);
            replaceAiTags(x, res.tags());
            resources.save(x);
            jobs.enqueue(x.getUserId(), id, JobType.EMBED);
        });
    }

    private void replaceAiTags(Resource r, List<String> names) {
        r.getTags().removeIf(t -> t.getOrigin() == TagOrigin.AI);
        for (String name : names) {
            String normalized = TagNames.normalize(name);
            if (normalized.isEmpty()) continue;
            Tag tag = tags.findByUserIdAndNormalizedName(r.getUserId(), normalized).orElseGet(() -> {
                Tag t = new Tag();
                t.setUserId(r.getUserId());
                t.setName(TagNames.clean(name));
                t.setNormalizedName(normalized);
                t.setOrigin(TagOrigin.AI);
                return tags.save(t);
            });
            r.getTags().add(tag);
        }
    }

    // ---------------------------------------------------------------- EMBED

    private void embedStep(ProcessingJob job) {
        UUID id = job.getResourceId();
        Resource r = activeResource(id);
        if (r == null) return;
        String content = contents.find(id).orElse("");
        if (content.isBlank()) throw new IllegalStateException("The resource has no content to embed");
        List<TextChunker.Chunk> chunks = chunker.chunk(content);
        if (chunks.isEmpty()) throw new IllegalStateException("The resource content produced no chunks");
        // Prefixing the title gives each chunk document context, which improves retrieval quality.
        List<String> texts = chunks.stream().map(c -> r.getTitle() + "\n\n" + c.content()).toList();
        List<float[]> vectors = embeddings.embedDocuments(texts);                          // Gemini call, no transaction
        List<com.recallbox.repository.ChunkEmbeddingRepository.NewChunk> rows = chunks.stream()
                .map(c -> new ChunkEmbeddingRepository.NewChunk(c.index(), c.content(), c.tokenEstimate(), c.start(), c.end())).toList();
        chunkRepo.replaceChunks(id, rows, vectors, embeddings.modelName(), embeddings.dimensions());
        tx.executeWithoutResult(s -> resources.findById(id).ifPresent(x -> {
            if (x.getAiStatus() == StepStatus.FAILED) {
                x.setProcessingStatus(ProcessingStatus.PARTIAL);     // summary failed earlier; search still works
            } else {
                x.setAiStatus(StepStatus.READY);
                x.setProcessingStatus(ProcessingStatus.READY);
            }
            resources.save(x);
        }));
    }

    // ---------------------------------------------------------------- failure transitions

    /** Called by the worker once a job has failed for good (non-retryable error or attempts exhausted). */
    public void onPermanentFailure(ProcessingJob job, Throwable cause) {
        UUID id = job.getResourceId();
        if (id == null) return;
        try {
            tx.executeWithoutResult(s -> resources.findById(id).ifPresent(r -> {
                switch (job.getJobType()) {
                    case EXTRACT, REPROCESS -> {
                        r.setExtractionStatus(StepStatus.FAILED);
                        r.setAiStatus(StepStatus.SKIPPED);
                        r.setProcessingStatus(ProcessingStatus.FAILED);
                    }
                    case SUMMARIZE -> {
                        r.setAiStatus(StepStatus.FAILED);
                        r.setProcessingStatus(ProcessingStatus.PROCESSING);
                        jobs.enqueue(r.getUserId(), id, JobType.EMBED);   // keep the resource searchable even without a summary
                    }
                    case EMBED, TAG -> {
                        r.setAiStatus(StepStatus.FAILED);
                        r.setProcessingStatus(ProcessingStatus.PARTIAL);
                    }
                }
                resources.save(r);
            }));
        } catch (RuntimeException e) {
            log.error("Could not record the failure of job {} on resource {}", job.getId(), id, e);
        }
    }

    /** Describes a failure for jobs.last_error without leaking internals. */
    public static String describe(Throwable t) {
        if (t instanceof ExtractionException || t instanceof AiProviderException) return t.getMessage();
        return t.getClass().getSimpleName() + (t.getMessage() == null ? "" : ": " + t.getMessage());
    }

    private Resource activeResource(UUID id) {
        Resource r = resources.findById(id).orElse(null);
        return r == null || r.getDeletedAt() != null ? null : r;
    }

    private static String clip(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
