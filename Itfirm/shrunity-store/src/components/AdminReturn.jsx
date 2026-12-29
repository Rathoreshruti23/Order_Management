import { useId, useState } from 'react';
import { formatINR } from '../utils/format';

const ACTIONS = { Approved: 'Approve return', Declined: 'Decline return', 'Refund due': 'Mark items as received', Refunded: 'Mark refund as sent' };

// A customer's return as an admin sees it. onChange(order, { status, note, restock, upiId }) moves it on.
export default function AdminReturn({ order, busy, onChange }) {
  const id = useId();
  const r = order.orderReturn;
  const cash = order.paymentMethod === 'COD';
  const [declining, setDeclining] = useState(false);
  const [note, setNote] = useState('');
  const [restock, setRestock] = useState(r.reason !== 'Damaged or faulty');
  const money = formatINR(r.refund);

  const act = (status) => {
    if (status === 'Declined' && !declining) return setDeclining(true);
    if (status === 'Refund due' && !cash && !window.confirm(`Mark the items as received? ${money} goes back to the customer right away.`)) return undefined;
    const question = cash
      ? `Have you sent ${money} to ${r.upiId}? The customer is told that it's on its way.`
      : `Razorpay normally sends this refund by itself. Only continue if its dashboard shows no refund for this order and you've sent ${money} another way. Otherwise the customer could be paid twice.`;
    if (status === 'Refunded' && !window.confirm(question)) return undefined;
    // The UPI ID is sent along so that the backend notices if the customer has just changed it
    return onChange(order, { status, note: note.trim(), restock, upiId: r.upiId });
  };

  return (
    <section className="mt-4 rounded-2xl bg-cream-100 p-4 text-sm" aria-label={`Return for order #${order.id}`}>
      <h3 className="font-sans font-medium">Return: {r.status.toLowerCase()}</h3>
      <ul className="mt-1">
        {order.items.map((it, i) => it.returnQuantity > 0 && <li key={i}>{it.returnQuantity} × {it.name}, size {it.size}, {it.color}</li>)}
      </ul>
      <p className="mt-1 break-words text-ink-soft">{r.reason}{r.details && `: ${r.details}`}</p>
      <p className="mt-1 break-words">Refund {money}{cash ? <> by UPI to <span className="font-medium">{r.upiId}</span></> : ' through Razorpay'}</p>
      {r.note && <p className="mt-1 break-words">Declined because: {r.note}</p>}
      {r.status === 'Refund due' && !cash && <p className="mt-1">{r.nextStatuses.length ? "Razorpay hasn't sent this refund for over an hour. We keep trying. If it can't be sent, pay the customer another way and mark it as sent." : 'Razorpay sends this refund within a few minutes.'}</p>}
      {r.nextStatuses.includes('Refund due') && !declining && (
        <label className="mt-3 flex cursor-pointer items-center gap-3">
          <input type="checkbox" checked={restock} onChange={(e) => setRestock(e.target.checked)} className="accent-blush-600" />Put the items back in stock when they arrive
        </label>
      )}
      {declining && (
        <div className="mt-3">
          <label htmlFor={`${id}-note`} className="mb-1.5 block font-medium">Why are you declining? The customer sees this.</label>
          <textarea id={`${id}-note`} rows={2} maxLength={500} value={note} onChange={(e) => setNote(e.target.value)} className="field" />
        </div>
      )}
      {r.nextStatuses.length > 0 && (
        <div className="mt-3 flex flex-wrap gap-2">
          {r.nextStatuses.filter((s) => !declining || s === 'Declined').map((s) => (
            <button key={s} type="button" disabled={busy || (declining && !note.trim())} onClick={() => act(s)} className={`btn ${s === 'Declined' && !declining ? 'btn-outline' : 'btn-primary'}`}>{ACTIONS[s]}</button>
          ))}
          {declining && <button type="button" onClick={() => setDeclining(false)} className="btn btn-outline">Back</button>}
        </div>
      )}
    </section>
  );
}
