import { api } from './api';

// The signed-in customer's wishlist: product IDs, oldest first.
//   GET    /wishlist       -> [productId]
//   POST   /wishlist       body: { productIds } -> [productId], the whole wishlist with these added
//   DELETE /wishlist/{id}
export const wishlistService = {
  async get() {
    const { data } = await api.get('/wishlist');
    return data;
  },
  async add(productIds) {
    const { data } = await api.post('/wishlist', { productIds });
    return data;
  },
  async remove(productId) {
    await api.delete(`/wishlist/${productId}`);
  },
};
