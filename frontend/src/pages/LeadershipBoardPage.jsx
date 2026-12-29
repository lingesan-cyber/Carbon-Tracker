import React, { useState, useEffect, useMemo } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Trophy,
  Award,
  Sparkles,
  Footprints,
  Flame,
  TrendingDown,
  TrendingUp,
  RefreshCw,
  Clock,
  Users,
  ShieldCheck,
  Car,
  Zap,
  Utensils,
  ShoppingBag,
  Trash2,
  AlertCircle,
  ChevronDown,
  ChevronUp,
  Crown,
  CheckCircle2,
  Info,
} from 'lucide-react';
import {
  ResponsiveContainer,
  BarChart,
  Bar,
  XAxis,
  YAxis,
  Tooltip,
  Cell,
} from 'recharts';
import { useNotification } from '../context/NotificationContext';
import leaderboardService from '../services/leaderboardService';
import { useAuth } from '../context/AuthContext';
import { translateCategory, translateDynamicMessage } from '../utils/dynamicTranslation';

const PERIODS = [
  { key: 'THIS_MONTH', labelKey: 'leaderboard.period.thisMonth' },
  { key: 'LAST_MONTH', labelKey: 'leaderboard.period.lastMonth' },
  { key: 'LAST_3_MONTHS', labelKey: 'leaderboard.period.last3Months' },
  { key: 'ALL_TIME', labelKey: 'leaderboard.period.allTime' },
];

const CATEGORY_ICONS = {
  TRANSPORTATION: Car,
  ENERGY: Zap,
  FOOD: Utensils,
  SHOPPING: ShoppingBag,
  WASTE: Trash2,
};

const LeadershipBoardPage = () => {
  const { t, i18n } = useTranslation();
  const { user } = useAuth();
  const { showNotification } = useNotification();

  const [selectedPeriod, setSelectedPeriod] = useState('THIS_MONTH');
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState(null);
  const [data, setData] = useState(null);
  const [expandedLeaders, setExpandedLeaders] = useState(false);

  const fetchLeaderboard = async (period, isManualRefresh = false) => {
    if (isManualRefresh) setRefreshing(true);
    else setLoading(true);
    setError(null);

    try {
      const response = await leaderboardService.getOverview(period);
      setData(response);
      if (isManualRefresh) {
        showNotification(
          t('leaderboard.header.refreshSuccess', 'Leaderboard updated with latest community data!'),
          'success'
        );
      }
    } catch (err) {
      console.error('Failed to load leaderboard data:', err);
      setError(err?.response?.data?.message || err?.message || t('leaderboard.error.fetchFailed', 'Unable to fetch leaderboard metrics. Please try again.'));
      showNotification(
        t('leaderboard.error.fetchFailed', 'Unable to fetch leaderboard metrics. Please try again.'),
        'error'
      );
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  };

  useEffect(() => {
    fetchLeaderboard(selectedPeriod);
  }, [selectedPeriod]);

  const handleRefresh = () => {
    fetchLeaderboard(selectedPeriod, true);
  };

  // Helper to get translated period label
  const getPeriodLabel = (periodKey) => {
    const periodObj = PERIODS.find((p) => p.key === periodKey);
    return periodObj ? t(periodObj.labelKey, periodObj.key.replace('_', ' ')) : periodKey;
  };

  // Helper to localize badge names & level names
  const getBadgeName = (badgeName) => {
    if (!badgeName) return '';
    const key = badgeName.toLowerCase().replace(/[^a-z0-9]+/g, '_').replace(/^_+|_+$/g, '');
    if (i18n.exists(`badges.levels.${key}`)) {
      return t(`badges.levels.${key}`);
    }
    if (i18n.exists(`badges.items.${key}.name`)) {
      return t(`badges.items.${key}.name`);
    }
    return badgeName;
  };

  // Helper for dynamic localized benchmark insight
  const getBenchmarkInsight = () => {
    const bm = data?.benchmark;
    if (!bm) return null;
    const commAvg = Number(bm.communityAverage || 0);
    const diff = Number(bm.percentDifferenceFromCommunity || 0);
    const percentile = Math.round(bm.percentile || 0);
    const footprint = Number(bm.userFootprint || 0).toFixed(1);

    if (commAvg === 0) {
      return t('leaderboard.benchmark.insightFirst', bm.insightMessage);
    }
    if (diff < 0) {
      return t('leaderboard.benchmark.insightLower', {
        percent: Math.abs(diff).toFixed(1),
        percentile,
        defaultValue: bm.insightMessage,
      });
    }
    if (diff === 0) {
      return t('leaderboard.benchmark.insightMatch', {
        footprint,
        percentile,
        defaultValue: bm.insightMessage,
      });
    }
    return t('leaderboard.benchmark.insightHigher', {
      percent: Math.abs(diff).toFixed(1),
      percentile,
      defaultValue: bm.insightMessage,
    });
  };

  // Prepare horizontal comparison chart data strictly within the 3-color palette:
  // 1. Emerald Green (#10B981) - Primary User Accent
  // 2. Dark Forest Green (#022C22) - Top 10% Benchmark
  // 3. Soft Emerald Tint (#A7F3D0) - Community Average
  const benchmarkChartData = useMemo(() => {
    if (!data?.benchmark) return [];
    const myFootprint = Number(data.benchmark.userFootprint || 0);
    const top10 = Number(data.benchmark.top10Average || 0);
    const community = Number(data.benchmark.communityAverage || 0);

    return [
      {
        name: t('leaderboard.benchmark.yourFootprint', 'Your Footprint'),
        footprint: myFootprint,
        fill: '#10B981', // 1. Emerald Green
      },
      {
        name: t('leaderboard.benchmark.top10', 'Top 10% Benchmark'),
        footprint: top10,
        fill: '#022C22', // 2. Dark Forest Green
      },
      {
        name: t('leaderboard.benchmark.communityAvg', 'Community Average'),
        footprint: community,
        fill: '#A7F3D0', // 3. Soft Emerald Tint
      },
    ];
  }, [data, t, i18n.language]);

  // Real derived ranking insights strictly from existing API payload (no fabricated values)
  const rankingInsights = useMemo(() => {
    if (!data) return null;
    const rank = Number(data.myPerformance?.rank || 0);
    const totalParticipants = Number(data.myPerformance?.totalParticipants || data.totalEligibleUsers || 0);
    const usersAhead = rank > 0 ? Math.max(0, rank - 1) : null;
    const earnedBadges = Number(data.myPerformance?.earnedBadgesCount || 0);
    const ecoLevel = data.achievements?.ecoLevel || null;
    const bestCategory = (data.categoryBenchmarks || [])
      .filter((cat) => cat.difference != null)
      .sort((a, b) => Number(a.difference) - Number(b.difference))[0] || null;

    return {
      rank,
      totalParticipants,
      usersAhead,
      earnedBadges,
      ecoLevel,
      bestCategory,
    };
  }, [data]);

  const categoryCount = data?.categoryBenchmarks?.length || 0;
  const embedInsightsInCategoryGrid = categoryCount === 5 && Boolean(rankingInsights);

  // Format timestamp helper
  const formattedTime = useMemo(() => {
    if (!data?.lastUpdated) return t('common.justNow', 'Just now');
    try {
      const date = new Date(data.lastUpdated);
      return date.toLocaleTimeString(i18n.language || 'en', { hour: '2-digit', minute: '2-digit' });
    } catch {
      return t('common.justNow', 'Just now');
    }
  }, [data?.lastUpdated, i18n.language, t]);

  const renderRankingInsightsContent = () => {
    if (!rankingInsights) return null;
    const { rank, usersAhead, earnedBadges, ecoLevel, bestCategory } = rankingInsights;

    return (
      <div className="bg-gradient-to-br from-emerald-50/80 via-white to-teal-50/60 p-5 rounded-2xl border border-emerald-200/80 shadow-sm hover:shadow-card transition-all duration-200 flex flex-col h-full">
        <div className="flex items-center justify-between gap-2 mb-3">
          <div className="flex items-center gap-2.5 min-w-0">
            <div className="w-8 h-8 rounded-xl flex items-center justify-center bg-emerald-600 text-white shadow-xs flex-shrink-0">
              <Trophy className="w-4 h-4" />
            </div>
            <div className="min-w-0">
              <h3 className="font-bold text-sm text-slate-900 truncate">
                {t('leaderboard.insights.title', 'Your Ranking Insights')}
              </h3>
              <p className="text-[11px] text-slate-500 truncate">
                {t('leaderboard.insights.subtitle', 'Live snapshot from your rank data')}
              </p>
            </div>
          </div>
          {rank > 0 && (
            <span className="text-[10px] font-bold uppercase tracking-wider px-2 py-0.5 rounded-full bg-emerald-100 text-emerald-800 border border-emerald-200 flex-shrink-0 whitespace-nowrap">
              #{rank}
            </span>
          )}
        </div>

        <div className="grid grid-cols-2 gap-2.5 flex-1">
          <div className="p-2.5 rounded-xl bg-white/90 border border-emerald-100 flex flex-col justify-center">
            <span className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">
              {t('leaderboard.insights.usersAhead', 'Users Ahead')}
            </span>
            <span className="text-base font-extrabold text-slate-900 mt-0.5">
              {usersAhead === null ? '-' : usersAhead === 0 ? '0' : usersAhead}
            </span>
            <span className="text-[10px] text-slate-500 truncate">
              {usersAhead === 0
                ? t('leaderboard.insights.leading', 'Leading the board')
                : usersAhead === null
                ? t('leaderboard.insights.unranked', 'Log to rank')
                : t('leaderboard.insights.aheadOfYou', 'Ahead of you')}
            </span>
          </div>

          <div className="p-2.5 rounded-xl bg-white/90 border border-emerald-100 flex flex-col justify-center">
            <span className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">
              {t('leaderboard.insights.nextLevelXp', 'Next Level')}
            </span>
            <span className="text-base font-extrabold text-emerald-700 mt-0.5">
              {ecoLevel?.isMaxLevel
                ? t('leaderboard.insights.maxBadge', 'MAX')
                : ecoLevel?.xpToNextLevel != null
                ? `${ecoLevel.xpToNextLevel} XP`
                : '-'}
            </span>
            <span className="text-[10px] text-slate-500 truncate">
              {ecoLevel?.isMaxLevel
                ? t('leaderboard.achievements.maxRank', 'Max Rank Reached')
                : getBadgeName(ecoLevel?.nextLevelName) || t('leaderboard.insights.toAdvance', 'To advance')}
            </span>
          </div>
        </div>

        <div className="mt-3 pt-2.5 border-t border-emerald-100/90 flex items-center justify-between gap-2 text-[11px] text-slate-600">
          <span className="truncate">
            {bestCategory
              ? `${t('leaderboard.insights.strongest', 'Strongest')}: ${translateCategory(bestCategory.category) || bestCategory.categoryDisplayName}`
              : t('leaderboard.insights.badgesLabel', 'Earned Badges')}
          </span>
          <span className="font-bold text-emerald-800 whitespace-nowrap flex-shrink-0">
            {t('leaderboard.insights.badgeCount', {
              count: earnedBadges,
              defaultValue: `${earnedBadges} ${earnedBadges === 1 ? 'badge' : 'badges'}`,
            })}
          </span>
        </div>
      </div>
    );
  };

  return (
    <div className="space-y-6 animate-fade-in pb-10 min-w-0">
      {/* ======================================================== */}
      {/* SECTION A: HEADER & TIME FILTERS                         */}
      {/* ======================================================== */}
      <div className="bg-white p-5 sm:p-6 rounded-2xl border border-slate-200/90 shadow-sm flex flex-col lg:flex-row lg:items-center justify-between gap-5 transition-all">
        <div>
          <div className="inline-flex items-center gap-2 px-2.5 py-1 rounded-full bg-emerald-50 text-emerald-800 border border-emerald-200/80 text-xs font-semibold mb-2">
            <Trophy className="w-3.5 h-3.5 text-emerald-600" />
            <span>{t('leaderboard.title', 'Leadership Board')}</span>
            <span className="w-1.5 h-1.5 rounded-full bg-emerald-500 animate-pulse" />
            <span className="text-[10px] uppercase font-bold tracking-wider text-emerald-600">
              {t('nav.live', 'LIVE')}
            </span>
          </div>
          <h1 className="text-xl sm:text-2xl font-bold tracking-tight text-slate-900">
            {t('leaderboard.title', 'Leadership Board')}
          </h1>
          <p className="text-xs sm:text-sm text-slate-500 mt-0.5">
            {t('leaderboard.subtitle', 'See how your sustainability journey compares with the community.')}
          </p>

          {/* Quick Header Metadata Badges */}
          {data && !loading && (
            <div className="flex flex-wrap items-center gap-2 mt-3 text-xs font-medium">
              <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg bg-emerald-50 text-emerald-800 border border-emerald-200/70">
                <Crown className="w-3.5 h-3.5 text-emerald-600" />
                {t('leaderboard.header.rankBadge', { rank: data.myPerformance?.rank || '-' })}
              </span>
              <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg bg-slate-50 text-slate-700 border border-slate-200">
                <Users className="w-3.5 h-3.5 text-emerald-600" />
                {t('leaderboard.header.activeMembers', { count: data.totalEligibleUsers || 0 })}
              </span>
              <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg bg-slate-50 text-slate-500 border border-slate-200">
                <Clock className="w-3.5 h-3.5 text-slate-400" />
                {t('leaderboard.header.lastUpdated', { time: formattedTime })}
              </span>
            </div>
          )}
        </div>

        {/* Action Controls: Period Selector & Refresh */}
        <div className="flex flex-wrap items-center gap-3">
          <div className="flex flex-wrap sm:inline-flex gap-1 sm:gap-0 p-1 rounded-xl bg-slate-100 border border-slate-200/80 shadow-inner">
            {PERIODS.map((period) => {
              const active = selectedPeriod === period.key;
              return (
                <button
                  key={period.key}
                  type="button"
                  onClick={() => setSelectedPeriod(period.key)}
                  className={`px-3 sm:px-4 py-2 rounded-lg text-xs sm:text-sm font-semibold transition-all duration-200 whitespace-nowrap ${
                    active
                      ? 'bg-emerald-600 text-white shadow-sm shadow-emerald-700/20'
                      : 'text-slate-600 hover:text-emerald-800 hover:bg-white/60'
                  }`}
                >
                  {t(period.labelKey, period.key.replace('_', ' '))}
                </button>
              );
            })}
          </div>

          <button
            type="button"
            onClick={handleRefresh}
            disabled={loading || refreshing}
            title={t('leaderboard.header.refresh', 'Refresh Data')}
            className="p-2.5 rounded-xl bg-white text-emerald-700 hover:bg-emerald-50 border border-slate-200 hover:border-emerald-300 transition-all shadow-sm active:scale-95 disabled:opacity-50"
          >
            <RefreshCw className={`w-4 h-4 ${refreshing ? 'animate-spin' : ''}`} />
          </button>
        </div>
      </div>

      {/* Minimum Cohort Threshold Notice (if applicable) */}
      {data && !data.cohortThresholdMet && !loading && (
        <div className="p-4 rounded-2xl bg-emerald-50/80 border border-emerald-200 flex items-start gap-3 shadow-sm animate-fade-in">
          <Info className="w-5 h-5 text-emerald-700 flex-shrink-0 mt-0.5" />
          <div className="text-xs sm:text-sm text-slate-700 leading-relaxed">
            <span className="font-bold text-emerald-900">
              {t('leaderboard.cohortNotice.title', 'Community Baseline In Progress')} —{' '}
            </span>
            {t('leaderboard.cohortNotice.desc', {
              count: data.totalEligibleUsers ?? 0,
              defaultValue: `Community benchmarking will become available as more members join. Currently, there are ${data.totalEligibleUsers ?? 0} active members on the platform.`,
            })}
          </div>
        </div>
      )}

      {/* Error Banner */}
      {error && (
        <div className="p-4 rounded-2xl bg-rose-50 border border-rose-200 flex items-center justify-between gap-3 text-rose-800 text-sm shadow-sm">
          <div className="flex items-center gap-2">
            <AlertCircle className="w-5 h-5 text-rose-600 flex-shrink-0" />
            <span>{error}</span>
          </div>
          <button
            onClick={() => fetchLeaderboard(selectedPeriod)}
            className="px-3 py-1 rounded-xl bg-rose-600 hover:bg-rose-700 text-xs font-semibold text-white transition-colors shadow-sm"
          >
            {t('leaderboard.error.retry', 'Retry')}
          </button>
        </div>
      )}

      {/* Loading Skeletons */}
      {loading && !data && (
        <div className="space-y-6">
          <div className="grid grid-cols-2 md:grid-cols-3 lg:grid-cols-5 gap-4">
            {[...Array(5)].map((_, i) => (
              <div key={i} className="h-32 rounded-2xl bg-white border border-slate-200/80 animate-pulse shadow-sm" />
            ))}
          </div>
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-stretch">
            <div className="lg:col-span-7 h-80 rounded-2xl bg-white border border-slate-200/80 animate-pulse shadow-sm" />
            <div className="lg:col-span-5 h-80 rounded-2xl bg-white border border-slate-200/80 animate-pulse shadow-sm" />
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4 xl:gap-5">
            {[...Array(6)].map((_, i) => (
              <div key={i} className="h-44 rounded-2xl bg-white border border-slate-200/80 animate-pulse shadow-sm" />
            ))}
          </div>
          <div className="h-40 rounded-2xl bg-white border border-slate-200/80 animate-pulse shadow-sm" />
        </div>
      )}

      {/* Content Loaded */}
      {data && (
        <>
          {/* ======================================================== */}
          {/* SECTION B: YOUR PERFORMANCE OVERVIEW (5 CARDS)           */}
          {/* ======================================================== */}
          <div className="grid grid-cols-2 md:grid-cols-3 lg:grid-cols-5 items-stretch gap-4">
            {/* 1. Global Rank (Featured Highlight in Dark Forest Green) */}
            <div className="relative flex flex-col justify-between min-w-0 overflow-hidden rounded-2xl border border-emerald-800 bg-gradient-to-br from-emerald-950 via-emerald-900 to-forest-900 p-5 text-white shadow-card transition-all duration-300 hover:-translate-y-0.5 group">
              <div className="absolute top-0 right-0 p-3 opacity-10 group-hover:opacity-20 transition-opacity">
                <Crown className="w-16 h-16 text-emerald-300" />
              </div>
              <div className="flex items-center justify-between mb-3">
                <span className="text-xs font-semibold uppercase tracking-wider text-emerald-300/90">
                  {t('leaderboard.overview.globalRank', 'Your Global Rank')}
                </span>
                <div className="w-9 h-9 rounded-xl bg-emerald-800/60 border border-emerald-700/60 flex items-center justify-center text-emerald-300">
                  <Crown className="w-4 h-4" />
                </div>
              </div>
              <div>
                <div className="text-2xl sm:text-3xl font-extrabold tracking-tight text-white flex items-baseline gap-1">
                  <span>#{data.myPerformance?.rank || '-'}</span>
                  <span className="text-xs font-normal text-emerald-300/70">
                    / {data.totalEligibleUsers}
                  </span>
                </div>
                <div className="text-[11px] text-emerald-200/70 mt-1">
                  {t('leaderboard.overview.globalRankSub', { total: data.totalEligibleUsers })}
                </div>
              </div>
            </div>

            {/* 2. Eco Score */}
            <div className="relative flex flex-col justify-between min-w-0 overflow-hidden rounded-2xl border border-slate-200/80 bg-white p-5 text-slate-900 shadow-sm transition-all duration-300 hover:border-emerald-200 hover:shadow-card hover:-translate-y-0.5 group">
              <div className="flex items-center justify-between mb-3">
                <span className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                  {t('leaderboard.overview.ecoScore', 'Your Eco Score')}
                </span>
                <div className="w-9 h-9 rounded-xl bg-emerald-50 border border-emerald-100 flex items-center justify-center text-emerald-700">
                  <Sparkles className="w-4 h-4" />
                </div>
              </div>
              <div>
                <div className="text-2xl sm:text-3xl font-extrabold tracking-tight text-slate-900">
                  {data.myPerformance?.ecoScore?.toLocaleString() || 0}{' '}
                  <span className="text-xs font-bold text-emerald-700 uppercase">XP</span>
                </div>
                <div className="text-[11px] text-slate-500 mt-1 truncate">
                  {getBadgeName(data.myPerformance?.currentBadgeName) || t('badges.levels.eco_explorer', 'Eco Explorer')}
                </div>
              </div>
            </div>

            {/* 3. Monthly Carbon Footprint */}
            <div className="relative flex flex-col justify-between min-w-0 overflow-hidden rounded-2xl border border-slate-200/80 bg-white p-5 text-slate-900 shadow-sm transition-all duration-300 hover:border-emerald-200 hover:shadow-card hover:-translate-y-0.5 group">
              <div className="flex items-center justify-between mb-3">
                <span className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                  {t('leaderboard.overview.carbonFootprint', 'Carbon Footprint')}
                </span>
                <div className="w-9 h-9 rounded-xl bg-emerald-50 border border-emerald-100 flex items-center justify-center text-emerald-700">
                  <Footprints className="w-4 h-4" />
                </div>
              </div>
              <div>
                <div className="text-2xl sm:text-3xl font-extrabold tracking-tight text-slate-900">
                  {data.myPerformance?.carbonFootprint != null
                    ? Number(data.myPerformance.carbonFootprint).toFixed(1)
                    : '0.0'}{' '}
                  <span className="text-xs font-normal text-slate-500">{t('units.kg')}</span>
                </div>
                <div className="text-[11px] text-slate-500 mt-1 flex items-center gap-1">
                  {data.myPerformance?.trend === 'IMPROVED' && (
                    <span className="text-emerald-700 font-semibold inline-flex items-center gap-0.5">
                      <TrendingDown className="w-3 h-3" /> {t('leaderboard.overview.trendImproved', 'Improved')}
                    </span>
                  )}
                  {data.myPerformance?.trend === 'INCREASED' && (
                    <span className="text-slate-800 font-semibold inline-flex items-center gap-0.5">
                      <TrendingUp className="w-3 h-3 text-slate-600" /> {t('leaderboard.overview.trendHigher', 'Higher')}
                    </span>
                  )}
                  {(!data.myPerformance?.trend || data.myPerformance?.trend === 'STABLE') && (
                    <span>
                      {t('leaderboard.overview.trackedIn', {
                        period: getPeriodLabel(selectedPeriod),
                        defaultValue: `Tracked in ${getPeriodLabel(selectedPeriod)}`,
                      })}
                    </span>
                  )}
                </div>
              </div>
            </div>

            {/* 4. Community Percentile */}
            <div className="relative flex flex-col justify-between min-w-0 overflow-hidden rounded-2xl border border-slate-200/80 bg-white p-5 text-slate-900 shadow-sm transition-all duration-300 hover:border-emerald-200 hover:shadow-card hover:-translate-y-0.5 group">
              <div className="flex items-center justify-between mb-3">
                <span className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                  {t('leaderboard.overview.percentile', 'Percentile')}
                </span>
                <div className="w-9 h-9 rounded-xl bg-emerald-50 border border-emerald-100 flex items-center justify-center text-emerald-700">
                  <ShieldCheck className="w-4 h-4" />
                </div>
              </div>
              <div>
                <div className="text-2xl sm:text-3xl font-extrabold tracking-tight text-slate-900">
                  {data.myPerformance?.percentile != null
                    ? `${Math.round(data.myPerformance.percentile)}%`
                    : '0%'}
                </div>
                <div className="text-[11px] text-slate-500 mt-1 truncate">
                  {t('leaderboard.overview.percentileSub', {
                    percent: Math.round(data.myPerformance?.percentile || 0),
                  })}
                </div>
              </div>
            </div>

            {/* 5. Activity Streak */}
            <div className="col-span-2 md:col-span-1 relative flex flex-col justify-between min-w-0 overflow-hidden rounded-2xl border border-slate-200/80 bg-white p-5 text-slate-900 shadow-sm transition-all duration-300 hover:border-emerald-200 hover:shadow-card hover:-translate-y-0.5 group">
              <div className="flex items-center justify-between mb-3">
                <span className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                  {t('leaderboard.overview.streak', 'Activity Streak')}
                </span>
                <div className="w-9 h-9 rounded-xl bg-emerald-50 border border-emerald-100 flex items-center justify-center text-emerald-700">
                  <Flame className="w-4 h-4" />
                </div>
              </div>
              <div>
                <div className="text-2xl sm:text-3xl font-extrabold tracking-tight text-slate-900 flex items-baseline gap-1">
                  <span>{data.myPerformance?.streak || 0}</span>
                  <span className="text-xs font-normal text-slate-500">{t('common.days', 'Days')}</span>
                </div>
                <div className="text-[11px] text-slate-500 mt-1">
                  {t('leaderboard.overview.streakSub', 'Consecutive tracking days')}
                </div>
              </div>
            </div>
          </div>

          {/* ======================================================== */}
          {/* SECTION C: PEER COMPARISON & TOP ECO LEADERS             */}
          {/* ======================================================== */}
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-stretch">
            {/* Left: Your Carbon Benchmark Chart */}
            <div className="lg:col-span-7 flex flex-col min-w-0">
              <div className="bg-white p-5 sm:p-6 rounded-2xl border border-slate-200/90 shadow-sm hover:shadow-card transition-all flex flex-col h-full">
                <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 mb-5">
                  <div className="min-w-0">
                    <h2 className="text-lg font-bold text-slate-900 flex items-center gap-2">
                      <TrendingDown className="w-5 h-5 text-emerald-600 flex-shrink-0" />
                      <span>{t('leaderboard.benchmark.title', 'Your Carbon Benchmark')}</span>
                    </h2>
                    <p className="text-xs text-slate-500 mt-0.5">
                      {t(
                        'leaderboard.benchmark.subtitle',
                        'Compare your carbon output with community milestones (lower is better)'
                      )}
                    </p>
                  </div>
                  <div className="flex flex-wrap items-center gap-3 text-xs text-slate-600 font-medium flex-shrink-0">
                    <span className="flex items-center gap-1.5">
                      <span className="w-2.5 h-2.5 rounded-full bg-emerald-500" />
                      {t('leaderboard.benchmark.legendYou', 'You')}
                    </span>
                    <span className="flex items-center gap-1.5">
                      <span className="w-2.5 h-2.5 rounded-full" style={{ backgroundColor: '#022C22' }} />
                      {t('leaderboard.benchmark.legendTop10', 'Top 10%')}
                    </span>
                    <span className="flex items-center gap-1.5">
                      <span className="w-2.5 h-2.5 rounded-full border border-emerald-300" style={{ backgroundColor: '#A7F3D0' }} />
                      {t('leaderboard.benchmark.legendPeerAvg', 'Peer Avg')}
                    </span>
                  </div>
                </div>

                {/* Horizontal Comparison Chart */}
                <div className="flex-1 flex flex-col justify-center min-h-[250px]">
                  <div className="h-64 w-full">
                    <ResponsiveContainer width="100%" height="100%">
                      <BarChart
                        layout="vertical"
                        data={benchmarkChartData}
                        margin={{ top: 8, right: 24, left: 4, bottom: 8 }}
                      >
                        <XAxis
                          type="number"
                          stroke="#94A3B8"
                          fontSize={11}
                          tickLine={false}
                          axisLine={false}
                          unit={` ${t('units.kg')}`}
                        />
                        <YAxis
                          type="category"
                          dataKey="name"
                          stroke="#475569"
                          fontSize={12}
                          fontWeight={500}
                          tickLine={false}
                          axisLine={false}
                          width={118}
                        />
                        <Tooltip
                          cursor={{ fill: 'rgba(16, 185, 129, 0.05)' }}
                          content={({ active, payload }) => {
                            if (active && payload && payload.length) {
                              const item = payload[0];
                              return (
                                <div className="p-3 rounded-xl bg-white border border-emerald-200 shadow-md">
                                  <p className="text-xs text-slate-500 font-medium">{item.payload.name}</p>
                                  <p className="text-base font-bold text-emerald-700">
                                    {Number(item.value).toFixed(2)} {t('leaderboard.benchmark.unit', 'kg CO₂e')}
                                  </p>
                                </div>
                              );
                            }
                            return null;
                          }}
                        />
                        <Bar dataKey="footprint" radius={[0, 8, 8, 0]} barSize={26}>
                          {benchmarkChartData.map((entry, index) => (
                            <Cell key={`cell-${index}`} fill={entry.fill} />
                          ))}
                        </Bar>
                      </BarChart>
                    </ResponsiveContainer>
                  </div>
                </div>

                {/* Dynamic Comparison Insight Box */}
                {data.benchmark && (
                  <div className="mt-4 p-4 rounded-xl bg-emerald-50/70 border border-emerald-200/80 flex items-start gap-3">
                    <CheckCircle2 className="w-5 h-5 text-emerald-600 flex-shrink-0 mt-0.5" />
                    <div className="text-xs sm:text-sm text-slate-700 leading-relaxed">
                      <span className="font-bold text-emerald-900">
                        {t('leaderboard.benchmark.insightTitle', 'Benchmarking Insight')}:{' '}
                      </span>
                      {getBenchmarkInsight()}
                    </div>
                  </div>
                )}
              </div>
            </div>

            {/* Right: Top Eco Leaders */}
            <div className="lg:col-span-5 flex flex-col min-w-0">
              <div className="bg-white p-5 sm:p-6 rounded-2xl border border-slate-200/90 shadow-sm hover:shadow-card transition-all flex flex-col h-full">
                <div className="flex items-start justify-between gap-3 mb-4">
                  <div className="min-w-0">
                    <h2 className="text-lg font-bold text-slate-900 flex items-center gap-2">
                      <Crown className="w-5 h-5 text-emerald-600 flex-shrink-0" />
                      <span>{t('leaderboard.leaders.title', 'Top Eco Leaders')}</span>
                    </h2>
                    <p className="text-xs text-slate-500 mt-0.5">
                      {t('leaderboard.leaders.subtitle', 'Community leaders with lowest carbon output')}
                    </p>
                  </div>
                  <span className="text-xs text-slate-500 font-medium whitespace-nowrap flex-shrink-0 pt-0.5">
                    {getPeriodLabel(selectedPeriod)}
                  </span>
                </div>

                {/* Leaders List */}
                <div className="space-y-2.5 flex-1 flex flex-col">
                  {(data.topLeaders || []).length === 0 ? (
                    <div className="flex-1 flex flex-col items-center justify-center p-8 text-center text-slate-500 text-sm rounded-xl bg-slate-50/70 border border-dashed border-slate-200">
                      <Crown className="w-7 h-7 text-slate-300 mb-2" />
                      <span>{t('leaderboard.leaders.empty', 'No leaderboard rankings available yet.')}</span>
                    </div>
                  ) : (
                    (expandedLeaders ? data.topLeaders : (data.topLeaders || []).slice(0, 5)).map((leader) => {
                      const isTop1 = leader.rank === 1;
                      const isTop2 = leader.rank === 2;
                      const isTop3 = leader.rank === 3;
                      const isYou = Boolean(
                        leader.isCurrentUser ||
                          leader.currentUser ||
                          (user?.id != null &&
                            leader.userId != null &&
                            Number(leader.userId) === Number(user.id))
                      );

                      return (
                        <div
                          key={leader.userId ?? `${leader.displayName}-${leader.rank}`}
                          className={`p-3 rounded-xl transition-all duration-200 flex items-center justify-between gap-3 ${
                            isYou
                              ? 'bg-emerald-50/90 border-2 border-emerald-500 shadow-sm ring-2 ring-emerald-500/10'
                              : isTop1
                              ? 'bg-emerald-50/40 border border-emerald-200/80 hover:bg-emerald-50/70'
                              : 'bg-white border border-slate-200/70 hover:bg-slate-50/70'
                          }`}
                        >
                          {/* Rank Badge & Member Info */}
                          <div className="flex items-center gap-3 min-w-0">
                            <div
                              className={`w-8 h-8 rounded-xl flex items-center justify-center font-extrabold text-xs flex-shrink-0 shadow-xs ${
                                isTop1
                                  ? 'bg-gradient-to-br from-emerald-950 to-forest-900 text-white border border-emerald-800'
                                  : isTop2 || isTop3
                                  ? 'bg-emerald-100 text-emerald-900 font-bold border border-emerald-200'
                                  : 'bg-slate-100 text-slate-600 font-semibold border border-slate-200'
                              }`}
                            >
                              {isTop1 ? <Crown className="w-4 h-4 text-emerald-300" /> : `#${leader.rank}`}
                            </div>

                            <div className="min-w-0">
                              <div className="flex items-center gap-1.5">
                                <span
                                  className={`text-sm truncate ${
                                    isYou ? 'text-emerald-900 font-extrabold' : 'text-slate-800 font-semibold'
                                  }`}
                                >
                                  {leader.displayName}
                                </span>
                                {isYou && (
                                  <span className="text-[9px] font-black uppercase tracking-wider px-1.5 py-0.5 rounded-md bg-emerald-600 text-white shadow-xs flex-shrink-0">
                                    {t('leaderboard.leaders.youBadge', 'YOU')}
                                  </span>
                                )}
                              </div>
                              <div className="text-[11px] text-slate-500 truncate flex items-center gap-1.5 font-medium">
                                <span>{getBadgeName(leader.ecoBadge) || t('badges.items.first_step.name', 'Eco Scout')}</span>
                                <span>•</span>
                                <span>
                                  {t('leaderboard.leaders.streakDays', {
                                    count: leader.streak || 0,
                                    defaultValue: `${leader.streak || 0}d streak`,
                                  })}
                                </span>
                              </div>
                            </div>
                          </div>

                          {/* Emissions Output (Primary Ranking metric) */}
                          <div className="text-right flex-shrink-0">
                            <div className="text-sm font-extrabold text-emerald-700 whitespace-nowrap">
                              {Number(leader.carbonFootprint).toFixed(1)}{' '}
                              <span className="text-[10px] text-slate-500 font-normal">{t('units.kg')}</span>
                            </div>
                            <div className="text-[10px] text-slate-500 font-medium whitespace-nowrap">
                              {leader.ecoScore} XP
                            </div>
                          </div>
                        </div>
                      );
                    })
                  )}
                </div>

                {/* Show More / Show Less Toggle */}
                {(data.topLeaders || []).length > 5 && (
                  <button
                    type="button"
                    onClick={() => setExpandedLeaders(!expandedLeaders)}
                    className="w-full mt-4 pt-3 border-t border-slate-100 text-xs font-semibold text-emerald-700 hover:text-emerald-800 transition-colors flex items-center justify-center gap-1.5"
                  >
                    {expandedLeaders ? (
                      <>
                        {t('leaderboard.leaders.showLess', 'Show Top 5')}
                        <ChevronUp className="w-4 h-4" />
                      </>
                    ) : (
                      <>
                        {t('leaderboard.leaders.loadMore', 'Show All Top 10')}
                        <ChevronDown className="w-4 h-4" />
                      </>
                    )}
                  </button>
                )}
              </div>
            </div>
          </div>

          {/* ======================================================== */}
          {/* SECTION D: FULL-WIDTH CATEGORY-WISE PEER BENCHMARKING    */}
          {/* ======================================================== */}
          <div className="space-y-4">
            <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-2">
              <div>
                <h2 className="text-lg font-bold text-slate-900 flex items-center gap-2">
                  <Footprints className="w-5 h-5 text-emerald-600 flex-shrink-0" />
                  <span>{t('leaderboard.categories.title', 'Category-wise Peer Benchmarking')}</span>
                </h2>
                <p className="text-xs text-slate-500 mt-0.5">
                  {t(
                    'leaderboard.categories.subtitle',
                    'Deep-dive into your emissions across major lifestyle sectors'
                  )}
                </p>
              </div>
              {categoryCount > 0 && (
                <span className="text-xs font-semibold text-emerald-800 bg-emerald-50 border border-emerald-200/80 px-2.5 py-1 rounded-full self-start sm:self-auto">
                  {t('leaderboard.categories.countLabel', {
                    count: categoryCount,
                    defaultValue: `${categoryCount} ${categoryCount === 1 ? 'category' : 'categories'}`,
                  })}
                </span>
              )}
            </div>

            {categoryCount === 0 ? (
              <div className="bg-white p-8 rounded-2xl border border-dashed border-slate-200 text-center text-sm text-slate-500">
                {t('leaderboard.categories.empty', 'No category benchmarking data available for this period yet.')}
              </div>
            ) : (
              <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4 xl:gap-5 items-stretch">
                {data.categoryBenchmarks?.map((cat) => {
                  const Icon = CATEGORY_ICONS[cat.category] || Footprints;
                  const isExcellent = cat.performanceStatus === 'EXCELLENT';
                  const isGood = cat.performanceStatus === 'GOOD';

                  return (
                    <div
                      key={cat.category}
                      className="bg-white p-5 rounded-2xl border border-slate-200/80 hover:border-emerald-300 shadow-sm hover:shadow-card transition-all duration-200 flex flex-col h-full min-w-0"
                    >
                      {/* Top row: Category name & Status pill */}
                      <div className="flex items-center justify-between gap-2 mb-3">
                        <div className="flex items-center gap-2.5 min-w-0">
                          <div className="w-8 h-8 rounded-xl flex items-center justify-center bg-emerald-50 text-emerald-700 border border-emerald-100 shadow-xs flex-shrink-0">
                            <Icon className="w-4 h-4" />
                          </div>
                          <span className="font-bold text-sm text-slate-900 truncate">
                            {translateCategory(cat.category) || cat.categoryDisplayName}
                          </span>
                        </div>

                        <span
                          className={`text-[10px] font-bold uppercase tracking-wider px-2 py-0.5 rounded-full border flex-shrink-0 whitespace-nowrap ${
                            isExcellent
                              ? 'bg-emerald-100 text-emerald-800 border-emerald-300'
                              : isGood
                              ? 'bg-emerald-50 text-emerald-700 border-emerald-200'
                              : 'bg-slate-100 text-slate-700 border-slate-200'
                          }`}
                        >
                          {isExcellent
                            ? t('leaderboard.categories.status.excellent', 'Efficient')
                            : isGood
                            ? t('leaderboard.categories.status.good', 'On Track')
                            : t('leaderboard.categories.status.needsImprovement', 'Attention')}
                        </span>
                      </div>

                      {/* Metric Comparisons */}
                      <div className="grid grid-cols-3 gap-2 py-2.5 border-y border-slate-100 text-center">
                        <div className="min-w-0">
                          <div className="text-[10px] text-slate-400 uppercase font-semibold">
                            {t('leaderboard.categories.yourEmissions', 'You')}
                          </div>
                          <div className="text-sm font-extrabold text-slate-900 mt-0.5 whitespace-nowrap">
                            {Number(cat.userEmissions).toFixed(1)}
                            <span className="text-[10px] text-slate-500 font-normal"> {t('units.kg')}</span>
                          </div>
                        </div>
                        <div className="min-w-0">
                          <div className="text-[10px] text-slate-400 uppercase font-semibold">
                            {t('leaderboard.categories.communityAvg', 'Peer Avg')}
                          </div>
                          <div className="text-sm font-bold text-slate-600 mt-0.5 whitespace-nowrap">
                            {Number(cat.communityAverage).toFixed(1)}
                            <span className="text-[10px] text-slate-500 font-normal"> {t('units.kg')}</span>
                          </div>
                        </div>
                        <div className="min-w-0">
                          <div className="text-[10px] text-slate-400 uppercase font-semibold">
                            {t('leaderboard.categories.top10Avg', 'Top 10%')}
                          </div>
                          <div className="text-sm font-bold text-emerald-700 mt-0.5 whitespace-nowrap">
                            {Number(cat.top10Average).toFixed(1)}
                            <span className="text-[10px] text-slate-500 font-normal"> {t('units.kg')}</span>
                          </div>
                        </div>
                      </div>

                      {/* Difference Indicator */}
                      <div className="flex items-center justify-between gap-2 text-xs my-2.5">
                        <span className="text-slate-500 font-medium truncate">
                          {t('leaderboard.categories.difference', 'vs Peer Average')}:
                        </span>
                        <span
                          className={`font-semibold whitespace-nowrap flex-shrink-0 ${
                            Number(cat.difference) <= 0 ? 'text-emerald-700' : 'text-slate-800'
                          }`}
                        >
                          {Number(cat.difference) <= 0 ? '-' : '+'}
                          {Math.abs(Number(cat.difference)).toFixed(1)} {t('units.kg')} ({cat.percentageDifference > 0 ? '+' : ''}
                          {cat.percentageDifference}%)
                        </span>
                      </div>

                      {/* Practical Recommendation / Suggestion pinned to bottom */}
                      <div className="mt-auto pt-2.5 text-[11px] text-slate-600 leading-snug border-t border-slate-100">
                        {t(`leaderboard.categories.tips.${cat.category}_${cat.performanceStatus}`, cat.suggestion)}
                      </div>
                    </div>
                  );
                })}

                {/* Fill the 6th slot seamlessly with real ranking insights when 5 categories exist */}
                {embedInsightsInCategoryGrid && renderRankingInsightsContent()}
              </div>
            )}
          </div>

          {/* ======================================================== */}
          {/* SECTION E: ECO CHAMPION PROGRESS & ACTIVE CHALLENGES     */}
          {/* ======================================================== */}
          {data.achievements && (
            <div className="bg-white p-5 sm:p-6 rounded-2xl border border-slate-200/90 shadow-sm hover:shadow-card transition-all space-y-5">
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                <div>
                  <h2 className="text-lg font-bold text-slate-900 flex items-center gap-2">
                    <Award className="w-5 h-5 text-emerald-600 flex-shrink-0" />
                    <span>{t('leaderboard.achievements.title', 'Your Sustainability Achievements')}</span>
                  </h2>
                  <p className="text-xs text-slate-500 mt-0.5">
                    {t(
                      'leaderboard.achievements.subtitle',
                      'Gamified milestones and next challenges on your green path'
                    )}
                  </p>
                </div>
                <span className="inline-flex items-center gap-1.5 text-xs font-bold text-emerald-800 bg-emerald-50 border border-emerald-200/80 px-3 py-1 rounded-full self-start sm:self-auto">
                  <Sparkles className="w-3.5 h-3.5 text-emerald-600" />
                  {t('leaderboard.achievements.totalXp', {
                    xp: data.achievements.stats?.totalXp || 0,
                    defaultValue: `${data.achievements.stats?.totalXp || 0} Total XP`,
                  })}
                </span>
              </div>

              <div
                className={`grid grid-cols-1 gap-5 items-stretch ${
                  data.achievements.nextChallenge ? 'lg:grid-cols-12' : ''
                }`}
              >
                {/* Level Progress */}
                <div
                  className={`p-5 rounded-xl bg-emerald-50/60 border border-emerald-200/70 flex flex-col justify-between gap-3 ${
                    data.achievements.nextChallenge ? 'lg:col-span-7' : ''
                  }`}
                >
                  <div className="flex items-center justify-between gap-3">
                    <div className="min-w-0">
                      <span className="text-[10px] font-bold uppercase tracking-wider text-emerald-700">
                        {t('leaderboard.achievements.levelNumber', {
                          level: data.achievements.ecoLevel?.levelNumber || 1,
                          defaultValue: `Level ${data.achievements.ecoLevel?.levelNumber || 1}`,
                        })}
                      </span>
                      <div className="text-base font-extrabold text-slate-900 truncate mt-0.5">
                        {getBadgeName(data.achievements.ecoLevel?.levelName) ||
                          t('badges.levels.eco_beginner', 'Eco Starter')}
                      </div>
                    </div>
                    <span className="text-sm font-extrabold text-emerald-700 whitespace-nowrap flex-shrink-0">
                      {Math.round(data.achievements.ecoLevel?.progressPercentage || 0)}%
                    </span>
                  </div>

                  <div className="w-full h-3 rounded-full bg-emerald-100/90 overflow-hidden">
                    <div
                      className="h-full bg-emerald-600 rounded-full transition-all duration-500"
                      style={{
                        width: `${Math.min(100, Math.max(4, data.achievements.ecoLevel?.progressPercentage || 0))}%`,
                      }}
                    />
                  </div>

                  <div className="flex flex-wrap justify-between items-center gap-2 text-xs text-slate-600 font-medium">
                    <span>
                      {t('leaderboard.achievements.totalXp', {
                        xp: data.achievements.stats?.totalXp || 0,
                        defaultValue: `${data.achievements.stats?.totalXp || 0} Total XP`,
                      })}
                    </span>
                    <span className="font-semibold text-emerald-800">
                      {data.achievements.ecoLevel?.isMaxLevel
                        ? t('leaderboard.achievements.maxRank', 'Max Rank Reached')
                        : t('leaderboard.achievements.xpToNext', {
                            xp: data.achievements.ecoLevel?.xpToNextLevel || 0,
                            nextLevel:
                              getBadgeName(data.achievements.ecoLevel?.nextLevelName) || t('leaderboard.insights.nextLevelXp', 'Next Level'),
                            defaultValue: `${data.achievements.ecoLevel?.xpToNextLevel || 0} XP to ${
                              data.achievements.ecoLevel?.nextLevelName || 'Next Level'
                            }`,
                          })}
                    </span>
                  </div>
                </div>

                {/* Next Challenge Card (if available) */}
                {data.achievements.nextChallenge && (
                  <div className="lg:col-span-5 p-5 rounded-xl bg-slate-50/70 border border-slate-200/80 flex flex-col justify-between gap-2.5">
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-[10px] uppercase font-bold tracking-wider text-emerald-800 bg-emerald-100 px-2.5 py-0.5 rounded-full">
                        {t('leaderboard.achievements.nextChallenge', 'Next Challenge')}
                      </span>
                      <span className="text-xs font-extrabold text-emerald-700">
                        {Math.round(data.achievements.nextChallenge.progressPercentage || 0)}%
                      </span>
                    </div>
                    <div className="font-bold text-sm text-slate-900">
                      {getBadgeName(data.achievements.nextChallenge.badge?.name) ||
                        data.achievements.nextChallenge.badge?.name}
                    </div>
                    <div className="w-full h-2 rounded-full bg-slate-200/80 overflow-hidden">
                      <div
                        className="h-full bg-emerald-500 rounded-full transition-all duration-500"
                        style={{
                          width: `${Math.min(100, Math.max(4, data.achievements.nextChallenge.progressPercentage || 0))}%`,
                        }}
                      />
                    </div>
                    <p className="text-xs text-slate-600 leading-snug">
                      {translateDynamicMessage(data.achievements.nextChallenge.motivationalMessage)}
                    </p>
                  </div>
                )}
              </div>
            </div>
          )}

          {/* Fallback Ranking Insights row when category count != 5 */}
          {!embedInsightsInCategoryGrid && rankingInsights && (
            <div>{renderRankingInsightsContent()}</div>
          )}
        </>
      )}
    </div>
  );
};

export default LeadershipBoardPage;
