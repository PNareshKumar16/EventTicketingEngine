import axios from 'axios';

const rawApiUrl = (import.meta.env.VITE_API_URL || '').trim().replace(/\/+$/, '');
const API_BASE_URL = rawApiUrl
  ? /^https?:\/\//i.test(rawApiUrl)
    ? rawApiUrl
    : `https://${rawApiUrl}`
  : '';

const api = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
});

api.interceptors.request.use((config) => {
  const token = localStorage.getItem('ticketing_token');
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

api.interceptors.response.use(
  (response) => response,
  (error) => {
    const message =
      error.response?.data?.message ||
      error.response?.data?.error ||
      error.message ||
      'Request failed';
    return Promise.reject({
      status: error.response?.status,
      message,
      fieldErrors: error.response?.data?.fieldErrors || null,
      raw: error,
    });
  }
);

export const authApi = {
  login: (payload) => api.post('/api/auth/login', payload).then((r) => r.data),
  register: (payload) => api.post('/api/auth/register', payload).then((r) => r.data),
};

export const eventsApi = {
  getAll: () => api.get('/api/events').then((r) => r.data),
  getSeats: (eventId) => api.get(`/api/events/${eventId}/seats`).then((r) => r.data),
  createAdminEvent: (payload) => api.post('/api/admin/events', payload).then((r) => r.data),
};

export const seatsApi = {
  lock: (seatId) => api.post(`/api/seats/${seatId}/lock`).then((r) => r.data),
  unlock: (seatId) => api.delete(`/api/seats/${seatId}/lock`).then((r) => r.data),
};

export const bookingsApi = {
  checkout: (seatId, idempotencyKey) =>
    api
      .post(
        '/api/bookings/checkout',
        { seatId },
        {
          headers: {
            'Idempotency-Key': idempotencyKey,
          },
        }
      )
      .then((r) => r.data),
  getMyBookings: () => api.get('/api/bookings/my').then((r) => r.data),
};

export default api;
