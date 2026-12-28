import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Pencil, Plus, Trash2 } from 'lucide-react';
import SafeImage from '../components/SafeImage';
import { EmptyState, ErrorState, PageLoader } from '../components/StateViews';
import { useToast } from '../context/ToastContext';
import { categories } from '../data/categories';
import { adminProductService } from '../services/adminProductService';
import { getErrorMessage } from '../services/api';
import { formatINR } from '../utils/format';
import { totalStock } from '../utils/stock';

function StockNote({ product }) {
  const total = totalStock(product);
  if (total == null) return <span className="font-medium text-blush-600">Stock not set, so it never sells out</span>;
  if (total === 0) return <span className="font-medium text-blush-600">Sold out</span>;
  const gone = product.stock.filter((s) => s.quantity === 0).length;
  return <span className="text-ink-soft">{total} in stock{gone > 0 && `, ${gone} of ${product.stock.length} options sold out`}</span>;
}

const categoryName = (slug) => categories.find((c) => c.slug === slug)?.name || slug;

export default function AdminProducts() {
  const { push } = useToast();
  const [state, setState] = useState({ products: [], loading: true, error: '' });
  const [deletingId, setDeletingId] = useState(null);

  const load = useCallback(() => {
    setState((s) => ({ ...s, loading: true, error: '' }));
    adminProductService
      .list()
      .then((products) => setState({ products, loading: false, error: '' }))
      .catch((err) => setState({ products: [], loading: false, error: getErrorMessage(err, "We couldn't load the products.") }));
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const remove = async (product) => {
    if (!window.confirm(`Delete "${product.name}" from the store? This can't be undone.`)) return;
    setDeletingId(product.id);
    try {
      await adminProductService.remove(product.id);
      setState((s) => ({ ...s, products: s.products.filter((p) => p.id !== product.id) }));
      push(`${product.name} deleted.`);
    } catch (err) {
      push(getErrorMessage(err, `We couldn't delete ${product.name}.`), 'error');
    } finally {
      setDeletingId(null);
    }
  };

  return (
    <div className="container-page py-10">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <h1 className="section-title">Manage products</h1>
        <Link to="/admin/products/new" className="btn btn-primary"><Plus className="h-4 w-4" aria-hidden="true" />Add product</Link>
      </div>
      <div className="mt-8">
        {state.loading ? (
          <PageLoader label="Loading products…" />
        ) : state.error ? (
          <ErrorState message={state.error} onRetry={load} />
        ) : state.products.length === 0 ? (
          <EmptyState title="No products yet"><p>Products you add appear in the store straight away.</p></EmptyState>
        ) : (
          <ul className="divide-y divide-ink/10 rounded-3xl bg-white px-4 sm:px-6">
            {state.products.map((p) => (
              <li key={p.id} className="flex flex-wrap items-center gap-4 py-4">
                <SafeImage src={p.image} alt="" className="h-16 w-12 shrink-0 rounded-lg" />
                <div className="min-w-0 flex-1 basis-40">
                  <Link to={`/products/${p.id}`} className="font-medium hover:text-blush-600">{p.name}</Link>
                  <p className="text-sm text-ink-soft">{[categoryName(p.category), p.trending && 'Trending', p.isNew && 'New arrival'].filter(Boolean).join(', ')}</p>
                  <p className="text-sm"><StockNote product={p} /></p>
                </div>
                <p className="text-sm font-medium">
                  {formatINR(p.salePrice)}
                  {p.salePrice < p.price && <span className="ml-2 font-normal text-ink-mute line-through"><span className="sr-only">Original price </span>{formatINR(p.price)}</span>}
                </p>
                <div className="flex gap-2">
                  <Link to={`/admin/products/${p.id}`} className="btn btn-outline px-4 py-2"><Pencil className="h-4 w-4" aria-hidden="true" />Edit<span className="sr-only"> {p.name}</span></Link>
                  <button type="button" onClick={() => remove(p)} disabled={deletingId === p.id} className="btn btn-outline px-4 py-2"><Trash2 className="h-4 w-4" aria-hidden="true" />Delete<span className="sr-only"> {p.name}</span></button>
                </div>
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  );
}
