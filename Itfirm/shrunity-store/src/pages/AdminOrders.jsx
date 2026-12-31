import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import AdminReturn from '../components/AdminReturn';
import OrderStatusBadge from '../components/OrderStatusBadge';
import { EmptyState, ErrorState, PageLoader } from '../components/StateViews';
import { useToast } from '../context/ToastContext';
import { adminOrderService } from '../services/adminOrderService';
import { getErrorMessage } from '../services/api';
import { formatINR } from '../utils/format';

const STATUSES = ['Awaiting payment', 'Placed', 'Shipped', 'Delivered', 'Cancelled'];
const RETURNS = 'returns'; // in the address, instead of a status: returns that need something done
const ACTIONS = { Shipped: 'Mark as shipped', Delivered: 'Mark as delivered', Cancelled: 'Cancel order' };

function OrderCard({ order, busy, onChange, onReturnChange }) {
  const a = order.shippingAddress;
  return (
    <li className="rounded-3xl bg-white p-5 sm:p-6">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="font-sans text-sm font-medium">Order #{order.id}<span className="font-normal text-ink-soft"> placed {new Date(order.createdAt).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' })}</span></h2>
        <OrderStatusBadge status={order.status} />
      </div>
      <div className="mt-4 grid gap-5 text-sm sm:grid-cols-2">
        <div>
          <h3 className="font-sans font-medium">Items</h3>
          <ul className="mt-1 space-y-1.5">
            {order.items.map((it, i) => (
              <li key={i}>{it.quantity} × {it.name}<span className="block text-ink-soft">Size {it.size}, {it.color}, {formatINR(it.price)} each</span></li>
            ))}
          </ul>
        </div>
        <div>
          <h3 className="font-sans font-medium">Deliver to</h3>
          <address className="mt-1 break-words not-italic text-ink-soft">
            {a.fullName}<br />{a.line1}<br />{a.city}, {a.state} {a.pincode}<br />{a.phone}<br />{order.customerEmail}
          </address>
        </div>
      </div>
      <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-ink/10 pt-4">
        <p className="text-sm"><span className="font-semibold">Total {formatINR(order.total)}</span><span className="text-ink-soft">, {order.shippingFee ? `including ${formatINR(order.shippingFee)} shipping` : 'free shipping'}, {order.couponCode && `${formatINR(order.discount)} off with ${order.couponCode}, `}{order.paymentMethod === 'COD' ? 'cash on delivery' : `online payment: ${order.paymentStatus.toLowerCase()}`}</span></p>
        <div className="flex flex-wrap gap-2">
          {order.nextStatuses.map((s) => (
            <button key={s} type="button" disabled={busy} onClick={() => onChange(order, s)} className={`btn ${s === 'Cancelled' ? 'btn-outline' : 'btn-primary'}`}>{ACTIONS[s] || s}<span className="sr-only"> #{order.id}</span></button>
          ))}
        </div>
      </div>
      {order.orderReturn && <AdminReturn key={order.orderReturn.status} order={order} busy={busy} onChange={onReturnChange} />}
    </li>
  );
}

export default function AdminOrders() {
  const { push } = useToast();
  const [params, setParams] = useSearchParams();
  const status = params.get('status') || '';
  const page = Math.max(0, (Number(params.get('page')) || 1) - 1);
  const [state, setState] = useState({ data: null, error: '' });
  const [attempt, setAttempt] = useState(0);
  const [busyId, setBusyId] = useState(null);

  useEffect(() => {
    let cancelled = false;
    setState({ data: null, error: '' });
    (status === RETURNS ? adminOrderService.listReturns({ page }) : adminOrderService.list({ status, page }))
      .then((data) => !cancelled && setState({ data, error: '' }))
      .catch((err) => !cancelled && setState({ data: null, error: getErrorMessage(err, "We couldn't load the orders.") }));
    return () => { cancelled = true; };
  }, [status, page, attempt]);

  const reload = () => setAttempt((n) => n + 1);
  const show = (nextStatus, nextPage = 0) => {
    const next = new URLSearchParams();
    if (nextStatus) next.set('status', nextStatus);
    if (nextPage > 0) next.set('page', String(nextPage + 1));
    setParams(next);
  };

  const replace = (updated) => setState((s) => ({ ...s, data: s.data && { ...s.data, content: s.data.content.map((o) => (o.id === updated.id ? updated : o)) } }));

  const change = async (order, nextStatus) => {
    if (nextStatus === 'Cancelled' && !window.confirm(`Cancel order #${order.id}? This can't be undone. ${order.status === 'Shipped' ? "Its items won't go back into stock: add them by editing the products once the parcel returns." : 'Its items go back into stock.'}${order.paymentStatus === 'Paid' ? ` The customer gets ${formatINR(order.total)} back.` : ''}`)) return;
    setBusyId(order.id);
    try {
      replace(await adminOrderService.updateStatus(order.id, nextStatus));
      push(`Order #${order.id} is now ${nextStatus.toLowerCase()}.`);
    } catch (err) {
      push(getErrorMessage(err, `We couldn't update order #${order.id}.`), 'error');
      // The order may have changed since the page loaded, for example if the customer cancelled it.
      if (err.response?.status === 400) reload();
    } finally {
      setBusyId(null);
    }
  };

  const changeReturn = async (order, change) => {
    setBusyId(order.id);
    try {
      replace(await adminOrderService.updateReturn(order.id, change));
      push(`Return for order #${order.id} updated.`);
    } catch (err) {
      push(getErrorMessage(err, `We couldn't update the return for order #${order.id}.`), 'error');
      if (err.response?.status === 400) reload();
    } finally {
      setBusyId(null);
    }
  };

  const { data, error } = state;
  const pill = (active) => `rounded-full border px-4 py-1.5 text-sm font-medium ${active ? 'border-ink bg-ink text-white' : 'border-ink/25 hover:border-ink'}`;

  return (
    <div className="container-page max-w-4xl py-10">
      <h1 className="section-title">Manage orders</h1>
      <div className="mt-6 flex flex-wrap gap-2" role="group" aria-label="Filter by status">
        <button type="button" onClick={() => show('')} aria-pressed={!status} className={pill(!status)}>All</button>
        {STATUSES.map((s) => <button key={s} type="button" onClick={() => show(s)} aria-pressed={status === s} className={pill(status === s)}>{s}</button>)}
        <button type="button" onClick={() => show(RETURNS)} aria-pressed={status === RETURNS} className={pill(status === RETURNS)}>Returns to handle</button>
      </div>
      <div className="mt-8">
        {error ? (
          <ErrorState message={error} onRetry={reload} />
        ) : !data ? (
          <PageLoader label="Loading orders…" />
        ) : data.content.length === 0 ? (
          <EmptyState title={status === RETURNS ? 'No returns to handle' : status ? `No ${status.toLowerCase()} orders` : 'No orders here'}>
            {page > 0 ? <button type="button" onClick={() => show(status)} className="btn btn-outline">Go to the first page</button> : <p>{status === RETURNS ? 'Returns appear here when customers ask for them.' : 'Orders appear here when customers place them.'}</p>}
          </EmptyState>
        ) : (
          <>
            <p className="mb-4 text-sm text-ink-soft" role="status">{data.totalElements} {data.totalElements === 1 ? 'order' : 'orders'}</p>
            <ul className="space-y-5">
              {data.content.map((o) => <OrderCard key={o.id} order={o} busy={busyId === o.id} onChange={change} onReturnChange={changeReturn} />)}
            </ul>
            {data.totalPages > 1 && (
              <nav aria-label="Pages" className="mt-8 flex items-center justify-center gap-4 text-sm">
                <button type="button" disabled={page === 0} onClick={() => show(status, page - 1)} className="btn btn-outline">Newer</button>
                <span>Page {page + 1} of {data.totalPages}</span>
                <button type="button" disabled={page + 1 >= data.totalPages} onClick={() => show(status, page + 1)} className="btn btn-outline">Older</button>
              </nav>
            )}
          </>
        )}
      </div>
    </div>
  );
}
