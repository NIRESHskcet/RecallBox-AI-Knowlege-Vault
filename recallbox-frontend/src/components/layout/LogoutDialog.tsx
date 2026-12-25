import { useState } from 'react';
import { LogOut } from 'lucide-react';
import { useAuth } from '@/contexts/AuthContext';
import { Button, Modal } from '@/components/common/ui';

export function LogoutDialog({ open, onClose }: { open: boolean; onClose: () => void }) {
  const { signOut } = useAuth(); const [busy, setBusy] = useState(false);
  const go = async () => { setBusy(true); await signOut(); setBusy(false); };
  return (
    <Modal open={open} onClose={busy ? () => {} : onClose} eyebrow="Session management" title={<span className="flex items-start gap-3"><span className="grid h-11 w-11 shrink-0 place-items-center rounded-full bg-danger/10 text-danger"><LogOut className="h-5 w-5" /></span><span>Are you sure you want to log out?</span></span>}>
      <p className="text-sm leading-relaxed text-muted">You’ll need to sign in again to access your saved knowledge, collections and AI assistant. Anything you’ve already saved stays in your account.</p>
      <div className="mt-6 flex justify-end gap-3">
        <Button variant="secondary" onClick={onClose} disabled={busy} data-autofocus>Cancel</Button>
        <Button onClick={go} loading={busy}><LogOut className="h-4 w-4" />Log out</Button>
      </div>
    </Modal>
  );
}
