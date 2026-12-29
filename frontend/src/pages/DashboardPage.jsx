import React, { useState, useEffect, useCallback } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Globe,
  Calendar,
  Clock,
  TrendingDown,
  Sparkles,
  RefreshCw,
  PlusCircle,
} from 'lucide-react';
import StatCard from '../components/common/StatCard';
import Button from '../components/common/Button';
import EmissionsChart from '../components/dashboard/EmissionsChart';
import CategoryPieChart from '../components/dashboard/CategoryPieChart';
import RecentActivitiesList from '../components/dashboard/RecentActivitiesList';
import MyEnvironmentalImpact from '../components/dashboard/MyEnvironmentalImpact';
import { dashboardService } from '../services/dashboardService';
import goalService from '../services/goalService';
import recommendationService from '../services/recommendationService';
import { useNavigate } from 'react-router-dom';

const DashboardPage = () => {
  const { t } = useTranslation();
  const [data, setData] = useState(null);
  const [activeGoal, setActiveGoal] = useState(null);
  const [savedTip, setSavedTip] = useState(null);
  const [insightsLoading, setInsightsLoading] = useState(false);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState('');
  const navigate = useNavigate();

  const fetchEnvironmentalInsights = useCallback(async (topCategoryKey) => {
    setInsightsLoading(true);
    try {
      const [goalsResult, historyResult] = await Promise.allSettled([
        goalService.getGoals(),
        recommendationService.getHistory(),
      ]);

      if (goalsResult.status === 'fulfilled') {
        const goals = goalsResult.value || [];
        const active = goals.find((g) => g.status === 'IN_PROGRESS' && g.rawStatus === 'ACTIVE')
          || goals.find((g) => g.status === 'IN_PROGRESS')
          || null;
        setActiveGoal(active);
      } else {
        setActiveGoal(null);
      }

      // Read only saved recommendation history from DB (never triggers a new Gemini API call)
      if (historyResult.status === 'fulfilled' && Array.isArray(historyResult.value) && historyResult.value.length > 0) {
        try {
          const detail = await recommendationService.getHistoryDetail(historyResult.value[0].id);
          const recs = Array.isArray(detail?.recommendations) ? detail.recommendations : [];
          const matched = topCategoryKey
            ? recs.find((r) => String(r.category || '').toUpperCase() === topCategoryKey)
            : null;
          setSavedTip(matched || recs[0] || null);
        } catch {
          setSavedTip(null);
        }
      } else {
        setSavedTip(null);
      }
    } finally {
      setInsightsLoading(false);
    }
  }, []);

  const fetchDashboardData = useCallback(async () => {
    try {
      setError('');
      const summary = await dashboardService.getDashboardSummary();
      setData(summary);
      const topCat = (summary.categoryBreakdown || [])
        .filter((c) => Number(c.value) > 0)
        .sort((a, b) => Number(b.value) - Number(a.value))[0];
      fetchEnvironmentalInsights(topCat?.key ? String(topCat.key).toUpperCase() : null);
    } catch (error) {
      console.error('Failed to load dashboard data', error);
      setError(error.response?.data?.message || t('dashboard.loadError', { defaultValue: 'Unable to load dashboard data.' }));
    } finally {
      setIsLoading(false);
    }
  }, [fetchEnvironmentalInsights]);

  useEffect(() => {
    fetchDashboardData();

    // Listen to global activity and goal updates
    const handleUpdate = () => {
      fetchDashboardData();
    };

    window.addEventListener('carbon:activity-updated', handleUpdate);
    window.addEventListener('carbon:goal-updated', handleUpdate);
    return () => {
      window.removeEventListener('carbon:activity-updated', handleUpdate);
      window.removeEventListener('carbon:goal-updated', handleUpdate);
    };
  }, [fetchDashboardData]);

  if (isLoading) {
    return (
      <div className="flex items-center justify-center min-h-[60vh]">
        <div className="flex flex-col items-center gap-3">
          <RefreshCw className="w-8 h-8 text-emerald-600 animate-spin" />
          <p className="text-sm font-semibold text-slate-600">
            {t('common.loading')}
          </p>
        </div>
      </div>
    );
  }

  if (error || !data) {
    return (
      <div className="flex items-center justify-center min-h-[60vh]">
        <div className="text-center">
          <p className="text-sm font-semibold text-rose-700">{error || t('dashboard.noActivitiesYet')}</p>
          <Button className="mt-4" variant="outline" onClick={fetchDashboardData} icon={RefreshCw}>
            {t('common.refresh')}
          </Button>
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-6 animate-fade-in pb-10">
      {/* Top Banner / Welcome Action Bar */}
      <div className="flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4 bg-white p-5 rounded-2xl border border-slate-200/90 shadow-sm">
        <div>
          <div className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full bg-emerald-50 text-emerald-800 border border-emerald-200 text-xs font-semibold mb-1">
            <Sparkles className="w-3.5 h-3.5 text-emerald-600" />
            <span>{t('dashboard.welcome')}</span>
          </div>
          <h2 className="text-lg font-bold text-slate-900 tracking-tight">
            {t('dashboard.title')}
          </h2>
          <p className="text-xs text-slate-500">
            {t('dashboard.subtitle')}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <Button
            onClick={() => navigate('/log-activity')}
            icon={PlusCircle}
            variant="primary"
            size="md"
            className="shadow-sm shadow-emerald-700/20"
          >
            {t('dashboard.quickLog')}
          </Button>
        </div>
      </div>

      {/* 4 Core Emission Metrics Required by Prompt */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 items-stretch gap-4 xl:gap-6">
        {/* Total CO2 Emissions */}
        <StatCard
          title={t('dashboard.totalCarbonLogged')}
          value={data.totalEmissions}
          unit={t('common.kgCO2e')}
          change="35%"
          changeType="decrease"
          changeText={t('dashboard.vsAnnualBudget', { defaultValue: 'vs annual budget' })}
          icon={Globe}
          iconColor="emerald"
          highlight={true}
        />

        {/* Daily Emissions */}
        <StatCard
          title={t('dashboard.dailyAverage')}
          value={data.dailyEmissions}
          unit={t('common.kgCO2e')}
          change={`2.4 ${t('units.kg')}`}
          changeType="decrease"
          changeText={t('dashboard.underDailyTarget', { defaultValue: 'under daily target' })}
          icon={Clock}
          iconColor="sky"
        />

        {/* Weekly Emissions */}
        <StatCard
          title={t('dashboard.weeklyEmissions')}
          value={data.weeklyEmissions}
          unit={t('common.kgCO2e')}
          change="12%"
          changeType="decrease"
          changeText={t('dashboard.vsPast7Days', { defaultValue: 'vs past 7 days' })}
          icon={Calendar}
          iconColor="amber"
        />

        {/* Monthly Emissions */}
        <StatCard
          title={t('dashboard.monthlyBudget')}
          value={data.monthlyEmissions}
          unit={t('common.kgCO2e')}
          change={`${data.reductionPercent}%`}
          changeType="decrease"
          changeText={t('dashboard.reductionVsBaseline', { defaultValue: 'reduction vs baseline' })}
          icon={TrendingDown}
          iconColor="purple"
        />
      </div>

      {/* Carbon Footprint Charts (Area Trend + Category Donut) */}
      <div className="grid grid-cols-1 lg:grid-cols-12 items-stretch gap-6">
        <div className="lg:col-span-7 flex flex-col min-w-0">
          <EmissionsChart
            trendData={data.trendData}
            monthlyHistory={data.monthlyHistory}
          />
        </div>
        <div className="lg:col-span-5 flex flex-col min-w-0">
          <CategoryPieChart
            categoryBreakdown={data.categoryBreakdown}
            totalEmissions={data.totalEmissions}
          />
        </div>
      </div>

      {/* Recent Activities & My Environmental Impact */}
      <div className="grid grid-cols-1 lg:grid-cols-12 items-stretch gap-6">
        <div className="lg:col-span-7 flex flex-col min-w-0">
          <RecentActivitiesList activities={data.recentActivities} />
        </div>

        <div className="lg:col-span-5 flex flex-col min-w-0">
          <MyEnvironmentalImpact
            categoryBreakdown={data.categoryBreakdown}
            totalEmissions={data.totalEmissions}
            weeklyComparison={data.weeklyComparison}
            recentActivities={data.recentActivities}
            activeGoal={activeGoal}
            savedTip={savedTip}
            insightsLoading={insightsLoading}
          />
        </div>
      </div>

    </div>
  );
};

export default DashboardPage;
