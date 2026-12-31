import { useEffect, useRef, useState } from 'react';
import { formatINR } from '../utils/format';

const HEIGHT = 200;
const orderCount = (n) => `${n} ${n === 1 ? 'order' : 'orders'}`;

// A round number at or above the highest value, and the lines up to it.
function ticksFor(highest) {
  const rough = Math.max(highest, 100) / 4;
  const unit = 10 ** Math.floor(Math.log10(rough));
  const step = [1, 2, 2.5, 5, 10].map((m) => m * unit).find((s) => s >= rough);
  return Array.from({ length: Math.ceil(Math.max(highest, 100) / step) + 1 }, (_, i) => i * step);
}

// Like ₹20K, ₹1.5L and ₹2Cr once the axis reaches 10,000. The step decides, so that all its labels look alike.
function shortINR(value, [, step], highest) {
  if (highest < 10000 || value === 0) return formatINR(value);
  const [size, letter] = step >= 1e7 ? [1e7, 'Cr'] : step >= 1e5 ? [1e5, 'L'] : [1e3, 'K'];
  return `₹${Number((value / size).toFixed(2))}${letter}`;
}

// bars: [{ key, label, name, sales, orders }], oldest first. label goes under the chart, name into the details.
export default function SalesChart({ title, bars, columnName }) {
  const [active, setActive] = useState(null);
  const plot = useRef(null);
  const ticks = ticksFor(Math.max(...bars.map((b) => b.sales)));
  const top = ticks[ticks.length - 1];
  const every = Math.ceil(bars.length / (bars.length > 7 ? 5 : 7)); // these fit on a phone
  const shown = active != null ? bars[active] : null;
  const center = (i) => ((i + 0.5) / bars.length) * 100;

  // After a tap the details stay until the next tap elsewhere.
  useEffect(() => {
    if (active == null) return undefined;
    const onDown = (e) => { if (!plot.current?.contains(e.target)) setActive(null); };
    document.addEventListener('pointerdown', onDown);
    return () => document.removeEventListener('pointerdown', onDown);
  }, [active]);

  const onKeyDown = (e) => {
    const last = bars.length - 1;
    const next = { ArrowLeft: Math.max(0, (active ?? bars.length) - 1), ArrowRight: Math.min(last, (active ?? -1) + 1), Home: 0, End: last }[e.key];
    if (next === undefined) return;
    e.preventDefault();
    setActive(next);
  };

  return (
    <figure className="rounded-3xl bg-white p-5 sm:p-6">
      <figcaption className="font-medium">{title}</figcaption>
      <div className="mt-8 flex">
        <div className="relative w-12 shrink-0 text-xs tabular-nums text-ink-mute" style={{ height: HEIGHT }} aria-hidden="true">
          {ticks.map((t) => <span key={t} className="absolute right-2 translate-y-1/2" style={{ bottom: `${(t / top) * 100}%` }}>{shortINR(t, ticks, top)}</span>)}
        </div>
        <div className="min-w-0 flex-1">
          <div ref={plot} role="group" tabIndex={0} aria-label={`${title}. Use the left and right arrow keys to read each bar.`} onKeyDown={onKeyDown} onFocus={(e) => e.target.matches(':focus-visible') && setActive((a) => a ?? bars.length - 1)} onBlur={() => setActive(null)} onPointerLeave={(e) => e.pointerType !== 'touch' && setActive(null)} className="relative" style={{ height: HEIGHT }}>
            {ticks.map((t) => <div key={t} className={`absolute inset-x-0 h-px ${t === 0 ? 'bg-ink/30' : 'bg-ink/10'}`} style={{ bottom: `${(t / top) * 100}%` }} />)}
            <div className="absolute inset-0 flex">
              {bars.map((b, i) => (
                <div key={b.key} onPointerEnter={() => setActive(i)} onPointerDown={() => setActive(i)} className="flex h-full min-w-0 flex-1 items-end justify-center px-px">
                  <div className={`w-full max-w-[24px] rounded-t ${active === i ? 'bg-blush-400' : 'bg-blush-600'}`} style={{ height: `${(b.sales / top) * 100}%`, minHeight: b.sales > 0 ? 2 : 0 }} />
                </div>
              ))}
            </div>
            {shown && (
              <div className="pointer-events-none absolute z-10 whitespace-nowrap rounded-xl border border-ink/10 bg-white px-3 py-2 text-sm shadow-lg" style={{ left: `${center(active)}%`, bottom: `calc(${Math.min((shown.sales / top) * 100, 75)}% + 8px)`, transform: `translateX(-${center(active)}%)` }}>
                <p className="font-semibold">{formatINR(shown.sales)}</p>
                <p className="text-ink-soft">{orderCount(shown.orders)}, {shown.name}</p>
              </div>
            )}
          </div>
          <div className="relative mt-2 h-4 text-xs text-ink-mute" aria-hidden="true">
            {bars.map((b, i) => (bars.length - 1 - i) % every === 0 && <span key={b.key} className="absolute -translate-x-1/2 whitespace-nowrap" style={{ left: `${center(i)}%` }}>{b.label}</span>)}
          </div>
        </div>
      </div>
      <p className="sr-only" role="status">{shown && `${shown.name}: ${formatINR(shown.sales)}, ${orderCount(shown.orders)}`}</p>
      <details className="mt-5 text-sm">
        <summary className="cursor-pointer text-ink-soft">Show as a table</summary>
        <table className="mt-3 w-full max-w-md tabular-nums">
          <thead><tr className="border-b border-ink/20 text-left"><th className="py-2 font-medium">{columnName}</th><th className="py-2 text-right font-medium">Sales</th><th className="py-2 text-right font-medium">Orders</th></tr></thead>
          <tbody>
            {[...bars].reverse().map((b) => <tr key={b.key} className="border-b border-ink/10"><td className="py-1.5">{b.name}</td><td className="py-1.5 text-right">{formatINR(b.sales)}</td><td className="py-1.5 text-right">{b.orders}</td></tr>)}
          </tbody>
        </table>
      </details>
    </figure>
  );
}
