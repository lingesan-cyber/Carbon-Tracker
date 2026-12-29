import api from './api';

const resolveBasePath = (roleScope = 'USER') => {
  switch (roleScope?.toUpperCase()) {
    case 'ADMIN':
      return '/admin/notifications';
    case 'ORGANIZATION':
      return '/org/notifications';
    case 'USER':
    default:
      return '/notifications';
  }
};

export const notificationService = {
  async getNotifications({ roleScope = 'USER', unreadOnly = false, page = 0, size = 20 } = {}) {
    const base = resolveBasePath(roleScope);
    const { data } = await api.get(base, {
      params: { unreadOnly, page, size },
    });
    return data || { items: [], unreadCount: 0, totalElements: 0, totalPages: 0, page: 0, size };
  },

  async getUnreadCount(roleScope = 'USER') {
    const base = resolveBasePath(roleScope);
    const { data } = await api.get(`${base}/unread-count`);
    return Number(data?.unreadCount ?? 0);
  },

  async markAsRead(roleScope = 'USER', notificationId) {
    const base = resolveBasePath(roleScope);
    const { data } = await api.patch(`${base}/${notificationId}/read`);
    window.dispatchEvent(new CustomEvent('carbon:notifications-updated'));
    return data;
  },

  async markAllAsRead(roleScope = 'USER') {
    const base = resolveBasePath(roleScope);
    await api.patch(`${base}/read-all`);
    window.dispatchEvent(new CustomEvent('carbon:notifications-updated'));
  },
};

export default notificationService;
