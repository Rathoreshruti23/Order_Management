import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { reviewService } from '../services/reviewService';
import Rating from './Rating';

// The latest reviews, for the home page. Left out while there are none.
export default function Reviews() {
  const [reviews, setReviews] = useState([]);

  useEffect(() => {
    let cancelled = false;
    reviewService.latest().then((data) => !cancelled && setReviews(data)).catch(() => {});
    return () => { cancelled = true; };
  }, []);

  if (!reviews.length) return null;
  return (
    <section className="container-page mt-24" aria-labelledby="reviews-title">
      <h2 id="reviews-title" className="section-title">What customers say</h2>
      <ul className="mt-8 grid gap-5 md:grid-cols-3">
        {reviews.map((r) => (
          <li key={r.id} className="flex flex-col gap-4 rounded-2xl bg-white p-6">
            <Rating value={r.rating} />
            <blockquote className="line-clamp-6 flex-1 whitespace-pre-line break-words text-ink-soft">{r.text}</blockquote>
            <p className="text-sm">
              <span className="font-medium">{r.name}</span>
              {r.productId ? <span className="text-ink-mute"> about <Link to={`/products/${r.productId}#reviews`} className="underline underline-offset-4 hover:text-blush-600">{r.productName}</Link></span> : r.city && <span className="text-ink-mute"> from {r.city}</span>}
            </p>
          </li>
        ))}
      </ul>
    </section>
  );
}
