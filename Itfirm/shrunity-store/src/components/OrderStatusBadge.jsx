const STYLES = {
  'Awaiting payment': 'bg-amber-100',
  Placed: 'bg-blush-100',
  Shipped: 'bg-sky-100',
  Delivered: 'bg-green-100',
  Cancelled: 'bg-ink/10 text-ink-soft',
};

export default function OrderStatusBadge({ status }) {
  return <p className={`rounded-full px-3 py-1 text-sm font-medium ${STYLES[status] || 'bg-blush-100'}`}>{status}</p>;
}
