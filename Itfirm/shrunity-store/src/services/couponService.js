import { api } from './api';

// POST /coupons/check  body: { code, items } -> { code, discount }, or 400 with the reason it can't be used
// Admins:
//   Coupon: { id, code, percent, amount, maxDiscount, minOrder, lastDay, maxUses, active, expired, uses, deletable }
//     Either percent or amount is set. lastDay is like '2027-01-31'.
//   GET    /admin/coupons      -> Coupon[], newest first
//   POST   /admin/coupons      body: { code, percent | amount, maxDiscount, minOrder, lastDay, maxUses } -> Coupon
//   PUT    /admin/coupons/{id} body: { active }
//   DELETE /admin/coupons/{id} only while no order has used it
export const couponService = {
  async check(code, items) {
    const { data } = await api.post('/coupons/check', {
      code,
      items: items.map(({ productId, size, color, qty }) => ({ productId, size, color, quantity: qty })),
    });
    return data;
  },
  async list() {
    const { data } = await api.get('/admin/coupons');
    return data;
  },
  async create(coupon) {
    const { data } = await api.post('/admin/coupons', coupon);
    return data;
  },
  async setActive(id, active) {
    await api.put(`/admin/coupons/${id}`, { active });
  },
  async remove(id) {
    await api.delete(`/admin/coupons/${id}`);
  },
};
