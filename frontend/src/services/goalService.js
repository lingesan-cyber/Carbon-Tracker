import api from './api';
import { getLocalDateString } from '../utils/emissionCalculator';

const mapGoal = (goal) => {
  const isAchieved = goal.status === 'COMPLETED' || goal.predictionStatus === 'ACHIEVED';
  const isPaused = goal.status === 'PAUSED';
  const isFailed = goal.status === 'FAILED' || goal.predictionStatus === 'FAILED' || goal.predictionStatus === 'EXPIRED';
  const hasActivityData = Boolean(goal.hasActivityData);

  return {
    ...goal,
    currentKg: hasActivityData ? Number(goal.currentEmissions ?? goal.currentValue ?? 0) : null,
    targetKg: Number(goal.targetEmissions ?? goal.targetValue ?? 0),
    baselineKg: Number(goal.baselineEmissions ?? (Number(goal.targetValue || 0) * 1.25)),
    targetDate: goal.endDate,
    progress: isAchieved ? 100 : hasActivityData ? Number(goal.completionPercentage ?? goal.progressPercent ?? 0) : 0,
    completionPercentage: isAchieved ? 100 : hasActivityData ? Number(goal.completionPercentage ?? goal.progressPercent ?? 0) : 0,
    targetReductionPercentage: Number(goal.targetReductionPercentage ?? 20),
    currentReductionPercentage: hasActivityData ? Number(goal.currentReductionPercentage ?? 0) : 0,
    isEmissionIncrease: Boolean(hasActivityData && (goal.isEmissionIncrease || (goal.currentReductionPercentage < 0))),
    emissionDifferenceKg: Number(goal.emissionDifferenceKg ?? 0),
    totalExpectedReductionKg: Number(goal.totalExpectedReductionKg ?? 0),
    status: isAchieved ? 'ACHIEVED' : isFailed ? 'FAILED' : isPaused ? 'PAUSED' : 'IN_PROGRESS',
    rawStatus: goal.status,
    hasActivityData,
    celebrationShown: Boolean(goal.celebrationShown),
    predictionStatus: goal.predictionStatus || 'ON_TRACK',
    predictionExplanation: goal.predictionExplanation || '',
    expectedProgressPercent: Number(goal.expectedProgressPercent || 0),
    requiredWeeklyReductionRate: Number(goal.requiredWeeklyReductionRate || 0),
    daysRemaining: Number(goal.daysRemaining ?? 0),
    durationDays: Number(goal.durationDays || 30),
    category: goal.category || null,
    categoryLabel: goal.categoryLabel || 'All Categories',
  };
};

const toPayload = (goal) => ({
  title: goal.title,
  description: goal.description || '',
  targetValue: Number(goal.targetValue ?? goal.targetKg ?? 0),
  currentValue: Number(goal.currentValue ?? goal.currentKg ?? 0),
  unit: goal.unit || 'kg CO2e',
  startDate: goal.startDate || getLocalDateString(),
  endDate: goal.endDate || goal.targetDate,
  targetReductionPercentage: goal.targetReductionPercentage ? Number(goal.targetReductionPercentage) : undefined,
  baselineEmissions: goal.baselineEmissions ? Number(goal.baselineEmissions) : undefined,
  durationDays: goal.durationDays ? Number(goal.durationDays) : undefined,
  category: goal.category && goal.category !== 'ALL' ? goal.category : null,
});

export const goalService = {
  async getGoals() {
    const { data } = await api.get('/goals');
    return Array.isArray(data) ? data.map(mapGoal) : [];
  },

  async getSummary() {
    const { data } = await api.get('/goals/summary');
    return data || {};
  },

  async getBaseline(startDate, category) {
    const params = {};
    if (startDate) params.startDate = startDate;
    if (category && category !== 'ALL') params.category = category;
    const { data } = await api.get('/goals/baseline', { params });
    return data || {};
  },

  async getWeeklyProgress(goalId) {
    const { data } = await api.get(`/goals/${goalId}/weekly-progress`);
    return Array.isArray(data) ? data : [];
  },

  async createGoal(goalData) {
    const { data } = await api.post('/goals', toPayload(goalData));
    return mapGoal(data);
  },

  async updateGoal(id, updates) {
    if (updates.status) {
      const dbStatus = updates.status === 'ACHIEVED'
        ? 'COMPLETED'
        : updates.status === 'PAUSED'
        ? 'PAUSED'
        : 'ACTIVE';

      const { data } = await api.patch(`/goals/${id}/status`, null, {
        params: { status: dbStatus },
      });
      return mapGoal(data);
    }
    const { data } = await api.put(`/goals/${id}`, toPayload(updates));
    return mapGoal(data);
  },

  async pauseGoal(id) {
    const { data } = await api.patch(`/goals/${id}/pause`);
    return mapGoal(data);
  },

  async resumeGoal(id) {
    const { data } = await api.patch(`/goals/${id}/resume`);
    return mapGoal(data);
  },

  async recalculateGoals() {
    const { data } = await api.post('/goals/recalculate');
    return Array.isArray(data) ? data.map(mapGoal) : [];
  },

  async deleteGoal(id) {
    await api.delete(`/goals/${id}`);
    return { success: true, id };
  },

  async getNotifications() {
    const { data } = await api.get('/goals/notifications');
    return Array.isArray(data) ? data : [];
  },

  async markNotificationRead(id) {
    await api.patch(`/goals/notifications/${id}/read`);
  },

  async markAllNotificationsRead() {
    await api.patch('/goals/notifications/read-all');
  },

  async markCelebrationSeen(id) {
    try {
      const { data } = await api.patch(`/goals/${id}/celebration-seen`);
      return mapGoal(data);
    } catch (err) {
      console.warn('Failed to mark celebration seen:', err);
      return null;
    }
  },
};

export default goalService;
