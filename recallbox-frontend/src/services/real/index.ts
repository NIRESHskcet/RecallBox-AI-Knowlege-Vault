import { request, refreshSession, tokenStore } from '../client';
import { buildUrl } from '../client';
import { toList, toPage } from '../normalize';
import type {
  AssistantService, AuthService, CollectionService, FavoriteService, ResourceService, SearchService, UserService,
} from '../contracts';
import { ApiError } from '../client';
import type { AssistantStatus, Collection, Conversation, KeywordHit, Resource, SemanticHit, Summary, User } from '@/types/api';

export const realAuth: AuthService = {
  async beginGoogleLogin() {
    // GET /auth/google answers 302 -> Google. Must be a top-level navigation, not fetch().
    window.location.assign(buildUrl('/auth/google'));
  },
  async restoreSession() {
    try {
      if (!tokenStore.get()) await refreshSession(); // cookie-based session restore (POST /auth/refresh)
      return await request<User>('/users/me');
    } catch (e) {
      if (e instanceof ApiError && (e.status === 401 || e.status === 403)) return null;
      throw e;
    }
  },
  async logout() {
    try { await request<void>('/auth/logout', { method: 'POST' }); } finally { tokenStore.set(null); }
  },
};

export const realUsers: UserService = {
  getMe: () => request<User>('/users/me'),
  requestAccountDeletion: () => request<void>('/users/me', { method: 'DELETE' }),
};

export const realResources: ResourceService = {
  async list(p = {}, signal) {
    return toPage<Resource>(await request('/resources', { query: { ...p }, signal }), p.page, p.size);
  },
  get: (id) => request<Resource>(`/resources/${id}`),
  create: (body) => request<Resource>('/resources', { method: 'POST', body }),
  update: (id, body) => request<Resource>(`/resources/${id}`, { method: 'PATCH', body }),
  remove: (id) => request<void>(`/resources/${id}`, { method: 'DELETE' }),
  reprocess: (id) => request(`/resources/${id}/process`, { method: 'POST', body: { mode: 'REPROCESS' } }),
  async summary(id) {
    try { return await request<Summary>(`/resources/${id}/summary`); }
    catch (e) { if (e instanceof ApiError && e.status === 404) return null; throw e; }
  },
};

export const realCollections: CollectionService = {
  async list() { return toList<Collection>(await request('/collections')); },
  get: (id) => request<Collection>(`/collections/${id}`),
  create: (body) => request<Collection>('/collections', { method: 'POST', body }),
  update: (id, body) => request<Collection>(`/collections/${id}`, { method: 'PATCH', body }),
  remove: (id) => request<void>(`/collections/${id}`, { method: 'DELETE' }),
  addResource: (c, r) => request<void>(`/collections/${c}/resources/${r}`, { method: 'POST' }),
  removeResource: (c, r) => request<void>(`/collections/${c}/resources/${r}`, { method: 'DELETE' }),
};

export const realFavorites: FavoriteService = {
  async list(p = {}) { return toPage<Resource>(await request('/favorites', { query: { ...p } }), p.page, p.size); },
  add: (id) => request<void>(`/resources/${id}/favorite`, { method: 'PUT' }),
  remove: (id) => request<void>(`/resources/${id}/favorite`, { method: 'DELETE' }),
};

export const realSearch: SearchService = {
  async keyword(p) {
    // GET /search accepts only q/page/size. When type/status filters are active use GET /resources?q= (documented filters).
    if (p.type || p.status) {
      return toPage<KeywordHit>(await request('/resources', { query: { q: p.q, type: p.type, status: p.status, page: p.page, size: p.size } }), p.page, p.size);
    }
    return toPage<KeywordHit>(await request('/search', { query: { q: p.q, page: p.page, size: p.size } }), p.page, p.size);
  },
  async semantic(p) {
    return toPage<SemanticHit>(await request('/search/semantic', { method: 'POST', body: p }), p.page, p.size);
  },
};

export const realAssistant: AssistantService = {
  status: () => request<AssistantStatus>('/assistant/status'),
  async listConversations() { return toList<Conversation>(await request('/assistant/conversations')); },
  createConversation: (title) => request<Conversation>('/assistant/conversations', { method: 'POST', body: title ? { title } : undefined }),
  getConversation: (id) => request(`/assistant/conversations/${id}`),
  ask: (id, content) => request(`/assistant/conversations/${id}/messages`, { method: 'POST', body: { content } }),
};
