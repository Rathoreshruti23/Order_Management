import { api } from './api';

// POST /orders  body: { items: [{ productId, size, color, quantity }], shippingAddress, paymentMethod,
//                       couponCode } couponCode is optional.
//   -> Order. Prices are NOT sent: the backend must price the order from its own catalogue.
// GET  /orders  -> Order[] | Spring Page { content: [] }
// POST /orders/{id}/cancel -> Order. Only while the order is cancellable.
// GET  /orders/payment-methods -> ['COD', 'ONLINE'], or ['COD'] if online payment isn't set up
// POST /orders/{id}/pay -> { order, checkout }. checkout is null if nothing is left to pay.
// POST /orders/{id}/check-payment -> Order. The backend asks Razorpay whether it's paid.
//   Order: { id, createdAt, status, cancellable, couponCode, discount, total, paymentMethod, paymentStatus, payBefore, shippingAddress,
//            returnBefore, orderReturn, items: [{ name, image, size, color, quantity, price, returnQuantity }] }
//     returnBefore: until when a return can be asked for, or null if it can't.
//     orderReturn: { status, reason, details, refund, upiId, note, refundedByHand } or null.
// POST /orders/{id}/return  body: { items: [{ line, quantity }], reason, details, upiId } -> Order
//   line is the position in the order's items, from 0. upiId is needed only if the order was paid in cash.
// PUT  /orders/{id}/return/upi  body: { upiId } -> Order. Until that refund is sent.
export const orderService = {
  async create({ items, shippingAddress, paymentMethod, couponCode }) {
    const body = {
      items: items.map(({ productId, size, color, qty }) => ({ productId, size, color, quantity: qty })),
      shippingAddress,
      paymentMethod,
      couponCode,
    };
    const { data } = await api.post('/orders', body);
    return data;
  },
  async list() {
    const { data } = await api.get('/orders');
    return Array.isArray(data) ? data : data?.content ?? [];
  },
  async paymentMethods() {
    const { data } = await api.get('/orders/payment-methods');
    return data;
  },
  async startPayment(id) {
    const { data } = await api.post(`/orders/${id}/pay`);
    return data;
  },
  async checkPayment(id) {
    const { data } = await api.post(`/orders/${id}/check-payment`);
    return data;
  },
  async requestReturn(id, { items, reason, details, upiId }) {
    const { data } = await api.post(`/orders/${id}/return`, { items, reason, details, upiId });
    return data;
  },
  async changeUpiId(id, upiId) {
    const { data } = await api.put(`/orders/${id}/return/upi`, { upiId });
    return data;
  },
  async cancel(id) {
    const { data } = await api.post(`/orders/${id}/cancel`);
    return data;
  },
};
