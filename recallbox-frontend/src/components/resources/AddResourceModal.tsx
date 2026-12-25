import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { ImageUp, Link2, StickyNote } from 'lucide-react';
import type { Collection, Resource } from '@/types/api';
import { ApiError, collectionService, resourceService } from '@/services';
import { useToast } from '@/contexts/ToastContext';
import { errorMessage, fieldErrorsOf } from '@/utils/errors';
import { cn, guessTypeFromUrl, isHttpUrl, TYPE_LABEL } from '@/utils/format';
import { Button, FieldLabel, InlineAlert, Modal, SegmentedControl } from '@/components/common/ui';

type Tab = 'link' | 'note' | 'screenshot';
const MAX_BYTES = 10 * 1024 * 1024; // client-side sanity limit only; the API documents no upload limits
const IMG_TYPES = ['image/png', 'image/jpeg', 'image/webp'];

interface Props { open: boolean; onClose: () => void; onCreated: (r: Resource) => void; initialUrl?: string; initialTab?: Tab; defaultCollectionId?: string }

export function AddResourceModal({ open, onClose, onCreated, initialUrl = '', initialTab = 'link', defaultCollectionId }: Props) {
  const toast = useToast();
  const [tab, setTab] = useState<Tab>(initialTab);
  const [url, setUrl] = useState(initialUrl); const [title, setTitle] = useState(''); const [content, setContent] = useState('');
  const [picked, setPicked] = useState<string[]>(defaultCollectionId ? [defaultCollectionId] : []);
  const [cols, setCols] = useState<Collection[]>([]);
  const [errors, setErrors] = useState<Record<string, string>>({}); const [formError, setFormError] = useState<string | null>(null);
  const [duplicateId, setDuplicateId] = useState<string | null | undefined>(undefined);
  const [busy, setBusy] = useState(false);
  const [file, setFile] = useState<File | null>(null); const [preview, setPreview] = useState<string | null>(null); const [fileError, setFileError] = useState<string | null>(null);
  const fileRef = useRef<HTMLInputElement>(null);

  useEffect(() => { if (open) { setTab(initialTab); setUrl(initialUrl); setErrors({}); setFormError(null); setDuplicateId(undefined); } }, [open, initialTab, initialUrl]);
  useEffect(() => { if (open) collectionService.list().then(setCols).catch(() => setCols([])); }, [open]);
  useEffect(() => () => { if (preview) URL.revokeObjectURL(preview); }, [preview]);

  const reset = () => { setUrl(''); setTitle(''); setContent(''); setFile(null); setPreview(null); setPicked(defaultCollectionId ? [defaultCollectionId] : []); };

  const submit = async () => {
    setErrors({}); setFormError(null); setDuplicateId(undefined);
    const e: Record<string, string> = {};
    if (tab === 'link') { if (!isHttpUrl(url.trim())) e.url = 'Enter a valid http:// or https:// URL.'; }
    if (tab === 'note') { if (!title.trim()) e.title = 'A title is required.'; if (!content.trim()) e.content = 'Write something to save.'; if (content.length > 100000) e.content = 'Notes are limited to 100,000 characters.'; }
    if (Object.keys(e).length) { setErrors(e); return; }
    setBusy(true);
    try {
      const body = tab === 'note'
        ? { resourceType: 'NOTE' as const, title: title.trim(), content, collectionIds: picked }
        : { url: url.trim(), title: title.trim() || null, collectionIds: picked };
      const r = await resourceService.create(body);
      toast.push('success', tab === 'note' ? 'Note saved.' : 'Saved. Extraction has been queued.');
      reset(); onCreated(r); onClose();
    } catch (err) {
      if (err instanceof ApiError && err.status === 409) { setDuplicateId(err.body?.existingResourceId ?? null); }
      else if (err instanceof ApiError && err.status === 400) { const f = fieldErrorsOf(err); setErrors(f); if (!Object.keys(f).length) setFormError(err.message); }
      else setFormError(errorMessage(err, 'Could not save this resource.'));
    } finally { setBusy(false); }
  };

  const onFile = (f: File | undefined) => {
    setFileError(null); if (!f) return;
    if (!IMG_TYPES.includes(f.type)) { setFileError('Choose a PNG, JPEG or WebP image.'); return; }
    if (f.size > MAX_BYTES) { setFileError('That image is larger than 10 MB.'); return; }
    setFile(f); setPreview(URL.createObjectURL(f));
  };

  const hint = tab === 'link' && isHttpUrl(url.trim()) ? guessTypeFromUrl(url.trim()) : null;

  return (
    <Modal open={open} onClose={busy ? () => {} : onClose} title="Add a resource" eyebrow="Save to your vault" wide>
      <SegmentedControl<Tab> label="Resource kind" value={tab} onChange={(t) => { setTab(t); setErrors({}); setFormError(null); setDuplicateId(undefined); }}
        options={[{ value: 'link', label: <><Link2 className="h-4 w-4" />Link</> }, { value: 'note', label: <><StickyNote className="h-4 w-4" />Note</> }, { value: 'screenshot', label: <><ImageUp className="h-4 w-4" />Screenshot</> }]} />
      <div className="mt-5 space-y-4">
        {tab === 'link' && (<>
          <FieldLabel label="URL" htmlFor="ar-url" error={errors.url} hint={hint ? `Looks like a ${TYPE_LABEL[hint]} link. The server confirms the type.` : 'Website, article, YouTube video or GitHub repository.'}>
            <input id="ar-url" className="field" inputMode="url" autoComplete="off" placeholder="https://" value={url} onChange={(e) => setUrl(e.target.value)} onKeyDown={(e) => e.key === 'Enter' && submit()} aria-invalid={!!errors.url} />
          </FieldLabel>
          <FieldLabel label="Title (optional)" htmlFor="ar-title" error={errors.title} hint="Leave blank to use the page title.">
            <input id="ar-title" className="field" maxLength={500} value={title} onChange={(e) => setTitle(e.target.value)} />
          </FieldLabel>
        </>)}
        {tab === 'note' && (<>
          <FieldLabel label="Title" htmlFor="ar-ntitle" error={errors.title}><input id="ar-ntitle" className="field" maxLength={500} value={title} onChange={(e) => setTitle(e.target.value)} /></FieldLabel>
          <FieldLabel label="Note" htmlFor="ar-content" error={errors.content} hint={`${content.length.toLocaleString()} / 100,000`}>
            <textarea id="ar-content" className="field min-h-[9rem] resize-y" value={content} onChange={(e) => setContent(e.target.value)} />
          </FieldLabel>
        </>)}
        {tab === 'screenshot' && (<>
          <InlineAlert kind="warn"><strong>Screenshot upload isn’t available yet.</strong> The V1 API contract defines no upload endpoint and no screenshot resource type, so nothing can be saved from this tab. You can preview and validate a file below.</InlineAlert>
          <input ref={fileRef} type="file" accept={IMG_TYPES.join(',')} className="sr-only" onChange={(e) => onFile(e.target.files?.[0])} aria-label="Choose screenshot" />
          <button type="button" onClick={() => fileRef.current?.click()} className="flex w-full flex-col items-center gap-2 rounded-2xl border-2 border-dashed border-line px-4 py-8 text-sm text-muted transition hover:border-accent hover:text-ink">
            {preview ? <img src={preview} alt="Selected screenshot preview" className="max-h-40 rounded-xl" /> : <ImageUp className="h-7 w-7" />}
            <span>{file ? `${file.name} (${(file.size / 1024).toFixed(0)} KB)` : 'Choose a PNG, JPEG or WebP (max 10 MB)'}</span>
          </button>
          {fileError && <p className="text-xs text-danger" role="alert">{fileError}</p>}
        </>)}

        {tab !== 'screenshot' && cols.length > 0 && (
          <fieldset>
            <legend className="mb-1.5 text-sm font-medium">Add to collections (optional)</legend>
            <div className="flex flex-wrap gap-2">
              {cols.map((c) => { const on = picked.includes(c.id); return (
                <button key={c.id} type="button" aria-pressed={on} onClick={() => setPicked((p) => (on ? p.filter((x) => x !== c.id) : [...p, c.id]))}
                  className={cn('rounded-full px-3.5 py-1.5 text-xs font-semibold transition', on ? 'bg-accent text-accent-ink' : 'bg-sunken text-muted hover:text-ink')}>{c.name}</button>); })}
            </div>
          </fieldset>)}

        {duplicateId !== undefined && (
          <InlineAlert kind="warn">You’ve already saved this URL. {duplicateId ? <Link to={`/app/resources/${duplicateId}`} onClick={onClose} className="font-semibold text-accent underline">View the existing resource</Link> : 'Search your vault to find it.'}</InlineAlert>)}
        {formError && <InlineAlert>{formError}</InlineAlert>}
      </div>
      <div className="mt-6 flex justify-end gap-3">
        <Button variant="secondary" onClick={onClose} disabled={busy}>Cancel</Button>
        {tab === 'screenshot' ? <Button disabled>Upload unavailable</Button> : <Button onClick={submit} loading={busy}>{tab === 'note' ? 'Save note' : 'Save link'}</Button>}
      </div>
    </Modal>
  );
}
