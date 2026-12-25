import { AlertCircle, CheckCircle2, Code2, FileText, Globe, Loader2, PlayCircle, StickyNote, Clock, CircleDashed } from 'lucide-react';
import type { ProcessingStatus, ResourceType, StepStatus } from '@/types/api';
import { STATUS_LABEL, TYPE_LABEL, cn } from '@/utils/format';

const ICONS = { ARTICLE: FileText, WEBSITE: Globe, GITHUB: Code2, YOUTUBE: PlayCircle, NOTE: StickyNote } as const;
const TILE: Record<ResourceType, string> = {
  ARTICLE: 'bg-accent-soft text-accent', WEBSITE: 'bg-sunken text-muted', GITHUB: 'bg-accent-soft text-accent', YOUTUBE: 'bg-peach text-amber', NOTE: 'bg-sunken text-ink',
};
const PILL: Record<ResourceType, string> = {
  ARTICLE: 'bg-accent-soft text-accent', WEBSITE: 'bg-sunken text-muted', GITHUB: 'bg-accent-soft text-accent', YOUTUBE: 'bg-peach text-amber', NOTE: 'bg-sunken text-ink',
};

export function TypeIcon({ type, className }: { type: ResourceType; className?: string }) {
  const I = ICONS[type];
  return <span className={cn('grid h-10 w-10 shrink-0 place-items-center rounded-xl', TILE[type], className)}><I className="h-5 w-5" aria-hidden /></span>;
}
export function TypeBadge({ type }: { type: ResourceType }) {
  return <span className={cn('rounded-full px-3 py-1 text-xs font-semibold', PILL[type])}>{TYPE_LABEL[type]}</span>;
}

const STATUS_STYLE: Record<ProcessingStatus, { cls: string; icon: typeof Clock }> = {
  QUEUED: { cls: 'bg-sunken text-muted', icon: Clock },
  PROCESSING: { cls: 'bg-accent-soft text-accent', icon: Loader2 },
  READY: { cls: 'bg-ok/10 text-ok', icon: CheckCircle2 },
  PARTIAL: { cls: 'bg-warn/10 text-warn', icon: AlertCircle },
  FAILED: { cls: 'bg-danger/10 text-danger', icon: AlertCircle },
};
export function StatusBadge({ status, className }: { status: ProcessingStatus; className?: string }) {
  const { cls, icon: I } = STATUS_STYLE[status];
  return (
    <span className={cn('inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-semibold', cls, className)} role="status">
      <I className={cn('h-3.5 w-3.5', status === 'PROCESSING' && 'animate-spin')} aria-hidden />{STATUS_LABEL[status]}
    </span>
  );
}
export function StepBadge({ label, status }: { label: string; status: StepStatus }) {
  if (status === 'SKIPPED') return <span className="inline-flex items-center gap-1.5 text-sm text-muted"><CircleDashed className="h-4 w-4" />{label}: Skipped</span>;
  const s = STATUS_STYLE[status];
  return <span className="inline-flex items-center gap-1.5 text-sm"><s.icon className={cn('h-4 w-4', s.cls.split(' ').find((c) => c.startsWith('text-')), status === 'PROCESSING' && 'animate-spin')} />{label}: {STATUS_LABEL[status]}</span>;
}
export function TagChip({ children }: { children: string }) {
  return <span className="rounded-full bg-sunken px-3 py-1 text-xs font-medium text-muted">{children}</span>;
}
