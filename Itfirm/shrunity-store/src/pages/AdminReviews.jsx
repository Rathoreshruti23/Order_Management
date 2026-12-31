import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import Rating from '../components/Rating';
import { EmptyState, ErrorState, PageLoader } from '../components/StateViews';
import { useToast } from '../context/ToastContext';
import { getErrorMessage } from '../services/api';
import { reviewService } from '../services/reviewService';

const FILTERS = [['', 'All'], ['visible', 'Visible'], ['hidden', 'Hidden']];

export default function AdminReviews() {
  const { push } = useToast();
  const [params, setParams] = useSearchParams();
  const show = params.get('show') || '';
  const page = Math.max(0, (Number(params.get('page')) || 1) - 1);
  const [state, setState] = useState({ data: null, error: '' });
  const [attempt, setAttempt] = useState(0);
  const [busyId, setBusyId] = useState(null);

  useEffect(() => {
    let cancelled = false;
    setState({ data: null, error: '' });
    reviewService
      .listAll({ hidden: show ? show === 'hidden' : undefined, page })
      .then((data) => !cancelled && setState({ data, error: '' }))
      .catch((err) => !cancelled && setState({ data: null, error: getErrorMessage(err, "We couldn't load the reviews.") }));
    return () => { cancelled = true; };
  }, [show, page, attempt]);

  const go = (nextShow, nextPage = 0) => {
    const next = new URLSearchParams();
    if (nextShow) next.set('show', nextShow);
    if (nextPage > 0) next.set('page', String(nextPage + 1));
    setParams(next);
  };

  const toggle = async (review) => {
    setBusyId(review.id);
    try {
      const updated = await reviewService.setHidden(review, !review.hidden);
      setState((s) => ({ ...s, data: s.data && { ...s.data, content: s.data.content.map((r) => (r.id === updated.id ? updated : r)) } }));
      push(updated.hidden ? 'Review hidden. It no longer counts towards the rating.' : 'Review visible again.');
    } catch (err) {
      push(getErrorMessage(err, "We couldn't update that review."), 'error');
      if ([400, 404].includes(err.response?.status)) setAttempt((n) => n + 1); // it's gone
    } finally {
      setBusyId(null);
    }
  };

  const { data, error } = state;
  return (
    <div className="container-page max-w-4xl py-10">
      <h1 className="section-title">Reviews</h1>
      <p className="mt-2 text-sm text-ink-soft">Hide spam, insults and personal details. Leave honest criticism: it helps shoppers trust the rest.</p>
      <div className="mt-6 flex flex-wrap gap-2" role="group" aria-label="Filter reviews">
        {FILTERS.map(([value, label]) => (
          <button key={value} type="button" onClick={() => go(value)} aria-pressed={show === value} className={`rounded-full border px-4 py-1.5 text-sm font-medium ${show === value ? 'border-ink bg-ink text-white' : 'border-ink/25 hover:border-ink'}`}>{label}</button>
        ))}
      </div>
      <div className="mt-8">
        {error ? (
          <ErrorState message={error} onRetry={() => setAttempt((n) => n + 1)} />
        ) : !data ? (
          <PageLoader label="Loading reviews…" />
        ) : data.content.length === 0 ? (
          <EmptyState title="No reviews here">
            {page > 0 ? <button type="button" onClick={() => go(show)} className="btn btn-outline">Go to the first page</button> : <p>Customers can review a product once it has been delivered.</p>}
          </EmptyState>
        ) : (
          <>
            <ul className="space-y-4">
              {data.content.map((r) => (
                <li key={r.id} className="rounded-3xl bg-white p-5 sm:p-6">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <Link to={`/products/${r.productId}`} className="font-medium underline-offset-4 hover:underline">{r.productName}</Link>
                    <Rating value={r.rating} />
                  </div>
                  <p className={`mt-3 whitespace-pre-line break-words ${r.text ? '' : 'text-ink-mute'}`}>{r.text || 'Stars only'}</p>
                  <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-ink/10 pt-4 text-sm">
                    <p className="min-w-0 break-words text-ink-soft">{r.name}, {r.customerEmail}, {new Date(r.createdAt).toLocaleDateString('en-IN', { dateStyle: 'medium' })}{r.hidden && <span className="font-medium text-ink"> (hidden)</span>}</p>
                    <button type="button" disabled={busyId === r.id} onClick={() => toggle(r)} className="btn btn-outline">{r.hidden ? 'Show again' : 'Hide'}<span className="sr-only"> the review by {r.name} of {r.productName}</span></button>
                  </div>
                </li>
              ))}
            </ul>
            {data.totalPages > 1 && (
              <nav aria-label="Pages" className="mt-8 flex items-center justify-center gap-4 text-sm">
                <button type="button" disabled={page === 0} onClick={() => go(show, page - 1)} className="btn btn-outline">Newer</button>
                <span>Page {page + 1} of {data.totalPages}</span>
                <button type="button" disabled={page + 1 >= data.totalPages} onClick={() => go(show, page + 1)} className="btn btn-outline">Older</button>
              </nav>
            )}
          </>
        )}
      </div>
    </div>
  );
}
