import { api } from './api';

// Every customer's orders. Needs an admin account.
//   GET /admin/orders?status=&page=&size=  -> { content: AdminOrder[], page, totalPages, totalElements }
//   PUT /admin/orders/{id}/status  body: { status } -> AdminOrder
//     AdminOrder: { id, createdAt, status, nextStatuses[], customerEmail, shippingAddress, paymentMethod, items[], shippingFee, total }
export const adminOrderService = {
  async list({ status, page }) {
    const { data } = await api.get('/admin/orders', { params: { status: status || undefined, page } });
    return data;
  },
  async updateStatus(id, status) {
    const { data } = await api.put(`/admin/orders/${id}/status`, { status });
    return data;
  },
};
