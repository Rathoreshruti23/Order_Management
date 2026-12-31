import { useEffect, useRef, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { Star } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { getErrorMessage } from '../services/api';
import { reviewService } from '../services/reviewService';
import Rating from './Rating';

const MAX_LENGTH = 1000;
const STAR_NAMES = ['Poor', 'Fair', 'Good', 'Very good', 'Excellent'];

function StarInput({ value, onChange }) {
  return (
    <fieldset>
      <legend className="mb-1 text-sm font-medium">Your rating</legend>
      <div className="flex items-center gap-1">
        {STAR_NAMES.map((name, i) => (
          <label key={name} className="cursor-pointer rounded-lg p-1 focus-within:ring-2 focus-within:ring-blush-300">
            <input type="radio" name="rating" value={i + 1} checked={value === i + 1} onChange={() => onChange(i + 1)} className="sr-only" />
            <Star aria-hidden="true" className={`h-7 w-7 ${i < value ? 'fill-blush-500 text-blush-500' : 'text-ink/30'}`} />
            <span className="sr-only">{i + 1} of 5: {name}</span>
          </label>
        ))}
        <span className="ml-2 text-sm text-ink-soft" aria-hidden="true">{STAR_NAMES[value - 1]}</span>
      </div>
    </fieldset>
  );
}

function ReviewForm({ productId, review, onDone, onCancel }) {
  const { push } = useToast();
  const [rating, setRating] = useState(review?.rating ?? 0);
  const [text, setText] = useState(review?.text ?? '');
  const [saving, setSaving] = useState(false);

  const submit = async (e) => {
    e.preventDefault();
    if (!rating) {
      push('Choose 1 to 5 stars first.', 'error');
      return;
    }
    setSaving(true);
    try {
      onDone(await reviewService.save(productId, { rating, text }));
      push('Thank you for your review.');
    } catch (err) {
      push(getErrorMessage(err, "We couldn't save your review. Please try again."), 'error');
      setSaving(false);
    }
  };

  return (
    <form onSubmit={submit} className="space-y-4 rounded-2xl bg-white p-5 sm:p-6">
      <StarInput value={rating} onChange={setRating} />
      <div>
        <label htmlFor="review-text" className="mb-1 block text-sm font-medium">Your review <span className="font-normal text-ink-soft">(optional)</span></label>
        <textarea id="review-text" rows={4} maxLength={MAX_LENGTH} value={text} onChange={(e) => setText(e.target.value)} placeholder="How does it fit and feel?" className="field" />
        <p className="mt-1 text-xs text-ink-mute">Everyone can read this, with your first name and the first letter of your last name.</p>
      </div>
      <div className="flex flex-wrap gap-3">
        <button type="submit" disabled={saving} className="btn btn-primary">{saving ? 'Saving…' : 'Save review'}</button>
        {onCancel && <button type="button" onClick={onCancel} className="btn btn-outline">Cancel</button>}
      </div>
    </form>
  );
}

function MyReview({ productId, onChange }) {
  const { status } = useAuth();
  const { push } = useToast();
  const location = useLocation();
  const [mine, setMine] = useState(null);
  const [editing, setEditing] = useState(false);
  const [deleting, setDeleting] = useState(false);

  useEffect(() => {
    setMine(null);
    if (status !== 'authenticated') return undefined;
    let cancelled = false;
    // Without an answer the reviews can still be read
    reviewService.mine(productId).then((data) => !cancelled && setMine(data)).catch(() => {});
    return () => { cancelled = true; };
  }, [productId, status]);

  if (status === 'loading') return null;
  if (status !== 'authenticated') {
    return <p className="text-sm text-ink-soft">Bought this? <Link to="/signin" state={{ from: { ...location, hash: '#reviews' } }} className="font-medium text-ink underline underline-offset-4 hover:text-blush-600">Sign in to review it</Link></p>;
  }
  if (!mine) return null;

  const update = (next) => {
    setMine(next);
    setEditing(false);
    onChange(next);
  };
  const remove = async () => {
    if (!window.confirm('Delete your review?')) return;
    setDeleting(true);
    try {
      update(await reviewService.remove(productId));
      push('Your review is deleted.');
    } catch (err) {
      push(getErrorMessage(err, "We couldn't delete your review. Please try again."), 'error');
    } finally {
      setDeleting(false);
    }
  };

  const { review } = mine;
  if (review?.hidden) return <p className="text-sm text-ink-soft">The shop has hidden your review, so other people can&apos;t see it.</p>;
  if (review && !editing) {
    return (
      <p className="flex flex-wrap items-center gap-x-4 gap-y-2 text-sm">
        <span className="text-ink-soft">You gave this {review.rating} {review.rating === 1 ? 'star' : 'stars'}.</span>
        <button type="button" onClick={() => setEditing(true)} className="underline underline-offset-4 hover:text-blush-600">Edit your review</button>
        <button type="button" onClick={remove} disabled={deleting} className="underline underline-offset-4 hover:text-red-700 disabled:opacity-60">Delete it</button>
      </p>
    );
  }
  if (!mine.allowed) return <p className="text-sm text-ink-soft">You can review this once you&apos;ve ordered it and it has been delivered.</p>;
  return <ReviewForm productId={productId} review={review} onDone={update} onCancel={review && (() => setEditing(false))} />;
}

// onScore gets { rating, reviewCount } when the customer changes their review.
export default function ProductReviews({ productId, onScore }) {
  const { hash } = useLocation();
  const section = useRef(null);
  const [state, setState] = useState({ reviews: [], next: 0, total: 0, loading: true, error: '' });
  const request = useRef(0); // the answers to older requests are ignored

  const load = (page) => {
    const id = ++request.current;
    setState((s) => ({ ...s, loading: true, error: '' }));
    reviewService
      .list(productId, page)
      .then((data) => id === request.current && setState((s) => {
        const shown = page === 0 ? [] : s.reviews;
        const known = new Set(shown.map((r) => r.id)); // a new review moves the others to later pages
        return {
          reviews: [...shown, ...data.content.filter((r) => !known.has(r.id))],
          next: page + 1 < data.totalPages ? page + 1 : null,
          total: data.totalElements,
          loading: false,
          error: '',
        };
      }))
      .catch((err) => id === request.current && setState((s) => ({ ...s, loading: false, error: getErrorMessage(err, "We couldn't load the reviews.") })));
  };

  useEffect(() => {
    load(0);
    return () => { request.current += 1; };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [productId]);

  useEffect(() => {
    if (hash === '#reviews') section.current?.scrollIntoView();
  }, [hash]);

  const changed = ({ rating, reviewCount }) => {
    onScore({ rating, reviewCount });
    load(0);
  };

  const { reviews, next, total, loading, error } = state;
  return (
    <section ref={section} id="reviews" className="mt-20 max-w-3xl scroll-mt-28" aria-labelledby="product-reviews-title">
      <h2 id="product-reviews-title" className="section-title">Reviews{total > 0 && <span className="font-sans text-lg font-normal text-ink-soft"> ({total})</span>}</h2>
      <p className="mt-2 text-sm text-ink-soft">Only customers who received this product can review it.</p>
      <div className="mt-6"><MyReview key={productId} productId={productId} onChange={changed} /></div>
      <ul className="mt-6 divide-y divide-ink/10">
        {reviews.map((r) => (
          <li key={r.id} className="py-5">
            <Rating value={r.rating} />
            {r.text && <p className="mt-2 whitespace-pre-line break-words">{r.text}</p>}
            <p className="mt-2 text-sm text-ink-soft"><span className="font-medium text-ink">{r.name}</span>, {new Date(r.createdAt).toLocaleDateString('en-IN', { dateStyle: 'medium' })}</p>
          </li>
        ))}
      </ul>
      {error ? (
        <p className="text-sm text-red-800" role="alert">{error} <button type="button" onClick={() => load(next ?? 0)} className="underline underline-offset-4">Try again</button></p>
      ) : loading ? (
        <p className="text-sm text-ink-soft" role="status">Loading reviews…</p>
      ) : reviews.length === 0 ? (
        <p className="text-ink-soft">No reviews yet.</p>
      ) : next !== null && (
        <button type="button" onClick={() => load(next)} className="btn btn-outline">Show more reviews</button>
      )}
    </section>
  );
}
