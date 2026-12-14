import axios from 'axios';

const api = axios.create({ baseURL: import.meta.env.VITE_API_URL || '' });

export const tokens = {
  get access() { return localStorage.getItem('accessToken'); },
  get refresh() { return localStorage.getItem('refreshToken'); },
  set(data) {
    localStorage.setItem('accessToken', data.accessToken);
    localStorage.setItem('refreshToken', data.refreshToken);
    localStorage.setItem('user', JSON.stringify({ email: data.email, role: data.role }));
  },
  clear() {
    ['accessToken', 'refreshToken', 'user'].forEach((k) => localStorage.removeItem(k));
  },
};

api.interceptors.request.use((config) => {
  if (tokens.access) config.headers.Authorization = `Bearer ${tokens.access}`;
  return config;
});

// On 401, try ONE refresh (shared by concurrent requests), then retry the original call.
let refreshing = null;
api.interceptors.response.use(
  (res) => res,
  async (error) => {
    const original = error.config;
    const isAuthCall = original?.url?.startsWith('/api/v1/auth/');
    if (error.response?.status === 401 && !original._retry && !isAuthCall && tokens.refresh) {
      original._retry = true;
      try {
        refreshing ??= axios
          .post((import.meta.env.VITE_API_URL || '') + '/api/v1/auth/refresh', { refreshToken: tokens.refresh })
          .then((r) => { tokens.set(r.data); })
          .finally(() => { refreshing = null; });
        await refreshing;
        original.headers.Authorization = `Bearer ${tokens.access}`;
        return api(original);
      } catch {
        tokens.clear();
        window.location.href = '/login';
      }
    }
    return Promise.reject(error);
  }
);

/** Turns a backend ProblemDetail into a readable message. */
export function errMsg(e) {
  const d = e.response?.data;
  if (d?.errors) return Object.entries(d.errors).map(([k, v]) => `${k}: ${v}`).join(', ');
  return d?.detail || e.message || 'Something went wrong';
}

export default api;
