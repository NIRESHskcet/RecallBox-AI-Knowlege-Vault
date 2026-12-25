import type { ProcessingStatus, ResourceType } from '@/types/api';

export function timeAgo(iso: string): string {
  const diff = Date.now() - new Date(iso).getTime();
  const m = Math.round(diff / 60000);
  if (m < 1) return 'just now';
  if (m < 60) return `${m}m ago`;
  const h = Math.round(m / 60);
  if (h < 24) return `${h}h ago`;
  const d = Math.round(h / 24);
  if (d < 30) return `${d}d ago`;
  return new Date(iso).toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' });
}

export function formatDate(iso: string): string {
  return new Date(iso).toLocaleDateString(undefined, { year: 'numeric', month: 'long', day: 'numeric' });
}

export function hostOf(url: string | null | undefined): string {
  if (!url) return '';
  try { return new URL(url).hostname.replace(/^www\./, ''); } catch { return url; }
}

export const isInFlight = (s: ProcessingStatus) => s === 'QUEUED' || s === 'PROCESSING';

export const TYPE_LABEL: Record<ResourceType, string> = {
  ARTICLE: 'Article', WEBSITE: 'Website', GITHUB: 'GitHub', YOUTUBE: 'YouTube', NOTE: 'Note',
};

export const STATUS_LABEL: Record<ProcessingStatus, string> = {
  QUEUED: 'Queued', PROCESSING: 'Processing', READY: 'Ready', PARTIAL: 'Partially processed', FAILED: 'Failed',
};

/** Client-side hint only. The backend is authoritative for resourceType (rest-api-contracts §3 rules). */
export function guessTypeFromUrl(url: string): ResourceType | null {
  try {
    const h = new URL(url).hostname.replace(/^www\./, '').toLowerCase();
    if (h === 'github.com') return 'GITHUB';
    if (h === 'youtube.com' || h === 'm.youtube.com' || h === 'youtu.be') return 'YOUTUBE';
    return 'WEBSITE';
  } catch { return null; }
}

export function isHttpUrl(v: string): boolean {
  try { const u = new URL(v); return u.protocol === 'http:' || u.protocol === 'https:'; } catch { return false; }
}

export function cn(...parts: Array<string | false | null | undefined>): string {
  return parts.filter(Boolean).join(' ');
}
