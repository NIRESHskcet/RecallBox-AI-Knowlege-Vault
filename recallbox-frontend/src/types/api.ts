/**
 * TypeScript DTOs mirroring openapi.yaml + rest-api-contracts.md.
 * Fields marked `// REST` are documented only in rest-api-contracts.md (absent from openapi.yaml).
 * Frontend types never mirror PostgreSQL rows directly; see docs/backend-integration-handoff.md §12.
 */
export type ResourceType = 'ARTICLE' | 'WEBSITE' | 'GITHUB' | 'YOUTUBE' | 'NOTE';
export type ProcessingStatus = 'QUEUED' | 'PROCESSING' | 'READY' | 'PARTIAL' | 'FAILED';
/** extraction_status / ai_status in schema.sql also allow SKIPPED. OpenAPI types them as plain string. */
export type StepStatus = ProcessingStatus | 'SKIPPED';

export interface User {
  id: string;
  email: string;
  displayName: string;
  avatarUrl: string | null;
  createdAt: string;
}

export interface Tag { id: string; name: string; origin: 'MANUAL' | 'AI' } // REST
export interface CollectionRef { id: string; name: string } // REST

export interface Summary { text: string; createdAt?: string }

export interface Resource {
  id: string;
  title: string;
  url: string | null;
  resourceType: ResourceType;
  processingStatus: ProcessingStatus;
  extractionStatus: StepStatus;
  aiStatus: StepStatus;
  createdAt: string;
  // REST list/detail extras (all optional: OpenAPI Resource schema does not define them)
  description?: string | null;
  sourceDomain?: string | null;
  sourceAuthor?: string | null;
  thumbnailUrl?: string | null;
  tags?: Tag[];
  collections?: CollectionRef[];
  summary?: Summary | null;
  updatedAt?: string;
}

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
  hasNext: boolean;
}

export interface ListResourcesParams {
  page?: number; size?: number; q?: string; type?: ResourceType; status?: ProcessingStatus;
  collectionId?: string; // REST
  sort?: string; // REST (allowlisted, e.g. createdAt,desc)
}

export interface CreateResourceRequest {
  url?: string;
  resourceType?: ResourceType;
  title?: string | null;
  description?: string | null;
  content?: string | null;
  collectionIds?: string[];
}
export interface UpdateResourceRequest { title?: string; description?: string }
export interface QueuedJob { resourceId: string; jobId: string; status: 'QUEUED' }

export interface Collection {
  id: string;
  name: string;
  description?: string | null;
  resourceCount?: number; // REST (POST /collections response)
  createdAt?: string;
}
export interface CreateCollectionRequest { name: string; description?: string }
export interface UpdateCollectionRequest { name?: string; description?: string } // REST

/** GET /search: "paginated resource results with matched title/snippet and match type" (shape not in OpenAPI). */
export interface KeywordHit extends Resource { snippet?: string | null; matchType?: string | null }
export interface SemanticHit { resourceId: string; title: string; snippet: string; score: number; url: string | null }
export interface KeywordSearchParams { q: string; page?: number; size?: number; type?: ResourceType; status?: ProcessingStatus }

export interface Conversation { id: string; title: string | null; createdAt: string; updatedAt?: string }
export type MessageRole = 'USER' | 'ASSISTANT' | 'SYSTEM';
export interface ChatMessage { id: string; role: MessageRole; content: string; createdAt: string; sources?: AssistantSource[] }
export interface AssistantSource {
  resourceId: string; chunkId?: string | null; title: string; url?: string | null; excerpt?: string | null; citationLabel?: string | null;
}
export interface AskResponse { userMessage: ChatMessage; assistantMessage: ChatMessage; sources: AssistantSource[] }
export interface ConversationDetail extends Conversation { messages: ChatMessage[] } // REST
export interface AssistantStatus {
  provider: string;
  chatModel: string;
  embeddingModel: string;
  configured: boolean;
  reachable: boolean;
  message?: string | null;
}

export interface FieldError { field: string; message: string }
export interface ApiErrorBody {
  timestamp?: string; status: number; code: string; message: string; path?: string; fieldErrors?: FieldError[]; traceId?: string;
  existingResourceId?: string; // REST: "optionally including the existing resource ID" on 409
}
