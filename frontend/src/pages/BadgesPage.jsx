import React, { useState, useEffect, useCallback } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Award,
  RefreshCw,
} from 'lucide-react';
import Button from '../components/common/Button';
import BadgeCard from '../components/badges/BadgeCard';
import EcoLevelCard from '../components/badges/EcoLevelCard';
import NextChallengeCard from '../components/badges/NextChallengeCard';
import StreakCalendar from '../components/badges/StreakCalendar';
import DailyMissions from '../components/badges/DailyMissions';
import BadgeFilterBar from '../components/badges/BadgeFilterBar';
import BadgeDetailModal from '../components/badges/BadgeDetailModal';
import CelebrationModal from '../components/badges/CelebrationModal';
import ImpactSummary from '../components/badges/ImpactSummary';
import { badgeService } from '../services/badgeService';
import { useNotification } from '../context/NotificationContext';
import { translateBadge } from '../utils/dynamicTranslation';

const SEEN_BADGES_KEY = 'carbon_tracker_seen_badges';

const BadgesPage = () => {
  const { t } = useTranslation();
  const [overview, setOverview] = useState(null);
  const [isLoading, setIsLoading] = useState(true);
  const [isLoadingMonth, setIsLoadingMonth] = useState(false);
  const [currentYearMonth, setCurrentYearMonth] = useState({
    year: new Date().getFullYear(),
    month: new Date().getMonth() + 1,
  });

  // Filters
  const [statusFilter, setStatusFilter] = useState('ALL'); // 'ALL' | 'UNLOCKED' | 'LOCKED'
  const [tierFilter, setTierFilter] = useState('ALL'); // 'ALL' | 'BRONZE' | 'SILVER' | 'GOLD' | 'PLATINUM'
  const [categoryFilter, setCategoryFilter] = useState('ALL');
  const [searchQuery, setSearchQuery] = useState('');

  // Modals
  const [selectedBadge, setSelectedBadge] = useState(null);
  const [celebrationBadge, setCelebrationBadge] = useState(null);

  const { showNotification } = useNotification();

  const checkForNewAchievements = useCallback((badgesList) => {
    if (!badgesList || badgesList.length === 0) return;

    try {
      const stored = localStorage.getItem(SEEN_BADGES_KEY);
      const unlockedBadges = badgesList.filter((b) => b.unlocked);
      const unlockedIds = unlockedBadges.map((b) => String(b.id));

      if (stored === null) {
        // First visit: acknowledge current badges so user isn't spammed
        localStorage.setItem(SEEN_BADGES_KEY, JSON.stringify(unlockedIds));
      } else {
        const seenIds = new Set(JSON.parse(stored));
        const newlyUnlocked = unlockedBadges.filter((b) => !seenIds.has(String(b.id)));

        if (newlyUnlocked.length > 0) {
          // Celebrate the first newly unlocked badge
          setCelebrationBadge(newlyUnlocked[0]);

          // Update storage with all unlocked IDs
          const updatedSeen = Array.from(new Set([...seenIds, ...unlockedIds]));
          localStorage.setItem(SEEN_BADGES_KEY, JSON.stringify(updatedSeen));
        }
      }
    } catch (e) {
      console.warn('Could not check seen badges in localStorage:', e);
    }
  }, []);

  const loadOverview = async (year, month, isMonthChange = false) => {
    try {
      if (isMonthChange) {
        setIsLoadingMonth(true);
      } else {
        setIsLoading(true);
      }

      const y = year || currentYearMonth.year;
      const m = month || currentYearMonth.month;

      let data = null;

      try {
        data = await badgeService.getOverview(y, m);
      } catch (overviewErr) {
        console.warn('Overview endpoint failed or unreachable, falling back to legacy badge endpoints:', overviewErr);

        // Fallback to getBadges() to guarantee badges load even if /overview is temporarily unavailable
        const fallbackBadges = await badgeService.getBadges();
        const unlockedBadges = fallbackBadges.filter((b) => b.unlocked);
        const lockedBadges = fallbackBadges.filter((b) => !b.unlocked);

        let nextChal = null;
        if (lockedBadges.length > 0) {
          const sortedLocked = [...lockedBadges].sort(
            (a, b) => (b.progressPercentage || 0) - (a.progressPercentage || 0)
          );
          const target = sortedLocked[0];
          nextChal = {
            badge: target,
            currentProgress: target.currentProgress || 0,
            requiredProgress: target.requiredProgress || target.criteriaValue || 1,
            remainingRequired: target.remainingProgress || target.criteriaValue || 1,
            progressPercentage: target.progressPercentage || 0,
            remainingUnit: 'steps',
            motivationalMessage: `Complete this activity to earn +${target.xpReward || 50} XP!`,
          };
        }

        const totalXp = unlockedBadges.reduce((sum, b) => sum + (b.xpReward || 50), 0);

        data = {
          ecoLevel: {
            levelNumber: totalXp >= 1500 ? 4 : totalXp >= 750 ? 3 : totalXp >= 300 ? 2 : 1,
            levelName:
              totalXp >= 1500
                ? 'Eco Legend'
                : totalXp >= 750
                  ? 'Eco Champion'
                  : totalXp >= 300
                    ? 'Eco Explorer'
                    : 'Eco Beginner',
            currentXp: totalXp,
            nextLevelXp: totalXp >= 1500 ? 3000 : totalXp >= 750 ? 1500 : totalXp >= 300 ? 750 : 300,
            prevLevelXp: totalXp >= 1500 ? 1500 : totalXp >= 750 ? 750 : totalXp >= 300 ? 300 : 0,
            progressPercentage: totalXp >= 3000 ? 100 : Math.min(100, (totalXp / 300) * 100),
            nextLevelName:
              totalXp >= 1500
                ? 'Planet Guardian'
                : totalXp >= 750
                  ? 'Eco Legend'
                  : totalXp >= 300
                    ? 'Eco Champion'
                    : 'Eco Explorer',
            xpToNextLevel: Math.max(0, 300 - totalXp),
            isMaxLevel: totalXp >= 3000,
          },
          stats: {
            totalValidActivities: 0,
            totalCo2eReducedKg: 0,
            unlockedBadgesCount: unlockedBadges.length,
            totalBadgesCount: fallbackBadges.length,
            currentStreak: 0,
            longestStreak: 0,
            totalXp: totalXp,
            milestones: [
              {
                title: 'First Activity Logged',
                description: 'Log your first carbon activity',
                achieved: unlockedBadges.some((b) => b.name === 'First Step'),
                icon: 'Footprints',
              },
              {
                title: '3-Day Logging Rhythm',
                description: 'Maintain 3 consecutive days of mindful tracking',
                achieved: unlockedBadges.some((b) => b.name === 'Streak Starter'),
                icon: 'Flame',
              },
              {
                title: 'Badge Collector (5+ Badges)',
                description: 'Earn 5 or more verified sustainability badges',
                achieved: unlockedBadges.length >= 5,
                icon: 'Award',
              },
              {
                title: 'Level 2: Eco Explorer',
                description: 'Accumulate 300+ XP through consistent actions',
                achieved: totalXp >= 300,
                icon: 'Sparkles',
              },
              {
                title: 'Target Achieved',
                description: 'Successfully fulfill a 30-day carbon reduction target',
                achieved: false,
                icon: 'CheckCircle2',
              },
            ],
          },
          nextChallenge: nextChal,
          streakCalendar: {
            year: y,
            month: m,
            currentStreak: 0,
            longestStreak: 0,
            activeDaysThisMonth: 0,
            daysInMonth: 30,
            consistencyPercentage: 0,
            activeDates: [],
            dateSummaries: {},
          },
          dailyMissions: [
            {
              id: 'mission_transit',
              title: 'Clean Commuter',
              description: 'Log a public transit, cycling or walking commute today',
              category: 'TRANSPORTATION',
              currentProgress: 0,
              targetProgress: 1,
              completed: false,
              xpReward: 25,
            },
            {
              id: 'mission_energy',
              title: 'Energy Mindfulness',
              description: 'Record your household electricity or natural gas usage today',
              category: 'ENERGY',
              currentProgress: 0,
              targetProgress: 1,
              completed: false,
              xpReward: 20,
            },
            {
              id: 'mission_food_waste',
              title: 'Sustainable Choices',
              description: 'Log a plant-based meal, compost, or recycling activity today',
              category: 'FOOD',
              currentProgress: 0,
              targetProgress: 1,
              completed: false,
              xpReward: 25,
            },
            {
              id: 'mission_streak',
              title: 'Daily Habit Keeper',
              description: 'Record at least one carbon activity today to sustain your streak',
              category: 'STREAK',
              currentProgress: 0,
              targetProgress: 1,
              completed: false,
              xpReward: 15,
            },
          ],
          badges: fallbackBadges,
        };
      }

      setOverview(data);
      if (data?.streakCalendar) {
        setCurrentYearMonth({
          year: data.streakCalendar.year,
          month: data.streakCalendar.month,
        });
      }

      // Check for celebration only on full load
      if (!isMonthChange && data?.badges) {
        checkForNewAchievements(data.badges);
      }
    } catch (err) {
      console.error('All badge loading attempts failed:', err);
      showNotification(
        t('badges.errorDefault', { defaultValue: 'Unable to load achievements. Please try again.' }),
        'error'
      );
    } finally {
      setIsLoading(false);
      setIsLoadingMonth(false);
    }
  };

  useEffect(() => {
    loadOverview();
  }, []);

  const handleMonthChange = (year, month) => {
    loadOverview(year, month, true);
  };

  const badges = overview?.badges || [];
  const unlockedCount = badges.filter((b) => b.unlocked).length;
  const lockedCount = badges.filter((b) => !b.unlocked).length;
  const isAllUnlocked = badges.length > 0 && unlockedCount === badges.length;

  const filteredBadges = badges.filter((b) => {
    // Status
    if (statusFilter === 'UNLOCKED' && !b.unlocked) return false;
    if (statusFilter === 'LOCKED' && b.unlocked) return false;

    // Tier
    if (tierFilter !== 'ALL' && b.tier?.toUpperCase() !== tierFilter.toUpperCase()) {
      return false;
    }

    // Category
    if (categoryFilter !== 'ALL' && b.category?.toUpperCase() !== categoryFilter.toUpperCase()) {
      return false;
    }

    // Search query
    if (searchQuery.trim()) {
      const q = searchQuery.toLowerCase();
      const loc = translateBadge(b);
      const title = (loc.name || b.name || '').toLowerCase();
      const desc = (loc.description || b.description || '').toLowerCase();
      if (!title.includes(q) && !desc.includes(q)) {
        return false;
      }
    }

    return true;
  });

  return (
    <div className="space-y-6 sm:space-y-8 animate-fade-in pb-16">
      {/* Feature A: Top Eco Level Card */}
      <EcoLevelCard
        ecoLevel={overview?.ecoLevel}
        stats={overview?.stats}
      />

      {/* Synchronize & Controls Bar */}
      <div className="flex items-center justify-between gap-4">
        <div>
          <h3 className="text-xl font-black text-slate-900 tracking-tight">
            {t('badges.achievementHub', { defaultValue: 'Sustainability Achievement Hub' })}
          </h3>
          <p className="text-xs text-slate-500">
            {t('badges.hubSubtitle', { defaultValue: 'Gamified habits, verified streak rhythms, and eco honors' })}
          </p>
        </div>

        <Button
          variant="outline"
          size="sm"
          onClick={() => loadOverview()}
          disabled={isLoading}
          icon={RefreshCw}
          className={isLoading ? 'animate-spin' : ''}
        >
          {t('badges.syncProgress', { defaultValue: 'Sync Progress' })}
        </Button>
      </div>

      {/* Feature B: Next Challenge & Feature E: Daily Missions */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6 items-stretch">
        <NextChallengeCard
          nextChallenge={overview?.nextChallenge}
          onSelectBadge={(badge) => setSelectedBadge(badge)}
          totalBadgesCount={badges.length}
          allBadgesUnlocked={isAllUnlocked}
        />

        <DailyMissions
          dailyMissions={overview?.dailyMissions}
        />
      </div>

      {/* Feature C: Sustainability Streak Calendar */}
      <StreakCalendar
        streakCalendar={overview?.streakCalendar}
        onMonthChange={handleMonthChange}
        isLoadingMonth={isLoadingMonth}
      />

      {/* Feature G: Environmental Impact Summary */}
      <ImpactSummary
        stats={overview?.stats}
      />

      {/* Feature D: Interactive Badge Collection Filters */}
      <div className="space-y-4 pt-2">
        <div className="flex items-center justify-between">
          <div>
            <h3 className="text-xl font-black text-slate-900 tracking-tight">
              {t('badges.badgeCollectionTitle', { defaultValue: 'Badge Collection' })}
            </h3>
            <p className="text-xs text-slate-500">
              {t('badges.collectionSubtitle', { defaultValue: 'Earn Bronze, Silver, Gold and Platinum badges across lifestyle categories' })}
            </p>
          </div>
        </div>

        <BadgeFilterBar
          statusFilter={statusFilter}
          setStatusFilter={setStatusFilter}
          tierFilter={tierFilter}
          setTierFilter={setTierFilter}
          categoryFilter={categoryFilter}
          setCategoryFilter={setCategoryFilter}
          searchQuery={searchQuery}
          setSearchQuery={setSearchQuery}
          totalCount={badges.length}
          unlockedCount={unlockedCount}
          lockedCount={lockedCount}
        />

        {/* Badges Grid */}
        {isLoading && !overview ? (
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 gap-4">
            {Array.from({ length: 8 }).map((_, i) => (
              <div key={i} className="h-52 bg-slate-100 rounded-3xl animate-pulse" />
            ))}
          </div>
        ) : filteredBadges.length === 0 ? (
          <div className="text-center py-16 bg-white rounded-3xl border border-slate-200 p-6 space-y-3">
            <Award className="w-12 h-12 text-slate-300 mx-auto" />
            <div className="space-y-1">
              <h4 className="text-sm font-bold text-slate-800">
                {t('badges.noBadgesInFilter', { defaultValue: 'No badges match your active filters' })}
              </h4>
              <p className="text-xs text-slate-500 max-w-sm mx-auto">
                {t('badges.tryClearingFilters', { defaultValue: 'Try resetting the tier, category, or search keywords to view other achievements.' })}
              </p>
            </div>
            <button
              onClick={() => {
                setStatusFilter('ALL');
                setTierFilter('ALL');
                setCategoryFilter('ALL');
                setSearchQuery('');
              }}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-slate-100 hover:bg-slate-200 text-xs font-bold text-slate-700 transition-colors"
            >
              <span>{t('badges.resetFilters', { defaultValue: 'Reset all filters' })}</span>
            </button>
          </div>
        ) : (
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 gap-4">
            {filteredBadges.map((badge) => (
              <BadgeCard
                key={badge.id}
                badge={badge}
                onSelect={(b) => setSelectedBadge(b)}
              />
            ))}
          </div>
        )}
      </div>

      {/* Feature D: Badge Detail Modal */}
      <BadgeDetailModal
        badge={selectedBadge}
        isOpen={Boolean(selectedBadge)}
        onClose={() => setSelectedBadge(null)}
      />

      {/* Feature F: Achievement Celebration Modal */}
      <CelebrationModal
        newBadge={celebrationBadge}
        isOpen={Boolean(celebrationBadge)}
        onClose={() => setCelebrationBadge(null)}
        onViewCollection={() => {
          setCelebrationBadge(null);
          window.scrollTo({ top: 900, behavior: 'smooth' });
        }}
      />
    </div>
  );
};

export default BadgesPage;
