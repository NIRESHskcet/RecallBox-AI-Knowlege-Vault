import { createContext, useCallback, useContext, useMemo, useState, type ReactNode } from 'react';
import { AlertTriangle, CheckCircle2, Info, X } from 'lucide-react';

type Kind = 'success' | 'error' | 'info';
interface Toast { id: number; kind: Kind; message: string }
interface Ctx { push: (kind: Kind, message: string) => void }
const ToastCtx = createContext<Ctx | null>(null);
let n = 0;

export function ToastProvider({ children }: { children: ReactNode }) {
  const [items, setItems] = useState<Toast[]>([]);
  const dismiss = useCallback((id: number) => setItems((l) => l.filter((t) => t.id !== id)), []);
  const push = useCallback((kind: Kind, message: string) => {
    const id = ++n; setItems((l) => [...l.slice(-3), { id, kind, message }]);
    setTimeout(() => dismiss(id), kind === 'error' ? 7000 : 4000);
  }, [dismiss]);
  const value = useMemo(() => ({ push }), [push]);
  const Icon = { success: CheckCircle2, error: AlertTriangle, info: Info };
  const tone = { success: 'text-ok', error: 'text-danger', info: 'text-accent' };
  return (
    <ToastCtx.Provider value={value}>
      {children}
      <div className="pointer-events-none fixed inset-x-0 bottom-4 z-[60] flex flex-col items-center gap-2 px-4" aria-live="polite">
        {items.map((t) => { const I = Icon[t.kind]; return (
          <div key={t.id} role="status" className="pointer-events-auto flex w-full max-w-md animate-rise items-start gap-3 rounded-2xl border border-line bg-surface px-4 py-3 text-sm shadow-pop">
            <I className={`mt-0.5 h-4 w-4 shrink-0 ${tone[t.kind]}`} />
            <p className="min-w-0 flex-1 break-words">{t.message}</p>
            <button onClick={() => dismiss(t.id)} aria-label="Dismiss" className="text-muted hover:text-ink"><X className="h-4 w-4" /></button>
          </div>); })}
      </div>
    </ToastCtx.Provider>
  );
}
export function useToast() { const c = useContext(ToastCtx); if (!c) throw new Error('useToast outside ToastProvider'); return c; }
