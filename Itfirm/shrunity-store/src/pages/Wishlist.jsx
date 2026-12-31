import { Link, useLocation } from 'react-router-dom';
import ProductGrid from '../components/ProductGrid';
import { EmptyState, ErrorState, ProductSkeletons } from '../components/StateViews';
import { useAuth } from '../context/AuthContext';
import { useWishlist } from '../context/WishlistContext';
import { useProducts } from '../hooks/useProducts';

export default function Wishlist() {
  const { status } = useAuth();
  const { ids, restoring, failed, retry: retryWishlist } = useWishlist();
  const { data, loading, error, retry } = useProducts();
  const location = useLocation();

  const byId = new Map(data.map((p) => [p.id, p]));
  const products = [...ids].reverse().map((id) => byId.get(id)).filter(Boolean); // the latest first

  return (
    <div className="container-page py-10">
      <h1 className="section-title">Your wishlist</h1>
      {status === 'unauthenticated' && (
        <p className="mt-2 text-sm text-ink-soft"><Link to="/signin" state={{ from: location }} className="font-medium text-ink underline underline-offset-4 hover:text-blush-600">Sign in</Link> to keep your wishlist and see it on your other devices.</p>
      )}
      <div className="mt-8">
        {error ? (
          <ErrorState message={error} onRetry={retry} />
        ) : failed ? (
          <ErrorState message="We couldn't load your wishlist." onRetry={retryWishlist} />
        ) : loading || (restoring && !products.length) ? (
          <ProductSkeletons />
        ) : products.length === 0 ? (
          <EmptyState title="Nothing saved yet">
            <p>Tap the heart on a product to save it for later.</p>
            <Link to="/products" className="btn btn-primary">Browse products</Link>
          </EmptyState>
        ) : (
          <>
            <p className="mb-6 text-sm text-ink-soft" role="status">{products.length} {products.length === 1 ? 'product' : 'products'}</p>
            <ProductGrid products={products} />
          </>
        )}
      </div>
    </div>
  );
}
