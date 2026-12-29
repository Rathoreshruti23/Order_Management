import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import AuthLayout from '../components/AuthLayout';
import { useAuth } from '../context/AuthContext';
import { authService } from '../services/authService';
import { getErrorMessage } from '../services/api';

const tokenFrom = (hash) => new URLSearchParams(hash.slice(1)).get('token') || '';

// Opened from the emailed link: /confirm-email#token=...
// Asks for a click instead of confirming at once, because some mail programs open links to scan them.
export default function ConfirmEmail() {
  const { refreshUser, isAuthenticated } = useAuth();
  const navigate = useNavigate();
  const { hash } = useLocation();
  const [token, setToken] = useState(() => tokenFrom(hash));
  const [state, setState] = useState({ status: 'waiting', error: '' });

  // Keep the token out of the address bar and the browser history.
  useEffect(() => {
    if (!tokenFrom(hash)) return;
    setToken(tokenFrom(hash));
    setState({ status: 'waiting', error: '' });
    navigate('/confirm-email', { replace: true });
  }, [hash, navigate]);

  const confirm = async () => {
    setState({ status: 'busy', error: '' });
    try {
      await authService.confirmEmail(token);
      setState({ status: 'done', error: '' });
      refreshUser();
    } catch (err) {
      setState({ status: 'waiting', error: getErrorMessage(err, "We couldn't confirm your address. Please try again.") });
    }
  };

  const newLink = <Link to="/profile" className="font-medium underline underline-offset-4">Get a new link from your profile</Link>;

  if (state.status === 'done') {
    return (
      <AuthLayout title="Email confirmed" subtitle="We'll email you when your orders are placed, shipped or cancelled.">
        <Link to={isAuthenticated ? '/orders' : '/products'} className="btn btn-primary w-full py-3">{isAuthenticated ? 'View your orders' : 'Start shopping'}</Link>
      </AuthLayout>
    );
  }
  if (!token) {
    return <AuthLayout title="Confirm your email" subtitle="This page needs the link from your email. Open the link again, or ask for a new one.">{newLink}</AuthLayout>;
  }
  return (
    <AuthLayout title="Confirm your email" subtitle="Only do this if you created a Shrunity account with this address.">
      {state.error && <p className="mb-5 rounded-xl bg-red-50 p-3 text-sm text-red-900" role="alert">{state.error} {newLink}</p>}
      <button type="button" onClick={confirm} disabled={state.status === 'busy'} className="btn btn-primary w-full py-3">{state.status === 'busy' ? 'Confirming…' : 'Confirm my email'}</button>
    </AuthLayout>
  );
}
