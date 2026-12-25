/** Local-only UI preferences (never sent to the backend; no settings endpoint exists in V1). */
export type StartPage = 'home' | 'collections' | 'assistant';
const KEY = 'recallbox.startPage';
const PATH: Record<StartPage, string> = { home: '/app', collections: '/app/collections', assistant: '/app/assistant' };
export function getStartPage(): StartPage { try { const v = localStorage.getItem(KEY); return v === 'collections' || v === 'assistant' ? v : 'home'; } catch { return 'home'; } }
export function setStartPage(v: StartPage) { try { localStorage.setItem(KEY, v); } catch { /* ignore */ } }
export const getStartPath = () => PATH[getStartPage()];
