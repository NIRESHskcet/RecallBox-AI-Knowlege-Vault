/** Summary text is documented as bullets separated by newlines (the REST example shows a literal "\\n"). */
export function summaryBullets(text: string | undefined | null): string[] {
  if (!text) return [];
  return text.replace(/\\n/g, '\n').split('\n').map((l) => l.replace(/^\s*[-•*]\s*/, '').trim()).filter(Boolean);
}
export function previewText(r: { description?: string | null; summary?: { text: string } | null }): string {
  return r.description?.trim() || summaryBullets(r.summary?.text)[0] || '';
}
