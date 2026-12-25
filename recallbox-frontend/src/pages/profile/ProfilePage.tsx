import { useState } from 'react';
import { Link } from 'react-router-dom';
import { BadgeCheck, CalendarDays, IdCard, KeyRound, LogOut, ShieldCheck, Power } from 'lucide-react';
import { useAuth } from '@/contexts/AuthContext';
import { GoogleG } from '@/components/common/Logo';
import { Button } from '@/components/common/ui';
import { LogoutDialog } from '@/components/layout/LogoutDialog';
import { formatDate } from '@/utils/format';

function Cell({ label, children, badge }: { label: string; children: React.ReactNode; badge?: string }) {
  return <div className="min-w-0 rounded-2xl bg-sunken/70 p-4"><div className="flex items-center justify-between"><p className="text-sm text-muted">{label}</p>{badge && <span className="rounded-full bg-accent-soft px-2.5 py-0.5 text-xs font-semibold text-accent">{badge}</span>}</div><div className="mt-1.5 break-words text-base font-semibold">{children}</div></div>;
}

export function ProfilePage() {
  const { user } = useAuth(); const [logout, setLogout] = useState(false);
  if (!user) return null;
  const initials = (user.displayName || user.email).split(/\s+/).map((p) => p[0]).slice(0, 2).join('').toUpperCase();
  return (
    <div className="mx-auto max-w-5xl">
      <section className="card flex flex-col items-center gap-6 p-6 text-center sm:flex-row sm:p-8 sm:text-left">
        <div className="grid h-28 w-28 shrink-0 place-items-center overflow-hidden rounded-full border-4 border-accent bg-surface text-4xl font-extrabold text-accent">
          {user.avatarUrl ? <img src={user.avatarUrl} alt="" referrerPolicy="no-referrer" className="h-full w-full object-cover" /> : initials}
        </div>
        <div className="min-w-0">
          <h1 className="break-words text-3xl font-extrabold">{user.displayName || 'RecallBox user'}</h1>
          <p className="mt-1 break-all text-muted">{user.email}</p>
          <p className="mt-3 inline-flex items-center gap-2 rounded-full bg-sunken px-3.5 py-1.5 text-sm font-medium"><GoogleG className="h-4 w-4" />Signed in with Google<BadgeCheck className="h-4 w-4 text-accent" /></p>
        </div>
      </section>

      <div className="mt-6 grid gap-6 lg:grid-cols-[minmax(0,1fr)_20rem]">
        <section className="card p-6 sm:p-7" aria-labelledby="acc-h">
          <div className="mb-4 flex items-center justify-between"><h2 id="acc-h" className="flex items-center gap-2 text-lg font-bold"><IdCard className="h-5 w-5 text-accent" />Account information</h2><span className="eyebrow">Read only</span></div>
          <div className="grid gap-3 sm:grid-cols-2">
            <Cell label="Full name">{user.displayName || '—'}</Cell>
            <Cell label="Email address" badge="Primary">{user.email}</Cell>
            <Cell label="Joined"><span className="inline-flex items-center gap-2"><CalendarDays className="h-4 w-4 text-muted" />{formatDate(user.createdAt)}</span></Cell>
            <Cell label="Authentication provider"><span className="inline-flex items-center gap-2"><KeyRound className="h-4 w-4 text-muted" />Google OAuth 2.0</span></Cell>
          </div>
          <p className="mt-4 text-xs text-muted">Your name, email and photo come from your Google account. The V1 API has no profile-update endpoint, so they can’t be edited here.</p>
        </section>

        <div className="space-y-6">
          <section className="card p-6" aria-labelledby="data-h"><h2 id="data-h" className="flex items-center gap-2 text-lg font-bold"><ShieldCheck className="h-5 w-5 text-accent" />Your data</h2>
            <p className="mt-3 text-sm leading-relaxed text-muted">Every resource, summary, embedding and assistant message is linked to your account only. You can delete individual resources, or your whole account, at any time.</p>
            <Link to="/app/settings" className="mt-3 inline-block text-sm font-semibold text-accent hover:underline">Manage in Settings</Link></section>
          <section className="card p-6" aria-labelledby="ses-h"><h2 id="ses-h" className="flex items-center gap-2 text-lg font-bold"><Power className="h-5 w-5" />Session</h2>
            <p className="mt-3 text-sm leading-relaxed text-muted">Sign out when using a shared or temporary device. Your saved resources stay in your account.</p>
            <Button variant="dangerSoft" className="mt-4 w-full" onClick={() => setLogout(true)}><LogOut className="h-4 w-4" />Sign out of RecallBox</Button></section>
        </div>
      </div>
      <LogoutDialog open={logout} onClose={() => setLogout(false)} />
    </div>
  );
}
