import { api } from './api';

// Always the real backend, even with VITE_USE_MOCK_DATA=true. Changes need an admin account.
//   POST /products, PUT /products/{id}
//     body: { name, category, price, salePrice?, sizes[], colors[{ name, hex }], image, description, tags[], trending, isNew,
//             stock?: [{ size, color, quantity, previous }] }  previous = the number the admin was shown
//   DELETE /products/{id}
//   POST /admin/images  multipart form with the photo as `file` -> { image }, the address to save with the product
export const adminProductService = {
  async list() {
    const { data } = await api.get('/products');
    return data;
  },
  async get(id) {
    const { data } = await api.get(`/products/${encodeURIComponent(id)}`);
    return data;
  },
  async save(id, product) {
    const { data } = id ? await api.put(`/products/${encodeURIComponent(id)}`, product) : await api.post('/products', product);
    return data;
  },
  async uploadPhoto(photo) {
    const body = new FormData();
    body.append('file', photo, 'photo.jpg');
    const { data } = await api.post('/admin/images', body, { headers: { 'Content-Type': 'multipart/form-data' }, timeout: 60000 });
    return data.image;
  },
  async remove(id) {
    await api.delete(`/products/${encodeURIComponent(id)}`);
  },
};
