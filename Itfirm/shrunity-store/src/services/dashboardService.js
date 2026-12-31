import { api } from './api';

// How the shop is doing. Needs an admin account. days is how many days to look at, today included.
//   GET /admin/dashboard?days= -> {
//     sales, orders, previousSales, previousOrders,  // previous: as many days before, up to the same time of day
//     refunds,  // for items that came back on these days, whenever they were ordered
//     days: [{ date: '2027-01-31', sales, orders }],
//     bestSellers: [{ productId, name, image, pieces, inStore }],
//     toShip, returnsToHandle, lowStockProducts, lowStock: [{ productId, name, image, soldOut, low }] } // all about now
export const dashboardService = {
  async get(days) {
    const { data } = await api.get('/admin/dashboard', { params: { days } });
    return data;
  },
};
