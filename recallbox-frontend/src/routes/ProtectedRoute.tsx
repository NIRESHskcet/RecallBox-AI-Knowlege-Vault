import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { useAuth } from '@/contexts/AuthContext';
import { Spinner } from '@/components/common/ui';

export function FullScreenLoader({ label = 'Loading…' }: { label?: string }) {
  return <div className="grid min-h-screen place-items-center"><div className="flex flex-col items-center gap-3 text-sm text-muted"><Spinner className="h-7 w-7" />{label}</div></div>;
}

export function ProtectedRoute() {
  const { status } = useAuth(); const loc = useLocation();
  if (status === 'loading') return <FullScreenLoader label="Restoring your session…" />;
  if (status === 'unauthenticated') return <Navigate to="/login" replace state={{ from: loc.pathname + loc.search }} />;
  return <Outlet />;
}

/** Keeps signed-in users out of /login and /register. */
export function PublicOnlyRoute() {
  const { status } = useAuth();
  if (status === 'loading') return <FullScreenLoader />;
  if (status === 'authenticated') return <Navigate to="/app" replace />;
  return <Outlet />;
}
