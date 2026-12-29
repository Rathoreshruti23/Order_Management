import { formatINR } from '../utils/format';

// Where a customer's return is.
export default function ReturnStatus({ order }) {
  const r = order.orderReturn;
  const cash = order.paymentMethod === 'COD';
  const money = formatINR(r.refund);
  const items = order.items.filter((it) => it.returnQuantity).map((it) => `${it.returnQuantity} × ${it.name}`).join(', ');
  const text = {
    Requested: "We're looking at your request and will let you know here.",
    Approved: `Approved. Pack the items unused, with their tags, and we'll contact you about getting them back. We'll refund ${money} once they arrive.`,
    'Refund due': `Your items have arrived. We're sending ${money} to ${cash ? r.upiId : 'the way you paid'}.`,
    Refunded: `We've refunded ${money} to ${cash ? r.upiId : 'the way you paid. It usually arrives within 5 to 7 working days'}.`,
    Declined: `We couldn't accept this return: ${r.note}`,
  }[r.status];

  return (
    <div className="mt-4 rounded-2xl bg-cream-100 p-4 text-sm">
      <p className="font-medium">Return of {items}</p>
      <p className="mt-1 break-words">{text}</p>
    </div>
  );
}
