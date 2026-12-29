import React from 'react';
import { useTranslation } from 'react-i18next';
import {
  Target,
  CheckCircle2,
  Clock,
  Calendar,
  Trash2,
  Edit2,
  TrendingDown,
  TrendingUp,
  AlertTriangle,
  AlertCircle,
  Pause,
  Play,
  BarChart2,
  Car,
  Zap,
  Utensils,
  Trash,
  ShoppingBag,
  Layers,
  Sparkles,
} from 'lucide-react';
import Button from '../common/Button';

const CATEGORY_MAP = {
  TRANSPORTATION: { label: 'Transportation', icon: Car, badge: 'bg-emerald-50 text-emerald-800 border-emerald-200' },
  ENERGY: { label: 'Home Energy', icon: Zap, badge: 'bg-amber-50 text-amber-800 border-amber-200' },
  FOOD: { label: 'Food & Diet', icon: Utensils, badge: 'bg-amber-50 text-amber-800 border-amber-200' },
  WASTE: { label: 'Waste & Recycling', icon: Trash, badge: 'bg-emerald-50 text-emerald-800 border-emerald-200' },
  SHOPPING: { label: 'Goods & Services', icon: ShoppingBag, badge: 'bg-slate-100 text-slate-800 border-slate-200' },
  ALL: { label: 'All Categories', icon: Layers, badge: 'bg-slate-100 text-slate-700 border-slate-200' },
};

const getPredictionStyle = (status) => {
  switch (status?.toUpperCase()) {
    case 'ACHIEVED':
      return {
        labelKey: 'goals.statusAchieved',
        defaultLabel: 'Achieved',
        badge: 'bg-emerald-100 text-emerald-800 border-emerald-300',
        icon: CheckCircle2,
      };
    case 'ON_TRACK':
      return {
        labelKey: 'goals.statusOnTrack',
        defaultLabel: 'On Track',
        badge: 'bg-emerald-50 text-emerald-700 border-emerald-200',
        icon: TrendingDown,
      };
    case 'AT_RISK':
      return {
        labelKey: 'goals.statusAtRisk',
        defaultLabel: 'At Risk',
        badge: 'bg-amber-50 text-amber-800 border-amber-200',
        icon: AlertTriangle,
      };
    case 'OFF_TRACK':
      return {
        labelKey: 'goals.statusOffTrack',
        defaultLabel: 'Off Track',
        badge: 'bg-red-50 text-red-800 border-red-200',
        icon: AlertCircle,
      };
    case 'EXPIRED':
    case 'FAILED':
      return {
        labelKey: 'goals.statusFailed',
        defaultLabel: 'Goal Failed',
        badge: 'bg-red-50 text-red-800 border-red-200',
        icon: AlertCircle,
      };
    case 'INSUFFICIENT_DATA':
      return {
        labelKey: 'goals.statusInsufficientData',
        defaultLabel: 'Not enough data to predict',
        badge: 'bg-slate-50 text-slate-600 border-slate-200',
        icon: Sparkles,
      };
    case 'PAUSED':
      return {
        labelKey: 'goals.statusPaused',
        defaultLabel: 'Paused',
        badge: 'bg-slate-100 text-slate-600 border-slate-200',
        icon: Pause,
      };
    default:
      return {
        labelKey: 'goals.statusInProgress',
        defaultLabel: 'In Progress',
        badge: 'bg-slate-50 text-slate-700 border-slate-200',
        icon: Clock,
      };
  }
};

export const GoalCard = ({
  goal,
  onViewAnalytics,
  onEdit,
  onDelete,
  onTogglePause,
}) => {
  const { t } = useTranslation();

  if (!goal) return null;

  const categoryInfo = CATEGORY_MAP[goal.category] || CATEGORY_MAP.ALL;
  const CategoryIcon = categoryInfo.icon;
  const pred = getPredictionStyle(goal.predictionStatus);
  const PredIcon = pred.icon;

  const baselineKg = Number(goal.baselineKg || 0);
  const targetKg = Number(goal.targetKg || 0);
  const hasActivityData = Boolean(goal.hasActivityData);
  const currentKg = hasActivityData ? Number(goal.currentKg || 0) : null;
  const targetReductionPct = Number(goal.targetReductionPercentage || 20);
  const currentReductionPct = hasActivityData ? Number(goal.currentReductionPercentage || 0) : 0;
  const progressPercent = hasActivityData
    ? Math.max(0, Math.min(100, Number(goal.completionPercentage ?? goal.progress ?? 0)))
    : 0;
  const isIncrease = hasActivityData && (goal.isEmissionIncrease || currentReductionPct < 0);
  const daysRemaining = Number(goal.daysRemaining ?? 0);
  const isPaused = goal.status === 'PAUSED' || goal.rawStatus === 'PAUSED';
  const isAchieved = goal.status === 'ACHIEVED' || goal.predictionStatus === 'ACHIEVED';
  const isFailed = goal.status === 'FAILED' || goal.rawStatus === 'FAILED' || goal.predictionStatus === 'FAILED';

  return (
    <div className="bg-white rounded-2xl border border-slate-200/80 p-5 shadow-sm hover:shadow-card transition-all flex flex-col justify-between space-y-4">
      <div className="space-y-3.5">
        {/* Top Badges Row */}
        <div className="flex items-center justify-between gap-2 flex-wrap">
          <span className={`inline-flex items-center gap-1.5 text-xs font-semibold px-2.5 py-1 rounded-full border ${categoryInfo.badge}`}>
            <CategoryIcon className="w-3.5 h-3.5" />
            {goal.category
              ? t(`categories.${goal.category}`, { defaultValue: categoryInfo.label })
              : t('goals.categoryAll', { defaultValue: categoryInfo.label })}
          </span>

          <div className="flex items-center gap-1.5">
            <span className={`inline-flex items-center gap-1 text-xs font-bold px-2.5 py-0.5 rounded-full border ${pred.badge}`}>
              <PredIcon className="w-3.5 h-3.5" />
              {t(pred.labelKey, { defaultValue: pred.defaultLabel })}
            </span>
          </div>
        </div>

        {/* Title & Description */}
        <div>
          <h3 className="font-bold text-slate-900 text-base leading-snug">
            {goal.title}
          </h3>
          {goal.description && (
            <p className="text-xs text-slate-500 mt-1 line-clamp-2 leading-relaxed">
              {goal.description}
            </p>
          )}
        </div>

        {/* Key Metrics Grid */}
        <div className="grid grid-cols-3 gap-2.5 p-3 rounded-xl bg-slate-50 border border-slate-100 text-center">
          <div>
            <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-400 block">
              {t('goals.baseline', { defaultValue: 'Baseline' })}
            </span>
            <span className="text-sm font-bold text-slate-800 block mt-0.5">
              {baselineKg.toFixed(1)}
            </span>
            <span className="text-[10px] text-slate-400 font-medium">{t('common.kgCO2e')}</span>
          </div>

          <div>
            <span className="text-[11px] font-semibold uppercase tracking-wider text-emerald-700 block">
              {t('goals.target', { defaultValue: 'Target' })} (-{targetReductionPct}%)
            </span>
            <span className="text-sm font-bold text-emerald-800 block mt-0.5">
              {targetKg.toFixed(1)}
            </span>
            <span className="text-[10px] text-emerald-600 font-medium">{t('common.kgCO2e')}</span>
          </div>

          <div>
            <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-400 block">
              {t('goals.current', { defaultValue: 'Current' })}
            </span>
            <span className={`text-sm font-bold block mt-0.5 ${hasActivityData ? 'text-slate-800' : 'text-slate-400 text-xs italic'}`}>
              {hasActivityData ? currentKg.toFixed(1) : t('goals.awaitingData', { defaultValue: 'Awaiting data' })}
            </span>
            <span className="text-[10px] text-slate-400 font-medium">
              {hasActivityData ? t('common.kgCO2e') : t('goals.noLogsYet', { defaultValue: 'No logs yet' })}
            </span>
          </div>
        </div>

        {/* Reduction Achieved or Increase Notice */}
        <div className="flex items-center justify-between text-xs">
          <div className="flex items-center gap-1.5 font-medium">
            {!hasActivityData ? (
              <span className="inline-flex items-center gap-1 text-slate-600 bg-slate-50 px-2.5 py-0.5 rounded-lg border border-slate-200 font-medium">
                <Clock className="w-3.5 h-3.5 text-slate-400" />
                {t('goals.awaitingActivityData', { defaultValue: 'Awaiting activity data' })}
              </span>
            ) : isFailed ? (
              <span className="inline-flex items-center gap-1 text-red-700 bg-red-50 px-2.5 py-0.5 rounded-lg border border-red-200 font-semibold">
                <AlertCircle className="w-3.5 h-3.5 text-red-500" />
                {t('goals.statusFailed', { defaultValue: 'Goal Failed' })}
              </span>
            ) : isIncrease ? (
              <span className="inline-flex items-center gap-1 text-amber-800 bg-amber-50 px-2.5 py-0.5 rounded-lg border border-amber-200 font-semibold">
                <TrendingUp className="w-3.5 h-3.5 text-amber-600" />
                +{Math.abs(currentReductionPct).toFixed(1)}% {t('goals.emissionIncrease', { defaultValue: 'increase above baseline' })}
              </span>
            ) : (
              <span className="inline-flex items-center gap-1 text-emerald-800 bg-emerald-50 px-2.5 py-0.5 rounded-lg border border-emerald-200 font-semibold">
                <TrendingDown className="w-3.5 h-3.5 text-emerald-600" />
                +{currentReductionPct.toFixed(1)}% {t('goals.reductionAchieved', { defaultValue: 'reduction achieved' })}
              </span>
            )}
          </div>

          <div className="flex items-center gap-1 text-slate-500 font-medium">
            <Clock className="w-3.5 h-3.5 text-slate-400" />
            <span>
              {isAchieved
                ? t('goals.completedBadge', { defaultValue: 'Achieved' })
                : isFailed
                ? t('goals.statusFailed', { defaultValue: 'Failed' })
                : daysRemaining > 0
                ? `${daysRemaining} ${t('goals.daysLeft', { defaultValue: 'days left' })}`
                : t('goals.deadlineEnded', { defaultValue: 'Ended' })}
            </span>
          </div>
        </div>

        {/* Animated Progress Bar */}
        <div>
          <div className="flex items-center justify-between text-xs mb-1">
            <span className="text-slate-500 font-medium">
              {t('goals.progressToTarget', { defaultValue: 'Progress to Target' })}
            </span>
            <span className="font-bold text-slate-900">{progressPercent.toFixed(0)}%</span>
          </div>
          <div className="w-full bg-slate-100 rounded-full h-2 overflow-hidden">
            <div
              className={`h-full rounded-full transition-all duration-700 ${
                isAchieved
                  ? 'bg-emerald-600'
                  : isFailed
                  ? 'bg-slate-400'
                  : isIncrease
                  ? 'bg-amber-500'
                  : 'bg-emerald-500'
              }`}
              style={{ width: `${progressPercent}%` }}
            />
          </div>
        </div>

        {/* Prediction explanation */}
        {goal.predictionExplanation && (
          <p className="text-[11px] text-slate-500 italic bg-slate-50 p-2 rounded-lg border border-slate-100">
            {goal.predictionExplanation}
          </p>
        )}
      </div>

      {/* Card Footer Actions */}
      <div className="pt-3 border-t border-slate-100 flex items-center justify-between gap-2">
        <Button
          variant="outline"
          size="sm"
          icon={BarChart2}
          onClick={() => onViewAnalytics(goal)}
          className="text-xs hover:border-emerald-500 hover:text-emerald-700 py-1"
        >
          {t('goals.viewAnalytics', { defaultValue: 'Weekly Analytics' })}
        </Button>

        <div className="flex items-center gap-1">
          <button
            type="button"
            onClick={() => onTogglePause(goal)}
            className="p-1.5 text-slate-400 hover:text-slate-700 hover:bg-slate-100 rounded-lg transition-colors"
            title={isPaused ? t('goals.resume') : t('goals.pause')}
          >
            {isPaused ? <Play className="w-4 h-4 text-emerald-600" /> : <Pause className="w-4 h-4" />}
          </button>

          <button
            type="button"
            onClick={() => onEdit(goal)}
            className="p-1.5 text-slate-400 hover:text-slate-700 hover:bg-slate-100 rounded-lg transition-colors"
            title={t('common.edit', { defaultValue: 'Edit' })}
          >
            <Edit2 className="w-4 h-4" />
          </button>

          <button
            type="button"
            onClick={() => onDelete(goal)}
            className="p-1.5 text-slate-400 hover:text-red-600 hover:bg-red-50 rounded-lg transition-colors"
            title={t('common.delete', { defaultValue: 'Delete' })}
          >
            <Trash2 className="w-4 h-4" />
          </button>
        </div>
      </div>
    </div>
  );
};

export default GoalCard;
