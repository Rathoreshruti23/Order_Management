import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import AuthLayout from '../components/AuthLayout';
import { getErrorMessage } from '../services/api';
import { newsletterService } from '../services/newsletterService';

const tokenFrom = (hash) => new URLSearchParams(hash.slice(1)).get('token') || '';

const TEXTS = {
  confirm: {
    title: 'Join the newsletter', subtitle: 'New collections and sale days, once a week.', button: 'Join the newsletter', busy: 'Joining…',
    doneTitle: "You're on the list", done: 'Watch your inbox for the next drop. Every email has a link to unsubscribe.',
    failed: "We couldn't add you to the list. Please try again.",
  },
  unsubscribe: {
    title: 'Unsubscribe', subtitle: 'We won\'t send you the newsletter any more. You\'ll still get emails about your orders.', button: 'Unsubscribe', busy: 'Unsubscribing…',
    doneTitle: "You've unsubscribed", done: "We've removed your address from the list.",
    failed: "We couldn't unsubscribe you. Please try again.",
  },
};

// Opened from our emails: /newsletter/confirm#token=... and /newsletter/unsubscribe#token=...
// Asks for a click instead of acting at once, because some mail programs open links to scan them.
export default function NewsletterLink({ action }) {
  const text = TEXTS[action];
  const navigate = useNavigate();
  const { hash, pathname } = useLocation();
  const [token, setToken] = useState(() => tokenFrom(hash));
  const [state, setState] = useState({ status: 'waiting', error: '' });

  // Keep the token out of the address bar and the browser history.
  useEffect(() => {
    if (!tokenFrom(hash)) return;
    setToken(tokenFrom(hash));
    setState({ status: 'waiting', error: '' });
    navigate(pathname, { replace: true });
  }, [hash, pathname, navigate]);

  const act = async () => {
    setState({ status: 'busy', error: '' });
    try {
      await newsletterService[action](token);
      setState({ status: 'done', error: '' });
    } catch (err) {
      setState({ status: 'waiting', error: getErrorMessage(err, text.failed) });
    }
  };

  if (state.status === 'done') {
    return <AuthLayout title={text.doneTitle} subtitle={text.done}><Link to="/products" className="btn btn-primary w-full py-3">Go to the store</Link></AuthLayout>;
  }
  if (!token) {
    return <AuthLayout title={text.title} subtitle="This page needs the link from our email. Please open the link again."><Link to="/" className="btn btn-outline w-full py-3">Go to the home page</Link></AuthLayout>;
  }
  return (
    <AuthLayout title={text.title} subtitle={text.subtitle}>
      {state.error && <p className="mb-5 rounded-xl bg-red-50 p-3 text-sm text-red-900" role="alert">{state.error}</p>}
      <button type="button" onClick={act} disabled={state.status === 'busy'} className="btn btn-primary w-full py-3">{state.status === 'busy' ? text.busy : text.button}</button>
    </AuthLayout>
  );
}
