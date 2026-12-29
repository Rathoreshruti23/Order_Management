import { useCallback, useEffect, useId, useState } from 'react';
import Field from '../components/Field';
import { ErrorState, PageLoader } from '../components/StateViews';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { getErrorMessage } from '../services/api';
import { newsletterService } from '../services/newsletterService';

const people = (n) => `${n} ${n === 1 ? 'person' : 'people'}`;

export default function AdminNewsletter() {
  const id = useId();
  const { user } = useAuth();
  const { push } = useToast();
  const [state, setState] = useState({ data: null, error: '' });
  const [form, setForm] = useState({ subject: '', text: '' });
  const [busy, setBusy] = useState(false);
  const { data } = state;

  const load = useCallback(async () => {
    try {
      setState({ data: await newsletterService.list(), error: '' });
    } catch (err) {
      // Keep what is on screen if only a refresh failed
      setState((s) => (s.data ? s : { data: null, error: getErrorMessage(err, "We couldn't load the newsletters.") }));
    }
  }, []);

  useEffect(() => { load(); }, [load]);

  const sending = data?.newsletters.some((n) => !n.finishedAt);
  useEffect(() => {
    if (!sending) return undefined;
    const timer = setInterval(load, 10000);
    return () => clearInterval(timer);
  }, [sending, load]);

  const set = (name) => (e) => setForm((f) => ({ ...f, [name]: e.target.value }));

  const run = async (action, done) => {
    setBusy(true);
    try {
      await action(form);
      push(done);
      return true;
    } catch (err) {
      push(getErrorMessage(err, "We couldn't send the newsletter. Please try again."), 'error');
      return false;
    } finally {
      setBusy(false);
    }
  };

  const send = async (e) => {
    e.preventDefault();
    if (!window.confirm(`Send "${form.subject.trim()}" to ${people(data.subscribers)}? This can't be undone.`)) return;
    if (await run(newsletterService.send, 'Your newsletter is on its way.')) {
      setForm({ subject: '', text: '' });
      load();
    }
  };

  if (state.error) return <div className="container-page py-10"><ErrorState message={state.error} onRetry={load} /></div>;
  if (!data) return <PageLoader label="Loading newsletters…" />;

  const ready = data.available && !busy && form.subject.trim() && form.text.trim();
  return (
    <div className="container-page max-w-3xl py-10">
      <h1 className="section-title">Newsletter</h1>
      <p className="mt-2 text-ink-soft">{data.subscribers === 0 ? 'Nobody has joined yet.' : `${people(data.subscribers)} on the list.`}</p>
      {!data.available && <p className="mt-6 rounded-xl bg-red-50 p-3 text-sm text-red-900">Emails aren&apos;t set up on the server, so people can&apos;t join and newsletters can&apos;t be sent.</p>}
      <form onSubmit={send} className="mt-8 space-y-5 rounded-3xl bg-white p-5 sm:p-6">
        <Field label="Subject" name="subject" maxLength={150} autoComplete="off" value={form.subject} onChange={set('subject')} />
        <div>
          <label htmlFor={`${id}-text`} className="mb-1.5 block text-sm font-medium">Message</label>
          <textarea id={`${id}-text`} rows={10} maxLength={10000} value={form.text} onChange={set('text')} aria-describedby={`${id}-hint`} className="field" />
          <p id={`${id}-hint`} className="mt-1.5 text-sm text-ink-mute">Plain text. Web addresses become links. We add a link to unsubscribe at the end.</p>
        </div>
        <div className="flex flex-wrap gap-3">
          <button type="submit" disabled={!ready || data.subscribers === 0} className="btn btn-primary">Send to {data.subscribers === 0 ? 'everyone' : people(data.subscribers)}</button>
          <button type="button" disabled={!ready} onClick={() => run(newsletterService.sendTest, `A test is on its way to ${user.email}.`)} className="btn btn-outline">Send me a test</button>
        </div>
      </form>
      {data.newsletters.length > 0 && (
        <section className="mt-10" aria-labelledby={`${id}-past`}>
          <h2 id={`${id}-past`} className="font-display text-2xl font-semibold">Sent newsletters</h2>
          <ul className="mt-4 divide-y divide-ink/10 rounded-3xl bg-white px-5 sm:px-6">
            {data.newsletters.map((n) => (
              <li key={n.id} className="py-4">
                <details>
                  <summary className="cursor-pointer break-words font-medium">{n.subject}</summary>
                  <p className="mt-2 whitespace-pre-wrap break-words text-sm">{n.text}</p>
                </details>
                <p className="mt-1 text-sm text-ink-soft">
                  {new Date(n.createdAt).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' })}, {n.finishedAt ? `sent to ${people(n.sent)}` : `sending: ${n.sent} sent so far`}{n.failed > 0 && `, ${people(n.failed)} may not have got it`}
                </p>
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}
