import { orderService } from './orderService';
import { loadScript } from '../utils/loadScript';

const RAZORPAY = 'https://checkout.razorpay.com/v1/checkout.js';

// Resolves to true once the customer has paid, or false if they close the window.
function openRazorpay(checkout, order, user) {
  return new Promise((resolve) => {
    new window.Razorpay({
      key: checkout.keyId,
      order_id: checkout.razorpayOrderId,
      amount: checkout.amount,
      currency: checkout.currency,
      timeout: checkout.secondsLeft,
      name: 'Shrunity',
      description: `Order #${order.id}`,
      prefill: { name: order.shippingAddress.fullName, email: user.email, contact: order.shippingAddress.phone },
      handler: () => resolve(true),
      modal: { ondismiss: () => resolve(false) },
    }).open();
  });
}

// Lets the customer pay for an order that is awaiting payment. Whether it's paid is the backend's answer.
export async function payOnline(orderId, user) {
  const { order, checkout } = await orderService.startPayment(orderId);
  if (!checkout) return { order, submitted: false };
  await loadScript(RAZORPAY);
  const submitted = await openRazorpay(checkout, order, user);
  try {
    return { order: await orderService.checkPayment(orderId), submitted };
  } catch (err) {
    // They have paid, so don't show this as a failure. The backend finds the payment by itself within minutes.
    if (submitted) return { order, submitted };
    throw err;
  }
}

export function describePayment({ order, submitted }) {
  if (order.paymentStatus === 'Paid') return ['Payment received. Thank you!'];
  if (submitted) return ["We're confirming your payment. Your order will update in a few minutes."];
  if (order.status === 'Awaiting payment') return ["You haven't paid yet. You can still pay from your orders.", 'error'];
  return [`Order #${order.id} is ${order.status.toLowerCase()}.`, 'error'];
}
