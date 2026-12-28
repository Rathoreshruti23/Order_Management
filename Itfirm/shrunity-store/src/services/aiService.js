import { api } from './api';
import { USE_MOCK_DATA } from '../config';
import { wait } from '../utils/format';
import { isSoldOut } from '../utils/stock';
import { mockRecommend } from './mockStylist';
import { productService } from './productService';

// Demo stylist, picking from the real catalogue when it is reachable so the suggested products can be opened and bought.
async function demoRecommend(payload) {
  const catalogue = await productService.list().catch(() => undefined);
  return mockRecommend(payload, catalogue?.filter((p) => !isSoldOut(p)));
}

// POST /ai/recommendations
//   body:     { message, preferences: { occasion?, budget?, size?, style? }, history: [{ role, content }] }
//   response: { reply: string, products: Product[], preferences?: {...} }
// The AI provider key lives on the Spring Boot server only; the browser never sees it.
export const aiService = {
  async recommend(payload) {
    if (USE_MOCK_DATA) {
      await wait(600);
      return mockRecommend(payload);
    }
    try {
      const { data } = await api.post('/ai/recommendations', payload, { timeout: 30000 });
      return {
        reply: data?.reply || '',
        products: data?.products ?? [],
        preferences: data?.preferences ?? payload.preferences,
        isMock: false,
      };
    } catch (error) {
      // Backend down, erroring, or without an AI endpoint yet (401 signed out, 404 signed in): use the demo stylist.
      const status = error.response?.status;
      if (!status || status >= 500 || status === 401 || status === 404) {
        return demoRecommend(payload);
      }
      throw error;
    }
  },
};
