import { api } from './api';

// POST /orders  body: { items: [{ productId, size, color, quantity }], shippingAddress, paymentMethod }
//   -> Order. Prices are NOT sent: the backend must price the order from its own catalogue.
// GET  /orders  -> Order[] | Spring Page { content: [] }
// POST /orders/{id}/cancel -> Order. Only while the order is cancellable.
// GET  /orders/payment-methods -> ['COD', 'ONLINE'], or ['COD'] if online payment isn't set up
// POST /orders/{id}/pay -> { order, checkout }. checkout is null if nothing is left to pay.
// POST /orders/{id}/check-payment -> Order. The backend asks Razorpay whether it's paid.
//   Order: { id, createdAt, status, cancellable, total, paymentMethod, paymentStatus, payBefore, shippingAddress,
//            items: [{ name, image, size, color, quantity, price }] }
export const orderService = {
  async create({ items, shippingAddress, paymentMethod }) {
    const body = {
      items: items.map(({ productId, size, color, qty }) => ({ productId, size, color, quantity: qty })),
      shippingAddress,
      paymentMethod,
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
  async cancel(id) {
    const { data } = await api.post(`/orders/${id}/cancel`);
    return data;
  },
};
