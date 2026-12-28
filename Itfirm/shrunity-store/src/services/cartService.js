import { api } from './api';

// Server-side cart for signed-in users, saved as a snapshot (last write wins).
//   GET /cart -> { items: [{ productId, name, image, price, mrp, size, color, quantity, available }] }
//   PUT /cart  body: { items: [{ productId, size, color, quantity }] } -> same as GET
export const lineKey = (productId, size, color) => `${productId}|${size}|${color}`;

const toLine = ({ quantity, ...item }) => ({ ...item, key: lineKey(item.productId, item.size, item.color), qty: quantity });

export const toPayload = (items) =>
  items.map(({ productId, size, color, qty }) => ({ productId, size, color, quantity: qty }));

export const cartService = {
  async get() {
    const { data } = await api.get('/cart');
    return (data?.items ?? []).map(toLine);
  },
  async save(items) {
    const { data } = await api.put('/cart', { items: toPayload(items) });
    return (data?.items ?? []).map(toLine);
  },
};
