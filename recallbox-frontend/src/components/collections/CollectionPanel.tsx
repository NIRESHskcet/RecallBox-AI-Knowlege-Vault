import { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Folder, Plus, Search, Settings2, X } from 'lucide-react';
import { collectionService, resourceService } from '@/services';
import { useAsync } from '@/hooks/useAsync';
import { useToast } from '@/contexts/ToastContext';
import { Button, ConfirmDialog, EmptyState, ErrorState, FieldLabel, InlineAlert, Modal, Skeleton } from '@/components/common/ui';
import { TypeIcon } from '@/components/resources/ResourceBits';
import { errorMessage, fieldErrorsOf } from '@/utils/errors';
import { TYPE_LABEL, timeAgo } from '@/utils/format';
import { previewText } from '@/utils/summary';
import type { Collection, Resource } from '@/types/api';

function AddResourcesModal({ open, onClose, collectionId, existing, onDone }: { open: boolean; onClose: () => void; collectionId: string; existing: Set<string>; onDone: () => void }) {
  const toast = useToast(); const all = useAsync((s) => resourceService.list({ size: 100, sort: 'createdAt,desc' }, s), [open], { enabled: open });
  const [sel, setSel] = useState<string[]>([]); const [busy, setBusy] = useState(false);
  useEffect(() => { if (open) setSel([]); }, [open]);
  const avail = (all.data?.items ?? []).filter((r) => !existing.has(r.id));
  const go = async () => {
    setBusy(true);
    const results = await Promise.allSettled(sel.map((id) => collectionService.addResource(collectionId, id)));
    const failed = results.filter((x) => x.status === 'rejected').length; setBusy(false);
    if (failed) toast.push('error', `${failed} of ${sel.length} could not be added.`); else toast.push('success', `Added ${sel.length} resource${sel.length > 1 ? 's' : ''}.`);
    onDone(); onClose();
  };
  return (
    <Modal open={open} onClose={onClose} title="Add resources" eyebrow="Collection" wide>
      {all.loading ? <Skeleton className="h-40" /> : all.error ? <ErrorState compact message={errorMessage(all.error)} onRetry={all.reload} />
        : avail.length === 0 ? <p className="py-6 text-center text-sm text-muted">Every resource you’ve saved is already in this collection.</p>
        : <ul className="max-h-[50vh] space-y-1 overflow-y-auto" aria-label="Resources you can add">{avail.map((r) => (
          <li key={r.id}><label className="flex cursor-pointer items-center gap-3 rounded-xl p-2 hover:bg-sunken">
            <input type="checkbox" className="h-4 w-4 accent-[rgb(var(--accent))]" checked={sel.includes(r.id)} onChange={(e) => setSel((s) => (e.target.checked ? [...s, r.id] : s.filter((x) => x !== r.id)))} />
            <TypeIcon type={r.resourceType} className="h-8 w-8" /><span className="min-w-0 flex-1 truncate text-sm font-medium">{r.title}</span></label></li>))}</ul>}
      <div className="mt-5 flex justify-end gap-3"><Button variant="secondary" onClick={onClose}>Cancel</Button><Button onClick={go} loading={busy} disabled={!sel.length}>Add {sel.length || ''} selected</Button></div>
    </Modal>
  );
}

function EditCollectionModal({ c, open, onClose, onSaved, onDeleted }: { c: Collection; open: boolean; onClose: () => void; onSaved: () => void; onDeleted: () => void }) {
  const toast = useToast(); const [name, setName] = useState(c.name); const [desc, setDesc] = useState(c.description ?? '');
  const [busy, setBusy] = useState(false); const [errs, setErrs] = useState<Record<string, string>>({}); const [formErr, setFormErr] = useState<string | null>(null); const [confirm, setConfirm] = useState(false);
  useEffect(() => { if (open) { setName(c.name); setDesc(c.description ?? ''); setErrs({}); setFormErr(null); } }, [open, c]);
  const save = async () => {
    if (!name.trim()) { setErrs({ name: 'A name is required.' }); return; }
    setBusy(true); setErrs({}); setFormErr(null);
    try { await collectionService.update(c.id, { name: name.trim(), description: desc }); toast.push('success', 'Collection updated.'); onSaved(); onClose(); }
    catch (e) { const f = fieldErrorsOf(e); setErrs(f); if (!Object.keys(f).length) setFormErr(errorMessage(e)); } finally { setBusy(false); }
  };
  const del = async () => { setBusy(true); try { await collectionService.remove(c.id); toast.push('success', 'Collection deleted. Its resources were kept.'); setConfirm(false); onClose(); onDeleted(); } catch (e) { toast.push('error', errorMessage(e)); } finally { setBusy(false); } };
  return (<>
    <Modal open={open && !confirm} onClose={onClose} title="Edit collection">
      <div className="space-y-4">
        <FieldLabel label="Name" htmlFor="ec-name" error={errs.name}><input id="ec-name" className="field" maxLength={120} value={name} onChange={(e) => setName(e.target.value)} /></FieldLabel>
        <FieldLabel label="Description" htmlFor="ec-desc" error={errs.description}><textarea id="ec-desc" className="field min-h-[5rem]" maxLength={500} value={desc} onChange={(e) => setDesc(e.target.value)} /></FieldLabel>
        {formErr && <InlineAlert>{formErr}</InlineAlert>}
      </div>
      <div className="mt-6 flex items-center justify-between gap-3"><Button variant="dangerSoft" onClick={() => setConfirm(true)}>Delete</Button><div className="flex gap-3"><Button variant="secondary" onClick={onClose}>Cancel</Button><Button onClick={save} loading={busy}>Save</Button></div></div>
    </Modal>
    <ConfirmDialog open={confirm} onClose={() => setConfirm(false)} onConfirm={del} loading={busy} title="Delete this collection?" body="The collection is removed. The resources inside it stay in your vault." confirmLabel="Delete collection" />
  </>);
}

export function CollectionPanel({ id, onChanged }: { id: string; onChanged: () => void }) {
  const nav = useNavigate(); const toast = useToast();
  const col = useAsync(() => collectionService.get(id), [id]);
  const items = useAsync((s) => resourceService.list({ collectionId: id, size: 100 }, s), [id]);
  const [q, setQ] = useState(''); const [add, setAdd] = useState(false); const [edit, setEdit] = useState(false);
  const close = () => nav('/app/collections');
  useEffect(() => { const k = (e: KeyboardEvent) => { if (e.key === 'Escape' && !add && !edit) close(); }; document.addEventListener('keydown', k); return () => document.removeEventListener('keydown', k); }); // eslint-disable-line react-hooks/exhaustive-deps
  const shown = useMemo(() => (items.data?.items ?? []).filter((r: Resource) => `${r.title} ${previewText(r)}`.toLowerCase().includes(q.toLowerCase())), [items.data, q]);
  const refresh = () => { col.reload(); items.reload(); onChanged(); };
  const remove = async (rid: string) => { try { await collectionService.removeResource(id, rid); toast.push('success', 'Removed from collection.'); refresh(); } catch (e) { toast.push('error', errorMessage(e)); } };
  const c = col.data;

  return (
    <div className="fixed inset-0 z-40">
      <div className="absolute inset-0 bg-ink/30 backdrop-blur-[2px]" onClick={close} aria-hidden />
      <aside role="dialog" aria-label="Collection view" className="absolute inset-y-0 right-0 flex w-full animate-rise flex-col bg-surface shadow-pop sm:w-[28rem]">
        <div className="relative bg-gradient-to-b from-accent/10 to-transparent px-5 pb-5 pt-5 sm:px-6">
          <button onClick={close} aria-label="Close collection view" className="absolute right-4 top-4 rounded-full p-1.5 text-muted hover:bg-sunken"><X className="h-5 w-5" /></button>
          <p className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-[0.14em] text-accent"><Folder className="h-3.5 w-3.5" />Collection view</p>
          {col.loading ? <Skeleton className="mt-3 h-20" /> : col.error ? <div className="mt-3"><ErrorState compact message={errorMessage(col.error, 'Could not load this collection.')} onRetry={col.reload} /></div> : c && (<>
            <h2 className="mt-2 break-words pr-8 text-2xl font-extrabold">{c.name}</h2>
            {c.description && <p className="mt-1.5 text-sm text-muted">{c.description}</p>}
            <p className="mt-3 text-sm font-medium">{items.data?.totalItems ?? c.resourceCount ?? 0} resources{c.createdAt && <span className="text-muted"> • Created {timeAgo(c.createdAt)}</span>}</p></>)}
        </div>
        <div className="flex-1 overflow-y-auto px-5 pb-4 sm:px-6">
          <div className="relative"><Search className="pointer-events-none absolute left-4 top-1/2 h-4 w-4 -translate-y-1/2 text-muted" /><input value={q} onChange={(e) => setQ(e.target.value)} className="pill-input py-2.5 pl-10" placeholder="Search within collection…" aria-label="Search within collection" /></div>
          <div className="mb-2 mt-4 flex items-center justify-between"><h3 className="font-display text-sm font-semibold">Included resources</h3><Button size="sm" variant="secondary" onClick={() => setAdd(true)}><Plus className="h-3.5 w-3.5" />Add resource</Button></div>
          {items.loading && !items.data ? <div className="space-y-2">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-16" />)}</div> : items.error ? <ErrorState compact message={errorMessage(items.error)} onRetry={items.reload} />
            : (items.data?.items.length ?? 0) === 0 ? <EmptyState icon={<Folder className="h-6 w-6" />} title="This collection is empty" body="Add resources to start organising your knowledge." action={<Button onClick={() => setAdd(true)}><Plus className="h-4 w-4" />Add resource</Button>} />
            : shown.length === 0 ? <p className="py-8 text-center text-sm text-muted">No resources match “{q}”.</p>
            : <ul className="space-y-1">{shown.map((r) => (
              <li key={r.id} className="group flex items-start gap-3 rounded-2xl p-2.5 hover:bg-sunken">
                <TypeIcon type={r.resourceType} className="h-9 w-9" />
                <Link to={`/app/resources/${r.id}`} className="min-w-0 flex-1"><p className="truncate font-semibold">{r.title}</p>{previewText(r) && <p className="line-clamp-2 text-sm text-muted">{previewText(r)}</p>}<p className="mt-0.5 text-xs text-muted">{TYPE_LABEL[r.resourceType]} • Added {timeAgo(r.createdAt)}</p></Link>
                <button onClick={() => remove(r.id)} aria-label={`Remove ${r.title} from collection`} className="rounded-full p-1.5 text-muted transition hover:bg-line hover:text-danger sm:opacity-0 sm:group-hover:opacity-100 sm:focus:opacity-100"><X className="h-4 w-4" /></button>
              </li>))}</ul>}
        </div>
        <div className="flex items-center justify-between border-t border-line px-5 py-4 sm:px-6">
          <Button variant="ghost" size="sm" onClick={() => setEdit(true)} disabled={!c}><Settings2 className="h-4 w-4" />Edit collection</Button>
          <Button size="sm" onClick={close}>Done</Button>
        </div>
        {c && <EditCollectionModal c={c} open={edit} onClose={() => setEdit(false)} onSaved={refresh} onDeleted={() => { onChanged(); close(); }} />}
        <AddResourcesModal open={add} onClose={() => setAdd(false)} collectionId={id} existing={new Set(items.data?.items.map((r) => r.id))} onDone={refresh} />
      </aside>
    </div>
  );
}
