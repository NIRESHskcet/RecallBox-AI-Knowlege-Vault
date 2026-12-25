import { ApiError } from '@/services/client';

export function errorMessage(e: unknown, fallback = 'Something went wrong. Please try again.'): string {
  if (e instanceof ApiError) {
    if (e.isNetwork) return e.message;
    if (e.status === 429) return 'Too many requests. Please wait a moment and try again.';
    if (e.status >= 500) return 'The server had a problem. Please try again shortly.';
    return e.message || fallback;
  }
  return fallback;
}
export function fieldErrorsOf(e: unknown): Record<string, string> {
  const out: Record<string, string> = {};
  if (e instanceof ApiError) for (const f of e.fieldErrors) out[f.field] = f.message;
  return out;
}
