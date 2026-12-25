import { Link } from 'react-router-dom';
import { ArrowRight, Bot, Folders, Link2, Lock, Search, Sparkles, Tags } from 'lucide-react';
import { Logo } from '@/components/common/Logo';
import { LinkButton } from '@/components/common/ui';
import { TypeIcon } from '@/components/resources/ResourceBits';
import { useAuth } from '@/contexts/AuthContext';

const FEATURES = [
  { icon: Link2, title: 'Save anything worth keeping', body: 'Websites, articles, YouTube videos, GitHub repositories and your own text notes, captured in one place.' },
  { icon: Sparkles, title: 'AI summaries', body: 'Every saved link is read, cleaned up and boiled down to a short three-bullet summary you can scan in seconds.' },
  { icon: Tags, title: 'Tags & collections', body: 'AI suggests tags as you save. Group related resources into collections and star the ones you return to most.' },
  { icon: Search, title: 'Search by meaning', body: 'Find a resource by what it’s about, not just the exact words in its title, alongside fast keyword search and filters.' },
  { icon: Bot, title: 'Ask your vault', body: 'Ask questions in plain language and get answers grounded in what you saved, with sources you can open.' },
  { icon: Lock, title: 'Yours alone', body: 'Everything you save is tied to your account only. Delete a resource, or your whole account, whenever you like.' },
];
const STEPS = [
  { n: '1', t: 'Save', b: 'Paste a link or write a note. RecallBox returns instantly and works in the background.' },
  { n: '2', t: 'Understand', b: 'Content is extracted, summarised and tagged, and its status is always visible.' },
  { n: '3', t: 'Recall', b: 'Search or ask a question and jump straight back to the source.' },
];

export function LandingPage() {
  const { status } = useAuth(); const authed = status === 'authenticated';
  return (
    <div className="min-h-screen overflow-x-hidden bg-bg">
      <header className="sticky top-0 z-30 border-b border-line/50 bg-bg/85 backdrop-blur">
        <div className="mx-auto flex max-w-6xl items-center gap-4 px-4 py-3 sm:px-8">
          <Logo />
          <nav className="ml-8 hidden items-center gap-6 text-sm font-medium text-muted md:flex" aria-label="Landing">
            <a href="#features" className="hover:text-ink">Features</a><a href="#how" className="hover:text-ink">How it works</a>
          </nav>
          <div className="ml-auto flex items-center gap-2">
            {authed ? <LinkButton to="/app" size="sm">Open RecallBox</LinkButton> : (<>
              <LinkButton to="/login" variant="ghost" size="sm">Log in</LinkButton><LinkButton to="/register" size="sm">Get started</LinkButton></>)}
          </div>
        </div>
      </header>

      <section className="relative">
        <div className="pointer-events-none absolute inset-x-0 top-0 h-[32rem] bg-gradient-to-b from-accent/12 to-transparent" aria-hidden />
        <div className="relative mx-auto max-w-6xl px-4 pb-16 pt-14 text-center sm:px-8 sm:pt-24">
          <p className="mx-auto mb-5 inline-flex items-center gap-1.5 rounded-full bg-accent-soft px-3.5 py-1.5 text-xs font-semibold text-accent"><Sparkles className="h-3.5 w-3.5" />AI-powered personal knowledge vault</p>
          <h1 className="text-5xl font-extrabold leading-[1.05] sm:text-7xl">
            <span className="inline-block animate-rise">Your ideas,</span>{' '}
            <span className="inline-block animate-rise text-accent" style={{ animationDelay: '.18s' }}>never lost.</span>
          </h1>
          <p className="mx-auto mt-6 max-w-2xl text-lg text-muted">RecallBox saves the links, videos, repositories and notes you care about, summarises them with AI, and lets you search or simply ask your way back to anything.</p>
          <div className="mt-8 flex flex-col items-center justify-center gap-3 sm:flex-row">
            <LinkButton to={authed ? '/app' : '/register'} size="lg">{authed ? 'Open your vault' : 'Start saving'}<ArrowRight className="h-4 w-4" /></LinkButton>
            <a href="#how" className="rounded-full px-6 py-3.5 text-base font-semibold text-muted hover:text-ink">See how it works</a>
          </div>

          <div className="card mx-auto mt-14 max-w-3xl p-4 text-left sm:p-6" aria-label="Illustration of a saved resource (not real data)">
            <div className="mb-4 flex items-center gap-3 rounded-full bg-sunken px-5 py-3 text-sm text-muted"><Link2 className="h-4 w-4 text-accent" /><span className="truncate">Paste an Article, YouTube, or GitHub URL to save…</span><span className="ml-auto hidden rounded-full bg-accent px-4 py-1.5 text-xs font-semibold text-accent-ink sm:inline">Save</span></div>
            {[{ t: 'ARTICLE' as const, h: 'Designing calm, conversational interfaces', d: 'Whitespace, soft elevation and progressive disclosure in knowledge tools.' }, { t: 'YOUTUBE' as const, h: 'Building local-first knowledge graphs', d: 'Indexing notes, articles and videos with lightweight vector search.' }].map((x) => (
              <div key={x.h} className="mt-3 flex items-start gap-3 rounded-2xl border border-line/60 p-4"><TypeIcon type={x.t} /><div className="min-w-0"><p className="font-bold">{x.h}</p><p className="text-sm text-muted">{x.d}</p></div></div>))}
            <p className="mt-3 text-center text-xs text-muted">Illustration</p>
          </div>
        </div>
      </section>

      <section id="features" className="mx-auto max-w-6xl scroll-mt-20 px-4 py-16 sm:px-8">
        <p className="eyebrow text-center text-accent">Features</p>
        <h2 className="mx-auto mt-2 max-w-2xl text-center text-3xl font-extrabold sm:text-4xl">Everything you save, ready when you need it</h2>
        <div className="mt-10 grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
          {FEATURES.map(({ icon: I, title, body }) => (
            <article key={title} className="card p-6"><span className="mb-4 grid h-11 w-11 place-items-center rounded-xl bg-accent-soft text-accent"><I className="h-5 w-5" /></span><h3 className="text-lg font-bold">{title}</h3><p className="mt-1.5 text-sm leading-relaxed text-muted">{body}</p></article>))}
        </div>
      </section>

      <section id="how" className="mx-auto max-w-6xl scroll-mt-20 px-4 py-16 sm:px-8">
        <p className="eyebrow text-center text-accent">How it works</p>
        <h2 className="mt-2 text-center text-3xl font-extrabold sm:text-4xl">From link to knowledge in three steps</h2>
        <ol className="mt-10 grid gap-5 md:grid-cols-3">
          {STEPS.map((s) => (<li key={s.n} className="card p-6"><span className="mb-4 grid h-10 w-10 place-items-center rounded-full bg-accent text-sm font-bold text-accent-ink">{s.n}</span><h3 className="text-lg font-bold">{s.t}</h3><p className="mt-1.5 text-sm text-muted">{s.b}</p></li>))}
        </ol>
      </section>

      <section className="mx-auto max-w-6xl px-4 pb-20 sm:px-8">
        <div className="rounded-3xl bg-accent px-6 py-12 text-center text-accent-ink sm:px-12">
          <Folders className="mx-auto mb-4 h-8 w-8 opacity-90" />
          <h2 className="text-3xl font-extrabold sm:text-4xl">Start building your vault today</h2>
          <p className="mx-auto mt-3 max-w-xl opacity-90">Sign in with Google and save your first link in under a minute.</p>
          <Link to={authed ? '/app' : '/register'} className="mt-7 inline-flex items-center gap-2 rounded-full bg-white px-7 py-3.5 font-semibold text-[#3b36c4] transition hover:brightness-95">{authed ? 'Open RecallBox' : 'Get started'}<ArrowRight className="h-4 w-4" /></Link>
        </div>
      </section>

      <footer className="border-t border-line/60">
        <div className="mx-auto flex max-w-6xl flex-col items-start gap-4 px-4 py-8 text-sm text-muted sm:flex-row sm:items-center sm:justify-between sm:px-8">
          <Logo /><p>© {new Date().getFullYear()} RecallBox</p>
          <div className="flex gap-5"><Link to="/login" className="hover:text-ink">Log in</Link><Link to="/register" className="hover:text-ink">Register</Link></div>
        </div>
      </footer>
    </div>
  );
}
