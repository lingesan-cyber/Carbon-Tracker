import React, { useState, useEffect, useCallback } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate } from 'react-router-dom';
import {
  Sparkles,
  RefreshCw,
  TrendingDown,
  Calendar,
  Car,
  Zap,
  Utensils,
  Trash2,
  ShoppingBag,
  Leaf,
  AlertCircle,
  ArrowRight,
  Flame,
  Clock,
  Layers,
  History,
  ChevronDown,
  ChevronUp,
} from 'lucide-react';
import recommendationService from '../services/recommendationService';
import goalService from '../services/goalService';
import { useNotification } from '../context/NotificationContext';
import Button from '../components/common/Button';
import { translateCategory, formatLocalizedDate } from '../utils/dynamicTranslation';
import {
  EmissionOverviewCards,
  RecommendationCard,
  RecommendationLoadingState,
  RecommendationHistoryTable,
  HistoryDetailModal,
} from '../components/recommendations';

const CATEGORY_ICONS = {
  TRANSPORTATION: Car,
  ENERGY: Zap,
  FOOD: Utensils,
  WASTE: Trash2,
  SHOPPING: ShoppingBag,
};

const CATEGORY_THEMES = {
  TRANSPORTATION: {
    badge: 'bg-emerald-50 text-emerald-800 border-emerald-200',
    bar: 'bg-emerald-600',
    border: 'border-emerald-200',
    iconBg: 'bg-emerald-100 text-emerald-800',
  },
  ENERGY: {
    badge: 'bg-amber-50 text-amber-800 border-amber-200',
    bar: 'bg-amber-500',
    border: 'border-amber-200',
    iconBg: 'bg-amber-100 text-amber-800',
  },
  FOOD: {
    badge: 'bg-amber-50 text-amber-800 border-amber-200',
    bar: 'bg-amber-500',
    border: 'border-amber-200',
    iconBg: 'bg-amber-100 text-amber-800',
  },
  WASTE: {
    badge: 'bg-emerald-50 text-emerald-800 border-emerald-200',
    bar: 'bg-emerald-600',
    border: 'border-emerald-200',
    iconBg: 'bg-emerald-100 text-emerald-800',
  },
  SHOPPING: {
    badge: 'bg-red-50 text-red-800 border-red-200',
    bar: 'bg-red-500',
    border: 'border-red-200',
    iconBg: 'bg-red-100 text-red-800',
  },
};

const formatTimeAgo = (dateString) => {
  if (!dateString) return null;
  const date = new Date(dateString);
  if (isNaN(date.getTime())) return null;
  return formatLocalizedDate(date, {
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
};

const AiRecommendationsPage = () => {
  const { t, i18n } = useTranslation();
  const currentLang = i18n.language || 'en';
  const { showNotification } = useNotification();
  const navigate = useNavigate();

  // Overview data (loads without triggering Gemini)
  const [overview, setOverview] = useState(null);
  const [loadingOverview, setLoadingOverview] = useState(true);

  // Recommendations data (either from latest cache/DB snapshot or freshly generated)
  const [recommendationData, setRecommendationData] = useState(null);
  const [generating, setGenerating] = useState(false);
  const [error, setError] = useState(null);
  const isGeneratingRef = React.useRef(false);

  // History state
  const [historyOpen, setHistoryOpen] = useState(false);
  const [historyList, setHistoryList] = useState([]);
  const [loadingHistory, setLoadingHistory] = useState(false);
  const [selectedSnapshot, setSelectedSnapshot] = useState(null);
  const [loadingSnapshot, setLoadingSnapshot] = useState(false);

  // Goals state for deduplication and "Set as Goal"
  const [existingGoals, setExistingGoals] = useState([]);
  const [creatingGoalTitle, setCreatingGoalTitle] = useState(null);

  // Fetch existing goals to detect duplicate goals across sessions/refreshes
  const fetchExistingGoals = useCallback(async () => {
    try {
      const goals = await goalService.getGoals();
      setExistingGoals(goals || []);
    } catch (err) {
      console.warn('Could not load existing goals for deduplication:', err);
    }
  }, []);

  useEffect(() => {
    fetchExistingGoals();

    const handleGoalUpdate = () => {
      fetchExistingGoals();
    };
    window.addEventListener('carbon:goal-updated', handleGoalUpdate);
    return () => {
      window.removeEventListener('carbon:goal-updated', handleGoalUpdate);
    };
  }, [fetchExistingGoals]);

  // Check if a recommendation already exists as a goal
  const isGoalAlreadyCreated = useCallback(
    (rec) => {
      if (!rec || !rec.activityName) return false;
      const recTitle = rec.activityName.toLowerCase().trim();
      const recCategory = rec.category ? rec.category.toUpperCase().trim() : null;

      return existingGoals.some((g) => {
        const gTitle = (g.title || '').toLowerCase().trim();
        const gCategory = g.category ? g.category.toUpperCase().trim() : null;
        const titleMatch = gTitle === recTitle;
        const categoryMatch = !recCategory || !gCategory || gCategory === recCategory;
        return titleMatch && categoryMatch && g.rawStatus !== 'CANCELLED';
      });
    },
    [existingGoals]
  );

  // Create a goal directly from a recommendation
  const handleCreateGoalFromRec = async (rec) => {
    if (!rec || creatingGoalTitle) return;

    const title = rec.activityName || 'Carbon Reduction Goal';
    setCreatingGoalTitle(title);

    try {
      const today = new Date();
      const startDate = today.toISOString().split('T')[0];
      const tomorrow = new Date(today);
      tomorrow.setDate(tomorrow.getDate() + 1);
      const endDate = tomorrow.toISOString().split('T')[0];

      const currentEmissions = Number(rec.currentEmissionsKg || 0);
      const potentialReduction = Number(rec.estimatedPotentialReductionKg || 0);

      // Meaningful reduction percentage based on potential reduction vs baseline
      let targetReductionPercentage = 20;
      if (currentEmissions > 0 && potentialReduction > 0) {
        const calculatedPct = Math.round((potentialReduction / currentEmissions) * 100);
        targetReductionPercentage = Math.min(50, Math.max(5, calculatedPct));
      }

      const goalPayload = {
        title: title,
        description: rec.action || rec.rationale || 'Targeted reduction based on AI recommendation.',
        category: rec.category || null,
        baselineEmissions: currentEmissions > 0 ? currentEmissions : undefined,
        targetReductionPercentage: targetReductionPercentage,
        targetValue: currentEmissions > 0 && potentialReduction > 0
          ? Math.max(0, currentEmissions - potentialReduction)
          : undefined,
        startDate: startDate,
        endDate: endDate,
        durationDays: 1, // Default duration = 1 day for AI-generated goals
        unit: 'kg CO2e',
      };

      const created = await goalService.createGoal(goalPayload);

      // Immediately update local existing goals so card updates instantly
      setExistingGoals((prev) => [created, ...prev]);

      showNotification(
        t('aiRecommendations.goalCreatedSuccess', { defaultValue: 'Goal created successfully!' }),
        'success'
      );

      window.dispatchEvent(new CustomEvent('carbon:goal-updated'));
    } catch (err) {
      console.error('Failed to create goal from recommendation:', err);
      showNotification(
        t('aiRecommendations.goalCreateError', { defaultValue: 'Failed to create goal. Please try again.' }),
        'error'
      );
    } finally {
      setCreatingGoalTitle(null);
    }
  };

  // Fetch overview metrics without calling Gemini
  const loadOverview = useCallback(async (lang) => {
    try {
      setLoadingOverview(true);
      const data = await recommendationService.getOverview(lang);
      setOverview(data);

      // If user already had a previously generated recommendation in DB/cache, display it
      if (data?.latestRecommendation && (!recommendationData || generating === false)) {
        setRecommendationData(data.latestRecommendation);
      }
    } catch (err) {
      console.error('Failed to load overview metrics:', err);
    } finally {
      setLoadingOverview(false);
    }
  }, [recommendationData, generating]);

  useEffect(() => {
    loadOverview(currentLang);
  }, [currentLang]);

  // Load history list when history section is toggled open
  const loadHistory = useCallback(async () => {
    try {
      setLoadingHistory(true);
      const list = await recommendationService.getHistory();
      setHistoryList(Array.isArray(list) ? list : []);
    } catch (err) {
      console.error('Failed to load history list:', err);
    } finally {
      setLoadingHistory(false);
    }
  }, []);

  const handleToggleHistory = () => {
    const nextState = !historyOpen;
    setHistoryOpen(nextState);
    if (nextState) {
      loadHistory();
    }
  };

  // Open historical snapshot modal
  const handleSelectHistory = async (historyId) => {
    try {
      setLoadingSnapshot(true);
      const detail = await recommendationService.getHistoryDetail(historyId);
      setSelectedSnapshot(detail);
    } catch (err) {
      console.error('Failed to load history detail:', err);
      showNotification(
        t('aiRecommendations.errorLoadingSnapshot', { defaultValue: 'Failed to load historical snapshot.' }),
        'error'
      );
    } finally {
      setLoadingSnapshot(false);
    }
  };

  // Explicit user trigger to generate/refresh AI recommendations using Gemini
  const handleGenerateRecommendations = async () => {
    if (generating || isGeneratingRef.current) return;
    try {
      isGeneratingRef.current = true;
      setGenerating(true);
      setError(null);

      const result = await recommendationService.regenerateRecommendations(currentLang);

      if (result?.aiAvailable) {
        setRecommendationData(result);
        showNotification(
          t('aiRecommendations.generatedSuccess', { defaultValue: 'AI recommendations successfully generated!' }),
          'success'
        );
      } else {
        // AI service unavailable across fallback models
        const busyMsg = result?.aiSummary || t('aiRecommendations.serviceBusy', { defaultValue: 'AI service is temporarily busy. Please try again.' });
        if (recommendationData && recommendationData.recommendations && recommendationData.recommendations.length > 0) {
          // Preserve previously generated recommendations on screen
          showNotification(busyMsg, 'warning');
        } else {
          setRecommendationData(result);
          setError(busyMsg);
          showNotification(busyMsg, 'error');
        }
      }

      // Re-fetch overview and history in background to sync potential savings & history rows
      loadOverview(currentLang);
      if (historyOpen) {
        loadHistory();
      }
    } catch (err) {
      console.error('Failed to generate recommendations:', err);
      const isTimeout = err.code === 'ECONNABORTED' || err.message?.toLowerCase().includes('timeout');
      const msg =
        err.response?.data?.message ||
        (isTimeout
          ? t('aiRecommendations.serviceBusy', { defaultValue: 'AI service is temporarily busy. Please try again.' })
          : t('aiRecommendations.serviceBusy', { defaultValue: 'AI service is temporarily busy. Please try again.' }));
      setError(msg);
      showNotification(msg, 'error');
    } finally {
      isGeneratingRef.current = false;
      setGenerating(false);
    }
  };

  const hasActivities = overview ? overview.hasActivities : (recommendationData && recommendationData.totalActivitiesLogged > 0);
  const recommendations = recommendationData?.recommendations || [];
  const topCategories = recommendationData?.topCategories || [];
  const aiAvailable = recommendationData?.aiAvailable ?? true;
  const rawPotentialSavingsKg = Number(recommendationData?.totalPotentialReductionKg ?? overview?.potentialMonthlyReductionKg ?? 0);
  const potentialSavingsKg = Number.isFinite(rawPotentialSavingsKg) && rawPotentialSavingsKg > 0 ? rawPotentialSavingsKg : 0;
  const treesEquivalent = Math.max(1, Math.round((potentialSavingsKg / 21) * 10) / 10);
  const kmAvoidedEquivalent = Math.round(potentialSavingsKg / 0.192);

  const lastGenTime = formatTimeAgo(
    recommendationData?.generatedAt || overview?.lastGeneratedAt,
    currentLang
  );

  return (
    <div className="max-w-7xl mx-auto space-y-8 animate-fade-in pb-16">
      {/* SECTION A: Header */}
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-4 border-b border-slate-200/80 pb-6">
        <div>
          <div className="flex items-center gap-2 mb-1.5 flex-wrap">
            <span className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-xs font-semibold bg-emerald-100 text-emerald-800 border border-emerald-200">
              <Sparkles className="w-3.5 h-3.5 text-emerald-600" />
              {t('aiRecommendations.title', { defaultValue: 'AI Sustainability Insights' })}
            </span>
            {lastGenTime && (
              <span className="inline-flex items-center gap-1 text-xs text-slate-500 font-medium">
                <Clock className="w-3 h-3 text-slate-400" />
                {t('aiRecommendations.lastUpdated', { defaultValue: 'Updated' })} {lastGenTime}
              </span>
            )}
          </div>
          <h1 className="text-2xl lg:text-3xl font-bold text-slate-900 tracking-tight">
            {t('aiRecommendations.title', { defaultValue: 'AI Sustainability Insights' })}
          </h1>
          <p className="text-sm text-slate-600 mt-1 max-w-2xl">
            {t('aiRecommendations.subtitle', {
              defaultValue:
                'Actionable carbon reduction strategies tailored by Gemini AI based on your actual 30-day activities.',
            })}
          </p>
        </div>

        <div className="flex items-center gap-3">
          <Button
            variant="primary"
            onClick={handleGenerateRecommendations}
            isLoading={generating}
            icon={RefreshCw}
            disabled={!hasActivities || generating}
            className="shadow-sm"
          >
            {generating
              ? t('aiRecommendations.generating', { defaultValue: 'Analyzing...' })
              : recommendations.length > 0
              ? t('aiRecommendations.generateNew', { defaultValue: 'Refresh Recommendations' })
              : t('aiRecommendations.generateAiBtn', { defaultValue: 'Generate AI Recommendations' })}
          </Button>
        </div>
      </div>

      {/* SECTION B: 30-Day Emission Overview Cards */}
      <EmissionOverviewCards overview={overview} loading={loadingOverview} currentLang={currentLang} />

      {/* No Activities Empty State */}
      {!hasActivities && !loadingOverview ? (
        <div className="bg-white rounded-3xl border border-slate-200/80 p-12 text-center shadow-sm max-w-2xl mx-auto my-6">
          <div className="w-16 h-16 rounded-2xl bg-emerald-50 text-emerald-600 flex items-center justify-center mx-auto mb-4 border border-emerald-100">
            <Leaf className="w-8 h-8" />
          </div>
          <h2 className="text-xl font-bold text-slate-900">
            {t('aiRecommendations.noActivitiesToAnalyze', { defaultValue: 'No activities logged in the last 30 days' })}
          </h2>
          <p className="text-slate-600 text-sm mt-2 max-w-md mx-auto leading-relaxed">
            {t('aiRecommendations.logActivitiesPrompt', {
              defaultValue: 'Log your daily transportation, food, energy, or waste activities to receive tailored AI recommendations.',
            })}
          </p>
          <div className="mt-6 flex flex-col sm:flex-row items-center justify-center gap-3">
            <Link to="/log-activity">
              <Button variant="primary" icon={ArrowRight}>
                {t('dashboard.quickLog', { defaultValue: 'Log Activity' })}
              </Button>
            </Link>
            <Link to="/activities">
              <Button variant="outline">
                {t('dashboard.viewAllActivities', { defaultValue: 'View Activities' })}
              </Button>
            </Link>
          </div>
        </div>
      ) : (
        <>
          {/* SECTION C & D: AI Recommendations Container */}
          <div className="space-y-6">
            {/* Scoped Loading State */}
            {generating && <RecommendationLoadingState />}

            {/* Error Banner with Retry */}
            {error && !generating && (
              <div className="p-5 rounded-2xl bg-red-50 border border-red-200 text-red-900 flex items-start justify-between gap-4 shadow-sm">
                <div className="flex items-start gap-3">
                  <AlertCircle className="w-5 h-5 text-red-600 flex-shrink-0 mt-0.5" />
                  <div>
                    <h4 className="font-bold text-red-950 text-sm">
                      {t('aiRecommendations.generationFailed', { defaultValue: 'Generation Failed' })}
                    </h4>
                    <p className="text-xs text-red-800 mt-0.5">{error}</p>
                  </div>
                </div>
                <Button
                  size="sm"
                  variant="outline"
                  onClick={handleGenerateRecommendations}
                  icon={RefreshCw}
                  disabled={generating}
                  isLoading={generating}
                  className="bg-white hover:bg-red-100 border-red-300 text-red-800 flex-shrink-0 text-xs py-1"
                >
                  {t('common.retry', { defaultValue: 'Retry' })}
                </Button>
              </div>
            )}

            {/* AI Service Fallback Notice */}
            {!aiAvailable && recommendationData?.aiSummary && !generating && (
              <div className="p-4 rounded-2xl bg-amber-50 border border-amber-200 text-amber-900 flex items-start gap-3.5 shadow-sm">
                <AlertCircle className="w-5 h-5 text-amber-600 flex-shrink-0 mt-0.5" />
                <div className="text-sm">
                  <h4 className="font-semibold text-amber-950">
                    {t('aiRecommendations.serviceNotice', { defaultValue: 'AI Service Notice' })}
                  </h4>
                  <p className="text-amber-800 mt-0.5">{recommendationData.aiSummary}</p>
                </div>
              </div>
            )}

            {/* Welcome State: Activities exist, but user hasn't generated recommendations yet */}
            {!generating && recommendations.length === 0 && !error && (
              <div className="bg-gradient-to-br from-emerald-50/70 via-white to-slate-50 rounded-3xl border border-emerald-200/80 p-8 sm:p-12 text-center shadow-sm max-w-2xl mx-auto my-4">
                <div className="w-16 h-16 rounded-2xl bg-emerald-100 text-emerald-700 flex items-center justify-center mx-auto mb-4 border border-emerald-200 shadow-sm">
                  <Sparkles className="w-8 h-8 text-emerald-600" />
                </div>
                <h3 className="text-xl font-bold text-slate-900">
                  {t('aiRecommendations.welcomeTitle', { defaultValue: 'Ready for AI Sustainability Insights?' })}
                </h3>
                <p className="text-slate-600 text-sm mt-2 max-w-md mx-auto leading-relaxed">
                  {t('aiRecommendations.welcomeSubtitle', {
                    defaultValue:
                      'Click below to let Gemini AI analyze your activity patterns and calculate actionable emission reduction steps.',
                  })}
                </p>
                <div className="mt-6 flex justify-center">
                  <Button
                    variant="primary"
                    onClick={handleGenerateRecommendations}
                    isLoading={generating}
                    disabled={generating}
                    icon={Sparkles}
                    size="lg"
                    className="shadow-sm"
                  >
                    {t('aiRecommendations.generateAiBtn', { defaultValue: 'Generate AI Recommendations' })}
                  </Button>
                </div>
              </div>
            )}

            {/* Top Categories Breakdown (when recommendations exist) */}
            {!generating && topCategories.length > 0 && (
              <div className="space-y-4 pt-2">
                <div>
                  <h2 className="text-lg font-bold text-slate-900 flex items-center gap-2">
                    <Flame className="w-5 h-5 text-amber-500" />
                    {t('aiRecommendations.topActivities', { defaultValue: 'Top 3 Emission Categories' })}
                  </h2>
                  <p className="text-xs text-slate-500 mt-0.5">
                    {t('dashboard.breakdown', { defaultValue: 'Category contribution to your total footprint' })}
                  </p>
                </div>

                <div className="grid grid-cols-1 md:grid-cols-3 gap-5">
                  {topCategories.map((cat, index) => {
                    const IconComponent = CATEGORY_ICONS[cat.category] || Leaf;
                    const theme = CATEGORY_THEMES[cat.category] || CATEGORY_THEMES.TRANSPORTATION;
                    const displayName = translateCategory(cat.category);

                    return (
                      <div
                        key={cat.category}
                        className="bg-white rounded-2xl border border-slate-200/80 p-5 shadow-sm hover:shadow-card transition-all flex flex-col justify-between"
                      >
                        <div>
                          <div className="flex items-center justify-between mb-3">
                            <div className="flex items-center gap-2.5">
                              <div className={`w-9 h-9 rounded-xl flex items-center justify-center ${theme.iconBg}`}>
                                <IconComponent className="w-4 h-4" />
                              </div>
                              <div>
                                <span className="text-[11px] font-bold text-slate-400 block uppercase tracking-wider">
                                  #{index + 1}
                                </span>
                                <h3 className="font-bold text-slate-900 text-sm">{displayName}</h3>
                              </div>
                            </div>

                            <span className={`text-xs font-bold px-2.5 py-0.5 rounded-full border ${theme.badge}`}>
                              {Number(cat.percentageOfTotal || 0).toFixed(0)}%
                            </span>
                          </div>

                          <div className="my-3">
                            <div className="flex items-baseline justify-between">
                              <span className="text-2xl font-bold text-slate-900">
                                {Number(cat.totalEmissionsKg || 0).toFixed(1)}
                              </span>
                              <span className="text-xs font-medium text-slate-500">
                                {t('common.kgCO2e', { defaultValue: 'kg CO₂e' })}
                              </span>
                            </div>

                            <div className="w-full bg-slate-100 rounded-full h-2 mt-2 overflow-hidden">
                              <div
                                className={`h-full rounded-full ${theme.bar} transition-all duration-700`}
                                style={{ width: `${Math.min(100, Math.max(8, cat.percentageOfTotal || 0))}%` }}
                              />
                            </div>

                            <p className="text-xs text-slate-500 mt-2 flex items-center gap-1.5">
                              <Layers className="w-3.5 h-3.5 text-slate-400" />
                              <span>
                                {cat.activityCount} {t('common.records', { defaultValue: 'activities' })}
                              </span>
                            </p>
                          </div>
                        </div>

                        {cat.topActivities && cat.topActivities.length > 0 && (
                          <div className="pt-3 border-t border-slate-100">
                            <span className="text-[11px] font-semibold text-slate-400 block uppercase tracking-wider mb-1.5">
                              {t('aiRecommendations.topActivities', { defaultValue: 'Key contributors' })}
                            </span>
                            <div className="flex flex-wrap gap-1.5">
                              {cat.topActivities.map((act, actIdx) => (
                                <span
                                  key={actIdx}
                                  className="text-xs font-medium px-2 py-0.5 rounded-md bg-slate-50 text-slate-700 border border-slate-200/60"
                                >
                                  {act}
                                </span>
                              ))}
                            </div>
                          </div>
                        )}
                      </div>
                    );
                  })}
                </div>
              </div>
            )}

            {/* AI Summary Banner */}
            {!generating && recommendationData?.aiSummary && recommendations.length > 0 && (
              <div className="p-5 rounded-2xl bg-emerald-50/70 border border-emerald-200/80 shadow-sm animate-fade-in">
                <div className="flex items-start gap-3.5">
                  <div className="w-10 h-10 rounded-xl bg-emerald-600 text-white flex items-center justify-center flex-shrink-0 shadow-sm">
                    <Sparkles className="w-5 h-5" />
                  </div>
                  <div className="space-y-1">
                    <h3 className="text-sm font-bold text-emerald-950 flex items-center gap-2">
                      {t('aiRecommendations.personalizedInsights', { defaultValue: 'AI Insights & Strategy' })}
                    </h3>
                    <p className="text-slate-700 text-sm leading-relaxed">{recommendationData.aiSummary}</p>
                  </div>
                </div>
              </div>
            )}

            {/* Recommendations Grid */}
            {!generating && recommendations.length > 0 && (
              <div className="space-y-4 pt-2">
                <div className="flex items-center justify-between">
                  <h2 className="text-lg font-bold text-slate-900 flex items-center gap-2">
                    <Sparkles className="w-5 h-5 text-emerald-600" />
                    {t('aiRecommendations.personalizedInsights', { defaultValue: 'Tailored Reduction Actions' })}
                    <span className="text-xs font-semibold px-2 py-0.5 rounded-full bg-emerald-100 text-emerald-800">
                      {recommendations.length}
                    </span>
                  </h2>
                </div>

                <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
                  {recommendations.map((rec, idx) => (
                    <RecommendationCard
                      key={idx}
                      recommendation={rec}
                      isGoalCreated={isGoalAlreadyCreated(rec)}
                      isCreating={creatingGoalTitle === rec.activityName}
                      onCreateGoal={handleCreateGoalFromRec}
                      onViewGoals={() => navigate('/goals')}
                    />
                  ))}
                </div>
              </div>
            )}

            {/* Environmental Real-World Impact Card */}
            {!generating && recommendations.length > 0 && potentialSavingsKg > 0 && (
              <div className="p-6 bg-gradient-to-br from-emerald-950 via-emerald-900 to-forest-900 text-white rounded-3xl shadow-card mt-6 animate-fade-in">
                <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-6">
                  <div className="space-y-2 max-w-xl">
                    <div className="flex items-center gap-2">
                      <span className="px-2.5 py-0.5 rounded-full text-xs font-bold bg-emerald-800 text-emerald-200 border border-emerald-700">
                        {t('ecoProgress.realWorldImpact', { defaultValue: 'Projected Real-World Impact' })}
                      </span>
                    </div>
                    <h3 className="text-xl font-bold text-white tracking-tight">
                      {t('aiRecommendations.projectedReductionTitle', {
                        value: potentialSavingsKg.toFixed(1),
                        defaultValue: `${potentialSavingsKg.toFixed(1)} kg CO₂e / 30 days reduction`,
                      })}
                    </h3>
                    <p className="text-emerald-100/80 text-sm leading-relaxed">
                      {t('ecoProgress.basedOnEmissions', {
                        defaultValue: 'Following these practical steps lowers your footprint with tangible environmental benefits:',
                      })}
                    </p>
                  </div>

                  <div className="grid grid-cols-2 gap-4 flex-shrink-0">
                    <div className="p-4 rounded-2xl bg-white/10 backdrop-blur-sm border border-white/10">
                      <span className="text-2xl font-bold text-white block">{treesEquivalent}</span>
                      <span className="text-xs text-emerald-200/90 mt-0.5 block">
                        {t('aiRecommendations.treeYearsEquiv', { defaultValue: 'Urban tree-years saved' })}
                      </span>
                    </div>
                    <div className="p-4 rounded-2xl bg-white/10 backdrop-blur-sm border border-white/10">
                      <span className="text-2xl font-bold text-white block">
                        {kmAvoidedEquivalent} {t('units.km', { defaultValue: 'km' })}
                      </span>
                      <span className="text-xs text-emerald-200/90 mt-0.5 block">
                        {t('aiRecommendations.drivingAvoidedEquiv', { defaultValue: 'Driving avoided' })}
                      </span>
                    </div>
                  </div>
                </div>
              </div>
            )}
          </div>

          {/* SECTION E: Recommendation History (Collapsible) */}
          <div className="pt-8 border-t border-slate-200/80 space-y-4">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2.5">
                <div className="w-8 h-8 rounded-xl bg-slate-100 text-slate-700 flex items-center justify-center">
                  <History className="w-4 h-4" />
                </div>
                <div>
                  <h2 className="text-lg font-bold text-slate-900">
                    {t('aiRecommendations.historyTitle', { defaultValue: 'Recommendation History' })}
                  </h2>
                  <p className="text-xs text-slate-500">
                    {t('aiRecommendations.historySubtitle', {
                      defaultValue: 'Browse previously saved AI snapshots stored in your account history.',
                    })}
                  </p>
                </div>
              </div>

              <Button
                variant="outline"
                size="sm"
                onClick={handleToggleHistory}
                icon={historyOpen ? ChevronUp : ChevronDown}
                className="text-xs"
              >
                {historyOpen
                  ? t('common.collapse', { defaultValue: 'Hide History' })
                  : t('common.expand', { defaultValue: 'Show History' })}
              </Button>
            </div>

            {historyOpen && (
              <div className="animate-fade-in">
                <RecommendationHistoryTable
                  historyList={historyList}
                  loading={loadingHistory}
                  onSelectHistory={handleSelectHistory}
                  currentLang={currentLang}
                />
              </div>
            )}
          </div>
        </>
      )}

      {/* SECTION F: History Detail Modal (Snapshot viewer) */}
      {selectedSnapshot && (
        <HistoryDetailModal
          snapshot={selectedSnapshot}
          onClose={() => setSelectedSnapshot(null)}
          currentLang={currentLang}
          onCreateGoal={handleCreateGoalFromRec}
          isGoalCreated={isGoalAlreadyCreated}
          creatingGoalTitle={creatingGoalTitle}
        />
      )}
    </div>
  );
};

export default AiRecommendationsPage;
