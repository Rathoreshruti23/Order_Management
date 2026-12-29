import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { GOOGLE_CLIENT_ID } from '../config';
import { loadScript } from '../utils/loadScript';

// Google Identity Services. Google renders its own button; we receive an ID token (JWT)
// that the Spring Boot backend must verify before issuing its own session token.
const divider = <div className="my-6 flex items-center gap-3 text-sm text-ink-mute"><span className="h-px flex-1 bg-ink/15" />or<span className="h-px flex-1 bg-ink/15" /></div>;
const SCRIPT_SRC = 'https://accounts.google.com/gsi/client';

export default function GoogleAuthButton({ mode = 'signin', onCredential }) {
  const container = useRef(null);
  const callback = useRef(onCredential);
  callback.current = onCredential;
  const [status, setStatus] = useState(GOOGLE_CLIENT_ID ? 'loading' : 'unconfigured');

  useEffect(() => {
    if (!GOOGLE_CLIENT_ID) return undefined;
    let cancelled = false;
    loadScript(SCRIPT_SRC)
      .then(() => {
        if (cancelled || !container.current) return;
        window.google.accounts.id.initialize({
          client_id: GOOGLE_CLIENT_ID,
          callback: (response) => callback.current(response.credential),
        });
        const width = Math.min(400, Math.max(200, container.current.offsetWidth || 320));
        window.google.accounts.id.renderButton(container.current, {
          type: 'standard', theme: 'outline', size: 'large', shape: 'pill', width,
          text: mode === 'signup' ? 'signup_with' : 'signin_with',
        });
        setStatus('ready');
      })
      .catch(() => !cancelled && setStatus('error'));
    return () => { cancelled = true; };
  }, [mode]);

  if (status === 'unconfigured') {
    if (!import.meta.env.DEV) return null; // customers can't do anything about it
    return (
      <div>
        {divider}
        <button type="button" disabled className="btn btn-outline w-full">Continue with Google</button>
        <p className="mt-1.5 text-center text-xs text-ink-mute">Google sign-in is off. Set VITE_GOOGLE_CLIENT_ID in .env to enable it, and GOOGLE_CLIENT_ID for the backend.</p>
      </div>
    );
  }

  return (
    <div>
      {divider}
      <div ref={container} className="flex min-h-[44px] w-full justify-center" />
      {status === 'ready' && <p className="mt-3 text-center text-xs text-ink-mute">By continuing with Google, you agree to the <Link to="/terms" className="underline underline-offset-4">Terms of Use</Link> and <Link to="/privacy" className="underline underline-offset-4">Privacy Policy</Link>.</p>}
      {status === 'error' && <p className="mt-1.5 text-center text-sm text-red-700" role="alert">Google sign-in couldn't load. Check your connection or use email instead.</p>}
    </div>
  );
}
