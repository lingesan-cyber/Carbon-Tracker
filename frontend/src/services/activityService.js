import api from './api';
import { ACTIVITY_TYPES } from '../utils/constants';

const mapActivity = (activity) => ({
  ...activity,
  name: ACTIVITY_TYPES.find((type) => type.id === activity.activityType)?.name || activity.activityType,
  date: activity.logDate,
  emission: activity.co2eKg,
});

const toPayload = (data) => ({
  emissionFactorId: data.emissionFactorId || null,
  category: data.category,
  activityType: data.activityType,
  quantity: Number(data.quantity),
  unit: data.unit,
  logDate: data.logDate || data.date,
});

export const activityService = {
  async getActivities() {
    const { data } = await api.get('/activities');
    return data.map(mapActivity);
  },

  async addActivity(activityData) {
    const { data } = await api.post('/activities', toPayload(activityData));
    return mapActivity(data);
  },

  async updateActivity(id, activityData) {
    const { data } = await api.put(`/activities/${id}`, toPayload(activityData));
    return mapActivity(data);
  },

  async deleteActivity(id) {
    await api.delete(`/activities/${id}`);
    return { success: true, id };
  },
};
