import { api } from './api';
import { USE_MOCK_DATA } from '../config';
import { wait } from '../utils/format';

// POST /newsletter/subscribe    body: { email }. Emails a link to confirm.
// POST /newsletter/confirm      body: { token }, from that link
// POST /newsletter/unsubscribe  body: { token }, from the link in every newsletter
// For admins:
// GET  /admin/newsletters       -> { subscribers, available, newsletters: [{ id, subject, text, createdAt, finishedAt, sent, failed }] }
// POST /admin/newsletters       body: { subject, text }. Sends it to every subscriber in the background.
// POST /admin/newsletters/test  body: { subject, text }. Sends it to the signed-in admin only.
export const newsletterService = {
  async subscribe(email) {
    if (USE_MOCK_DATA) {
      await wait(500); // demo mode: nothing is stored
      return;
    }
    await api.post('/newsletter/subscribe', { email: email.trim() });
  },
  async confirm(token) {
    await api.post('/newsletter/confirm', { token });
  },
  async unsubscribe(token) {
    await api.post('/newsletter/unsubscribe', { token });
  },
  async list() {
    const { data } = await api.get('/admin/newsletters');
    return data;
  },
  async send({ subject, text }) {
    const { data } = await api.post('/admin/newsletters', { subject, text });
    return data;
  },
  async sendTest({ subject, text }) {
    await api.post('/admin/newsletters/test', { subject, text });
  },
};
