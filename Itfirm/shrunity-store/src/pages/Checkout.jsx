import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import CouponForm from '../components/CouponForm';
import Field from '../components/Field';
import { EmptyState, PageLoader } from '../components/StateViews';
import { OrderSummary } from './Cart';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';
import { useToast } from '../context/ToastContext';
import { couponService } from '../services/couponService';
import { orderService } from '../services/orderService';
import { describePayment, payOnline } from '../services/payOnline';
import { getErrorMessage } from '../services/api';
import { validateAddress } from '../utils/validators';

export default function Checkout() {
  const { user } = useAuth();
  const { items, restoring, clear, refresh } = useCart();
  const { push } = useToast();
  const navigate = useNavigate();
  const [form, setForm] = useState({ fullName: user?.fullName || user?.name || '', phone: '', line1: '', city: '', state: '', pincode: '' });
  const [errors, setErrors] = useState({});
  const [submitError, setSubmitError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [onlineAvailable, setOnlineAvailable] = useState(false);
  const [paymentMethod, setPaymentMethod] = useState('COD');
  const [paying, setPaying] = useState(false);
  const [coupon, setCoupon] = useState(null); // { code, discount }
  const [couponCode, setCouponCode] = useState('');
  const [couponError, setCouponError] = useState('');
  const [checkingCoupon, setCheckingCoupon] = useState(false);
  const couponRequest = useRef(0); // the answers to older requests are ignored

  useEffect(() => {
    let cancelled = false;
    orderService
      .paymentMethods()
      .then((methods) => !cancelled && setOnlineAvailable(methods.includes('ONLINE')))
      .catch(() => {}); // cash on delivery still works
    return () => { cancelled = true; };
  }, []);

  const checkCoupon = async (code) => {
    const request = ++couponRequest.current;
    setCheckingCoupon(true);
    setCouponError('');
    try {
      const checked = await couponService.check(code, items);
      if (request !== couponRequest.current) return;
      setCoupon(checked);
      setCouponCode('');
    } catch (err) {
      if (request !== couponRequest.current) return;
      setCoupon(null);
      setCouponCode(code);
      setCouponError(getErrorMessage(err, "We couldn't check your coupon. Please try again."));
    }
    setCheckingCoupon(false);
  };
  const removeCoupon = () => {
    couponRequest.current += 1;
    setCheckingCoupon(false);
    setCoupon(null);
  };

  // Prices or quantities can change while this page is open, and the discount with them.
  const priced = JSON.stringify(items.map(({ key, qty, price }) => [key, qty, price]));
  useEffect(() => {
    if (coupon && items.length) checkCoupon(coupon.code);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [priced]);

  const bind = (name) => ({
    name,
    value: form[name],
    error: errors[name],
    onChange: (e) => setForm((f) => ({ ...f, [name]: e.target.value })),
  });

  if (paying) return <PageLoader label="Waiting for your payment…" />;
  if (items.length === 0 && restoring) return <PageLoader label="Loading your cart…" />;
  if (items.length === 0) {
    return (
      <div className="container-page py-10">
        <EmptyState title="Nothing to check out yet">
          <Link to="/products" className="btn btn-primary">Continue shopping</Link>
        </EmptyState>
      </div>
    );
  }

  // The order exists by now, so whatever happens the customer continues from their orders.
  const pay = async (order) => {
    setPaying(true);
    try {
      push(...describePayment(await payOnline(order.id, user)));
    } catch (err) {
      push(getErrorMessage(err, "Your order is saved, but we couldn't open the payment window. Try again from your orders."), 'error');
    }
    navigate('/orders');
  };

  const submit = async (e) => {
    e.preventDefault();
    const found = validateAddress(form);
    setErrors(found);
    if (Object.keys(found).length) return;
    if (!coupon && couponCode.trim()) {
      setCouponError('Apply this code first, or clear it to order without a coupon.');
      return;
    }
    setSubmitting(true);
    setSubmitError('');
    try {
      // Prices are computed by the backend.
      const order = await orderService.create({ items, shippingAddress: form, paymentMethod, couponCode: coupon?.code });
      clear();
      if (paymentMethod === 'ONLINE') {
        await pay(order);
        return;
      }
      push('Order placed. Thank you!');
      navigate('/orders');
    } catch (err) {
      setSubmitError(getErrorMessage(err, "We couldn't place your order. Please try again."));
      if (err.response?.status === 400) {
        refresh();
        if (coupon) checkCoupon(coupon.code); // it may be the reason
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="container-page py-10">
      <h1 className="section-title">Checkout</h1>
      <div className="mt-8 grid gap-8 lg:grid-cols-[1fr_22rem]">
        <form id="checkout-form" onSubmit={submit} noValidate className="space-y-5 rounded-3xl bg-white p-6 sm:p-8">
          <h2 className="text-2xl font-semibold">Delivery address</h2>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Full name" autoComplete="name" {...bind('fullName')} />
            <Field label="Mobile number" type="tel" inputMode="numeric" autoComplete="tel-national" {...bind('phone')} />
          </div>
          <Field label="Street address" autoComplete="address-line1" {...bind('line1')} />
          <div className="grid gap-4 sm:grid-cols-3">
            <Field label="City" autoComplete="address-level2" {...bind('city')} />
            <Field label="State" autoComplete="address-level1" {...bind('state')} />
            <Field label="PIN code" inputMode="numeric" maxLength={6} autoComplete="postal-code" {...bind('pincode')} />
          </div>
          <fieldset>
            <legend className="font-display text-2xl font-semibold">Payment</legend>
            {[['COD', 'Cash on delivery'], ...(onlineAvailable ? [['ONLINE', 'Pay online by UPI, card or net banking']] : [])].map(([value, label]) => (
              <label key={value} className="mt-3 flex cursor-pointer items-center gap-3 rounded-xl border border-ink/20 p-4 text-sm">
                <input type="radio" name="paymentMethod" value={value} checked={paymentMethod === value} onChange={() => setPaymentMethod(value)} className="accent-blush-600" />{label}
              </label>
            ))}
          </fieldset>
          {submitError && <p className="rounded-xl bg-red-50 p-3 text-sm text-red-900" role="alert">{submitError} <Link to="/cart" className="font-medium underline underline-offset-4">Review your cart</Link></p>}
        </form>
        <OrderSummary coupon={coupon}>
          <CouponForm coupon={coupon} code={couponCode} error={couponError} busy={checkingCoupon} onType={(value) => { setCouponCode(value); setCouponError(''); }} onApply={() => checkCoupon(couponCode)} onRemove={removeCoupon} />
          <button type="submit" form="checkout-form" disabled={submitting} className="btn btn-primary mt-6 w-full py-3">{submitting ? 'Placing order…' : paymentMethod === 'ONLINE' ? 'Continue to payment' : 'Place order'}</button>
        </OrderSummary>
      </div>
    </div>
  );
}
