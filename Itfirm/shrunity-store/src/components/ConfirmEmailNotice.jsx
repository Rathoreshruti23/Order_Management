import { useEffect, useState } from 'react';
import { useAuth } from '../context/AuthContext';
import { authService } from '../services/authService';
import { getErrorMessage } from '../services/api';

// Asks a signed-in customer to confirm their address, while that's needed.
export default function ConfirmEmailNotice() {
  const { user, refreshUser } = useAuth();
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);
  const needed = Boolean(user?.confirmEmail);

  // Coming back from the email, which usually opens in another tab.
  useEffect(() => {
    if (!needed) return undefined;
    window.addEventListener('focus', refreshUser);
    return () => window.removeEventListener('focus', refreshUser);
  }, [needed, refreshUser]);

  if (!needed) return null;

  const resend = async () => {
    setBusy(true);
    try {
      await authService.resendConfirmation();
      setMessage('The link is on its way. Check your spam folder too.');
    } catch (err) {
      setMessage(getErrorMessage(err, "We couldn't send the link. Please try again."));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="mt-6 rounded-2xl bg-blush-100 p-4 text-sm">
      <p><span className="font-medium">Confirm your email to get order updates.</span> Open the link we emailed to <span className="break-words">{user.email}</span>, or ask for one if you don&apos;t have it.</p>
      <button type="button" onClick={resend} disabled={busy} className="mt-1 underline underline-offset-4 disabled:opacity-60">{busy ? 'Sending…' : 'Send me a link'}</button>
      <p role="status" className={message ? 'mt-1' : 'sr-only'}>{message}</p>
    </div>
  );
}
