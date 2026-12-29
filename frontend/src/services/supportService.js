import api from './api';

export const TICKET_CATEGORIES = [
  'TECHNICAL_ISSUE',
  'LOGIN_REGISTRATION',
  'FORGOT_PASSWORD_OTP',
  'CARBON_TRACKING',
  'DASHBOARD_ANALYTICS',
  'GOALS_ACHIEVEMENTS',
  'LEADERBOARD',
  'LANGUAGE_TRANSLATION',
  'FEATURE_REQUEST',
  'GENERAL_QUERY',
  'OTHER',
];

export const TICKET_PRIORITIES = ['LOW', 'MEDIUM', 'HIGH'];

export const TICKET_STATUSES = ['OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED'];

export const supportService = {
  // User endpoints
  async createTicket({ subject, category, priority, description, attachment }) {
    if (attachment) {
      const formData = new FormData();
      formData.append('subject', subject.trim());
      formData.append('category', category);
      formData.append('priority', priority);
      formData.append('description', description.trim());
      formData.append('attachment', attachment);
      const { data } = await api.post('/support/tickets', formData, {
        headers: { 'Content-Type': 'multipart/form-data' },
      });
      return data;
    }

    const { data } = await api.post('/support/tickets', {
      subject: subject.trim(),
      category,
      priority,
      description: description.trim(),
    });
    return data;
  },

  async getMyTickets({ status, search } = {}) {
    const params = {};
    if (status && status !== 'ALL') params.status = status;
    if (search && search.trim()) params.search = search.trim();
    const { data } = await api.get('/support/tickets/my', { params });
    return Array.isArray(data) ? data : [];
  },

  async getMyTicketDetail(id) {
    const { data } = await api.get(`/support/tickets/${id}`);
    return data;
  },

  async addUserReply(id, message) {
    const { data } = await api.post(`/support/tickets/${id}/replies`, {
      message: message.trim(),
    });
    return data;
  },

  async openAttachment(id, fileName, isAdmin = false) {
    const url = isAdmin
      ? `/admin/support/tickets/${id}/attachment`
      : `/support/tickets/${id}/attachment`;
    const response = await api.get(url, { responseType: 'blob' });
    const blobUrl = URL.createObjectURL(response.data);
    const link = document.createElement('a');
    link.href = blobUrl;
    link.target = '_blank';
    link.download = fileName || 'attachment';
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    setTimeout(() => URL.revokeObjectURL(blobUrl), 15000);
  },

  // Admin endpoints
  async getAdminStatistics() {
    const { data } = await api.get('/admin/support/tickets/statistics');
    return data || {};
  },

  async getAdminTickets({ status, priority, search, page = 0, size = 15 } = {}) {
    const params = { page, size };
    if (status && status !== 'ALL') params.status = status;
    if (priority && priority !== 'ALL') params.priority = priority;
    if (search && search.trim()) params.search = search.trim();
    const { data } = await api.get('/admin/support/tickets', { params });
    return data || { content: [], totalPages: 0, totalElements: 0, number: 0 };
  },

  async getAdminTicketDetail(id) {
    const { data } = await api.get(`/admin/support/tickets/${id}`);
    return data;
  },

  async addAdminReply(id, { message, markInProgress = false }) {
    const { data } = await api.post(`/admin/support/tickets/${id}/reply`, {
      message: message.trim(),
      markInProgress,
    });
    return data;
  },

  async updateAdminTicketStatus(id, { status, resolutionMessage, note }) {
    const { data } = await api.patch(`/admin/support/tickets/${id}/status`, {
      status,
      resolutionMessage: resolutionMessage ? resolutionMessage.trim() : null,
      note: note ? note.trim() : null,
    });
    return data;
  },
};

export default supportService;
