import { useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { Archive, FolderOpen, Plus, Search, Settings2, Trash2 } from 'lucide-react';
import { collectionService } from '@/services';
import { useAsync } from '@/hooks/useAsync';
import { useToast } from '@/contexts/ToastContext';
import { Button, ConfirmDialog, EmptyState, ErrorState, FieldLabel, InlineAlert, KebabMenu, Modal, PageHeader, Skeleton } from '@/components/common/ui';
import { CollectionTile } from '@/components/collections/collectionVisual';
import { CollectionPanel } from '@/components/collections/CollectionPanel';
import { errorMessage, fieldErrorsOf } from '@/utils/errors';
import { timeAgo } from '@/utils/format';
import type { Collection } from '@/types/api';

type Sort = 'recent' | 'name' | 'size';

function CreateModal({ open, onClose, onCreated }: { open: boolean; onClose: () => void; onCreated: (c: Collection) => void }) {
  const toast = useToast(); const [name, setName] = useState(''); const [desc, setDesc] = useState(''); const [busy, setBusy] = useState(false);
  const [errs, setErrs] = useState<Record<string, string>>({}); const [formErr, setFormErr] = useState<string | null>(null);
  useEffect(() => { if (open) { setName(''); setDesc(''); setErrs({}); setFormErr(null); } }, [open]);
  const go = async () => {
    if (!name.trim()) { setErrs({ name: 'Give your collection a name.' }); return; }
    setBusy(true); setErrs({}); setFormErr(null);
    try { const c = await collectionService.create({ name: name.trim(), description: desc.trim() || undefined }); toast.push('success', 'Collection created.'); onCreated(c); onClose(); }
    catch (e) { const f = fieldErrorsOf(e); setErrs(f); if (!Object.keys(f).length) setFormErr(errorMessage(e, 'Could not create the collection.')); } finally { setBusy(false); }
  };
  return (
    <Modal open={open} onClose={onClose} title="Create collection" eyebrow="Organise your knowledge">
      <div className="space-y-4">
        <FieldLabel label="Name" htmlFor="cc-name" error={errs.name}><input id="cc-name" className="field" maxLength={120} value={name} onChange={(e) => setName(e.target.value)} onKeyDown={(e) => e.key === 'Enter' && go()} placeholder="e.g. Backend Development" /></FieldLabel>
        <FieldLabel label="Description (optional)" htmlFor="cc-desc" error={errs.description}><textarea id="cc-desc" className="field min-h-[5rem]" maxLength={500} value={desc} onChange={(e) => setDesc(e.target.value)} /></FieldLabel>
        {formErr && <InlineAlert>{formErr}</InlineAlert>}
      </div>
      <div className="mt-6 flex justify-end gap-3"><Button variant="secondary" onClick={onClose} disabled={busy}>Cancel</Button><Button onClick={go} loading={busy}>Create</Button></div>
    </Modal>
  );
}

export function CollectionsPage() {
  const { collectionId } = useParams(); const nav = useNavigate(); const toast = useToast();
  const cols = useAsync(() => collectionService.list(), []);
  const [q, setQ] = useState(''); const [sort, setSort] = useState<Sort>('recent'); const [create, setCreate] = useState(false);
  const [del, setDel] = useState<Collection | null>(null); const [busy, setBusy] = useState(false); const searchRef = useRef<HTMLInputElement>(null);

  useEffect(() => { const k = (e: KeyboardEvent) => { if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') { e.preventDefault(); searchRef.current?.focus(); } }; document.addEventListener('keydown', k); return () => document.removeEventListener('keydown', k); }, []);

  const shown = useMemo(() => {
    const list = (cols.data ?? []).filter((c) => `${c.name} ${c.description ?? ''}`.toLowerCase().includes(q.toLowerCase()));
    if (sort === 'name') list.sort((a, b) => a.name.localeCompare(b.name));
    if (sort === 'size') list.sort((a, b) => (b.resourceCount ?? 0) - (a.resourceCount ?? 0));
    return list;
  }, [cols.data, q, sort]);

  const doDelete = async () => { if (!del) return; setBusy(true); try { await collectionService.remove(del.id); toast.push('success', 'Collection deleted. Its resources were kept.'); setDel(null); cols.reload(); } catch (e) { toast.push('error', errorMessage(e)); } finally { setBusy(false); } };

  return (
    <div>
      <PageHeader eyebrow="Knowledge architecture" title="Your Collections" subtitle="Organize your knowledge into meaningful spaces." actions={<Button onClick={() => setCreate(true)}><Plus className="h-4 w-4" />Create Collection</Button>} />
      <div className="mx-auto mb-5 max-w-4xl">
        <div className="relative"><Search className="pointer-events-none absolute left-5 top-1/2 h-5 w-5 -translate-y-1/2 text-accent" /><input ref={searchRef} value={q} onChange={(e) => setQ(e.target.value)} className="pill-input bg-surface py-3.5 pl-12 pr-16 shadow-card" placeholder="Search your collections…" aria-label="Search your collections" /><kbd className="pointer-events-none absolute right-5 top-1/2 hidden -translate-y-1/2 rounded-md bg-sunken px-2 py-0.5 text-xs text-muted sm:block">⌘K</kbd></div>
      </div>
      <div className="mb-5 flex items-center justify-between gap-3">
        <p className="text-sm text-muted">{cols.data ? `${shown.length} of ${cols.data.length}` : ''}</p>
        <label className="flex items-center gap-2 text-sm text-muted">Sort by
          <select value={sort} onChange={(e) => setSort(e.target.value as Sort)} className="rounded-full bg-sunken px-3 py-1.5 text-sm font-medium text-ink outline-none focus:ring-2 focus:ring-accent/30"><option value="recent">Recently created</option><option value="name">Name</option><option value="size">Most resources</option></select></label>
      </div>

      {cols.loading && !cols.data ? <div className="grid gap-5 sm:grid-cols-2 xl:grid-cols-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-52" />)}</div>
        : cols.error ? <ErrorState message={errorMessage(cols.error, 'Could not load your collections.')} onRetry={cols.reload} />
        : (cols.data?.length ?? 0) === 0 ? <EmptyState icon={<FolderOpen className="h-6 w-6" />} title="No collections yet" body="Collections group related resources, like “Backend Development” or “Reading list”." action={<Button onClick={() => setCreate(true)}><Plus className="h-4 w-4" />Create your first collection</Button>} />
        : shown.length === 0 ? <p className="py-12 text-center text-muted">No collections match “{q}”.</p>
        : <ul className="grid gap-5 sm:grid-cols-2 xl:grid-cols-3">{shown.map((c) => (
          <li key={c.id} className="card relative flex min-w-0 flex-col p-5 transition hover:-translate-y-0.5">
            <div className="flex items-start justify-between"><CollectionTile id={c.id} />
              <KebabMenu label={`Actions for ${c.name}`} items={[{ label: 'Open', icon: <FolderOpen className="h-4 w-4" />, onSelect: () => nav(`/app/collections/${c.id}`) }, { label: 'Edit', icon: <Settings2 className="h-4 w-4" />, onSelect: () => nav(`/app/collections/${c.id}`) }, { label: 'Delete', icon: <Trash2 className="h-4 w-4" />, danger: true, onSelect: () => setDel(c) }]} /></div>
            <h2 className="mt-4 break-words text-lg font-bold leading-snug"><Link to={`/app/collections/${c.id}`} className="after:absolute after:inset-0 after:rounded-3xl">{c.name}</Link></h2>
            <p className="mt-1.5 line-clamp-2 min-h-[2.5rem] text-sm text-muted">{c.description || 'No description.'}</p>
            <div className="mt-4 flex items-center justify-between text-xs font-medium text-muted"><span className="inline-flex items-center gap-1.5"><Archive className="h-4 w-4 text-accent" />{c.resourceCount ?? 0} resources</span>{c.createdAt && <span>Created {timeAgo(c.createdAt)}</span>}</div>
          </li>))}</ul>}

      {collectionId && <CollectionPanel id={collectionId} onChanged={cols.reload} />}
      <CreateModal open={create} onClose={() => setCreate(false)} onCreated={() => cols.reload()} />
      <ConfirmDialog open={!!del} onClose={() => setDel(null)} onConfirm={doDelete} loading={busy} title="Delete this collection?" body={<>“{del?.name}” will be removed. The resources inside it stay in your vault.</>} confirmLabel="Delete collection" />
    </div>
  );
}
