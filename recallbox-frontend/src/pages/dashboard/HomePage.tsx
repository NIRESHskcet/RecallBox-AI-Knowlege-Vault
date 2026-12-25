import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Code2, FileText, Link2, PlayCircle, Plus, Search, Sparkles, Inbox } from 'lucide-react';
import { ApiError, collectionService, resourceService } from '@/services';
import { useAsync } from '@/hooks/useAsync';
import { useFavorites } from '@/contexts/FavoritesContext';
import { useToast } from '@/contexts/ToastContext';
import { Button, EmptyState, ErrorState, InlineAlert, Skeleton } from '@/components/common/ui';
import { ResourceCard } from '@/components/resources/ResourceCard';
import { AddResourceModal } from '@/components/resources/AddResourceModal';
import { errorMessage } from '@/utils/errors';
import { isHttpUrl, isInFlight } from '@/utils/format';

function Stat({ label, value, to }: { label: string; value: number | null | undefined; to?: string }) {
  const body = (<><p className="text-2xl font-extrabold">{value ?? '—'}</p><p className="text-xs font-medium text-muted">{label}</p></>);
  return to ? <Link to={to} className="card block px-5 py-4 transition hover:-translate-y-0.5">{body}</Link> : <div className="card px-5 py-4">{body}</div>;
}

export function HomePage() {
  const nav = useNavigate(); const toast = useToast(); const fav = useFavorites();
  const [url, setUrl] = useState(''); const [saving, setSaving] = useState(false); const [err, setErr] = useState<string | null>(null); const [dup, setDup] = useState<string | null | undefined>();
  const [q, setQ] = useState(''); const [modal, setModal] = useState<'link' | 'note' | null>(null);

  const recent = useAsync((s) => resourceService.list({ page: 0, size: 6, sort: 'createdAt,desc' }, s), [], { refetchWhen: (d) => d.items.some((i) => isInFlight(i.processingStatus)) });
  const total = useAsync((s) => resourceService.list({ page: 0, size: 1 }, s), [recent.data?.totalItems]);
  const cols = useAsync(() => collectionService.list(), []);

  const save = async () => {
    setErr(null); setDup(undefined);
    if (!isHttpUrl(url.trim())) { setErr('Paste a valid http:// or https:// URL, or use “More options” to write a note.'); return; }
    setSaving(true);
    try { await resourceService.create({ url: url.trim() }); toast.push('success', 'Saved. Extraction has been queued.'); setUrl(''); recent.reload(); }
    catch (e) { if (e instanceof ApiError && e.status === 409) setDup(e.body?.existingResourceId ?? null); else setErr(errorMessage(e, 'Could not save this link.')); }
    finally { setSaving(false); }
  };
  const search = () => { const t = q.trim(); nav(t ? `/app/search?q=${encodeURIComponent(t)}` : '/app/search'); };

  return (
    <div>
      <section className="mx-auto max-w-3xl pb-2 pt-2 text-center">
        <h1 className="text-4xl font-extrabold leading-tight sm:text-6xl">
          <span className="inline-block animate-rise">Your ideas,</span>{' '}<span className="inline-block animate-rise text-accent" style={{ animationDelay: '.18s' }}>never lost.</span>
        </h1>
        <p className="mt-3 text-lg text-muted animate-rise" style={{ animationDelay: '.3s' }}>What will you remember today?</p>
      </section>

      <section className="mx-auto mt-8 max-w-4xl">
        <form onSubmit={(e) => { e.preventDefault(); save(); }} className="card flex items-center gap-2 rounded-full p-2 pl-5 shadow-pop">
          <Link2 className="hidden h-5 w-5 shrink-0 text-accent sm:block" aria-hidden />
          <input value={url} onChange={(e) => setUrl(e.target.value)} inputMode="url" placeholder="Paste an Article, YouTube, or GitHub URL to save…" aria-label="URL to save" className="min-w-0 flex-1 bg-transparent py-2.5 text-sm outline-none placeholder:text-muted/70 sm:text-base" />
          <Button type="submit" loading={saving} className="shrink-0"><Sparkles className="h-4 w-4" />Save</Button>
        </form>
        <div className="mt-3 flex flex-wrap items-center justify-center gap-x-4 gap-y-1 text-sm text-muted">
          <span className="inline-flex items-center gap-1.5"><FileText className="h-4 w-4 text-accent" />Article</span><span className="inline-flex items-center gap-1.5"><PlayCircle className="h-4 w-4 text-amber" />YouTube</span><span className="inline-flex items-center gap-1.5"><Code2 className="h-4 w-4 text-accent" />GitHub</span>
          <button onClick={() => setModal('link')} className="inline-flex items-center gap-1 font-semibold text-accent hover:underline"><Plus className="h-4 w-4" />More options (note, collections)</button>
        </div>
        {err && <div className="mt-3"><InlineAlert>{err}</InlineAlert></div>}
        {dup !== undefined && <div className="mt-3"><InlineAlert kind="warn">You’ve already saved this URL. {dup ? <Link className="font-semibold text-accent underline" to={`/app/resources/${dup}`}>View it</Link> : null}</InlineAlert></div>}

        <form onSubmit={(e) => { e.preventDefault(); search(); }} role="search" className="relative mt-7">
          <Search className="pointer-events-none absolute left-5 top-1/2 h-5 w-5 -translate-y-1/2 text-muted" aria-hidden />
          <input value={q} onChange={(e) => setQ(e.target.value)} className="pill-input py-3.5 pl-12" placeholder="Search saved resources by title, content or tags…" aria-label="Search saved resources" />
        </form>
      </section>

      <section className="mx-auto mt-8 grid max-w-4xl grid-cols-3 gap-3 sm:gap-4" aria-label="Your vault at a glance">
        <Stat label="Resources" value={total.data?.totalItems} />
        <Stat label="Collections" value={cols.data?.length} to="/app/collections" />
        <Stat label="Favorites" value={fav.count} to="/app/favorites" />
      </section>

      <section className="mx-auto mt-10 max-w-4xl">
        <div className="mb-4 flex items-center justify-between"><h2 className="text-xl font-bold">Recently Saved Resources</h2><Link to="/app/search" className="text-sm font-semibold text-accent hover:underline">Browse all</Link></div>
        {recent.loading && !recent.data ? <div className="space-y-4">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-40" />)}</div>
          : recent.error ? <ErrorState message={errorMessage(recent.error, 'Could not load your resources.')} onRetry={recent.reload} />
          : recent.data && recent.data.items.length === 0 ? <EmptyState icon={<Inbox className="h-6 w-6" />} title="Nothing saved yet" body="Paste a link above or write a note. Your first resource will show up here." action={<Button onClick={() => setModal('note')}>Write a note</Button>} />
          : <div className="space-y-4">{recent.data?.items.map((r) => <ResourceCard key={r.id} resource={r} onDeleted={recent.reload} onReprocessed={recent.reload} />)}</div>}
      </section>

      <AddResourceModal open={modal !== null} onClose={() => setModal(null)} initialTab={modal ?? 'link'} onCreated={recent.reload} />
    </div>
  );
}
