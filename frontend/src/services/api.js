import axios from 'axios';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api';

const api = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
    ...(import.meta.env.DEV ? { 'ngrok-skip-browser-warning': 'true' } : {}),
  },
  timeout: 15000,
});

const TOKEN_KEY = 'carbon_tracker_token';
const USER_KEY = 'carbon_tracker_user';
let authValidationPromise = null;

const clearAuthentication = () => {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(USER_KEY);
  window.dispatchEvent(new CustomEvent('auth:unauthorized'));
};

const validateAuthentication = () => {
  if (!localStorage.getItem(TOKEN_KEY)) {
    return Promise.resolve(false);
  }
  if (!authValidationPromise) {
    let meEndpoint = '/auth/me';
    try {
      const storedUser = JSON.parse(localStorage.getItem(USER_KEY) || '{}');
      if (String(storedUser?.role || '').toUpperCase() === 'ORGANIZATION') {
        meEndpoint = '/org/auth/me';
      }
    } catch {
      // default to /auth/me
    }
    authValidationPromise = api.get(meEndpoint, { skipAuthLogout: true })
      .then(() => true)
      .catch((validationError) => {
        if (validationError.response?.status === 401) {
          clearAuthentication();
        }
        return false;
      })
      .finally(() => {
        authValidationPromise = null;
      });
  }
  return authValidationPromise;
};

const PUBLIC_ORG_AUTH_PATHS = [
  '/org/auth/register',
  '/org/auth/login',
  '/org/auth/forgot-password',
  '/org/auth/verify-otp',
  '/org/auth/reset-password',
];

const isPublicOrgAuthRequest = (url = '') => {
  const normalized = url.split('?')[0];
  return PUBLIC_ORG_AUTH_PATHS.some((path) => normalized === path || normalized.endsWith(path));
};

api.interceptors.request.use((config) => {
  if (!isPublicOrgAuthRequest(config.url)) {
    const token = localStorage.getItem(TOKEN_KEY);
    if (token) {
      config.headers = config.headers || {};
      config.headers.Authorization = `Bearer ${token}`;
    }
  }
  return config;
});

api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const config = error.config || {};
    const isAuthRequest = config.url?.includes('/auth/');
    if (error.response?.status === 401 && !config.skipAuthLogout && !isAuthRequest) {
      await validateAuthentication();
    }
    return Promise.reject(error);
  }
);

export default api;
export { API_BASE_URL };
