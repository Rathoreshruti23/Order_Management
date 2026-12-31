import { useCallback, useEffect, useState } from 'react';
import Field from '../components/Field';
import { EmptyState, ErrorState, PageLoader } from '../components/StateViews';
import { useToast } from '../context/ToastContext';
import { getErrorMessage } from '../services/api';
import { couponService } from '../services/couponService';
import { formatINR } from '../utils/format';

const EMPTY = { code: '', type: 'percent', value: '', maxDiscount: '', minOrder: '', lastDay: '', maxUses: '' };
const today = () => new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' }); // like 2027-01-31
const number = (text) => (text.trim() ? Number(text) : null);

function describe(c) {
  return [
    c.percent ? `${c.percent}% off${c.maxDiscount ? `, at most ${formatINR(c.maxDiscount)}` : ''}` : `${formatINR(c.amount)} off`,
    c.minOrder > 0 && `orders from ${formatINR(c.minOrder)}`,
    c.lastDay && `until ${new Date(`${c.lastDay}T00:00`).toLocaleDateString('en-IN', { dateStyle: 'medium' })}`,
  ].filter(Boolean).join(', ');
}

export default function AdminCoupons() {
  const { push } = useToast();
  const [state, setState] = useState({ coupons: null, error: '' });
  const [form, setForm] = useState(EMPTY);
  const [formError, setFormError] = useState('');
  const [saving, setSaving] = useState(false);
  const [busyId, setBusyId] = useState(null);

  const load = useCallback(async () => {
    try {
      setState({ coupons: await couponService.list(), error: '' });
    } catch (err) {
      setState({ coupons: null, error: getErrorMessage(err, "We couldn't load the coupons.") });
    }
  }, []);
  useEffect(() => { load(); }, [load]);

  const bind = (name) => ({ name, value: form[name], autoComplete: 'off', onChange: (e) => setForm((f) => ({ ...f, [name]: e.target.value })) });
  const percent = form.type === 'percent';

  const create = async (e) => {
    e.preventDefault();
    const numbers = { value: number(form.value), maxDiscount: percent ? number(form.maxDiscount) : null, minOrder: number(form.minOrder), maxUses: number(form.maxUses) };
    if (Object.values(numbers).some((n) => n !== null && !Number.isInteger(n))) {
      setFormError('Use whole numbers, without commas or symbols.');
      return;
    }
    const { value, ...rest } = numbers;
    setSaving(true);
    setFormError('');
    try {
      const made = await couponService.create({ code: form.code, [percent ? 'percent' : 'amount']: value, ...rest, lastDay: form.lastDay || null });
      push(`${made.code} is ready to use.`);
      setForm(EMPTY);
      load();
    } catch (err) {
      setFormError(getErrorMessage(err, "We couldn't create the coupon. Please try again."));
    } finally {
      setSaving(false);
    }
  };

  const run = async (coupon, action, done) => {
    setBusyId(coupon.id);
    try {
      await action();
      push(done);
    } catch (err) {
      push(getErrorMessage(err, "We couldn't change that coupon. Please try again."), 'error');
    }
    await load();
    setBusyId(null);
  };
  const remove = (c) => window.confirm(`Delete ${c.code}?`) && run(c, () => couponService.remove(c.id), `${c.code} is deleted.`);
  const toggle = (c) => run(c, () => couponService.setActive(c.id, !c.active), c.active ? `${c.code} is switched off.` : `${c.code} works again.`);

  const { coupons, error } = state;
  if (error) return <div className="container-page py-10"><ErrorState message={error} onRetry={load} /></div>;
  if (!coupons) return <PageLoader label="Loading coupons…" />;

  return (
    <div className="container-page max-w-3xl py-10">
      <h1 className="section-title">Coupons</h1>
      <p className="mt-2 text-ink-soft">Each customer can use a coupon once. Cancelled orders don&apos;t count.</p>
      <form onSubmit={create} noValidate className="mt-8 space-y-5 rounded-3xl bg-white p-5 sm:p-6">
        <h2 className="font-display text-2xl font-semibold">New coupon</h2>
        <Field label="Code" maxLength={20} placeholder="WELCOME10" hint="3 to 20 letters and numbers. Capitals don't matter." {...bind('code')} />
        <fieldset>
          <legend className="mb-1.5 text-sm font-medium">Discount</legend>
          <div className="flex flex-wrap gap-x-6 gap-y-2 text-sm">
            {[['percent', 'Percentage'], ['amount', 'Fixed amount']].map(([value, label]) => (
              <label key={value} className="flex cursor-pointer items-center gap-2"><input type="radio" name="type" value={value} checked={form.type === value} onChange={bind('type').onChange} className="accent-blush-600" />{label}</label>
            ))}
          </div>
        </fieldset>
        <div className="grid gap-5 sm:grid-cols-2">
          <Field label={percent ? 'Percent off' : 'Rupees off'} inputMode="numeric" {...bind('value')} />
          {percent && <Field label="At most, in rupees (optional)" inputMode="numeric" {...bind('maxDiscount')} />}
          <Field label={`Minimum order, in rupees${percent ? ' (optional)' : ''}`} inputMode="numeric" {...bind('minOrder')} />
          <Field label="Last day (optional)" type="date" min={today()} {...bind('lastDay')} />
          <Field label="Total uses (optional)" inputMode="numeric" hint="For all customers together." {...bind('maxUses')} />
        </div>
        {formError && <p className="rounded-xl bg-red-50 p-3 text-sm text-red-900" role="alert">{formError}</p>}
        <button type="submit" disabled={saving} className="btn btn-primary">{saving ? 'Creating…' : 'Create coupon'}</button>
      </form>
      {coupons.length === 0 ? <EmptyState title="No coupons yet" /> : (
        <ul className="mt-8 space-y-4">
          {coupons.map((c) => {
            const usedUp = c.maxUses != null && c.uses >= c.maxUses;
            const status = !c.active ? 'Off' : c.expired ? 'Expired' : usedUp ? 'Used up' : 'On';
            return (
              <li key={c.id} className="flex flex-wrap items-center justify-between gap-4 rounded-3xl bg-white p-5 text-sm sm:p-6">
                <div className="min-w-0">
                  <p className="flex flex-wrap items-center gap-3"><span className="break-all text-base font-semibold">{c.code}</span><span className={`rounded-full px-2.5 py-1 text-xs font-medium ${status === 'On' ? 'bg-green-100 text-green-900' : 'bg-ink/10'}`}>{status}</span></p>
                  <p className="mt-1">{describe(c)}</p>
                  <p className="mt-1 text-ink-soft">Used {c.uses} {c.uses === 1 ? 'time' : 'times'}{c.maxUses != null && ` of ${c.maxUses}`}</p>
                </div>
                <div className="flex gap-3">
                  {c.deletable && <button type="button" disabled={busyId === c.id} onClick={() => remove(c)} className="btn btn-outline">Delete<span className="sr-only"> {c.code}</span></button>}
                  <button type="button" disabled={busyId === c.id} onClick={() => toggle(c)} className="btn btn-outline">{c.active ? 'Switch off' : 'Switch on'}<span className="sr-only"> {c.code}</span></button>
                </div>
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}
