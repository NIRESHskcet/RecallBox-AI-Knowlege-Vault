import type { Page } from '@/types/api';

/** OpenAPI leaves several list responses untyped; accept either a bare array or the standard pagination envelope. */
export function toPage<T>(data: unknown, fallbackPage = 0, fallbackSize = 20): Page<T> {
  if (Array.isArray(data)) {
    return { items: data as T[], page: 0, size: data.length, totalItems: data.length, totalPages: data.length ? 1 : 0, hasNext: false };
  }
  const d = (data ?? {}) as Partial<Page<T>>;
  const items = d.items ?? [];
  return {
    items, page: d.page ?? fallbackPage, size: d.size ?? fallbackSize,
    totalItems: d.totalItems ?? items.length, totalPages: d.totalPages ?? (items.length ? 1 : 0), hasNext: d.hasNext ?? false,
  };
}
export function toList<T>(data: unknown): T[] {
  return Array.isArray(data) ? (data as T[]) : toPage<T>(data).items;
}
