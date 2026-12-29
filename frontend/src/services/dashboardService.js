import api from './api';
import { CATEGORIES } from '../utils/constants';
import { ACTIVITY_TYPES } from '../utils/constants';
import { calculateEquivalents } from '../utils/emissionCalculator';

const toNumber = (value) => Number(value || 0);

const formatDate = (date) => {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
};

export const dashboardService = {
  async getDashboardSummary() {
    const today = new Date();
    const from = new Date(today.getFullYear(), today.getMonth() - 5, 1);
    const { data } = await api.get('/dashboard');
    let analytics = null;
    try {
      const analyticsResponse = await api.get('/analytics', {
        params: {
          from: formatDate(from),
          to: formatDate(today),
        },
      });
      analytics = analyticsResponse.data;
    } catch (error) {
      console.error('Failed to load detailed analytics; using dashboard summary', error);
    }

    const total = toNumber(data.totalCo2Kg);
    const recentActivities = (data.recentActivities || []).map((activity) => ({
      ...activity,
      name: ACTIVITY_TYPES.find((type) => type.id === activity.activityType)?.name || activity.activityType,
      date: activity.logDate,
      emission: activity.co2eKg,
    }));
    const categoryData = analytics?.categories
      || Object.entries(data.categoryWiseEmissions || {}).map(([category, totalCo2Kg]) => ({
        category,
        totalCo2Kg,
      }));
    const categoryBreakdown = categoryData.map(({ category, totalCo2Kg }) => ({
      key: category,
      name: CATEGORIES[category]?.label || category,
      value: toNumber(totalCo2Kg),
      color: CATEGORIES[category]?.color || '#059669',
      percentage: total ? Math.round((toNumber(totalCo2Kg) / total) * 100) : 0,
    }));
    const daily = analytics?.daily || recentActivities
      .slice()
      .reverse()
      .map((activity) => ({
        date: activity.date,
        totalCo2Kg: activity.emission,
      }));
    const trendData = daily.slice(-7).map(({ date, totalCo2Kg }) => ({
      day: date,
      emissions: toNumber(totalCo2Kg),
      target: 0,
    }));
    const last7 = daily.slice(-7);
    const prev7 = daily.slice(-14, -7);
    const current7Total = last7.reduce((sum, d) => sum + toNumber(d.totalCo2Kg), 0);
    const previous7Total = prev7.reduce((sum, d) => sum + toNumber(d.totalCo2Kg), 0);
    const deltaKg = current7Total - previous7Total;
    const hasPreviousWindow = prev7.length > 0 && previous7Total > 0;
    const percentChange = hasPreviousWindow
      ? Math.round(((current7Total - previous7Total) / previous7Total) * 1000) / 10
      : null;
    const weeklyComparison = {
      days: last7.map(({ date, totalCo2Kg }) => ({
        date,
        label: String(date).slice(5),
        emissions: Math.round(toNumber(totalCo2Kg) * 100) / 100,
      })),
      currentTotal: Math.round(current7Total * 100) / 100,
      previousTotal: Math.round(previous7Total * 100) / 100,
      deltaKg: Math.round(deltaKg * 100) / 100,
      percentChange,
      hasPreviousWindow,
      direction:
        !hasPreviousWindow
          ? (current7Total > 0 ? 'new' : 'flat')
          : Math.abs(deltaKg) < 0.01
          ? 'flat'
          : deltaKg < 0
          ? 'decrease'
          : 'increase',
    };
    const monthlyHistory = (analytics?.monthly || []).map(({ month, totalCo2Kg }) => ({
      month,
      emissions: toNumber(totalCo2Kg),
    }));

    return {
      totalEmissions: total,
      dailyEmissions: toNumber(data.dailyCo2Kg),
      weeklyEmissions: toNumber(data.weeklyCo2Kg),
      monthlyEmissions: toNumber(data.monthlyCo2Kg),
      reductionPercent: 0,
      ecoScore: 0,
      categoryBreakdown,
      trendData,
      weeklyComparison,
      monthlyHistory,
      equivalents: calculateEquivalents(total),
      recentActivities,
      totalActivities: data.totalActivities || 0,
      averageCo2Kg: toNumber(data.averageCo2Kg),
    };
  },
};
