import type {
  AskResponse, AssistantStatus, Collection, Conversation, ConversationDetail, CreateCollectionRequest, CreateResourceRequest, KeywordHit,
  KeywordSearchParams, ListResourcesParams, Page, QueuedJob, Resource, SemanticHit, Summary, UpdateCollectionRequest,
  UpdateResourceRequest, User,
} from '@/types/api';

/** Service interfaces. Real (services/real) and mock (services/mock) implementations both satisfy these. */
export interface AuthService {
  /** Real: full-page redirect to GET /auth/google. Mock: simulates a completed login. */
  beginGoogleLogin(): Promise<void>;
  /** Returns the signed-in user, or null when there is no valid session. */
  restoreSession(): Promise<User | null>;
  logout(): Promise<void>;
}
export interface UserService {
  getMe(): Promise<User>;
  requestAccountDeletion(): Promise<void>;
}
export interface ResourceService {
  list(p?: ListResourcesParams, signal?: AbortSignal): Promise<Page<Resource>>;
  get(id: string): Promise<Resource>;
  create(body: CreateResourceRequest): Promise<Resource>;
  update(id: string, body: UpdateResourceRequest): Promise<Resource>;
  remove(id: string): Promise<void>;
  reprocess(id: string): Promise<QueuedJob>;
  summary(id: string): Promise<Summary | null>;
}
export interface CollectionService {
  list(): Promise<Collection[]>;
  get(id: string): Promise<Collection>; // REST-only endpoint
  create(body: CreateCollectionRequest): Promise<Collection>;
  update(id: string, body: UpdateCollectionRequest): Promise<Collection>; // REST-only
  remove(id: string): Promise<void>; // REST-only
  addResource(collectionId: string, resourceId: string): Promise<void>; // REST-only
  removeResource(collectionId: string, resourceId: string): Promise<void>; // REST-only
}
export interface FavoriteService {
  list(p?: { page?: number; size?: number }): Promise<Page<Resource>>;
  add(resourceId: string): Promise<void>;
  remove(resourceId: string): Promise<void>;
}
export interface SearchService {
  keyword(p: KeywordSearchParams): Promise<Page<KeywordHit>>;
  semantic(p: { query: string; page?: number; size?: number }): Promise<Page<SemanticHit>>;
}
export interface AssistantService {
  status(): Promise<AssistantStatus>;
  listConversations(): Promise<Conversation[]>;
  createConversation(title?: string): Promise<Conversation>;
  getConversation(id: string): Promise<ConversationDetail>; // REST-only
  ask(conversationId: string, content: string): Promise<AskResponse>;
}
