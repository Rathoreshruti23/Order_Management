import { useId, useState } from 'react';
import Field from './Field';
import { orderService } from '../services/orderService';
import { getErrorMessage } from '../services/api';
import { formatINR } from '../utils/format';
import { isUpiId, UPI_HELP } from '../utils/upi';

// Keep in step with ReturnRequest.java
const REASONS = ["Doesn't fit", 'Not as described', 'Damaged or faulty', 'Wrong item', 'Changed my mind'];

// Asks to send items of a delivered order back.
export default function ReturnForm({ order, onDone, onCancel }) {
  const id = useId();
  const [quantities, setQuantities] = useState(() => order.items.map(() => 0));
  const [form, setForm] = useState({ reason: '', details: '', upiId: '' });
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const cash = order.paymentMethod === 'COD';
  const priceOf = (counts) => order.items.reduce((sum, it, i) => sum + it.price * counts[i], 0);
  const chosen = priceOf(quantities);
  // Less their share of the coupon. Keep in step with CustomerOrder.paidFor
  const refund = chosen - Math.floor((chosen * (order.discount || 0)) / priceOf(order.items.map((it) => it.quantity)));
  const setQuantity = (line, quantity) => setQuantities((all) => all.map((q, i) => (i === line ? quantity : q)));
  const set = (name) => (e) => setForm((f) => ({ ...f, [name]: e.target.value }));

  const submit = async (e) => {
    e.preventDefault();
    if (!refund) return setError('Choose what you want to return.');
    if (!form.reason) return setError('Choose a reason.');
    if (cash && !isUpiId(form.upiId)) return setError(UPI_HELP);
    setBusy(true);
    setError('');
    try {
      const items = quantities.map((quantity, line) => ({ line, quantity })).filter((l) => l.quantity > 0);
      return onDone(await orderService.requestReturn(order.id, { items, ...form }));
    } catch (err) {
      setBusy(false);
      return setError(getErrorMessage(err, "We couldn't send your request. Please try again."));
    }
  };

  return (
    <form onSubmit={submit} noValidate className="mt-4 space-y-4 rounded-2xl bg-cream-100 p-4 text-sm" aria-label={`Return items of order #${order.id}`}>
      <fieldset>
        <legend className="font-medium">What do you want to return?</legend>
        {order.items.map((it, line) => (
          <div key={line} className="mt-2 flex flex-wrap items-center justify-between gap-2">
            <label className="flex cursor-pointer items-center gap-3">
              <input type="checkbox" checked={quantities[line] > 0} onChange={(e) => setQuantity(line, e.target.checked ? it.quantity : 0)} className="accent-blush-600" />
              <span>{it.name}, size {it.size}, {it.color}</span>
            </label>
            {it.quantity > 1 && quantities[line] > 0 && (
              <select aria-label={`How many of ${it.name}`} value={quantities[line]} onChange={(e) => setQuantity(line, Number(e.target.value))} className="field w-auto py-1.5">
                {Array.from({ length: it.quantity }, (_, i) => <option key={i} value={i + 1}>{i + 1} of {it.quantity}</option>)}
              </select>
            )}
          </div>
        ))}
      </fieldset>
      <div>
        <label htmlFor={`${id}-reason`} className="mb-1.5 block font-medium">Reason</label>
        <select id={`${id}-reason`} value={form.reason} onChange={set('reason')} className="field">
          <option value="">Choose a reason</option>
          {REASONS.map((r) => <option key={r}>{r}</option>)}
        </select>
      </div>
      <div>
        <label htmlFor={`${id}-details`} className="mb-1.5 block font-medium">Details (optional)</label>
        <textarea id={`${id}-details`} rows={2} maxLength={500} value={form.details} onChange={set('details')} className="field" />
      </div>
      {cash && <Field label="UPI ID for your refund" name="upiId" maxLength={100} placeholder="name@bank" autoComplete="off" hint="You paid in cash, so we'll send the money here." value={form.upiId} onChange={set('upiId')} />}
      <p>{refund > 0 && <span className="font-medium">Refund: {formatINR(refund)}{order.discount > 0 && ', after your coupon'}. </span>}Items need to be unused, with their tags. Shipping isn&apos;t refunded. You can ask once per order, so include everything you want to return.</p>
      {error && <p className="rounded-xl bg-red-50 p-3 text-red-900" role="alert">{error}</p>}
      <div className="flex flex-wrap gap-3">
        <button type="submit" disabled={busy} className="btn btn-primary">{busy ? 'Sending…' : 'Ask for a return'}</button>
        <button type="button" onClick={onCancel} className="btn btn-outline">Close</button>
      </div>
    </form>
  );
}
