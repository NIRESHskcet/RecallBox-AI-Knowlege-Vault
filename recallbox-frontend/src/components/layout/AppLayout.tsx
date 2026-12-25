import { useEffect, useState } from 'react';
import { Link, Outlet, useLocation } from 'react-router-dom';
import { FlaskConical, Menu, Sparkles, User } from 'lucide-react';
import { isMockApi } from '@/services';
import { useAuth } from '@/contexts/AuthContext';
import { Logo } from '@/components/common/Logo';
import { Sidebar } from './Sidebar';
import { LogoutDialog } from './LogoutDialog';

export function AppLayout() {
  const { user } = useAuth(); const loc = useLocation();
  const [menu, setMenu] = useState(false); const [logout, setLogout] = useState(false);
  useEffect(() => { setMenu(false); window.scrollTo(0, 0); }, [loc.pathname]);
  const initials = (user?.displayName || user?.email || '?').split(/\s+/).map((p) => p[0]).slice(0, 2).join('').toUpperCase();

  return (
    <div className="min-h-screen">
      <aside className="fixed inset-y-0 left-0 z-30 hidden w-64 lg:block"><Sidebar onLogout={() => setLogout(true)} /></aside>
      {menu && (
        <div className="fixed inset-0 z-40 lg:hidden">
          <div className="absolute inset-0 bg-ink/40 backdrop-blur-sm" onClick={() => setMenu(false)} aria-hidden />
          <aside className="absolute inset-y-0 left-0 w-72 max-w-[85vw] animate-rise bg-bg shadow-pop"><Sidebar onLogout={() => { setMenu(false); setLogout(true); }} onNavigate={() => setMenu(false)} onClose={() => setMenu(false)} /></aside>
        </div>)}
      <div className="lg:pl-64">
        {isMockApi && (
          <div role="note" className="flex items-center justify-center gap-2 bg-warn/15 px-4 py-1.5 text-center text-xs font-medium text-ink">
            <FlaskConical className="h-3.5 w-3.5 shrink-0 text-warn" /><span><strong>Mock API mode.</strong> Data is simulated in your browser, not from a backend.</span>
          </div>)}
        <header className="sticky top-0 z-20 flex items-center gap-3 border-b border-line/50 bg-bg/85 px-4 py-3 backdrop-blur sm:px-8">
          <button onClick={() => setMenu(true)} aria-label="Open menu" className="grid h-10 w-10 place-items-center rounded-full text-ink hover:bg-sunken lg:hidden"><Menu className="h-5 w-5" /></button>
          <div className="lg:hidden"><Logo to="/app" withMark={false} /></div>
          <div className="ml-auto flex items-center gap-2">
            <Link to="/app/assistant" className="inline-flex items-center gap-2 rounded-full bg-accent-soft px-3.5 py-2 text-sm font-semibold text-accent transition hover:brightness-95" aria-label="Ask the AI assistant"><Sparkles className="h-4 w-4" /><span className="hidden sm:inline">Ask AI</span></Link>
            <Link to="/app/profile" aria-label="Your profile" className="grid h-10 w-10 place-items-center rounded-full bg-accent text-sm font-bold text-accent-ink shadow-[0_8px_18px_-8px_rgb(var(--accent)/0.9)]">{user ? initials : <User className="h-4 w-4" />}</Link>
          </div>
        </header>
        <main className="mx-auto w-full max-w-6xl px-4 py-8 sm:px-8 sm:py-10"><Outlet /></main>
      </div>
      <LogoutDialog open={logout} onClose={() => setLogout(false)} />
    </div>
  );
}
