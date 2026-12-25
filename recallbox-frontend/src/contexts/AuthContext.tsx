import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import { authService, ApiError } from '@/services';
import { setUnauthorizedHandler, tokenStore } from '@/services/client';
import type { User } from '@/types/api';

export type AuthProblem = 'session-expired' | 'cancelled' | 'network' | 'denied' | 'invalid' | null;
type Status = 'loading' | 'authenticated' | 'unauthenticated';
interface Ctx {
  status: Status; user: User | null; problem: AuthProblem;
  signIn: () => Promise<void>; completeSignIn: () => Promise<boolean>; signOut: () => Promise<void>; clearProblem: () => void;
  setUser: (u: User) => void;
}
const AuthCtx = createContext<Ctx | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [status, setStatus] = useState<Status>('loading');
  const [user, setUser] = useState<User | null>(null);
  const [problem, setProblem] = useState<AuthProblem>(null);
  const authed = useRef(false);

  const apply = useCallback((u: User | null) => { authed.current = !!u; setUser(u); setStatus(u ? 'authenticated' : 'unauthenticated'); }, []);

  useEffect(() => {
    let alive = true;
    authService.restoreSession()
      .then((u) => { if (alive) apply(u); })
      .catch((e) => { if (!alive) return; if (e instanceof ApiError && e.isNetwork) setProblem('network'); apply(null); });
    return () => { alive = false; };
  }, [apply]);

  // Any API call that still gets 401 after a refresh attempt means the session is gone.
  useEffect(() => {
    setUnauthorizedHandler(() => { if (authed.current) { tokenStore.set(null); setProblem('session-expired'); apply(null); } });
    return () => setUnauthorizedHandler(null);
  }, [apply]);

  const completeSignIn = useCallback(async () => {
    try { const u = await authService.restoreSession(); apply(u); if (!u) setProblem('invalid'); return !!u; }
    catch (e) { setProblem(e instanceof ApiError && e.isNetwork ? 'network' : 'invalid'); apply(null); return false; }
  }, [apply]);

  const signIn = useCallback(async () => {
    setProblem(null);
    await authService.beginGoogleLogin(); // real: navigates away. mock: resolves after a simulated handshake
    await completeSignIn();
  }, [completeSignIn]);

  const signOut = useCallback(async () => {
    try { await authService.logout(); } catch { /* session is cleared locally regardless */ }
    tokenStore.set(null); setProblem(null); apply(null);
  }, [apply]);

  const value = useMemo<Ctx>(() => ({ status, user, problem, signIn, completeSignIn, signOut, clearProblem: () => setProblem(null), setUser: (u) => setUser(u) }), [status, user, problem, signIn, completeSignIn, signOut]);
  return <AuthCtx.Provider value={value}>{children}</AuthCtx.Provider>;
}
export function useAuth() { const c = useContext(AuthCtx); if (!c) throw new Error('useAuth outside AuthProvider'); return c; }
