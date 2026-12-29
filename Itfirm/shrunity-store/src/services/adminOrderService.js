import { api } from './api';

// Every customer's orders. Needs an admin account.
//   GET /admin/orders?status=&page=&size=  -> { content: AdminOrder[], page, totalPages, totalElements }
//   PUT /admin/orders/{id}/status  body: { status } -> AdminOrder
//     AdminOrder: { id, createdAt, status, nextStatuses[], customerEmail, shippingAddress, paymentMethod, items[], shippingFee, total, orderReturn }
//   GET /admin/orders/returns?page=&size=  -> the same, for returns that still need something done
//   PUT /admin/orders/{id}/return  body: { status, note, restock, upiId } -> AdminOrder, moved to one of orderReturn.nextStatuses
export const adminOrderService = {
  async list({ status, page }) {
    const { data } = await api.get('/admin/orders', { params: { status: status || undefined, page } });
    return data;
  },
  async listReturns({ page }) {
    const { data } = await api.get('/admin/orders/returns', { params: { page } });
    return data;
  },
  async updateReturn(id, { status, note, restock, upiId }) {
    const { data } = await api.put(`/admin/orders/${id}/return`, { status, note, restock, upiId });
    return data;
  },
  async updateStatus(id, status) {
    const { data } = await api.put(`/admin/orders/${id}/status`, { status });
    return data;
  },
};
