import api from './api';

export const leaderboardService = {
  async getOverview(period = 'THIS_MONTH') {
    const { data } = await api.get('/leaderboard/overview', {
      params: { period },
    });
    return data;
  },

  async getRankings(period = 'THIS_MONTH', page = 0, size = 10) {
    const { data } = await api.get('/leaderboard/rankings', {
      params: { period, page, size },
    });
    return data;
  },

  async getBenchmarks(period = 'THIS_MONTH') {
    const { data } = await api.get('/leaderboard/benchmarks', {
      params: { period },
    });
    return data;
  },

  async getCategoryBenchmarks(period = 'THIS_MONTH') {
    const { data } = await api.get('/leaderboard/category-benchmarks', {
      params: { period },
    });
    return data;
  },

  async getMyPerformance(period = 'THIS_MONTH') {
    const { data } = await api.get('/leaderboard/my-performance', {
      params: { period },
    });
    return data;
  },
};

export default leaderboardService;
