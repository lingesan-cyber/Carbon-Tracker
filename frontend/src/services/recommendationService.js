import api from './api';

export const recommendationService = {
  getRecommendations: async (lang) => {
    const params = lang ? { lang } : {};
    const response = await api.get('/recommendations', { params, timeout: 60000 });
    return response.data;
  },

  regenerateRecommendations: async (lang) => {
    const params = lang ? { lang } : {};
    const response = await api.post('/recommendations/generate', null, { params, timeout: 75000 });
    return response.data;
  },

  getOverview: async (lang) => {
    const params = lang ? { lang } : {};
    const response = await api.get('/recommendations/overview', { params });
    return response.data;
  },

  getHistory: async () => {
    const response = await api.get('/recommendations/history');
    return response.data;
  },

  getHistoryDetail: async (id) => {
    const response = await api.get(`/recommendations/history/${id}`);
    return response.data;
  },
};

export default recommendationService;
