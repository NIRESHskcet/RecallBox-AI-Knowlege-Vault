import { useState } from 'react';
import { Check, Database, Info, Monitor, Moon, Palette, SlidersHorizontal, Sun, Trash2 } from 'lucide-react';
import { useTheme, type ThemePreference } from '@/contexts/ThemeContext';
import { useAuth } from '@/contexts/AuthContext';
import { useToast } from '@/contexts/ToastContext';
import { env } from '@/config/env';
import { isMockApi, userService } from '@/services';
import { Button, InlineAlert, Modal, PageHeader, SegmentedControl } from '@/components/common/ui';
import { getStartPage, setStartPage, type StartPage } from '@/utils/preferences';
import { errorMessage } from '@/utils/errors';
import { cn } from '@/utils/format';

const THEMES: { v: ThemePreference; label: string; sub: string; icon: typeof Sun }[] = [
  { v: 'light', label: 'Light', sub: 'Daylight studio canvas', icon: Sun }, { v: 'dark', label: 'Dark', sub: 'Low-light focus mode', icon: Moon }, { v: 'system', label: 'System adaptive', sub: 'Follows OS preference', icon: Monitor },
];
function Preview({ v }: { v: ThemePreference }) {
  const L = <div className="h-full flex-1 bg-[#eef0f7] p-2"><div className="h-1.5 w-8 rounded bg-[#c9cde0]" /><div className="mt-3 h-4 rounded bg-white shadow-sm" /></div>;
  const D = <div className="h-full flex-1 bg-[#23252f] p-2"><div className="h-1.5 w-8 rounded bg-[#4b4f62]" /><div className="mt-3 h-4 rounded bg-[#2f3140]" /></div>;
  return <div className="flex h-16 w-full overflow-hidden rounded-xl border border-line">{v === 'light' ? L : v === 'dark' ? D : <>{L}{D}</>}</div>;
}

export function SettingsPage() {
  const { theme, resolved, setTheme } = useTheme(); const { signOut } = useAuth(); const toast = useToast();
  const [start, setStart] = useState<StartPage>(getStartPage);
  const [del, setDel] = useState(false); const [confirmText, setConfirmText] = useState(''); const [busy, setBusy] = useState(false); const [err, setErr] = useState<string | null>(null);

  const deleteAccount = async () => {
    setBusy(true); setErr(null);
    try { await userService.requestAccountDeletion(); toast.push('info', 'Deletion request accepted. You have been signed out.'); setDel(false); await signOut(); }
    catch (e) { setErr(errorMessage(e, 'Could not submit the deletion request.')); } finally { setBusy(false); }
  };

  return (
    <div className="mx-auto max-w-3xl">
      <PageHeader eyebrow="Workspace preferences" title="Settings" />
      <section aria-labelledby="ap-h">
        <h2 id="ap-h" className="mb-1 flex items-center gap-2 text-xl font-bold"><Palette className="h-5 w-5 text-accent" />Appearance</h2>
        <p className="mb-4 text-sm text-muted">Choose how RecallBox looks on this device. System adaptive follows your operating system.</p>
        <div role="radiogroup" aria-label="Theme" className="grid gap-3 sm:grid-cols-3">
          {THEMES.map(({ v, label, sub, icon: I }) => { const on = theme === v; return (
            <button key={v} role="radio" aria-checked={on} onClick={() => setTheme(v)} className={cn('card flex flex-col gap-3 p-4 text-left transition', on ? 'border-accent bg-accent-soft ring-2 ring-accent/30' : 'hover:-translate-y-0.5')}>
              <Preview v={v} /><span className="flex items-center gap-2 font-semibold"><I className="h-4 w-4" />{label}{on && <Check className="ml-auto h-4 w-4 text-accent" />}</span><span className="-mt-2 text-xs text-muted">{sub}</span></button>); })}
        </div>
        <p className="mt-3 flex items-center gap-2 rounded-2xl bg-sunken px-4 py-3 text-sm text-muted"><Info className="h-4 w-4 shrink-0 text-accent" />Currently showing the {resolved} theme{theme === 'system' ? ' (matching your OS)' : ''}. Saved on this device only.</p>
      </section>

      <section className="mt-10" aria-labelledby="vp-h">
        <h2 id="vp-h" className="mb-4 flex items-center gap-2 text-xl font-bold"><SlidersHorizontal className="h-5 w-5 text-accent" />Preferences</h2>
        <div className="card flex flex-col gap-4 p-5 sm:flex-row sm:items-center sm:justify-between">
          <div><p className="font-semibold">Start page</p><p className="text-sm text-muted">The page you land on after signing in.</p></div>
          <SegmentedControl<StartPage> label="Start page" value={start} onChange={(v) => { setStart(v); setStartPage(v); }} options={[{ value: 'home', label: 'Home' }, { value: 'collections', label: 'Collections' }, { value: 'assistant', label: 'AI assistant' }]} />
        </div>
      </section>

      <section className="mt-10" aria-labelledby="dv-h">
        <h2 id="dv-h" className="mb-4 flex items-center gap-2 text-xl font-bold"><Database className="h-5 w-5 text-accent" />Connection</h2>
        <div className="card space-y-1.5 p-5 text-sm">
          <p><span className="text-muted">Mode: </span><strong>{isMockApi ? 'Mock API (simulated data)' : 'Real backend'}</strong></p>
          {!isMockApi && <p className="break-all"><span className="text-muted">API base URL: </span><code className="font-mono text-xs">{env.apiBaseUrl}</code></p>}
          <p className="text-xs text-muted">Switch with VITE_USE_MOCK_API in your .env file.</p>
        </div>
      </section>

      <section className="mt-10" aria-labelledby="dz-h">
        <h2 id="dz-h" className="mb-4 flex items-center gap-2 text-xl font-bold text-danger"><Trash2 className="h-5 w-5" />Danger zone</h2>
        <div className="card flex flex-col gap-4 border-danger/30 p-5 sm:flex-row sm:items-center sm:justify-between">
          <div><p className="font-semibold">Delete account</p><p className="text-sm text-muted">Permanently removes your account, saved resources, summaries and search indexes.</p></div>
          <Button variant="dangerSoft" onClick={() => { setConfirmText(''); setErr(null); setDel(true); }}>Delete account</Button>
        </div>
      </section>

      <Modal open={del} onClose={busy ? () => {} : () => setDel(false)} title="Delete your account?">
        <p className="text-sm leading-relaxed text-muted">This submits a deletion request. All of your saved resources, summaries, embeddings and assistant history will be permanently removed. This can’t be undone.</p>
        <label htmlFor="del-confirm" className="mt-4 block text-sm font-medium">Type <strong>DELETE</strong> to confirm</label>
        <input id="del-confirm" className="field mt-1.5" value={confirmText} onChange={(e) => setConfirmText(e.target.value)} autoComplete="off" />
        {err && <div className="mt-3"><InlineAlert>{err}</InlineAlert></div>}
        <div className="mt-6 flex justify-end gap-3"><Button variant="secondary" onClick={() => setDel(false)} disabled={busy}>Cancel</Button><Button variant="danger" onClick={deleteAccount} loading={busy} disabled={confirmText !== 'DELETE'}>Delete my account</Button></div>
      </Modal>
    </div>
  );
}
