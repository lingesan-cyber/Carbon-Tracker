import api from './api';

export const adminService = {
  async getOverview(params = {}) {
    const { data } = await api.get('/admin/overview', { params });
    return data;
  },
  async getPlatformHealth() {
    const { data } = await api.get('/admin/platform-health');
    return data;
  },
  async getUsers(params = {}) {
    const { data } = await api.get('/admin/users', { params });
    return data;
  },
  async getUserDetails(id) {
    const { data } = await api.get(`/admin/users/${id}`);
    return data;
  },
  async updateUser(id, userData) {
    const { data } = await api.put(`/admin/users/${id}`, userData);
    return data;
  },
  async setUserStatus(id, active) {
    const { data } = await api.patch(`/admin/users/${id}/status`, { active });
    return data;
  },
  async setUserRole(id, role) {
    const { data } = await api.patch(`/admin/users/${id}/role`, { role });
    return data;
  },
  async deleteUser(id) {
    await api.delete(`/admin/users/${id}`);
  },
  async getActivities(params = {}) {
    const { data } = await api.get('/admin/activities', { params });
    return data;
  },
  async getEmissionFactors(params = { includeInactive: true }) {
    const { data } = await api.get('/admin/emission-factors', { params });
    return data;
  },
  async createEmissionFactor(payload) {
    const { data } = await api.post('/admin/emission-factors', payload);
    return data;
  },
  async updateEmissionFactor(id, payload) {
    const { data } = await api.put(`/admin/emission-factors/${id}`, payload);
    return data;
  },
  async deleteEmissionFactor(id) {
    await api.delete(`/admin/emission-factors/${id}`);
  },
  async getOrganizationSummary() {
    const { data } = await api.get('/admin/organizations/summary');
    return data;
  },
  async getOrganizations(params = {}) {
    const { data } = await api.get('/admin/organizations', { params });
    return data;
  },
  async getOrganizationDetails(organizationId, params = {}) {
    const { data } = await api.get(`/admin/organizations/${organizationId}`, { params });
    return data;
  },
  async getOrganizationEmployees(organizationId, params = {}) {
    const { data } = await api.get(`/admin/organizations/${organizationId}/employees`, { params });
    return Array.isArray(data) ? data : [];
  },
  async getOrganizationEmployeeDetails(organizationId, userId) {
    const { data } = await api.get(`/admin/organizations/${organizationId}/employees/${userId}`);
    return data;
  },
  async getOrganizationAnalytics(organizationId, params = {}) {
    const { data } = await api.get(`/admin/organizations/${organizationId}/analytics`, { params });
    return data;
  },
  async updateOrganization(organizationId, payload) {
    const { data } = await api.put(`/admin/organizations/${organizationId}`, payload);
    return data;
  },
  async fetchOrganizationLogoBlob(organizationId) {
    const { data } = await api.get(`/admin/organizations/${organizationId}/logo`, {
      responseType: 'blob',
    });
    return data;
  },
  async uploadOrganizationLogo(organizationId, file) {
    const formData = new FormData();
    formData.append('file', file);
    const { data } = await api.post(`/admin/organizations/${organizationId}/logo`, formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
    });
    return data;
  },
  async activateOrganization(organizationId) {
    const { data } = await api.put(`/admin/organizations/${organizationId}/activate`);
    return data;
  },
  async deactivateOrganization(organizationId) {
    const { data } = await api.put(`/admin/organizations/${organizationId}/deactivate`);
    return data;
  },
  async deleteOrganization(organizationId) {
    const { data } = await api.delete(`/admin/organizations/${organizationId}`);
    return data;
  },
  async getOrganizationAuditLogs(organizationId) {
    const { data } = await api.get(`/admin/organizations/${organizationId}/audit-logs`);
    return Array.isArray(data) ? data : [];
  },
  async getOrganizationVerificationSummary() {
    const { data } = await api.get('/admin/organization-verifications/summary');
    return data;
  },
  async getOrganizationVerifications(params = {}) {
    const { data } = await api.get('/admin/organization-verifications', { params });
    return data;
  },
  async getOrganizationVerificationDetails(organizationId) {
    const { data } = await api.get(`/admin/organization-verifications/${organizationId}`);
    return data;
  },
  async approveOrganizationVerification(organizationId) {
    const { data } = await api.post(`/admin/organization-verifications/${organizationId}/approve`);
    return data;
  },
  async rejectOrganizationVerification(organizationId, reason) {
    const { data } = await api.post(`/admin/organization-verifications/${organizationId}/reject`, { reason });
    return data;
  },
  async fetchOrganizationDocumentBlob(organizationId, documentId, mode = 'preview') {
    const { data } = await api.get(
      `/admin/organization-verifications/${organizationId}/documents/${documentId}/${mode}`,
      { responseType: 'blob' }
    );
    return data;
  },
  async getAdminProfile() {
    const { data } = await api.get('/admin/profile');
    return data;
  },
  async updateAdminProfile(payload) {
    const { data } = await api.put('/admin/profile', payload);
    return data;
  },
  async changeAdminPassword(payload) {
    await api.put('/admin/profile/password', payload);
  },
  async updateAdminPreferences(payload) {
    const { data } = await api.patch('/admin/profile/preferences', payload);
    return data;
  },
  async fetchAdminProfilePhotoBlob() {
    const { data } = await api.get('/admin/profile/photo', { responseType: 'blob' });
    return data;
  },
  async uploadAdminProfilePhoto(file) {
    const formData = new FormData();
    formData.append('file', file);
    const { data } = await api.post('/admin/profile/photo', formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
    });
    return data;
  },
  async deleteAdminProfilePhoto() {
    const { data } = await api.delete('/admin/profile/photo');
    return data;
  },
};
