import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { ArrowRight, Brain, Clock3, Lock, ShieldCheck, Sparkles, Star, WifiOff, XCircle, Ban, KeyRound, Search } from 'lucide-react';
import { Logo, GoogleG } from '@/components/common/Logo';
import { Button } from '@/components/common/ui';
import { useAuth, type AuthProblem } from '@/contexts/AuthContext';
import { isMockApi } from '@/services';
import { getStartPath } from '@/utils/preferences';

type View = 'ready' | 'connecting' | Exclude<AuthProblem, null>;
const COPY: Record<Exclude<View, 'ready' | 'connecting'>, { title: string; body: string; code: string; icon: typeof Lock; cta: string }> = {
  'session-expired': { title: 'Your session has expired.', body: 'For your security, RecallBox needs you to sign in again to continue accessing your vault.', code: 'AUTH_SESSION_EXPIRED', icon: Clock3, cta: 'Continue with Google' },
  cancelled: { title: 'Sign-in was cancelled.', body: 'No changes were made. You can try again whenever you’re ready.', code: 'AUTH_CANCELLED', icon: XCircle, cta: 'Try again' },
  network: { title: 'We couldn’t reach RecallBox.', body: 'Check your connection (and that the server is running), then try again.', code: 'AUTH_NETWORK_ERROR', icon: WifiOff, cta: 'Try again' },
  invalid: { title: 'We couldn’t verify your sign-in.', body: 'The sign-in response was not valid or has expired. Please start again.', code: 'AUTH_TOKEN_INVALID', icon: KeyRound, cta: 'Start again' },
  denied: { title: 'Access was denied.', body: 'Google did not grant RecallBox permission to sign you in. Try again, or use a different Google account.', code: 'AUTH_ACCESS_DENIED', icon: Ban, cta: 'Try again' },
};
const STAGES = ['Contacting Google', 'Establishing your session', 'Loading your vault'];

export function AuthPage({ mode = 'login' }: { mode?: 'login' | 'register' }) {
  const { signIn, problem, clearProblem } = useAuth(); const nav = useNavigate(); const loc = useLocation();
  const [params] = useSearchParams();
  const [connecting, setConnecting] = useState(false); const [stage, setStage] = useState(0);
  // The backend may redirect back with ?error=... (exact param is not specified in the contracts; see handoff §17).
  const queryProblem = ({ access_denied: 'denied', cancelled: 'cancelled', invalid: 'invalid' } as Record<string, AuthProblem>)[params.get('error') ?? ''] ?? null;
  const shown: AuthProblem = problem ?? queryProblem;
  const view: View = connecting ? 'connecting' : shown ?? 'ready';
  const from = (loc.state as { from?: string } | null)?.from;

  useEffect(() => { if (!connecting) return; const t = setInterval(() => setStage((s) => Math.min(s + 1, STAGES.length - 1)), 600); return () => clearInterval(t); }, [connecting]);

  const start = async () => {
    clearProblem(); setStage(0); setConnecting(true);
    try { await signIn(); nav(from ?? getStartPath(), { replace: true }); }
    catch { /* AuthContext exposes the failure through `problem` */ }
    finally { setConnecting(false); }
  };
  const cancel = () => { setConnecting(false); clearProblem(); };

  const c = view !== 'ready' && view !== 'connecting' ? COPY[view] : null;
  const Icon = c?.icon ?? Star;

  return (
    <div className="relative flex min-h-screen flex-col overflow-hidden bg-bg">
      <div className="pointer-events-none absolute inset-x-0 top-0 h-[28rem] bg-gradient-to-b from-accent/10 to-transparent" aria-hidden />
      <header className="relative flex items-center justify-between px-5 py-5 sm:px-12"><Logo /><span className="hidden items-center gap-2 rounded-full bg-surface/70 px-3 py-1 text-xs font-medium text-muted sm:inline-flex"><span className="h-2 w-2 rounded-full bg-accent" />{isMockApi ? 'Mock sign-in (no backend)' : 'Google OAuth 2.0'}</span></header>

      <main className="relative flex flex-1 items-center justify-center px-4 py-8">
        <section className="card w-full max-w-[34rem] animate-rise overflow-hidden p-7 text-center sm:p-10" aria-live="polite">
          {view === 'session-expired' && <div className="absolute inset-x-0 top-0 h-1 bg-gradient-to-r from-accent to-accent/40" />}
          <div className={`mx-auto mb-5 grid h-16 w-16 place-items-center rounded-2xl ${c ? 'bg-accent-soft text-accent' : 'bg-accent text-accent-ink shadow-[0_14px_30px_-12px_rgb(var(--accent)/0.9)]'}`}>
            {view === 'connecting' ? <GoogleG className="h-8 w-8" /> : <Icon className="h-7 w-7" fill={c ? 'none' : 'currentColor'} />}
          </div>

          {view === 'ready' && (<>
            <p className="mx-auto mb-4 inline-flex items-center gap-1.5 rounded-full bg-sunken px-3.5 py-1.5 text-xs font-medium text-muted"><Sparkles className="h-3.5 w-3.5 text-accent" />Your knowledge, one conversation away</p>
            <h1 className="text-3xl font-extrabold sm:text-4xl">{mode === 'register' ? 'Create your RecallBox account' : 'Welcome to RecallBox'}</h1>
            <p className="mx-auto mt-3 max-w-sm text-muted">{mode === 'register' ? 'RecallBox accounts are created with Google. Your account is set up automatically the first time you sign in.' : 'Your personal space to save, organize, and rediscover everything you learn.'}</p>
          </>)}
          {view === 'connecting' && (<>
            <h1 className="text-3xl font-extrabold">Connecting to Google…</h1>
            <p className="mx-auto mt-3 max-w-sm text-muted">Verifying your sign-in and establishing your session.</p>
            <div className="mx-auto mt-6 flex items-center justify-between rounded-2xl bg-sunken px-4 py-3 text-sm"><span className="flex items-center gap-2"><span className="h-2 w-2 animate-pulse rounded-full bg-accent" />{STAGES[stage]}</span><span className="font-medium text-accent">Stage {stage + 1}/{STAGES.length}</span></div>
          </>)}
          {c && (<>
            <p className="mb-3"><span className="rounded-full bg-sunken px-3 py-1 font-mono text-[11px] text-muted">{c.code}</span></p>
            <h1 className="text-3xl font-extrabold sm:text-4xl">{c.title}</h1>
            <p className="mx-auto mt-3 max-w-sm text-muted">{c.body}</p>
          </>)}

          <div className="mx-auto mt-7 max-w-sm">
            <Button size="lg" className="w-full" variant={view === 'ready' ? 'secondary' : 'primary'} onClick={start} disabled={connecting} loading={connecting}>
              {!connecting && <GoogleG className="h-5 w-5" />}{connecting ? 'Connecting…' : c?.cta ?? 'Continue with Google'}{c && <ArrowRight className="h-4 w-4" />}
            </Button>
            {view === 'connecting' && <p className="mt-2 text-xs text-muted">Interaction paused while connecting</p>}
            {view === 'connecting' && !isMockApi && <button onClick={cancel} className="mt-5 text-sm font-medium text-muted hover:text-ink">Cancel and return to sign in</button>}
            {view === 'connecting' && isMockApi && <button onClick={cancel} className="mt-5 text-sm font-medium text-muted hover:text-ink">Cancel</button>}
          </div>

          <p className="mt-6 flex items-center justify-center gap-2 text-sm text-muted"><ShieldCheck className="h-4 w-4 text-accent" />Sign-in is handled by Google. RecallBox never sees your password.</p>

          {view === 'ready' && (
            <ul className="mt-7 grid grid-cols-1 gap-3 rounded-2xl bg-sunken/70 p-4 text-left sm:grid-cols-3 sm:text-center">
              {[{ i: Brain, t: 'AI summaries', s: 'Instant synthesis' }, { i: Lock, t: 'Private to you', s: 'Per-account isolation' }, { i: Search, t: 'Search by meaning', s: 'Semantic recall' }].map(({ i: I, t, s }) => (
                <li key={t} className="flex items-center gap-3 sm:flex-col sm:gap-1"><I className="h-5 w-5 text-accent" /><span><span className="block text-sm font-semibold">{t}</span><span className="block text-xs text-muted">{s}</span></span></li>))}
            </ul>)}
          <p className="mt-6 text-sm text-muted">{mode === 'register' ? <>Already have an account? <Link to="/login" className="font-semibold text-accent">Sign in</Link></> : <>New here? <Link to="/register" className="font-semibold text-accent">Create an account</Link></>} · <Link to="/" className="font-semibold text-accent">Back to home</Link></p>
        </section>
      </main>
      <footer className="relative flex flex-col gap-2 px-5 py-5 text-xs text-muted sm:flex-row sm:justify-between sm:px-12"><span>© {new Date().getFullYear()} RecallBox. Your personal knowledge vault.</span></footer>
    </div>
  );
}
