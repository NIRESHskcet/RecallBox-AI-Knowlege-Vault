import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { Search, Sparkles, Telescope } from 'lucide-react';
import { searchService, isMockApi } from '@/services';
import { useAsync, useDebounced } from '@/hooks/useAsync';
import { EmptyState, ErrorState, InlineAlert, PageHeader, Pagination, SegmentedControl, Skeleton } from '@/components/common/ui';
import { ResourceCard } from '@/components/resources/ResourceCard';
import { TypeIcon } from '@/components/resources/ResourceBits';
import { errorMessage } from '@/utils/errors';
import { TYPE_LABEL, hostOf, isInFlight } from '@/utils/format';
import type { KeywordHit, Page, ProcessingStatus, ResourceType, SemanticHit } from '@/types/api';

type Mode = 'keyword' | 'semantic';
const TYPES = Object.keys(TYPE_LABEL) as ResourceType[];
const STATUSES: ProcessingStatus[] = ['QUEUED', 'PROCESSING', 'READY', 'PARTIAL', 'FAILED'];
const SIZE = 10;

export function SearchPage() {
  const [params, setParams] = useSearchParams();
  const mode: Mode = params.get('mode') === 'semantic' ? 'semantic' : 'keyword';
  const type = (TYPES as string[]).includes(params.get('type') ?? '') ? (params.get('type') as ResourceType) : undefined;
  const status = (STATUSES as string[]).includes(params.get('status') ?? '') ? (params.get('status') as ProcessingStatus) : undefined;
  const page = Math.max(0, Number(params.get('page') ?? 0) || 0);
  const [text, setText] = useState(params.get('q') ?? '');
  const q = useDebounced(text.trim(), 350);

  const patch = (next: Record<string, string | undefined>) => setParams((p) => { const n = new URLSearchParams(p); for (const [k, v] of Object.entries(next)) { if (v) n.set(k, v); else n.delete(k); } return n; }, { replace: true });
  useEffect(() => { patch({ q: q || undefined, page: undefined }); }, [q]); // eslint-disable-line react-hooks/exhaustive-deps

  const kw = useAsync<Page<KeywordHit>>(() => searchService.keyword({ q, page, size: SIZE, type, status }), [q, page, type, status], { enabled: mode === 'keyword' && q.length > 0, refetchWhen: (d) => d.items.some((r) => isInFlight(r.processingStatus)) });
  const sem = useAsync<Page<SemanticHit>>(() => searchService.semantic({ query: q, page, size: SIZE }), [q, page], { enabled: mode === 'semantic' && q.length > 0 });
  const active = mode === 'keyword' ? kw : sem;
  const data = active.data;

  return (
    <div>
      <PageHeader eyebrow="Search" title="Find anything you’ve saved" subtitle="Search by keyword, or by meaning." />
      <div className="mx-auto max-w-4xl">
        <form role="search" onSubmit={(e) => e.preventDefault()} className="relative">
          <Search className="pointer-events-none absolute left-6 top-1/2 h-5 w-5 -translate-y-1/2 text-accent" />
          <input autoFocus={!text} value={text} onChange={(e) => setText(e.target.value)} maxLength={mode === 'semantic' ? 1000 : 300} placeholder={mode === 'semantic' ? 'Describe what you’re looking for…' : 'Search by title, content or tags…'} aria-label="Search query" className="pill-input bg-surface py-4 pl-14 text-base shadow-pop" />
        </form>
        <div className="mt-4 flex flex-wrap items-center gap-3">
          <SegmentedControl<Mode> label="Search mode" value={mode} onChange={(m) => patch({ mode: m === 'semantic' ? 'semantic' : undefined, page: undefined })} options={[{ value: 'keyword', label: <><Search className="h-4 w-4" />Keyword</> }, { value: 'semantic', label: <><Sparkles className="h-4 w-4" />Semantic</> }]} />
          {mode === 'keyword' && (<>
            <select aria-label="Filter by type" value={type ?? ''} onChange={(e) => patch({ type: e.target.value || undefined, page: undefined })} className="rounded-full bg-sunken px-4 py-2 text-sm outline-none focus:ring-2 focus:ring-accent/30"><option value="">All types</option>{TYPES.map((t) => <option key={t} value={t}>{TYPE_LABEL[t]}</option>)}</select>
            <select aria-label="Filter by status" value={status ?? ''} onChange={(e) => patch({ status: e.target.value || undefined, page: undefined })} className="rounded-full bg-sunken px-4 py-2 text-sm outline-none focus:ring-2 focus:ring-accent/30"><option value="">Any status</option>{STATUSES.map((s) => <option key={s} value={s}>{s.charAt(0) + s.slice(1).toLowerCase()}</option>)}</select></>)}
        </div>
        {mode === 'semantic' && <p className="mt-3 text-sm text-muted">Semantic search finds resources by meaning using AI embeddings on the server.{isMockApi && ' (Mock mode uses simple term matching instead.)'}</p>}

        <div className="mt-7">
          {q.length === 0 ? <EmptyState icon={<Telescope className="h-6 w-6" />} title="Start typing to search" body="Results come from your own saved resources only." />
            : active.loading && !data ? <div className="space-y-4">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-36" />)}</div>
            : active.error ? <ErrorState message={errorMessage(active.error, 'Search failed. Please try again.')} onRetry={active.reload} />
            : data && data.items.length === 0 ? <EmptyState icon={<Search className="h-6 w-6" />} title={`No results for “${q}”`} body={mode === 'keyword' ? 'Try different words, remove filters, or switch to semantic search.' : 'Nothing in your vault matches that meaning yet.'} />
            : data && (<>
              <p className="mb-3 text-sm text-muted" aria-live="polite">{data.totalItems} result{data.totalItems === 1 ? '' : 's'}</p>
              {mode === 'keyword'
                ? <div className="space-y-4">{(data as Page<KeywordHit>).items.map((r) => <ResourceCard key={r.id} resource={r} snippet={r.snippet} onDeleted={active.reload} onReprocessed={active.reload} />)}</div>
                : <ul className="space-y-4">{(data as Page<SemanticHit>).items.map((h) => (
                  <li key={h.resourceId} className="card p-5"><div className="flex items-start gap-3"><TypeIcon type="ARTICLE" className="h-9 w-9" />
                    <div className="min-w-0 flex-1"><Link to={`/app/resources/${h.resourceId}`} className="line-clamp-2 break-words font-bold hover:text-accent">{h.title}</Link>
                      {h.url && <p className="truncate text-xs text-muted">{hostOf(h.url)}</p>}
                      {h.snippet && <p className="mt-2 line-clamp-3 text-sm text-muted">{h.snippet}</p>}</div>
                    <span className="shrink-0 rounded-full bg-accent-soft px-2.5 py-1 text-xs font-semibold text-accent" title="Internal similarity signal, not a probability">Similarity {h.score.toFixed(2)}</span></div></li>))}</ul>}
              <Pagination page={data.page} totalPages={data.totalPages} onChange={(p) => patch({ page: p ? String(p) : undefined })} />
            </>)}
        </div>
        {mode === 'keyword' && type === undefined && status === undefined && <div className="mt-6"><InlineAlert kind="info">Tip: pick a type or status filter to narrow keyword results.</InlineAlert></div>}
      </div>
    </div>
  );
}
