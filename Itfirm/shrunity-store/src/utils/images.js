import { API_BASE_URL } from '../config';

// Photos uploaded by an admin are saved as /images/{id}, an address on the backend's API.
export const isUploadedImage = (image) => /^\/images\/[0-9a-f]{32}$/.test(image || '');

export const imageUrl = (image) => (isUploadedImage(image) ? `${API_BASE_URL.replace(/\/+$/, '')}${image}` : image);
