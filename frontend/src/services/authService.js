import api, { API_BASE_URL } from './api';

const TOKEN_KEY = 'carbon_tracker_token';
const USER_KEY = 'carbon_tracker_user';

const normalizeUser = (data) => {
  const role = String(data.role || 'USER').toUpperCase();
  return {
    id: data.id,
    name: data.name || data.organizationName,
    organizationName: data.organizationName || null,
    organizationId: data.organizationId ?? null,
    email: data.email,
    role,
    accountType: data.accountType || (role === 'ORGANIZATION' ? 'ORGANIZATION' : role),
    active: data.active !== false && data.status !== 'INACTIVE',
    status: data.status || (data.active === false ? 'INACTIVE' : 'ACTIVE'),
    verificationStatus: data.verificationStatus || 'APPROVED',
    employeeCount: data.employeeCount ?? 0,
    activeEmployeeCount: data.activeEmployeeCount ?? 0,
    contactEmail: data.contactEmail || null,
    contactPhone: data.contactPhone || null,
    website: data.website || null,
    address: data.address || null,
    industry: data.industry || null,
    hasLogo: Boolean(data.hasLogo),
    logoUrl: data.logoUrl || null,
    notifyEmployeeActivity: data.notifyEmployeeActivity ?? true,
    notifyAnalyticsUpdates: data.notifyAnalyticsUpdates ?? true,
    notifyAccountAlerts: data.notifyAccountAlerts ?? true,
    mustChangePassword: Boolean(data.mustChangePassword),
    preferredLanguage: data.preferredLanguage || 'en',
    emailGoalNotifications: data.emailGoalNotifications !== false,
    createdAt: data.createdAt || null,
    updatedAt: data.updatedAt || null,
  };
};

const saveSession = (data) => {
  if (!data?.token) {
    throw new Error('Authentication response did not contain a JWT token');
  }
  const user = normalizeUser(data);
  localStorage.setItem(TOKEN_KEY, data.token);
  localStorage.setItem(USER_KEY, JSON.stringify(user));
  return { token: data.token, user };
};

const getBackendBaseUrl = () => {
  const normalized = String(API_BASE_URL || '').trim().replace(/\/+$/, '');
  if (!/^https?:\/\//i.test(normalized)) {
    return '';
  }
  return normalized.replace(/\/api$/i, '');
};

export const authService = {
  getGoogleAuthUrl() {
    return `${getBackendBaseUrl()}/oauth2/authorization/google`;
  },

  saveOAuthSession(data) {
    return saveSession(data);
  },

  async exchangeOAuthCode(code) {
    const { data } = await api.post('/auth/oauth2/exchange', { code });
    return saveSession(data);
  },

  async login(credentials) {
    const { data } = await api.post('/auth/login', credentials);
    return saveSession(data);
  },

  async loginOrganization(credentials) {
    const { data } = await api.post('/org/auth/login', credentials);
    return saveSession(data);
  },

  async getAuthenticatedUser() {
    const current = this.getCurrentUser();
    const endpoint = current?.role === 'ORGANIZATION' ? '/org/auth/me' : '/auth/me';
    const { data } = await api.get(endpoint, { skipAuthLogout: true });
    return normalizeUser(data);
  },

  async register(credentials) {
    const { data } = await api.post('/auth/register', credentials);
    return data;
  },

  async registerOrganization(orgData) {
    const config =
      orgData instanceof FormData
        ? { headers: { 'Content-Type': 'multipart/form-data' } }
        : undefined;
    const { data } = await api.post('/org/auth/register', orgData, config);
    return data;
  },

  async forgotPassword(email) {
    const { data } = await api.post('/auth/forgot-password', { email });
    return data;
  },

  async forgotPasswordOrganization(email) {
    const { data } = await api.post('/org/auth/forgot-password', { email });
    return data;
  },

  async verifyOtp(email, otp) {
    const { data } = await api.post('/auth/verify-otp', { email, otp });
    return data;
  },

  async verifyOtpOrganization(email, otp) {
    const { data } = await api.post('/org/auth/verify-otp', { email, otp });
    return data;
  },

  async resetPassword({ email, resetToken, newPassword, confirmPassword }) {
    const { data } = await api.post('/auth/reset-password', {
      email,
      resetToken,
      newPassword,
      confirmPassword,
    });
    return data;
  },

  async resetPasswordOrganization({ email, resetToken, newPassword, confirmPassword }) {
    const { data } = await api.post('/org/auth/reset-password', {
      email,
      resetToken,
      newPassword,
      confirmPassword,
    });
    return data;
  },

  logout() {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(USER_KEY);
  },

  getCurrentUser() {
    try {
      const value = localStorage.getItem(USER_KEY);
      const user = value ? JSON.parse(value) : null;
      return user ? normalizeUser(user) : null;
    } catch {
      return null;
    }
  },

  getToken() {
    return localStorage.getItem(TOKEN_KEY);
  },

  isAuthenticated() {
    return Boolean(localStorage.getItem(TOKEN_KEY));
  },
};
