import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, ExternalLink, FolderPlus, Pencil, RefreshCw, Star, Trash2 } from 'lucide-react';
import { ApiError, collectionService, resourceService } from '@/services';
import { useAsync } from '@/hooks/useAsync';
import { useFavorites } from '@/contexts/FavoritesContext';
import { useToast } from '@/contexts/ToastContext';
import { Button, ConfirmDialog, EmptyState, ErrorState, FieldLabel, InlineAlert, Modal, Skeleton } from '@/components/common/ui';
import { StatusBadge, StepBadge, TagChip, TypeBadge, TypeIcon } from '@/components/resources/ResourceBits';
import { errorMessage, fieldErrorsOf } from '@/utils/errors';
import { cn, formatDate, hostOf, isInFlight } from '@/utils/format';
import { summaryBullets } from '@/utils/summary';
import type { Resource } from '@/types/api';

function EditModal({ r, open, onClose, onSaved }: { r: Resource; open: boolean; onClose: () => void; onSaved: (r: Resource) => void }) {
  const toast = useToast();
  const [title, setTitle] = useState(r.title); const [desc, setDesc] = useState(r.description ?? ''); const [busy, setBusy] = useState(false);
  const [errs, setErrs] = useState<Record<string, string>>({}); const [formErr, setFormErr] = useState<string | null>(null);
  useEffect(() => { if (open) { setTitle(r.title); setDesc(r.description ?? ''); setErrs({}); setFormErr(null); } }, [open, r]);
  const save = async () => {
    if (!title.trim()) { setErrs({ title: 'A title is required.' }); return; }
    setBusy(true); setErrs({}); setFormErr(null);
    try { const u = await resourceService.update(r.id, { title: title.trim(), description: desc }); toast.push('success', 'Resource updated.'); onSaved(u); onClose(); }
    catch (e) { const f = fieldErrorsOf(e); setErrs(f); if (!Object.keys(f).length) setFormErr(errorMessage(e)); }
    finally { setBusy(false); }
  };
  return (
    <Modal open={open} onClose={onClose} title="Edit resource" wide>
      <div className="space-y-4">
        <FieldLabel label="Title" htmlFor="ed-title" error={errs.title}><input id="ed-title" className="field" maxLength={500} value={title} onChange={(e) => setTitle(e.target.value)} /></FieldLabel>
        <FieldLabel label="Description" htmlFor="ed-desc" error={errs.description} hint={`${desc.length} / 2000`}><textarea id="ed-desc" className="field min-h-[7rem] resize-y" maxLength={2000} value={desc} onChange={(e) => setDesc(e.target.value)} /></FieldLabel>
        {formErr && <InlineAlert>{formErr}</InlineAlert>}
        <p className="text-xs text-muted">Only the title and description are editable. Extraction and AI results are managed by the system.</p>
      </div>
      <div className="mt-6 flex justify-end gap-3"><Button variant="secondary" onClick={onClose} disabled={busy}>Cancel</Button><Button onClick={save} loading={busy}>Save changes</Button></div>
    </Modal>
  );
}

export function ResourceDetailPage() {
  const { id = '' } = useParams(); const nav = useNavigate(); const toast = useToast(); const { isFavorite, toggle } = useFavorites();
  const res = useAsync((_s) => resourceService.get(id), [id], { refetchWhen: (d) => isInFlight(d.processingStatus), interval: 3000 });
  const r = res.data;
  const needsSummary = !!r && r.summary === undefined && (r.processingStatus === 'READY' || r.processingStatus === 'PARTIAL');
  const sum = useAsync(() => resourceService.summary(id), [id, r?.processingStatus], { enabled: needsSummary });
  const cols = useAsync(() => collectionService.list(), []);
  const [edit, setEdit] = useState(false); const [del, setDel] = useState(false); const [busy, setBusy] = useState(false); const [pick, setPick] = useState('');

  if (res.loading && !r) return <div className="mx-auto max-w-3xl space-y-4"><Skeleton className="h-8 w-40" /><Skeleton className="h-40" /><Skeleton className="h-52" /></div>;
  if (res.error) {
    const nf = res.error instanceof ApiError && res.error.status === 404;
    return nf ? <EmptyState icon={<Trash2 className="h-6 w-6" />} title="Resource not found" body="It may have been deleted, or it isn’t in your vault." action={<Button onClick={() => nav('/app')}>Back to Home</Button>} /> : <ErrorState message={errorMessage(res.error, 'Could not load this resource.')} onRetry={res.reload} />;
  }
  if (!r) return null;

  const summary = r.summary ?? sum.data ?? null; const bullets = summaryBullets(summary?.text); const fav = isFavorite(r.id);
  const inColl = new Set(r.collections?.map((c) => c.id));
  const available = (cols.data ?? []).filter((c) => !inColl.has(c.id));

  const remove = async () => { setBusy(true); try { await resourceService.remove(r.id); toast.push('success', 'Resource deleted.'); nav('/app', { replace: true }); } catch (e) { toast.push('error', errorMessage(e, 'Could not delete the resource.')); setBusy(false); } };
  const reprocess = async () => { try { await resourceService.reprocess(r.id); toast.push('info', 'Reprocessing queued.'); res.reload(); } catch (e) { toast.push('error', errorMessage(e, 'Could not queue reprocessing.')); } };
  const addToCollection = async () => { if (!pick) return; try { await collectionService.addResource(pick, r.id); toast.push('success', 'Added to collection.'); setPick(''); res.reload(); } catch (e) { toast.push('error', errorMessage(e, 'Could not add to the collection.')); } };

  return (
    <article className="mx-auto max-w-3xl">
      <button onClick={() => (window.history.length > 1 ? nav(-1) : nav('/app'))} className="mb-5 inline-flex items-center gap-1.5 text-sm font-medium text-muted hover:text-ink"><ArrowLeft className="h-4 w-4" />Back</button>
      <div className="card p-5 sm:p-8">
        <div className="flex flex-wrap items-center gap-2"><TypeIcon type={r.resourceType} /><TypeBadge type={r.resourceType} /><StatusBadge status={r.processingStatus} />
          <span className="ml-auto flex items-center gap-1">
            <button onClick={() => toggle(r.id)} aria-pressed={fav} aria-label={fav ? 'Remove from favorites' : 'Add to favorites'} className="grid h-9 w-9 place-items-center rounded-full hover:bg-sunken"><Star className={cn('h-5 w-5', fav ? 'fill-amber text-amber' : 'text-muted')} /></button>
            <Button variant="secondary" size="sm" onClick={() => setEdit(true)}><Pencil className="h-3.5 w-3.5" />Edit</Button>
          </span>
        </div>
        <h1 className="mt-4 break-words text-2xl font-extrabold sm:text-3xl">{r.title}</h1>
        <p className="mt-2 text-sm text-muted">{[r.sourceDomain || hostOf(r.url), r.sourceAuthor, `Saved ${formatDate(r.createdAt)}`].filter(Boolean).join(' • ')}</p>
        {r.url && <a href={r.url} target="_blank" rel="noopener noreferrer" className="mt-3 inline-flex max-w-full items-center gap-1.5 text-sm font-semibold text-accent hover:underline"><ExternalLink className="h-4 w-4 shrink-0" /><span className="truncate">{r.url}</span></a>}
        {r.description && <p className="mt-4 whitespace-pre-line break-words text-[15px] leading-relaxed">{r.description}</p>}
      </div>

      <section className="card mt-5 p-5 sm:p-8" aria-labelledby="sum-h">
        <h2 id="sum-h" className="text-lg font-bold">AI summary</h2>
        {bullets.length > 0 ? <ul className="mt-3 space-y-2.5">{bullets.map((b, i) => <li key={i} className="flex gap-3 text-[15px] leading-relaxed"><span className="mt-2 h-1.5 w-1.5 shrink-0 rounded-full bg-accent" />{b}</li>)}</ul>
          : isInFlight(r.processingStatus) ? <p className="mt-2 text-sm text-muted">The summary will appear here once processing finishes. This page updates automatically.</p>
          : r.processingStatus === 'FAILED' ? <p className="mt-2 text-sm text-muted">No summary because processing failed. Try reprocessing below.</p>
          : <p className="mt-2 text-sm text-muted">No summary is available for this resource.</p>}
        {(r.tags?.length ?? 0) > 0 && <div className="mt-5 flex flex-wrap gap-2" aria-label="Tags">{r.tags!.map((t) => <TagChip key={t.id}>{t.name}</TagChip>)}</div>}
      </section>

      <section className="card mt-5 p-5 sm:p-8" aria-labelledby="proc-h">
        <h2 id="proc-h" className="text-lg font-bold">Processing</h2>
        <div className="mt-3 flex flex-wrap gap-x-6 gap-y-2"><StepBadge label="Extraction" status={r.extractionStatus} /><StepBadge label="AI" status={r.aiStatus} /></div>
        {r.processingStatus === 'PARTIAL' && <div className="mt-4"><InlineAlert kind="warn">This resource is usable, but one or more optional steps failed.</InlineAlert></div>}
        {r.processingStatus === 'FAILED' && <div className="mt-4"><InlineAlert>Processing failed after retries. The link may be unreachable or blocked.</InlineAlert></div>}
        <Button variant="secondary" size="sm" className="mt-4" onClick={reprocess} disabled={isInFlight(r.processingStatus)}><RefreshCw className="h-3.5 w-3.5" />Reprocess</Button>
      </section>

      <section className="card mt-5 p-5 sm:p-8" aria-labelledby="col-h">
        <h2 id="col-h" className="text-lg font-bold">Collections</h2>
        <div className="mt-3 flex flex-wrap gap-2">{r.collections?.length ? r.collections.map((c) => <Link key={c.id} to={`/app/collections/${c.id}`} className="rounded-full bg-accent-soft px-3.5 py-1.5 text-xs font-semibold text-accent">{c.name}</Link>) : <p className="text-sm text-muted">Not in any collection yet.</p>}</div>
        {available.length > 0 && (
          <div className="mt-4 flex flex-col gap-2 sm:flex-row">
            <select aria-label="Choose a collection" value={pick} onChange={(e) => setPick(e.target.value)} className="field sm:max-w-xs"><option value="">Add to collection…</option>{available.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select>
            <Button variant="secondary" onClick={addToCollection} disabled={!pick}><FolderPlus className="h-4 w-4" />Add</Button>
          </div>)}
      </section>

      <div className="mt-6 flex justify-end"><Button variant="dangerSoft" onClick={() => setDel(true)}><Trash2 className="h-4 w-4" />Delete resource</Button></div>
      <EditModal r={r} open={edit} onClose={() => setEdit(false)} onSaved={() => res.reload()} />
      <ConfirmDialog open={del} onClose={() => setDel(false)} onConfirm={remove} loading={busy} title="Delete this resource?" body="It will be permanently removed along with its summary, tags and search index entries." confirmLabel="Delete" />
    </article>
  );
}
