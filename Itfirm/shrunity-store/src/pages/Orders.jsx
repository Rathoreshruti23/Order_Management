import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import ConfirmEmailNotice from '../components/ConfirmEmailNotice';
import OrderStatusBadge from '../components/OrderStatusBadge';
import ReturnForm from '../components/ReturnForm';
import ReturnStatus from '../components/ReturnStatus';
import SafeImage from '../components/SafeImage';
import { EmptyState, ErrorState, PageLoader } from '../components/StateViews';
import { useToast } from '../context/ToastContext';
import { useAuth } from '../context/AuthContext';
import { describePayment, payOnline } from '../services/payOnline';
import { orderService } from '../services/orderService';
import { getErrorMessage } from '../services/api';
import { formatINR } from '../utils/format';

const PAYMENT_NOTES = { Paid: 'paid online', 'Refund due': 'refund on its way', Refunded: 'refunded' };

export default function Orders() {
  const [state, setState] = useState({ orders: [], loading: true, error: '' });

  const { push } = useToast();
  const { user } = useAuth();
  const [busyId, setBusyId] = useState(null);
  const [returningId, setReturningId] = useState(null);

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

  const replace = (updated) => setState((s) => ({ ...s, orders: s.orders.map((o) => (o.id === updated.id ? updated : o)) }));

  const cancel = async (order) => {
    if (!window.confirm(`Cancel order #${order.id}? This can't be undone.${order.paymentStatus === 'Paid' ? ` We'll refund ${formatINR(order.total)}.` : ''}`)) return;
    setBusyId(order.id);
    try {
      replace(await orderService.cancel(order.id));
      push(`Order #${order.id} cancelled.`);
    } catch (err) {
      push(getErrorMessage(err, "We couldn't cancel your order. Please try again."), 'error');
      if (err.response?.status === 400) load(); // it has probably shipped: show its new status
    } finally {
      setBusyId(null);
    }
  };

  const pay = async (order) => {
    setBusyId(order.id);
    try {
      const result = await payOnline(order.id, user);
      replace(result.order);
      push(...describePayment(result));
    } catch (err) {
      push(getErrorMessage(err, "We couldn't open the payment window. Please try again."), 'error');
      if (err.response?.status === 400) load();
    } finally {
      setBusyId(null);
    }
  };

  const returnSent = (updated) => {
    replace(updated);
    setReturningId(null);
    push('Return requested. We\'ll let you know here once we\'ve looked at it.');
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
                      {o.status === 'Delivered' && it.productId && <Link to={`/products/${it.productId}#reviews`} className="underline underline-offset-4 hover:text-blush-600">Review<span className="sr-only"> {it.name}</span></Link>}
                    </li>
                  ))}
                </ul>
                <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-ink/10 pt-3">
                  {o.cancellable ? <button type="button" onClick={() => cancel(o)} disabled={busyId === o.id} className="text-sm underline underline-offset-4 hover:text-red-700 disabled:opacity-60">Cancel order<span className="sr-only"> #{o.id}</span></button>
                    : o.returnBefore && returningId !== o.id ? <button type="button" onClick={() => setReturningId(o.id)} className="text-sm underline underline-offset-4">Return items<span className="sr-only"> of order #{o.id}</span> until {new Date(o.returnBefore).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', timeZone: 'Asia/Kolkata' })}</button> : <span />}
                  <p className="font-semibold">Total {formatINR(o.total)}{PAYMENT_NOTES[o.paymentStatus] && <span className="font-normal text-ink-soft">, {PAYMENT_NOTES[o.paymentStatus]}</span>}{o.couponCode && <span className="block text-right text-sm font-normal text-ink-soft">{formatINR(o.discount)} off with {o.couponCode}</span>}</p>
                </div>
                {returningId === o.id && <ReturnForm order={o} onDone={returnSent} onCancel={() => setReturningId(null)} />}
                {o.orderReturn && <ReturnStatus order={o} onChange={replace} />}
                {o.payBefore && (
                  <div className="mt-4 flex flex-wrap items-center justify-between gap-3 rounded-2xl bg-amber-50 p-4 text-sm">
                    <p>Pay by {new Date(o.payBefore).toLocaleTimeString('en-IN', { timeStyle: 'short' })} to keep these items.</p>
                    <button type="button" onClick={() => pay(o)} disabled={busyId === o.id} className="btn btn-primary">Pay now<span className="sr-only"> for order #{o.id}</span></button>
                  </div>
                )}
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  );
}
