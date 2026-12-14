import axios from 'axios';

const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080/api/v1',
});

export function connectStore(store, onUnauthorized) {
  const request = api.interceptors.request.use((config) => {
    const { token } = store.getState().auth;
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  });
  const response = api.interceptors.response.use(undefined, (error) => {
    if (error.response?.status === 401 && !error.config?.url?.startsWith('/auth/')) {
      store.dispatch(onUnauthorized());
    }
    return Promise.reject(error);
  });
  return () => {
    api.interceptors.request.eject(request);
    api.interceptors.response.eject(response);
  };
}

export default api;
