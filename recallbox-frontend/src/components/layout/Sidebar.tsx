import { NavLink } from 'react-router-dom';
import { FolderOpen, Home, LogOut, Settings, Star, User, X } from 'lucide-react';
import { Logo } from '@/components/common/Logo';
import { cn } from '@/utils/format';

const top = [{ to: '/app', label: 'Home', icon: Home, end: true }, { to: '/app/collections', label: 'Collections', icon: FolderOpen }, { to: '/app/favorites', label: 'Favorites', icon: Star }];

function Item({ to, label, icon: I, end, onNavigate }: { to: string; label: string; icon: typeof Home; end?: boolean; onNavigate?: () => void }) {
  return (
    <NavLink to={to} end={end} onClick={onNavigate} className={({ isActive }) => cn('flex items-center gap-3 rounded-full px-4 py-2.5 text-[15px] font-medium transition', isActive ? 'bg-accent text-accent-ink shadow-[0_10px_24px_-12px_rgb(var(--accent)/0.9)]' : 'text-muted hover:bg-line/50 hover:text-ink')}>
      <I className="h-5 w-5" aria-hidden />{label}
    </NavLink>
  );
}

export function Sidebar({ onLogout, onNavigate, onClose }: { onLogout: () => void; onNavigate?: () => void; onClose?: () => void }) {
  return (
    <nav aria-label="Primary" className="flex h-full flex-col bg-sunken/60 px-4 pb-5 pt-6">
      <div className="mb-8 flex items-center justify-between px-2">
        <Logo to="/app" />
        {onClose && <button onClick={onClose} aria-label="Close menu" className="rounded-full p-1.5 text-muted hover:bg-line/50"><X className="h-5 w-5" /></button>}
      </div>
      <div className="space-y-1">{top.map((t) => <Item key={t.to} {...t} onNavigate={onNavigate} />)}</div>
      <div className="mt-auto space-y-1 border-t border-line pt-4">
        <Item to="/app/profile" label="Profile" icon={User} onNavigate={onNavigate} />
        <button onClick={onLogout} className="flex w-full items-center gap-3 rounded-full px-4 py-2.5 text-left text-[15px] font-medium text-muted transition hover:bg-line/50 hover:text-ink"><LogOut className="h-5 w-5" aria-hidden />Logout</button>
        <Item to="/app/settings" label="Settings" icon={Settings} onNavigate={onNavigate} />
      </div>
    </nav>
  );
}
