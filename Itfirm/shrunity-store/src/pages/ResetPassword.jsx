import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import AuthLayout from '../components/AuthLayout';
import Field from '../components/Field';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { authService } from '../services/authService';
import { getErrorMessage } from '../services/api';
import { validateNewPassword } from '../utils/validators';

const tokenFrom = (hash) => new URLSearchParams(hash.slice(1)).get('token') || '';

// Opened from the emailed link: /reset-password#token=...
export default function ResetPassword() {
  const { signOut } = useAuth();
  const { push } = useToast();
  const navigate = useNavigate();
  const { hash } = useLocation();
  const [token, setToken] = useState(() => tokenFrom(hash));
  const [values, setValues] = useState({ password: '', confirmPassword: '' });
  const [errors, setErrors] = useState({});
  const [formError, setFormError] = useState('');
  const [busy, setBusy] = useState(false);

  // Keep the token out of the address bar and the browser history.
  useEffect(() => {
    if (!tokenFrom(hash)) return;
    setToken(tokenFrom(hash));
    navigate('/reset-password', { replace: true });
  }, [hash, navigate]);

  const set = (name) => (e) => setValues((v) => ({ ...v, [name]: e.target.value }));

  const submit = async (e) => {
    e.preventDefault();
    const found = validateNewPassword(values);
    setErrors(found);
    if (Object.keys(found).length) return;
    setBusy(true);
    setFormError('');
    try {
      await authService.resetPassword({ token, password: values.password });
      signOut(); // the server has ended every session of this account
      push('Password changed. Sign in with your new password.');
      navigate('/signin', { replace: true });
    } catch (err) {
      setFormError(getErrorMessage(err, "We couldn't change your password. Please try again."));
      setBusy(false);
    }
  };

  const newLink = <Link to="/signin?reset=1" className="font-medium underline underline-offset-4">Get a new link</Link>;

  if (!token) {
    return (
      <AuthLayout title="Reset your password" subtitle="This page needs the link from your email. Open the link again, or ask for a new one.">
        {newLink}
      </AuthLayout>
    );
  }

  return (
    <AuthLayout title="Choose a new password" subtitle="You'll be signed out on your other devices.">
      <form onSubmit={submit} noValidate className="space-y-5">
        <Field label="New password" type="password" name="password" autoComplete="new-password" hint="At least 8 characters, with a letter and a number." value={values.password} onChange={set('password')} error={errors.password} />
        <Field label="Confirm new password" type="password" name="confirmPassword" autoComplete="new-password" value={values.confirmPassword} onChange={set('confirmPassword')} error={errors.confirmPassword} />
        {formError && <p className="rounded-xl bg-red-50 p-3 text-sm text-red-900" role="alert">{formError} {newLink}</p>}
        <button type="submit" disabled={busy} className="btn btn-primary w-full py-3">{busy ? 'Saving…' : 'Change password'}</button>
      </form>
    </AuthLayout>
  );
}
