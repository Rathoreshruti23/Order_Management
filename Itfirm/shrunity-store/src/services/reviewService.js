import { api } from './api';
import { USE_MOCK_DATA } from '../config';
import { reviews as sampleReviews } from '../data/reviews';

// Review: { id, productId, productName, rating, text, name, createdAt, hidden, customerEmail }. text may be null.
//   GET    /products/{id}/reviews?page=  -> { content: Review[], page, totalPages, totalElements }
//   GET    /reviews/latest               -> Review[], at most 3, for the home page
//   GET    /products/{id}/reviews/mine   -> Mine: { allowed, review, rating, reviewCount }
//     allowed: whether the signed-in customer received the product. rating and reviewCount are the product's.
//   PUT    /products/{id}/reviews/mine   body: { rating, text } -> Mine
//   DELETE /products/{id}/reviews/mine   -> Mine
// Admins:
//   GET /admin/reviews?hidden=&page=            -> the same as the first, with customerEmail
//   PUT /admin/products/{id}/reviews/{reviewId} body: { hidden } -> Review
const mine = (productId) => `/products/${productId}/reviews/mine`;

export const reviewService = {
  async list(productId, page) {
    const { data } = await api.get(`/products/${productId}/reviews`, { params: { page } });
    return data;
  },
  async latest() {
    if (USE_MOCK_DATA) return sampleReviews;
    const { data } = await api.get('/reviews/latest');
    return data;
  },
  async mine(productId) {
    const { data } = await api.get(mine(productId));
    return data;
  },
  async save(productId, { rating, text }) {
    const { data } = await api.put(mine(productId), { rating, text });
    return data;
  },
  async remove(productId) {
    const { data } = await api.delete(mine(productId));
    return data;
  },
  async listAll({ hidden, page }) {
    const { data } = await api.get('/admin/reviews', { params: { hidden, page } });
    return data;
  },
  async setHidden(review, hidden) {
    const { data } = await api.put(`/admin/products/${review.productId}/reviews/${review.id}`, { hidden });
    return data;
  },
};
