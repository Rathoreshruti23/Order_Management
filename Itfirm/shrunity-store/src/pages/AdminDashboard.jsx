import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import SafeImage from '../components/SafeImage';
import SalesChart from '../components/SalesChart';
import { ErrorState, PageLoader } from '../components/StateViews';
import { getErrorMessage } from '../services/api';
import { dashboardService } from '../services/dashboardService';
import { formatINR } from '../utils/format';

const PERIODS = [{ days: 7, label: 'Last 7 days' }, { days: 30, label: 'Last 30 days' }, { days: 91, label: 'Last 13 weeks' }];
const plural = (n, one, many) => `${n.toLocaleString('en-IN')} ${n === 1 ? one : many}`;
const dayAndMonth = (date) => new Date(`${date}T00:00`).toLocaleDateString('en-IN', { day: 'numeric', month: 'short' });

// One bar a day, or one a week if there are many days.
function toBars(days) {
  if (days.length <= 31) {
    return days.map((d) => ({
      key: d.date, label: dayAndMonth(d.date), sales: d.sales, orders: d.orders,
      name: new Date(`${d.date}T00:00`).toLocaleDateString('en-IN', { weekday: 'short', day: 'numeric', month: 'short' }),
    }));
  }
  const weeks = [];
  for (let i = 0; i < days.length; i += 7) {
    const week = days.slice(i, i + 7);
    const sum = (field) => week.reduce((total, d) => total + d[field], 0);
    weeks.push({ key: week[0].date, label: dayAndMonth(week[0].date), name: `${dayAndMonth(week[0].date)} to ${dayAndMonth(week[week.length - 1].date)}`, sales: sum('sales'), orders: sum('orders') });
  }
  return weeks;
}

function change(now, before, days) {
  if (!before) return now ? `None in the ${days} days before` : '';
  const percent = Math.round(((now - before) / before) * 100);
  if (percent === 0) return `Same as the ${days} days before`;
  return `${percent > 0 ? '▲' : '▼'} ${Math.abs(percent).toLocaleString('en-IN')}% ${percent > 0 ? 'more' : 'less'} than the ${days} days before`;
}

function Tile({ label, value, note }) {
  return (
    <div className="rounded-3xl bg-white p-4 sm:p-5">
      <p className="text-sm text-ink-soft">{label}</p>
      <p className="mt-1 whitespace-nowrap text-xl font-semibold sm:text-3xl">{value}</p>
      {note && <p className="mt-1 text-xs text-ink-soft">{note}</p>}
    </div>
  );
}

function ProductRow({ product, to, children }) {
  return (
    <li className="flex items-center gap-4 py-3">
      <SafeImage src={product.image} alt="" className="h-14 w-11 shrink-0 rounded-lg" />
      <div className="min-w-0 flex-1 text-sm">
        {to ? <Link to={to} className="break-words font-medium hover:text-blush-600">{product.name}</Link> : <p className="break-words font-medium">{product.name}</p>}
        {children}
      </div>
    </li>
  );
}

export default function AdminDashboard() {
  const [params, setParams] = useSearchParams();
  const period = PERIODS.find((p) => String(p.days) === params.get('days')) || PERIODS[1];
  const [state, setState] = useState({ data: null, days: null, error: '' }); // days: the period that data is about
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let cancelled = false;
    dashboardService
      .get(period.days)
      .then((data) => !cancelled && setState({ data, days: period.days, error: '' }))
      .catch((err) => !cancelled && setState({ data: null, days: null, error: getErrorMessage(err, "We couldn't load the dashboard.") }));
    return () => { cancelled = true; };
  }, [period.days, attempt]);

  const { data, days, error } = state;
  const retry = () => { setState({ data: null, days: null, error: '' }); setAttempt((n) => n + 1); };
  const pill = (active) => `rounded-full border px-4 py-1.5 text-sm font-medium ${active ? 'border-ink bg-ink text-white' : 'border-ink/25 hover:border-ink'}`;
  const bars = data && toBars(data.days);
  const most = data?.bestSellers[0]?.pieces;

  return (
    <div className="container-page max-w-5xl py-10">
      <h1 className="section-title">Dashboard</h1>
      {data && (
        <ul className="mt-4 flex flex-wrap gap-x-6 gap-y-2 text-sm">
          <li>{data.toShip > 0 ? <Link to="/admin/orders?status=Placed" className="font-medium underline underline-offset-4 hover:text-blush-600">{plural(data.toShip, 'order', 'orders')} to ship</Link> : 'No orders to ship'}</li>
          <li>{data.returnsToHandle > 0 ? <Link to="/admin/orders?status=returns" className="font-medium underline underline-offset-4 hover:text-blush-600">{plural(data.returnsToHandle, 'return', 'returns')} to handle</Link> : 'No returns to handle'}</li>
        </ul>
      )}
      <div className="mt-6 flex flex-wrap gap-2" role="group" aria-label="Period">
        {PERIODS.map((p) => <button key={p.days} type="button" onClick={() => setParams({ days: String(p.days) })} aria-pressed={p === period} className={pill(p === period)}>{p.label}</button>)}
      </div>
      {error ? <div className="mt-8"><ErrorState message={error} onRetry={retry} /></div> : !data ? <PageLoader label="Loading the dashboard…" /> : (
        <div className={`mt-6 space-y-6 transition-opacity ${days !== period.days ? 'opacity-50' : ''}`} aria-busy={days !== period.days}>
          <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
            <Tile label="Sales" value={formatINR(data.sales)} note={change(data.sales, data.previousSales, days)} />
            <Tile label="Orders" value={data.orders.toLocaleString('en-IN')} note={change(data.orders, data.previousOrders, days)} />
            <Tile label="Average order" value={data.orders ? formatINR(data.sales / data.orders) : '–'} />
            <Tile label="Refunded for returns" value={formatINR(data.refunds)} note="For items that came back in these days. Not taken off the sales" />
          </div>
          <SalesChart key={days} title={days > 31 ? 'Sales per week' : 'Sales per day'} columnName={days > 31 ? 'Week' : 'Day'} bars={bars} />
          <p className="text-sm text-ink-soft">Sales are what customers pay, with shipping and after coupons. Cash on delivery counts from the day it was ordered. Cancelled and unpaid orders don&apos;t count.</p>
          <div className="grid items-start gap-6 md:grid-cols-2">
            <section className="rounded-3xl bg-white p-5 sm:p-6" aria-labelledby="best-sellers">
              <h2 id="best-sellers" className="font-sans font-medium">Best sellers</h2>
              {data.bestSellers.length === 0 ? <p className="mt-3 text-sm text-ink-soft">Nothing sold in these days.</p> : (
                <ol className="mt-2 divide-y divide-ink/10">
                  {data.bestSellers.map((p) => (
                    <ProductRow key={p.productId} product={p} to={p.inStore && `/products/${p.productId}`}>
                      <div className="mt-1.5 flex items-center gap-2">
                        <div className="min-w-0 flex-1"><div className="h-2 rounded-r bg-blush-600" style={{ width: `${(p.pieces / most) * 100}%` }} /></div>
                        <span className="w-20 shrink-0 whitespace-nowrap text-right tabular-nums">{plural(p.pieces, 'piece', 'pieces')}</span>
                      </div>
                    </ProductRow>
                  ))}
                </ol>
              )}
            </section>
            <section className="rounded-3xl bg-white p-5 sm:p-6" aria-labelledby="low-stock">
              <h2 id="low-stock" className="font-sans font-medium">Running low now</h2>
              {data.lowStock.length === 0 ? <p className="mt-3 text-sm text-ink-soft">Nothing is running low.</p> : (
                <>
                  <ul className="mt-2 divide-y divide-ink/10">
                    {data.lowStock.map((p) => (
                      <ProductRow key={p.productId} product={p} to={`/admin/products/${p.productId}`}>
                        <p className="mt-0.5 text-ink-soft">{[p.soldOut > 0 && `${p.soldOut} sold out`, p.low > 0 && `${p.low} with 5 or fewer left`].filter(Boolean).join(', ')}</p>
                      </ProductRow>
                    ))}
                  </ul>
                  <p className="mt-3 text-xs text-ink-soft">Counted by size and colour.{data.lowStockProducts > data.lowStock.length && ` ${plural(data.lowStockProducts - data.lowStock.length, 'more product is', 'more products are')} running low too.`}</p>
                </>
              )}
            </section>
          </div>
        </div>
      )}
    </div>
  );
}
