import { useEffect, useRef } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import { useAuth } from '@/contexts/AuthContext';
import { FullScreenLoader } from '@/routes/ProtectedRoute';
import { getStartPath } from '@/utils/preferences';

/**
 * Landing route after the backend's Google OAuth callback redirects to the frontend (rest-api-contracts §2).
 * The contract does not name this path; /auth/callback is our assumption (handoff §17). No tokens are read from the URL:
 * the session is established from the secure refresh cookie via POST /auth/refresh then GET /users/me.
 */
export function AuthCallbackPage() {
  const { completeSignIn, status } = useAuth(); const nav = useNavigate(); const ran = useRef(false);
  useEffect(() => { if (ran.current) return; ran.current = true; completeSignIn().then((ok) => nav(ok ? getStartPath() : '/login', { replace: true })); }, [completeSignIn, nav]);
  if (status === 'authenticated') return <Navigate to={getStartPath()} replace />;
  return <FullScreenLoader label="Finishing sign-in…" />;
}
