import { useId } from 'react';

// The coupon field of the checkout. coupon is { code, discount } once applied, else null.
export default function CouponForm({ coupon, code, error, busy, onType, onApply, onRemove }) {
  const id = useId();
  if (coupon) {
    return (
      <p className="mt-4 flex items-center justify-between gap-3 rounded-xl bg-blush-50 p-3 text-sm" role="status">
        <span className="break-all"><span className="font-medium">{coupon.code}</span> applied</span>
        <button type="button" onClick={onRemove} className="underline underline-offset-4">Remove<span className="sr-only"> coupon</span></button>
      </p>
    );
  }
  return (
    <form onSubmit={(e) => { e.preventDefault(); onApply(); }} className="mt-4">
      <label htmlFor={id} className="mb-1.5 block text-sm font-medium">Coupon code</label>
      <div className="flex gap-2">
        <input id={id} value={code} onChange={(e) => onType(e.target.value)} maxLength={50} autoComplete="off" autoCapitalize="characters" spellCheck="false" aria-invalid={error ? 'true' : undefined} aria-describedby={error ? `${id}-error` : undefined} className={`field min-w-0 uppercase ${error ? 'field-error' : ''}`} />
        <button type="submit" disabled={busy || !code.trim()} className="btn btn-outline">{busy ? 'Checking…' : 'Apply'}</button>
      </div>
      {error && <p id={`${id}-error`} role="alert" className="mt-1.5 text-sm text-red-700">{error}</p>}
    </form>
  );
}
