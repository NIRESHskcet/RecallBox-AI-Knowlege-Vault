import { BookOpen, Compass, Layers, PlayCircle, Sparkles, Terminal } from 'lucide-react';

/** Decorative only: the Collection DTO has no icon/colour field, so a stable look is derived from the id. */
const LOOKS = [
  { icon: Sparkles, cls: 'from-[#5b5bf0] to-[#8b6cf5]' }, { icon: Layers, cls: 'from-[#4c46de] to-[#6a73f0]' }, { icon: Terminal, cls: 'from-[#6d4fe0] to-[#9d7cf0]' },
  { icon: Compass, cls: 'from-[#5e50e8] to-[#8a7bf2]' }, { icon: BookOpen, cls: 'from-[#4a43d6] to-[#6258e6]' }, { icon: PlayCircle, cls: 'from-[#7c6af0] to-[#a99cf7]' },
];
export function collectionLook(id: string) { let h = 0; for (const c of id) h = (h * 31 + c.charCodeAt(0)) >>> 0; return LOOKS[h % LOOKS.length]; }
export function CollectionTile({ id, className = 'h-14 w-14' }: { id: string; className?: string }) {
  const { icon: I, cls } = collectionLook(id);
  return <span className={`grid shrink-0 place-items-center rounded-2xl bg-gradient-to-br text-white shadow-[0_10px_22px_-10px_rgb(76_70_222/0.8)] ${cls} ${className}`}><I className="h-1/2 w-1/2" /></span>;
}
