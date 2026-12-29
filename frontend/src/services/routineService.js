import api from './api';

export const routineService = {
  async getOverview() {
    const { data } = await api.get('/routines/overview');
    return data;
  },

  async listRoutines() {
    const { data } = await api.get('/routines');
    return data;
  },

  async createRoutine(payload) {
    const { data } = await api.post('/routines', payload);
    return data;
  },

  async updateRoutine(id, payload) {
    const { data } = await api.put(`/routines/${id}`, payload);
    return data;
  },

  async pauseRoutine(id) {
    const { data } = await api.post(`/routines/${id}/pause`);
    return data;
  },

  async resumeRoutine(id) {
    const { data } = await api.post(`/routines/${id}/resume`);
    return data;
  },

  async skipToday(id) {
    const { data } = await api.post(`/routines/${id}/skip-today`);
    return data;
  },

  async deleteRoutine(id) {
    await api.delete(`/routines/${id}`);
  },

  async getHistory({ status = 'ALL', routineId = null, page = 0, size = 10 } = {}) {
    const params = { page, size };
    if (status && status !== 'ALL') params.status = status;
    if (routineId) params.routineId = routineId;
    const { data } = await api.get('/routines/history', { params });
    return data;
  },

  async getActiveEmissionFactors() {
    const { data } = await api.get('/emission-factors');
    return Array.isArray(data) ? data : [];
  },
};

export default routineService;
