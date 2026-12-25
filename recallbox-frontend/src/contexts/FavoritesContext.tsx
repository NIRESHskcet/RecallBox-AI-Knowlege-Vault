import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { favoriteService } from '@/services';
import { useAuth } from './AuthContext';
import { useToast } from './ToastContext';
import { errorMessage } from '@/utils/errors';

/**
 * The Resource DTO has no `isFavorite` flag (see handoff §17), so favourite state is derived from GET /favorites
 * (first 100 items) and updated optimistically on PUT/DELETE /resources/{id}/favorite.
 */
interface Ctx { ids: Set<string>; count: number | null; isFavorite: (id: string) => boolean; toggle: (id: string) => Promise<void>; reload: () => void }
const FavCtx = createContext<Ctx | null>(null);

export function FavoritesProvider({ children }: { children: ReactNode }) {
  const { status } = useAuth(); const toast = useToast();
  const [ids, setIds] = useState<Set<string>>(new Set());
  const [count, setCount] = useState<number | null>(null);
  const [tick, setTick] = useState(0);

  useEffect(() => {
    if (status !== 'authenticated') { setIds(new Set()); setCount(null); return; }
    let alive = true;
    favoriteService.list({ size: 100 }).then((p) => { if (alive) { setIds(new Set(p.items.map((r) => r.id))); setCount(p.totalItems); } }).catch(() => { /* non-fatal: stars start empty */ });
    return () => { alive = false; };
  }, [status, tick]);

  const toggle = useCallback(async (id: string) => {
    const was = ids.has(id);
    setIds((s) => { const n = new Set(s); if (was) n.delete(id); else n.add(id); return n; });
    setCount((c) => (c === null ? c : c + (was ? -1 : 1)));
    try { await (was ? favoriteService.remove(id) : favoriteService.add(id)); }
    catch (e) {
      setIds((s) => { const n = new Set(s); if (was) n.add(id); else n.delete(id); return n; });
      setCount((c) => (c === null ? c : c + (was ? 1 : -1)));
      toast.push('error', errorMessage(e, 'Could not update favorites.'));
    }
  }, [ids, toast]);

  const value = useMemo<Ctx>(() => ({ ids, count, isFavorite: (id) => ids.has(id), toggle, reload: () => setTick((t) => t + 1) }), [ids, count, toggle]);
  return <FavCtx.Provider value={value}>{children}</FavCtx.Provider>;
}
export function useFavorites() { const c = useContext(FavCtx); if (!c) throw new Error('useFavorites outside FavoritesProvider'); return c; }
