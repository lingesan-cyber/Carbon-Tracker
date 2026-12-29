import api from './api';

export const badgeService = {
  /**
   * Fetches the complete Gamification Overview for the authenticated user,
   * including Eco Level, Next Challenge, Streak Calendar, Daily Missions,
   * Badges with progress, and Environmental Impact Summary.
   */
  async getOverview(year, month) {
    const params = {};
    if (year) params.year = year;
    if (month) params.month = month;
    const { data } = await api.get('/badges/overview', { params });
    return data;
  },

  /**
   * Legacy / direct badges endpoint with enriched progress and tier mapping.
   */
  async getBadges() {
    try {
      const overview = await this.getOverview();
      if (overview?.badges) {
        return overview.badges;
      }
    } catch {
      // Fallback to separate endpoints if overview is unavailable
    }

    const [{ data: available }, { data: earned }] = await Promise.all([
      api.get('/badges'),
      api.get('/badges/earned'),
    ]);
    const earnedMap = new Map(earned.map((badge) => [badge.id, badge]));

    return available.map((badge) => {
      const earnedItem = earnedMap.get(badge.id);
      const isUnlocked = Boolean(earnedItem);
      return {
        ...badge,
        tier: badge.tier || 'BRONZE',
        category: badge.category || 'GENERAL',
        xpReward: badge.xpReward || 50,
        unlocked: isUnlocked,
        unlockedAt: earnedItem ? earnedItem.earnedAt : null,
        progressPercentage: isUnlocked ? 100 : 0,
        currentProgress: isUnlocked ? badge.criteriaValue : 0,
        requiredProgress: badge.criteriaValue,
        remainingProgress: isUnlocked ? 0 : badge.criteriaValue,
      };
    });
  },
};

export default badgeService;
