import { Compass } from 'lucide-react';
import { EmptyState, LinkButton } from '@/components/common/ui';

export function NotFoundPage() {
  return <div className="grid min-h-[60vh] place-items-center p-6"><EmptyState icon={<Compass className="h-6 w-6" />} title="Page not found" body="That page doesn’t exist or has moved." action={<LinkButton to="/">Go to RecallBox</LinkButton>} /></div>;
}
