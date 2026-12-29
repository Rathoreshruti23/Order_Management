import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import ConfirmEmailNotice from '../components/ConfirmEmailNotice';
import OrderStatusBadge from '../components/OrderStatusBadge';
import SafeImage from '../components/SafeImage';
import { EmptyState, ErrorState, PageLoader } from '../components/StateViews';
import { useToast } from '../context/ToastContext';
import { orderService } from '../services/orderService';
import { getErrorMessage } from '../services/api';
import { formatINR } from '../utils/format';

export default function Orders() {
  const [state, setState] = useState({ orders: [], loading: true, error: '' });

  const { push } = useToast();
  const [cancellingId, setCancellingId] = useState(null);

  const load = useCallback(() => {
    setState((s) => ({ ...s, loading: true, error: '' }));
    orderService
      .list()
      .then((orders) => setState({ orders, loading: false, error: '' }))
      .catch((err) => setState({ orders: [], loading: false, error: getErrorMessage(err, "We couldn't load your orders.") }));
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const cancel = async (order) => {
    if (!window.confirm(`Cancel order #${order.id}? This can't be undone.`)) return;
    setCancellingId(order.id);
    try {
      const updated = await orderService.cancel(order.id);
      setState((s) => ({ ...s, orders: s.orders.map((o) => (o.id === updated.id ? updated : o)) }));
      push(`Order #${order.id} cancelled.`);
    } catch (err) {
      push(getErrorMessage(err, "We couldn't cancel your order. Please try again."), 'error');
      if (err.response?.status === 400) load(); // it has probably shipped: show its new status
    } finally {
      setCancellingId(null);
    }
  };

  return (
    <div className="container-page max-w-3xl py-10">
      <h1 className="section-title">Your orders</h1>
      <ConfirmEmailNotice />
      <div className="mt-8">
        {state.loading ? (
          <PageLoader label="Loading orders…" />
        ) : state.error ? (
          <ErrorState message={state.error} onRetry={load} />
        ) : state.orders.length === 0 ? (
          <EmptyState title="No orders yet">
            <p>When you place an order, it shows up here.</p>
            <Link to="/products" className="btn btn-primary">Start shopping</Link>
          </EmptyState>
        ) : (
          <ul className="space-y-5">
            {state.orders.map((o) => (
              <li key={o.id} className="rounded-3xl bg-white p-5 sm:p-6">
                <div className="flex flex-wrap items-center justify-between gap-2 text-sm">
                  <p><span className="font-medium">Order #{o.id}</span>{o.createdAt && <span className="text-ink-soft"> placed {new Date(o.createdAt).toLocaleDateString('en-IN')}</span>}</p>
                  <OrderStatusBadge status={o.status} />
                </div>
                <ul className="mt-4 space-y-3">
                  {o.items?.map((it, i) => (
                    <li key={i} className="flex items-center gap-3 text-sm">
                      <SafeImage src={it.image} alt={it.name} className="h-16 w-12 rounded-lg" />
                      <span className="flex-1">{it.name}<span className="block text-ink-soft">Size {it.size}, {it.color}, qty {it.quantity}</span></span>
                    </li>
                  ))}
                </ul>
                <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-ink/10 pt-3">
                  {o.cancellable ? <button type="button" onClick={() => cancel(o)} disabled={cancellingId === o.id} className="text-sm underline underline-offset-4 hover:text-red-700 disabled:opacity-60">Cancel order<span className="sr-only"> #{o.id}</span></button> : <span />}
                  <p className="font-semibold">Total {formatINR(o.total)}</p>
                </div>
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  );
}
