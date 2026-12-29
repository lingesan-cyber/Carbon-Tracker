import api from './api';

export const userService = {
  async getProfile() {
    const { data } = await api.get('/users/profile');
    return data;
  },

  async updateProfile(profile) {
    const { data } = await api.put('/users/profile', profile);
    return data;
  },

  async changePassword(passwordData) {
    await api.put('/users/change-password', passwordData);
  },

  async updatePreferences(preferences) {
    const { data } = await api.patch('/users/preferences', preferences);
    return data;
  },
};
