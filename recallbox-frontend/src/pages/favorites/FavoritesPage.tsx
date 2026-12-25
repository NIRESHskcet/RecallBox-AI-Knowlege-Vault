import { useMemo, useState } from 'react';
import { LayoutGrid, List, Search, Star } from 'lucide-react';
import { favoriteService } from '@/services';
import { useAsync } from '@/hooks/useAsync';
import { useFavorites } from '@/contexts/FavoritesContext';
import { EmptyState, ErrorState, LinkButton, PageHeader, SegmentedControl, Skeleton } from '@/components/common/ui';
import { ResourceCard } from '@/components/resources/ResourceCard';
import { errorMessage } from '@/utils/errors';
import { cn, isInFlight } from '@/utils/format';
import { previewText } from '@/utils/summary';

type View = 'grid' | 'list'; type Sort = 'added' | 'title';

export function FavoritesPage() {
  const { ids } = useFavorites();
  const fav = useAsync(() => favoriteService.list({ size: 100 }), [], { refetchWhen: (d) => d.items.some((r) => isInFlight(r.processingStatus)) });
  const [view, setView] = useState<View>(() => (localStorage.getItem('recallbox.favView') as View) || 'grid');
  const [sort, setSort] = useState<Sort>('added'); const [q, setQ] = useState('');
  const setV = (v: View) => { setView(v); try { localStorage.setItem('recallbox.favView', v); } catch { /* ignore */ } };

  const shown = useMemo(() => {
    // `ids` makes un-starring remove the card immediately, without waiting for a reload.
    let list = (fav.data?.items ?? []).filter((r) => ids.has(r.id) && `${r.title} ${previewText(r)} ${r.tags?.map((t) => t.name).join(' ') ?? ''}`.toLowerCase().includes(q.toLowerCase()));
    if (sort === 'title') list = [...list].sort((a, b) => a.title.localeCompare(b.title));
    return list;
  }, [fav.data, ids, q, sort]);
  const total = (fav.data?.items ?? []).filter((r) => ids.has(r.id)).length;

  return (
    <div>
      <PageHeader eyebrow="Curated vault" title="Your Favorites" subtitle="Everything important, all in one place."
        actions={<>
          <SegmentedControl<View> label="Layout" value={view} onChange={setV} options={[{ value: 'grid', label: <><LayoutGrid className="h-4 w-4" />Grid</> }, { value: 'list', label: <><List className="h-4 w-4" />List</> }]} />
          <select aria-label="Sort favorites" value={sort} onChange={(e) => setSort(e.target.value as Sort)} className="rounded-full bg-surface px-4 py-2.5 text-sm font-medium shadow-card outline-none focus:ring-2 focus:ring-accent/30"><option value="added">Date added</option><option value="title">Title</option></select>
        </>} />
      <div className="relative mx-auto mb-7 max-w-4xl"><Search className="pointer-events-none absolute left-5 top-1/2 h-5 w-5 -translate-y-1/2 text-accent" /><input value={q} onChange={(e) => setQ(e.target.value)} className="pill-input bg-surface py-3.5 pl-12 shadow-card" placeholder="Search your favorites…" aria-label="Search your favorites" /></div>

      {fav.loading && !fav.data ? <div className="grid gap-5 md:grid-cols-2">{[0, 1, 2, 3].map((i) => <Skeleton key={i} className="h-44" />)}</div>
        : fav.error ? <ErrorState message={errorMessage(fav.error, 'Could not load your favorites.')} onRetry={fav.reload} />
        : total === 0 ? <EmptyState icon={<Star className="h-6 w-6" />} title="No favorites yet" body="Tap the star on any resource to keep it close. Your starred resources will appear here." action={<LinkButton to="/app">Browse your resources</LinkButton>} />
        : shown.length === 0 ? <p className="py-12 text-center text-muted">No favorites match “{q}”.</p>
        : <div className={cn('grid gap-5', view === 'grid' ? 'md:grid-cols-2' : 'grid-cols-1')}>{shown.map((r) => <ResourceCard key={r.id} resource={r} />)}</div>}
      {fav.data?.hasNext && <p className="mt-6 text-center text-xs text-muted">Showing your first 100 favorites.</p>}
    </div>
  );
}
