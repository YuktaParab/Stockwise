import axios from 'axios';

const apiClient = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080',
  timeout: 5000,
  headers: {
    Accept: 'application/json',
  },
});

apiClient.interceptors.request.use((config) => {
  const token = window.sessionStorage.getItem('stockwise_token');
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

apiClient.interceptors.response.use(
  (response) => response,
  (error) => {
    const requestUrl = error.config?.url || '';
    const isPublicAuthRequest =
      requestUrl.endsWith('/api/auth/login') ||
      requestUrl.endsWith('/api/auth/register');

    if (
      error.response?.status === 401 &&
      !isPublicAuthRequest &&
      typeof window !== 'undefined'
    ) {
      window.sessionStorage.removeItem('stockwise_token');
      window.dispatchEvent(new Event('stockwise:unauthorized'));
    }

    return Promise.reject(error);
  },
);

export default apiClient;
