import api from './api';

export const organizationService = {
  async getProfile() {
    const { data } = await api.get('/org/profile');
    return data;
  },

  async updateProfile(payload) {
    const { data } = await api.put('/org/profile', payload);
    return data;
  },

  async uploadLogo(file) {
    const formData = new FormData();
    formData.append('file', file);
    const { data } = await api.post('/org/profile/logo', formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
    });
    return data;
  },

  async fetchLogoBlob() {
    const { data } = await api.get('/org/profile/logo', {
      responseType: 'blob',
    });
    return data;
  },

  async deleteLogo() {
    const { data } = await api.delete('/org/profile/logo');
    return data;
  },

  async updateNotificationPreferences(payload) {
    const { data } = await api.put('/org/settings/notifications', payload);
    return data;
  },

  async changePassword(payload) {
    await api.put('/org/settings/password', payload);
  },

  async deactivateOrganization(currentPassword) {
    await api.post('/org/settings/deactivate', { currentPassword });
  },

  async getEmployees({ search, active } = {}) {
    const params = {};
    if (search && search.trim()) params.search = search.trim();
    if (active !== undefined && active !== '' && active !== null) params.active = active;
    const { data } = await api.get('/org/employees', { params });
    return Array.isArray(data) ? data : [];
  },

  async getEmployee(id) {
    const { data } = await api.get(`/org/employees/${id}`);
    return data;
  },

  async createEmployee(payload) {
    const { data } = await api.post('/org/employees', payload);
    return data;
  },

  async updateEmployee(id, payload) {
    const { data } = await api.put(`/org/employees/${id}`, payload);
    return data;
  },

  async setEmployeeStatus(id, active) {
    const { data } = await api.patch(`/org/employees/${id}/status`, { active });
    return data;
  },

  async removeEmployee(id) {
    await api.delete(`/org/employees/${id}`);
  },

  async resendEmployeeCredentials(id) {
    const { data } = await api.post(`/org/employees/${id}/resend-credentials`);
    return data;
  },

  async getAnalytics({ period = 'MONTHLY', from, to, employeeUserId } = {}) {
    const params = { period };
    if (from) params.from = from;
    if (to) params.to = to;
    if (employeeUserId) params.employeeUserId = employeeUserId;
    const { data } = await api.get('/org/analytics', { params });
    return data;
  },

  async getActionCenter({ period = 'MONTHLY', from, to } = {}) {
    const params = { period };
    if (from) params.from = from;
    if (to) params.to = to;
    const { data } = await api.get('/org/action-center', { params });
    return data;
  },

  async updateMonthlyTarget(monthlyEmissionTargetKg) {
    const { data } = await api.put('/org/settings/emission-target', {
      monthlyEmissionTargetKg:
        monthlyEmissionTargetKg === '' || monthlyEmissionTargetKg == null
          ? null
          : Number(monthlyEmissionTargetKg),
    });
    return data;
  },
};

export default organizationService;
