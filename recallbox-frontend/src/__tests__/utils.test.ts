import { describe, expect, it } from 'vitest';
import { toList, toPage } from '@/services/normalize';
import { summaryBullets } from '@/utils/summary';
import { guessTypeFromUrl, isHttpUrl } from '@/utils/format';

describe('normalize', () => {
  it('wraps a bare array into the pagination envelope', () => {
    const p = toPage<number>([1, 2]);
    expect(p).toMatchObject({ items: [1, 2], totalItems: 2, totalPages: 1, hasNext: false });
  });
  it('passes a real envelope through', () => {
    expect(toPage({ items: [1], page: 2, size: 1, totalItems: 9, totalPages: 9, hasNext: true }).totalItems).toBe(9);
  });
  it('toList accepts both shapes', () => { expect(toList([1])).toEqual([1]); expect(toList({ items: [2] })).toEqual([2]); });
});
describe('summaryBullets', () => {
  it('splits real and literal-escaped newlines and strips markers', () => {
    expect(summaryBullets('- a\n- b')).toEqual(['a', 'b']);
    expect(summaryBullets('- a\\n- b')).toEqual(['a', 'b']);
    expect(summaryBullets(null)).toEqual([]);
  });
});
describe('url helpers', () => {
  it('detects types', () => {
    expect(guessTypeFromUrl('https://github.com/a/b')).toBe('GITHUB');
    expect(guessTypeFromUrl('https://youtu.be/x')).toBe('YOUTUBE');
    expect(guessTypeFromUrl('https://example.com')).toBe('WEBSITE');
  });
  it('validates http(s) only', () => { expect(isHttpUrl('ftp://x.com')).toBe(false); expect(isHttpUrl('https://x.com')).toBe(true); });
});
