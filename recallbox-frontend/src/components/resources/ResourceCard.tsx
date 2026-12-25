import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ExternalLink, FolderMinus, RefreshCw, Star, Trash2 } from 'lucide-react';
import type { Resource } from '@/types/api';
import { useFavorites } from '@/contexts/FavoritesContext';
import { useToast } from '@/contexts/ToastContext';
import { resourceService } from '@/services';
import { errorMessage } from '@/utils/errors';
import { cn, formatDate, hostOf } from '@/utils/format';
import { previewText } from '@/utils/summary';
import { ConfirmDialog, KebabMenu } from '@/components/common/ui';
import { StatusBadge, TagChip, TypeBadge, TypeIcon } from './ResourceBits';

interface Props {
  resource: Resource;
  snippet?: string | null;
  onDeleted?: (id: string) => void;
  onRemoveFromCollection?: (id: string) => void;
  onReprocessed?: () => void;
  className?: string;
}

export function ResourceCard({ resource: r, snippet, onDeleted, onRemoveFromCollection, onReprocessed, className }: Props) {
  const { isFavorite, toggle } = useFavorites(); const toast = useToast(); const nav = useNavigate();
  const [confirm, setConfirm] = useState(false); const [busy, setBusy] = useState(false);
  const fav = isFavorite(r.id);
  const host = r.sourceDomain || hostOf(r.url) || 'Note';
  const text = snippet || previewText(r);
  const to = `/app/resources/${r.id}`;

  const doDelete = async () => {
    setBusy(true);
    try { await resourceService.remove(r.id); toast.push('success', 'Resource deleted.'); setConfirm(false); onDeleted?.(r.id); }
    catch (e) { toast.push('error', errorMessage(e, 'Could not delete the resource.')); }
    finally { setBusy(false); }
  };
  const reprocess = async () => {
    try { await resourceService.reprocess(r.id); toast.push('info', 'Reprocessing queued.'); onReprocessed?.(); }
    catch (e) { toast.push('error', errorMessage(e, 'Could not queue reprocessing.')); }
  };

  return (
    <article className={cn('card group relative flex min-w-0 flex-col gap-2.5 p-4 transition hover:-translate-y-0.5 sm:p-5', className)} onClick={(e) => { if (!(e.target as HTMLElement).closest('a,button')) nav(to); }}>
      <div className="flex items-center gap-2">
        <TypeIcon type={r.resourceType} className="h-9 w-9 rounded-lg" />
        <p className="min-w-0 flex-1 truncate text-sm text-muted"><span className="font-medium">{host}</span><span className="mx-1.5 opacity-50">•</span>{formatDate(r.createdAt)}</p>
        <div className="flex shrink-0 items-center gap-0.5">
          <span className="hidden sm:inline"><TypeBadge type={r.resourceType} /></span>
          <button onClick={() => toggle(r.id)} aria-pressed={fav} aria-label={fav ? 'Remove from favorites' : 'Add to favorites'} className="grid h-8 w-8 place-items-center rounded-full transition hover:bg-sunken">
            <Star className={cn('h-[18px] w-[18px]', fav ? 'fill-amber text-amber' : 'text-muted')} />
          </button>
          <KebabMenu items={[
            { label: 'Open original', icon: <ExternalLink className="h-4 w-4" />, onSelect: () => window.open(r.url!, '_blank', 'noopener,noreferrer'), hidden: !r.url },
            { label: 'Reprocess', icon: <RefreshCw className="h-4 w-4" />, onSelect: reprocess, hidden: r.processingStatus === 'QUEUED' || r.processingStatus === 'PROCESSING' },
            { label: 'Remove from collection', icon: <FolderMinus className="h-4 w-4" />, onSelect: () => onRemoveFromCollection?.(r.id), hidden: !onRemoveFromCollection },
            { label: 'Delete', icon: <Trash2 className="h-4 w-4" />, onSelect: () => setConfirm(true), danger: true },
          ]} />
        </div>
      </div>
      <h3 className="break-words text-base font-bold leading-snug sm:text-[17px]"><Link to={to} className="line-clamp-2 hover:text-accent">{r.title}</Link></h3>
      {text && <p className="line-clamp-2 break-words text-sm leading-relaxed text-muted">{text}</p>}
      <div className="mt-auto flex flex-wrap items-center gap-1.5 pt-1">
        <span className="sm:hidden"><TypeBadge type={r.resourceType} /></span>
        {r.processingStatus !== 'READY' && <StatusBadge status={r.processingStatus} />}
        {r.tags?.slice(0, 3).map((t) => <TagChip key={t.id}>{t.name}</TagChip>)}
      </div>
      <ConfirmDialog open={confirm} onClose={() => setConfirm(false)} onConfirm={doDelete} loading={busy} title="Delete this resource?"
        body={<>“{r.title}” and its summary, tags and search index entries will be permanently removed.</>} confirmLabel="Delete" />
    </article>
  );
}
