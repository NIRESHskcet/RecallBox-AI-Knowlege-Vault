import { env } from '@/config/env';
import type { ApiErrorBody, FieldError } from '@/types/api';

/** Normalised error thrown for every failed request (HTTP error body shape: rest-api-contracts §1). */
export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly fieldErrors: FieldError[];
  readonly traceId?: string;
  readonly body?: Partial<ApiErrorBody>;

  constructor(status: number, code: string, message: string, body?: Partial<ApiErrorBody>) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.fieldErrors = body?.fieldErrors ?? [];
    this.traceId = body?.traceId;
    this.body = body;
  }
  get isNetwork() { return this.status === 0; }
}

/**
 * Access token is kept in memory only (never localStorage). OpenAPI/REST docs do not say how the access
 * token reaches the browser (see handoff §17): we accept an optional `accessToken` in the /auth/refresh JSON body.
 * If the backend instead uses HttpOnly cookies only, no token is stored and `credentials: 'include'` carries the session.
 */
let accessToken: string | null = null;
export const tokenStore = {
  get: () => accessToken,
  set: (t: string | null) => { accessToken = t; },
};

let unauthorizedHandler: (() => void) | null = null;
export function setUnauthorizedHandler(fn: (() => void) | null) { unauthorizedHandler = fn; }

type Query = Record<string, string | number | boolean | undefined | null>;
export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  body?: unknown;
  query?: Query;
  /** false for public endpoints (auth/refresh). */
  auth?: boolean;
  signal?: AbortSignal;
}

export function buildUrl(path: string, query?: Query): string {
  const url = new URL(env.apiBaseUrl + path, window.location.origin);
  if (query) for (const [k, v] of Object.entries(query)) if (v !== undefined && v !== null && v !== '') url.searchParams.set(k, String(v));
  return url.toString();
}

let refreshInFlight: Promise<boolean> | null = null;
/** POST /auth/refresh using the secure refresh cookie. Single-flight. */
export function refreshSession(): Promise<boolean> {
  if (!refreshInFlight) {
    refreshInFlight = (async () => {
      try {
        const res = await fetch(buildUrl('/auth/refresh'), { method: 'POST', credentials: 'include', headers: { Accept: 'application/json' } });
        if (!res.ok) { tokenStore.set(null); return false; }
        const text = await res.text();
        if (text) { try { const j = JSON.parse(text) as { accessToken?: string }; if (j.accessToken) tokenStore.set(j.accessToken); } catch { /* body not JSON: cookie-only session */ } }
        return true;
      } catch { return false; }
      finally { setTimeout(() => { refreshInFlight = null; }, 0); }
    })();
  }
  return refreshInFlight;
}

async function toApiError(res: Response): Promise<ApiError> {
  let body: Partial<ApiErrorBody> | undefined;
  try { body = (await res.json()) as Partial<ApiErrorBody>; } catch { /* non-JSON error */ }
  return new ApiError(res.status, body?.code ?? `HTTP_${res.status}`, body?.message ?? res.statusText ?? 'Request failed', body);
}

export async function request<T>(path: string, opts: RequestOptions = {}, retried = false): Promise<T> {
  const { method = 'GET', body, query, auth = true, signal } = opts;
  const headers: Record<string, string> = { Accept: 'application/json' };
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  const token = tokenStore.get();
  if (auth && token) headers.Authorization = `Bearer ${token}`;

  let res: Response;
  try {
    res = await fetch(buildUrl(path, query), { method, headers, credentials: 'include', signal, body: body !== undefined ? JSON.stringify(body) : undefined });
  } catch (e) {
    if (e instanceof DOMException && e.name === 'AbortError') throw e;
    throw new ApiError(0, 'NETWORK_ERROR', 'Cannot reach the RecallBox server. Check your connection and try again.');
  }

  if (res.status === 401 && auth && !retried) {
    if (await refreshSession()) return request<T>(path, opts, true);
    unauthorizedHandler?.();
    throw await toApiError(res);
  }
  if (!res.ok) throw await toApiError(res);
  if (res.status === 204) return undefined as T;
  const text = await res.text();
  return (text ? JSON.parse(text) : undefined) as T;
}
