import { useState } from 'react';
import Field from './Field';
import { orderService } from '../services/orderService';
import { getErrorMessage } from '../services/api';
import { formatINR } from '../utils/format';
import { isUpiId, UPI_HELP } from '../utils/upi';

// Where a customer's return is. onChange gets the order after its UPI ID was corrected.
export default function ReturnStatus({ order, onChange }) {
  const r = order.orderReturn;
  const cash = order.paymentMethod === 'COD';
  const money = formatINR(r.refund);
  const items = order.items.filter((it) => it.returnQuantity).map((it) => `${it.returnQuantity} × ${it.name}`).join(', ');
  const refunded = cash ? ` to ${r.upiId}` : r.refundedByHand ? '' : ' to the way you paid. It usually arrives within 5 to 7 working days';
  const text = {
    Requested: "We're looking at your request and will let you know here.",
    Approved: `Approved. Pack the items unused, with their tags, and we'll contact you about getting them back. We'll refund ${money} once they arrive.`,
    'Refund due': `Your items have arrived. We're sending ${money}${cash ? '' : ' to the way you paid'}.`,
    Refunded: `We've refunded ${money}${refunded}.`,
    Declined: `We couldn't accept this return: ${r.note}`,
  }[r.status];

  return (
    <div className="mt-4 rounded-2xl bg-cream-100 p-4 text-sm">
      <p className="font-medium">Return of {items}</p>
      <p className="mt-1 break-words">{text}</p>
      {cash && !['Refunded', 'Declined'].includes(r.status) && <UpiId order={order} onChange={onChange} />}
    </div>
  );
}

function UpiId({ order, onChange }) {
  const { upiId } = order.orderReturn;
  const [typed, setTyped] = useState(null); // null while not editing
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const save = async (e) => {
    e.preventDefault();
    if (!isUpiId(typed)) return setError(UPI_HELP);
    setBusy(true);
    setError('');
    try {
      onChange(await orderService.changeUpiId(order.id, typed));
      return setTyped(null);
    } catch (err) {
      return setError(getErrorMessage(err, "We couldn't change your UPI ID. Please try again."));
    } finally {
      setBusy(false);
    }
  };

  if (typed === null) {
    return <p className="mt-2 break-words">Refund goes to <span className="font-medium">{upiId}</span>. <button type="button" onClick={() => setTyped(upiId)} className="underline underline-offset-4">Change<span className="sr-only"> UPI ID</span></button></p>;
  }
  return (
    <form onSubmit={save} noValidate className="mt-3 space-y-3">
      <Field label="UPI ID for your refund" name="upiId" maxLength={100} autoComplete="off" error={error} value={typed} onChange={(e) => setTyped(e.target.value)} />
      <div className="flex flex-wrap gap-3">
        <button type="submit" disabled={busy} className="btn btn-primary">{busy ? 'Saving…' : 'Save'}</button>
        <button type="button" onClick={() => { setTyped(null); setError(''); }} className="btn btn-outline">Close</button>
      </div>
    </form>
  );
}
