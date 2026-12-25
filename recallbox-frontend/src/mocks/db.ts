/**
 * MOCK DATABASE: simulated, in-browser data used only when VITE_USE_MOCK_API=true.
 * Nothing here is real backend data. Persisted in localStorage under `recallbox.mock.db.v1`.
 */
import type { ChatMessage, Collection, Conversation, Resource, Tag, User } from '@/types/api';

export interface MockResource extends Resource { summaryText?: string; content?: string; tagNames: string[] }
export interface MockConversation extends Conversation { messages: ChatMessage[] }
export interface MockDb {
  user: User;
  resources: MockResource[];
  collections: Collection[];
  membership: Record<string, string[]>; // collectionId -> resourceIds
  favorites: string[]; // resourceIds, newest first
  conversations: MockConversation[];
}

const KEY = 'recallbox.mock.db.v1';
export const MOCK_SESSION_KEY = 'recallbox.mock.session';
const ago = (h: number) => new Date(Date.now() - h * 3600_000).toISOString();
export const uid = () => (crypto.randomUUID ? crypto.randomUUID() : `${Date.now()}-${Math.random().toString(16).slice(2)}`);

function res(p: Partial<MockResource> & Pick<MockResource, 'title' | 'resourceType'>, hoursAgo: number): MockResource {
  return {
    id: uid(), url: null, processingStatus: 'READY', extractionStatus: 'READY', aiStatus: 'READY', createdAt: ago(hoursAgo), updatedAt: ago(hoursAgo),
    description: null, sourceDomain: null, tagNames: [], ...p,
  } as MockResource;
}

function seed(): MockDb {
  const r = [
    res({ title: 'Designing Calm, Conversational AI Interfaces', resourceType: 'ARTICLE', url: 'https://www.smashingmagazine.com/mock/calm-ai-interfaces', sourceDomain: 'smashingmagazine.com',
      description: 'An exploration of whitespace, soft elevation, and progressive disclosure in modern personal knowledge tools.', tagNames: ['Design Systems', 'AI UX', 'Minimalism'],
      summaryText: '- Whitespace lowers cognitive load in assistant UIs\n- Progressive disclosure keeps answers scannable\n- Soft elevation signals hierarchy without heavy borders' }, 3),
    res({ title: 'Building Local-First Knowledge Graphs with Embeddings', resourceType: 'YOUTUBE', url: 'https://www.youtube.com/watch?v=mock0001', sourceDomain: 'youtube.com',
      description: 'A deep-dive walkthrough on indexing personal notes, articles, and videos using lightweight vector search.', tagNames: ['Vector Search', 'Embeddings', 'Knowledge Graph'],
      summaryText: '- Chunk content before embedding it\n- Cosine similarity is a sensible default for retrieval\n- Store vectors next to the source records' }, 30),
    res({ title: 'recallbox/semantic-clipper: Fast web & YouTube metadata extractor', resourceType: 'GITHUB', url: 'https://github.com/recallbox-mock/semantic-clipper', sourceDomain: 'github.com',
      description: 'Open-source TypeScript library for extracting clean article text, YouTube metadata, and repository READMEs.', tagNames: ['TypeScript', 'Open Source', 'CLI'],
      summaryText: '- Extracts readable text from web pages\n- Reads repository README and metadata\n- Ships as a TypeScript library and CLI' }, 120),
    res({ title: 'Attention Is All You Need — Annotated', resourceType: 'ARTICLE', url: 'https://arxiv.org/abs/mock-attention', sourceDomain: 'arxiv.org',
      description: 'Interactive visual companion explaining multi-head attention and positional encodings step by step.', tagNames: ['Deep Learning', 'Transformers', 'Research'],
      summaryText: '- Self-attention relates every token to every other token\n- Multi-head attention learns several relations in parallel\n- Positional encodings restore word order' }, 200),
    res({ title: 'Spring Boot', resourceType: 'GITHUB', url: 'https://github.com/spring-projects/spring-boot', sourceDomain: 'github.com', description: null, tagNames: ['Java', 'Backend'],
      summaryText: '- Opinionated framework for production-grade Spring apps\n- Auto-configuration reduces boilerplate\n- Embedded servers simplify deployment' }, 300),
    res({ title: 'Quantization methods: notes', resourceType: 'NOTE', description: 'Memory bandwidth comparison, GGUF vs AWQ.', tagNames: ['LLMs'], content: 'GGUF vs AWQ on Apple Silicon: bandwidth bound, prefer 4-bit.',
      summaryText: '- Inference is memory-bandwidth bound\n- 4-bit quantisation is a good default' }, 400),
    res({ title: 'Example blog post (unreachable)', resourceType: 'WEBSITE', url: 'https://unreachable.example.com/post', sourceDomain: 'unreachable.example.com',
      processingStatus: 'FAILED', extractionStatus: 'FAILED', aiStatus: 'SKIPPED' }, 500),
    res({ title: 'Distributed systems reading list', resourceType: 'WEBSITE', url: 'https://example.com/distributed-systems', sourceDomain: 'example.com',
      processingStatus: 'PARTIAL', extractionStatus: 'READY', aiStatus: 'FAILED', description: 'Page content extracted but AI steps failed; use Reprocess.' }, 600),
  ];
  const c = [
    { id: uid(), name: 'AI Research & LLMs', description: 'Papers, architecture breakdowns, tokenizer insights, and prompt engineering playbooks.', createdAt: ago(900) },
    { id: uid(), name: 'Design Systems & UI Engineering', description: 'Component tokens, Figma files, and calm UI patterns.', createdAt: ago(800) },
    { id: uid(), name: 'Reading List', description: 'Longform deep dives to read later.', createdAt: ago(700) },
  ];
  const t = (title: string) => r.find((x) => x.title.startsWith(title))!.id;
  return {
    user: { id: uid(), email: 'mock.user@recallbox.local', displayName: 'Mock User', avatarUrl: null, createdAt: ago(24 * 90) },
    resources: r, collections: c,
    membership: { [c[0].id]: [t('Attention'), t('Building Local'), t('Quantization')], [c[1].id]: [t('Designing Calm')], [c[2].id]: [t('Distributed')] },
    favorites: [t('Designing Calm'), t('recallbox'), t('Attention')],
    conversations: [],
  };
}

let db: MockDb | null = null;
export function getDb(): MockDb {
  if (db) return db;
  try { const raw = localStorage.getItem(KEY); if (raw) { db = JSON.parse(raw) as MockDb; return db; } } catch { /* fall through */ }
  db = seed();
  save();
  return db;
}
export function save() { try { localStorage.setItem(KEY, JSON.stringify(db)); } catch { /* quota */ } }
export function resetMockDb() { db = seed(); save(); }

export const delay = (ms = 350) => new Promise<void>((r) => setTimeout(r, ms + Math.random() * 250));

export function tagsOf(r: MockResource): Tag[] {
  return r.tagNames.map((name) => ({ id: `tag-${name.toLowerCase().replace(/\s+/g, '-')}`, name, origin: 'AI' as const }));
}
