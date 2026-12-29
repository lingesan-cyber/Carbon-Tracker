import React, { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router-dom';
import {
  Car,
  Zap,
  Utensils,
  Trash2,
  ShoppingBag,
  Leaf,
  CheckCircle2,
  TrendingDown,
  AlertCircle,
  ChevronDown,
  ChevronUp,
  Info,
  Target,
  Check,
  RefreshCw,
  ArrowRight,
} from 'lucide-react';
import {
  translateCategory,
  translateDifficulty,
  translateImpact,
} from '../../utils/dynamicTranslation';
import goalService from '../../services/goalService';
import { useNotification } from '../../context/NotificationContext';

const CATEGORY_ICONS = {
  TRANSPORTATION: Car,
  ENERGY: Zap,
  FOOD: Utensils,
  WASTE: Trash2,
  SHOPPING: ShoppingBag,
};

const CATEGORY_STYLES = {
  TRANSPORTATION: {
    badge: 'bg-emerald-50 text-emerald-800 border-emerald-200',
    iconBg: 'bg-emerald-100 text-emerald-800',
  },
  ENERGY: {
    badge: 'bg-amber-50 text-amber-800 border-amber-200',
    iconBg: 'bg-amber-100 text-amber-800',
  },
  FOOD: {
    badge: 'bg-amber-50 text-amber-800 border-amber-200',
    iconBg: 'bg-amber-100 text-amber-800',
  },
  WASTE: {
    badge: 'bg-emerald-50 text-emerald-800 border-emerald-200',
    iconBg: 'bg-emerald-100 text-emerald-800',
  },
  SHOPPING: {
    badge: 'bg-red-50 text-red-800 border-red-200',
    iconBg: 'bg-red-100 text-red-800',
  },
};

const getDifficultyBadge = (difficulty) => {
  switch (difficulty?.toLowerCase()) {
    case 'easy':
      return 'bg-emerald-100 text-emerald-800 border-emerald-200';
    case 'medium':
      return 'bg-amber-100 text-amber-800 border-amber-200';
    case 'hard':
      return 'bg-red-100 text-red-800 border-red-200';
    default:
      return 'bg-slate-100 text-slate-700 border-slate-200';
  }
};

const getImpactBadge = (impact) => {
  switch (impact?.toLowerCase()) {
    case 'high':
      return 'bg-emerald-600 text-white';
    case 'medium':
      return 'bg-amber-100 text-amber-800 border-amber-200';
    case 'low':
      return 'bg-slate-100 text-slate-700 border-slate-200';
    default:
      return 'bg-slate-600 text-white';
  }
};

export const RecommendationCard = ({
  recommendation,
  isGoalCreated: propIsGoalCreated,
  isCreating: propIsCreating,
  onCreateGoal,
  onViewGoals,
}) => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { showNotification } = useNotification();
  const [expanded, setExpanded] = useState(false);
  const [internalCreating, setInternalCreating] = useState(false);
  const [internalCreated, setInternalCreated] = useState(false);

  if (!recommendation) return null;

  const category = recommendation.category || 'TRANSPORTATION';
  const IconComponent = CATEGORY_ICONS[category] || Leaf;
  const style = CATEGORY_STYLES[category] || CATEGORY_STYLES.TRANSPORTATION;
  const currentEmissions = Number(recommendation.currentEmissionsKg || 0);
  const potentialReduction = Number(recommendation.estimatedPotentialReductionKg || 0);

  const isGoalCreated = propIsGoalCreated ?? internalCreated;
  const isCreating = propIsCreating ?? internalCreating;

  const handleCreateGoalClick = async () => {
    if (isGoalCreated || isCreating) return;

    if (onCreateGoal) {
      onCreateGoal(recommendation);
      return;
    }

    // Self-contained fallback if parent didn't supply onCreateGoal
    try {
      setInternalCreating(true);
      const today = new Date();
      const startDate = today.toISOString().split('T')[0];
      const tomorrow = new Date(today);
      tomorrow.setDate(tomorrow.getDate() + 1);
      const endDate = tomorrow.toISOString().split('T')[0];

      let targetReductionPercentage = 20;
      if (currentEmissions > 0 && potentialReduction > 0) {
        const calculatedPct = Math.round((potentialReduction / currentEmissions) * 100);
        targetReductionPercentage = Math.min(50, Math.max(5, calculatedPct));
      }

      const payload = {
        title: recommendation.activityName || 'Carbon Reduction Goal',
        description: recommendation.action || recommendation.rationale || 'Targeted reduction based on AI recommendation.',
        category: recommendation.category || null,
        baselineEmissions: currentEmissions > 0 ? currentEmissions : undefined,
        targetReductionPercentage,
        targetValue: currentEmissions > 0 && potentialReduction > 0 ? Math.max(0, currentEmissions - potentialReduction) : undefined,
        startDate,
        endDate,
        durationDays: 1, // Default duration = 1 day for AI-generated goals
        unit: 'kg CO2e',
      };

      await goalService.createGoal(payload);
      setInternalCreated(true);
      showNotification(
        t('aiRecommendations.goalCreatedSuccess', { defaultValue: 'Goal created successfully!' }),
        'success'
      );
      window.dispatchEvent(new CustomEvent('carbon:goal-updated'));
    } catch (err) {
      console.error('Error creating goal from card:', err);
      showNotification(
        t('aiRecommendations.goalCreateError', { defaultValue: 'Failed to create goal. Please try again.' }),
        'error'
      );
    } finally {
      setInternalCreating(false);
    }
  };

  const handleNavigateToGoals = () => {
    if (onViewGoals) {
      onViewGoals();
    } else {
      navigate('/goals');
    }
  };

  return (
    <div className="bg-white rounded-2xl border border-slate-200/80 p-5 shadow-sm hover:shadow-card transition-all flex flex-col justify-between space-y-4">
      <div className="space-y-3.5">
        {/* Header Tags */}
        <div className="flex items-center justify-between gap-2">
          <span className={`inline-flex items-center gap-1.5 text-xs font-bold px-2.5 py-1 rounded-full border ${style.badge}`}>
            <IconComponent className="w-3.5 h-3.5" />
            {translateCategory(category)}
          </span>
          <span className={`text-[11px] font-bold px-2.5 py-0.5 rounded-full ${getImpactBadge(recommendation.impact)}`}>
            {translateImpact(recommendation.impact)}
          </span>
        </div>

        {/* Title & Baseline */}
        <div>
          <h3 className="font-bold text-slate-900 text-base leading-snug">
            {recommendation.activityName}
          </h3>
          {currentEmissions > 0 && (
            <p className="text-xs text-slate-500 mt-1">
              {t('charts.actual', { defaultValue: 'Current baseline' })}:{' '}
              <span className="font-semibold text-slate-700">
                {currentEmissions.toFixed(1)} {t('common.kgCO2e', { defaultValue: 'kg CO₂e' })}
              </span>
            </p>
          )}
        </div>

        {/* Problem / Identified Pattern */}
        {recommendation.emissionPattern && (
          <div className="p-3 bg-slate-50 rounded-xl border border-slate-100 text-xs text-slate-600 flex items-start gap-2">
            <AlertCircle className="w-4 h-4 text-slate-400 flex-shrink-0 mt-0.5" />
            <div>
              <span className="font-semibold text-slate-700 block mb-0.5">
                {t('aiRecommendations.patternIdentified', { defaultValue: 'Pattern Identified:' })}
              </span>
              <p className="leading-relaxed">{recommendation.emissionPattern}</p>
            </div>
          </div>
        )}

        {/* Recommended Action Box */}
        <div className="p-3.5 bg-emerald-50/70 border border-emerald-200/70 rounded-xl">
          <div className="flex items-start gap-2.5">
            <CheckCircle2 className="w-4 h-4 text-emerald-600 flex-shrink-0 mt-0.5" />
            <div className="flex-1 min-w-0">
              <span className="text-xs font-bold text-emerald-950 block">
                {t('aiRecommendations.recommendedAction', { defaultValue: 'Recommended Action:' })}
              </span>
              <p className="text-xs text-emerald-900 mt-0.5 leading-relaxed font-medium">
                {recommendation.action}
              </p>
            </div>
          </div>
        </div>

        {/* Action Row: View Details Toggle & Set as Goal Button */}
        <div className="flex items-center justify-between gap-2 pt-1 flex-wrap">
          {recommendation.rationale ? (
            <button
              type="button"
              onClick={() => setExpanded((prev) => !prev)}
              className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-600 hover:text-emerald-700 transition-colors py-1 cursor-pointer"
            >
              <span>
                {expanded
                  ? t('aiRecommendations.hideDetails', { defaultValue: 'Hide Details' })
                  : t('aiRecommendations.viewDetails', { defaultValue: 'View Details' })}
              </span>
              {expanded ? (
                <ChevronUp className="w-3.5 h-3.5" />
              ) : (
                <ChevronDown className="w-3.5 h-3.5" />
              )}
            </button>
          ) : (
            <div />
          )}

          {/* Goal Action Button */}
          {isGoalCreated ? (
            <div className="inline-flex items-center gap-1.5 text-xs font-bold text-emerald-800 bg-emerald-100/90 border border-emerald-300/90 px-3 py-1.5 rounded-xl shadow-2xs">
              <Check className="w-3.5 h-3.5 text-emerald-700 flex-shrink-0" />
              <span>{t('aiRecommendations.goalCreated', { defaultValue: 'Goal Created' })}</span>
              <button
                type="button"
                onClick={handleNavigateToGoals}
                className="inline-flex items-center gap-0.5 text-[11px] font-semibold text-emerald-900 hover:text-emerald-700 ml-1 underline cursor-pointer"
                title={t('aiRecommendations.viewInGoals', { defaultValue: 'View in Goals' })}
              >
                <span>{t('aiRecommendations.viewGoal', { defaultValue: 'View' })}</span>
                <ArrowRight className="w-3 h-3" />
              </button>
            </div>
          ) : (
            <button
              type="button"
              onClick={handleCreateGoalClick}
              disabled={isCreating}
              className="inline-flex items-center gap-1.5 text-xs font-bold px-3.5 py-1.5 rounded-xl bg-gradient-to-r from-emerald-600 to-forest-700 hover:from-emerald-700 hover:to-forest-800 text-white shadow-xs hover:shadow-md active:scale-95 transition-all duration-150 cursor-pointer disabled:opacity-60 disabled:cursor-not-allowed disabled:transform-none"
            >
              {isCreating ? (
                <>
                  <RefreshCw className="w-3.5 h-3.5 animate-spin" />
                  <span>{t('aiRecommendations.creatingGoal', { defaultValue: 'Creating Goal...' })}</span>
                </>
              ) : (
                <>
                  <Target className="w-3.5 h-3.5" />
                  <span>{t('aiRecommendations.setAsGoal', { defaultValue: 'Set as Goal' })}</span>
                </>
              )}
            </button>
          )}
        </div>

        {/* Collapsible Details */}
        {recommendation.rationale && expanded && (
          <div className="mt-2 p-3 rounded-xl bg-slate-50 border border-slate-100 text-xs text-slate-600 leading-relaxed animate-fade-in">
            <div className="flex items-start gap-2">
              <Info className="w-3.5 h-3.5 text-slate-400 flex-shrink-0 mt-0.5" />
              <div>
                <span className="font-semibold text-slate-800 block mb-0.5">
                  {t('aiRecommendations.whyItMatters', { defaultValue: 'Why it matters:' })}
                </span>
                <p>{recommendation.rationale}</p>
              </div>
            </div>
          </div>
        )}
      </div>

      {/* Footer: Potential Savings & Difficulty */}
      <div className="pt-3 border-t border-slate-100 flex items-center justify-between text-xs">
        <div className="flex items-center gap-1.5 text-emerald-800 font-bold bg-emerald-50 px-2.5 py-1 rounded-lg border border-emerald-200">
          <TrendingDown className="w-3.5 h-3.5 text-emerald-600" />
          <span>
            ~{potentialReduction.toFixed(1)} {t('common.kgCO2e', { defaultValue: 'kg CO₂e' })} / {t('dashboard.month', { defaultValue: 'mo' })}
          </span>
        </div>

        <span className={`px-2 py-0.5 rounded-full font-semibold border ${getDifficultyBadge(recommendation.difficulty)}`}>
          {translateDifficulty(recommendation.difficulty)}
        </span>
      </div>
    </div>
  );
};

export default RecommendationCard;
