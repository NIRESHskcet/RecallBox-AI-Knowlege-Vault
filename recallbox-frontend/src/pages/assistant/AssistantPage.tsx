import { useCallback, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { Bot, MessageSquarePlus, PanelLeft, RefreshCw, Send, Sparkles, User } from 'lucide-react';
import { assistantService, isMockApi } from '@/services';
import { useAsync } from '@/hooks/useAsync';
import { Button, ErrorState, InlineAlert, Skeleton } from '@/components/common/ui';
import { errorMessage } from '@/utils/errors';
import { cn, timeAgo } from '@/utils/format';
import type { AssistantStatus, ChatMessage } from '@/types/api';

export function AssistantPage() {
  const convs = useAsync(() => assistantService.listConversations(), []);
  const [activeId, setActiveId] = useState<string | null>(null);
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [input, setInput] = useState(''); const [sending, setSending] = useState(false); const [err, setErr] = useState<string | null>(null);
  const [loadingConv, setLoadingConv] = useState(false); const [loadErr, setLoadErr] = useState<string | null>(null); const [drawer, setDrawer] = useState(false);
  const [aiStatus, setAiStatus] = useState<AssistantStatus | null>(null);
  const [checkingStatus, setCheckingStatus] = useState(false);
  const endRef = useRef<HTMLDivElement>(null);
  useEffect(() => { endRef.current?.scrollIntoView({ behavior: 'smooth', block: 'end' }); }, [messages, sending]);

  const checkStatus = useCallback(async () => {
    setCheckingStatus(true);
    try {
      setAiStatus(await assistantService.status());
    } catch {
      setAiStatus(null);
    } finally {
      setCheckingStatus(false);
    }
  }, []);
  useEffect(() => { void checkStatus(); }, [checkStatus]);

  const aiUnavailable = aiStatus !== null && (!aiStatus.configured || !aiStatus.reachable);
  const providerLabel = aiStatus
    ? aiStatus.provider === 'ollama' ? 'Local' : aiStatus.provider === 'gemini' ? 'Cloud' : aiStatus.provider
    : null;

  const open = async (id: string) => {
    setActiveId(id); setDrawer(false); setErr(null); setLoadErr(null); setLoadingConv(true);
    try { const d = await assistantService.getConversation(id); setMessages(d.messages ?? []); }
    catch (e) { setMessages([]); setLoadErr(errorMessage(e, 'Could not load this conversation.')); } finally { setLoadingConv(false); }
  };
  const fresh = () => { setActiveId(null); setMessages([]); setErr(null); setLoadErr(null); setDrawer(false); };

  const send = async () => {
    const content = input.trim(); if (!content || sending) return;
    setSending(true); setErr(null);
    try {
      let id = activeId;
      if (!id) { const c = await assistantService.createConversation(content.slice(0, 60)); id = c.id; setActiveId(id); }
      setMessages((m) => [...m, { id: `tmp-${Date.now()}`, role: 'USER', content, createdAt: new Date().toISOString() }]); setInput('');
      const res = await assistantService.ask(id, content);
      setMessages((m) => [...m.filter((x) => !x.id.startsWith('tmp-')), res.userMessage, { ...res.assistantMessage, sources: res.sources }]);
      convs.reload();
    } catch (e) { setErr(errorMessage(e, 'The assistant could not answer. Your question wasn’t lost; try sending it again.')); setInput(content); setMessages((m) => m.filter((x) => !x.id.startsWith('tmp-'))); }
    finally { setSending(false); }
  };

  const list = (
    <div className="flex h-full flex-col">
      <Button variant="secondary" className="mb-3 w-full" onClick={fresh}><MessageSquarePlus className="h-4 w-4" />New conversation</Button>
      <p className="eyebrow mb-2 px-1">History</p>
      <div className="-mx-1 flex-1 space-y-1 overflow-y-auto px-1">
        {convs.loading && !convs.data ? <><Skeleton className="h-12" /><Skeleton className="h-12" /></> : convs.error ? <ErrorState compact message={errorMessage(convs.error)} onRetry={convs.reload} />
          : (convs.data?.length ?? 0) === 0 ? <p className="px-1 text-sm text-muted">No conversations yet.</p>
          : convs.data!.map((c) => (<button key={c.id} onClick={() => open(c.id)} className={cn('w-full rounded-xl px-3 py-2.5 text-left transition hover:bg-sunken', activeId === c.id && 'bg-accent-soft')}><p className="truncate text-sm font-semibold">{c.title || 'Untitled conversation'}</p><p className="text-xs text-muted">{timeAgo(c.updatedAt ?? c.createdAt)}</p></button>))}
      </div>
    </div>
  );

  return (
    <div className="grid h-[calc(100dvh-10.5rem)] min-h-[28rem] grid-cols-1 gap-5 lg:grid-cols-[17rem_minmax(0,1fr)]">
      <aside className="card hidden p-4 lg:block" aria-label="Conversations">{list}</aside>
      {drawer && <div className="fixed inset-0 z-40 lg:hidden"><div className="absolute inset-0 bg-ink/40" onClick={() => setDrawer(false)} aria-hidden /><div className="absolute inset-y-0 left-0 w-72 max-w-[85vw] bg-surface p-4 shadow-pop">{list}</div></div>}

      <section className="card flex min-h-0 min-w-0 flex-col" aria-label="Assistant conversation">
        <div className="flex items-center gap-3 border-b border-line/60 px-4 py-3 sm:px-6">
          <button onClick={() => setDrawer(true)} aria-label="Show conversations" className="grid h-9 w-9 place-items-center rounded-full hover:bg-sunken lg:hidden"><PanelLeft className="h-5 w-5" /></button>
          <span className="grid h-9 w-9 place-items-center rounded-xl bg-accent-soft text-accent"><Sparkles className="h-5 w-5" /></span>
          <div className="min-w-0 flex-1"><h1 className="truncate font-display text-base font-bold">Knowledge assistant</h1><p className="truncate text-xs text-muted">Answers grounded in your saved resources</p></div>
          {aiStatus && (
            <div className="flex shrink-0 items-center gap-2">
              <span
                className={cn(
                  'inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-[11px] font-medium',
                  aiUnavailable
                    ? 'border-amber-500/30 bg-amber-500/10 text-amber-700 dark:text-amber-300'
                    : 'border-line/70 bg-sunken text-muted',
                )}
                title={`${aiStatus.provider} · chat: ${aiStatus.chatModel} · embeddings: ${aiStatus.embeddingModel}`}
              >
                <span className={cn('h-1.5 w-1.5 rounded-full', aiUnavailable ? 'bg-amber-500' : 'bg-emerald-500')} />
                {aiUnavailable ? (!aiStatus.configured ? 'AI not configured' : `${providerLabel} offline`) : `${providerLabel} · ${aiStatus.chatModel}`}
              </span>
              {aiUnavailable && (
                <button
                  type="button"
                  onClick={() => void checkStatus()}
                  disabled={checkingStatus}
                  aria-label="Recheck AI status"
                  className="grid h-7 w-7 place-items-center rounded-full text-muted transition hover:bg-sunken hover:text-ink disabled:opacity-50"
                >
                  <RefreshCw className={cn('h-3.5 w-3.5', checkingStatus && 'animate-spin')} />
                </button>
              )}
            </div>
          )}
        </div>
        {aiUnavailable && (
          <div className="border-b border-amber-500/20 bg-amber-500/5 px-4 py-2 text-xs text-amber-800 dark:text-amber-200 sm:px-6" role="status">
            {aiStatus.message || 'The configured AI provider is currently offline.'}
          </div>
        )}
        <div className="min-h-0 flex-1 space-y-5 overflow-y-auto px-4 py-5 sm:px-6" aria-live="polite">
          {loadingConv ? <Skeleton className="h-24" /> : loadErr ? <ErrorState compact message={loadErr} onRetry={() => activeId && open(activeId)} />
            : messages.length === 0 ? (
              <div className="grid h-full place-items-center text-center"><div><span className="mx-auto mb-4 grid h-14 w-14 place-items-center rounded-2xl bg-accent-soft text-accent"><Bot className="h-7 w-7" /></span><h2 className="text-xl font-bold">Ask about what you’ve saved</h2><p className="mx-auto mt-1.5 max-w-sm text-sm text-muted">For example: “What do my saved resources say about JWT authentication?” If your vault doesn’t cover it, the assistant says so.</p></div></div>)
            : messages.map((m) => (
              <div key={m.id} className={cn('flex gap-3', m.role === 'USER' && 'flex-row-reverse')}>
                <span className={cn('mt-0.5 grid h-8 w-8 shrink-0 place-items-center rounded-full', m.role === 'USER' ? 'bg-accent text-accent-ink' : 'bg-accent-soft text-accent')}>{m.role === 'USER' ? <User className="h-4 w-4" /> : <Bot className="h-4 w-4" />}</span>
                <div className={cn('min-w-0 max-w-[85%] rounded-2xl px-4 py-3 text-[15px] leading-relaxed', m.role === 'USER' ? 'bg-accent text-accent-ink' : 'bg-sunken')}>
                  <p className="whitespace-pre-line break-words">{m.content}</p>
                  {m.sources && m.sources.length > 0 && (
                    <div className="mt-3 border-t border-line/70 pt-2.5"><p className="eyebrow mb-1.5">Sources</p>
                      <ul className="space-y-1.5">{m.sources.map((s) => (<li key={`${s.resourceId}-${s.chunkId ?? s.citationLabel}`} className="text-sm"><Link to={`/app/resources/${s.resourceId}`} className="font-semibold text-accent hover:underline">{s.citationLabel} {s.title}</Link>{s.excerpt && <p className="line-clamp-2 text-xs text-muted">{s.excerpt}</p>}</li>))}</ul></div>)}
                </div>
              </div>))}
          {sending && <div className="flex items-center gap-3 text-sm text-muted" role="status"><span className="grid h-8 w-8 place-items-center rounded-full bg-accent-soft text-accent"><Bot className="h-4 w-4" /></span><span className="flex gap-1"><i className="h-2 w-2 animate-bounce rounded-full bg-accent [animation-delay:-.2s]" /><i className="h-2 w-2 animate-bounce rounded-full bg-accent [animation-delay:-.1s]" /><i className="h-2 w-2 animate-bounce rounded-full bg-accent" /></span>Searching your vault…</div>}
          <div ref={endRef} />
        </div>
        <div className="border-t border-line/60 p-3 sm:p-4">
          {err && <div className="mb-3"><InlineAlert>{err}</InlineAlert></div>}
          <form onSubmit={(e) => { e.preventDefault(); send(); }} className="flex items-end gap-2">
            <textarea value={input} onChange={(e) => setInput(e.target.value)} onKeyDown={(e) => { if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); send(); } }} rows={1} maxLength={10000} aria-label="Your question" placeholder="Ask a question about your saved resources…" className="field max-h-40 min-h-[2.75rem] min-w-0 flex-1 resize-none rounded-2xl" />
            <Button type="submit" loading={sending} disabled={!input.trim()} aria-label="Send question" className="h-11 w-11 shrink-0 !p-0"><Send className="h-4 w-4" /></Button>
          </form>
          <p className="mt-2 text-center text-[11px] text-muted">{isMockApi ? 'Mock mode: answers are simulated, no AI model is called.' : 'Answers are generated from your saved content and may contain mistakes. Check the sources.'}</p>
        </div>
      </section>
    </div>
  );
}
