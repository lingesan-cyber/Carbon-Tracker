import React, { useMemo } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router-dom';
import {
  Flame,
  TrendingDown,
  TrendingUp,
  Minus,
  Target,
  Lightbulb,
  Car,
  Zap,
  Utensils,
  ShoppingBag,
  Trash2,
  Leaf,
  BarChart3,
  ArrowRight,
} from 'lucide-react';
import {
  BarChart,
  Bar,
  ResponsiveContainer,
  Tooltip,
  XAxis,
} from 'recharts';
import { formatEmission } from '../../utils/emissionCalculator';
import { translateCategory } from '../../utils/dynamicTranslation';
import Card from '../common/Card';

const CATEGORY_ICONS = {
  TRANSPORTATION: Car,
  ENERGY: Zap,
  FOOD: Utensils,
  SHOPPING: ShoppingBag,
  WASTE: Trash2,
};

const PRACTICAL_TIPS_BY_ACTIVITY = {
  petrol_car: 'Combine errands and swap 2 short car trips this week for public transit, cycling, or carpooling to cut commute CO₂e.',
  diesel_car: 'Keep tires properly inflated, avoid idling, and shift shorter daily drives to rail or bus when possible.',
  flight_short: 'Choose rail or virtual meetings for trips under 1,000 km — short-haul flights carry high per-km emissions.',
  flight_long: 'When flying long-haul, book nonstop economy routes and offset essential travel where verified programs exist.',
  grid_electricity: 'Shift heavy appliance loads off-peak, unplug standby chargers, and trim cooling/heating by 1–2°C.',
  heating_oil: 'Seal drafty windows, service the boiler annually, and lower thermostat settings slightly overnight.',
  beef_meal: 'Replace 1–2 beef or lamb meals per week with poultry, legumes, or plant-based dishes for a high-impact reduction.',
  dairy_milk: 'Try blending plant-based milk alternatives for coffee or cereal to lower recurring dietary emissions.',
  clothing_item: 'Extend garment lifespans through repair or secondhand swaps before buying new fast-fashion items.',
  smartphone: 'Keep electronics longer by replacing batteries and using protective cases to delay high-footprint replacements.',
  parcel_delivery: 'Batch online orders into fewer deliveries and choose standard or pickup-point shipping.',
  landfill_waste: 'Separate recyclables and compost organic kitchen scraps to keep methane-producing waste out of landfills.',
};

const PRACTICAL_TIPS_BY_CATEGORY = {
  TRANSPORTATION: 'Swap 2 weekly car commutes for bus, train, metro, or active travel to reduce your largest emission share.',
  ENERGY: 'Lower standby power draw, switch high-use bulbs to LED, and optimize AC or heating schedules by 1–2°C.',
  FOOD: 'Plan 2–3 plant-forward meals each week and minimize food waste to trim recurring dietary emissions.',
  SHOPPING: 'Consolidate online orders into single shipments and prioritize durable or secondhand goods.',
  WASTE: 'Increase recycling separation and compost food scraps to lower landfill methane emissions.',
};

const MyEnvironmentalImpact = ({
  categoryBreakdown = [],
  totalEmissions = 0,
  weeklyComparison = null,
  recentActivities = [],
  activeGoal = null,
  savedTip = null,
  insightsLoading = false,
}) => {
  const { t } = useTranslation();
  const navigate = useNavigate();

  // A. Top Emission Source derived from real user analytics
  const topSource = useMemo(() => {
    const valid = (categoryBreakdown || []).filter((c) => Number(c.value) > 0);
    if (valid.length === 0) return null;
    const sorted = [...valid].sort((a, b) => Number(b.value) - Number(a.value));
    const top = sorted[0];
    const total = Number(totalEmissions) > 0
      ? Number(totalEmissions)
      : valid.reduce((s, c) => s + Number(c.value || 0), 0);
    const pct = total > 0 ? Math.round((Number(top.value) / total) * 100) : 0;
    return {
      key: (top.key || '').toUpperCase(),
      label: translateCategory(top.key || top.name),
      value: Number(top.value || 0),
      color: top.color || '#059669',
      percentage: pct,
    };
  }, [categoryBreakdown, totalEmissions]);

  // D. Personalized Eco Improvement Tip (uses saved DB recommendation first, never triggers Gemini)
  const ecoTip = useMemo(() => {
    if (savedTip?.description) {
      return {
        title: savedTip.title || t('dashboard.impact.fromRecommendations', { defaultValue: 'From Your Recommendations' }),
        text: savedTip.description,
        categoryLabel: savedTip.category ? translateCategory(savedTip.category) : (topSource?.label || null),
        source: 'saved',
      };
    }
    if (!topSource) {
      return {
        title: t('dashboard.impact.emptyTipTitle', { defaultValue: 'Start Tracking to Unlock Insights' }),
        text: t('dashboard.impact.emptyTipText', { defaultValue: 'Log your first travel, energy, or food activity to receive practical tips tailored to your footprint.' }),
        categoryLabel: null,
        source: 'empty',
      };
    }
    const matchingRecent = (recentActivities || []).find(
      (a) => (a.category || '').toUpperCase() === topSource.key && PRACTICAL_TIPS_BY_ACTIVITY[a.activityType]
    );
    const text = matchingRecent
      ? t(`dashboard.impact.activityTips.${matchingRecent.activityType}`, {
          defaultValue: PRACTICAL_TIPS_BY_ACTIVITY[matchingRecent.activityType],
        })
      : t(`dashboard.impact.categoryTips.${topSource.key}`, {
          defaultValue: PRACTICAL_TIPS_BY_CATEGORY[topSource.key]
            || `Focus on your ${topSource.label} activities this week — small consistent reductions here deliver the biggest drop in your footprint.`,
        });

    return {
      title: matchingRecent
        ? t('dashboard.impact.tipForActivity', {
            name: matchingRecent.name,
            defaultValue: `Tip for ${matchingRecent.name}`,
          })
        : t('dashboard.impact.focusOnCategory', {
            category: topSource.label,
            defaultValue: `Focus on ${topSource.label}`,
          }),
      text,
      categoryLabel: topSource.label,
      source: 'analytics',
    };
  }, [savedTip, topSource, recentActivities, t]);

  const TopIcon = (topSource && CATEGORY_ICONS[topSource.key]) || Flame;

  const trend = weeklyComparison || { days: [], currentTotal: 0, previousTotal: 0, deltaKg: 0, percentChange: null, hasPreviousWindow: false, direction: 'flat' };
  const isDecrease = trend.direction === 'decrease';
  const isIncrease = trend.direction === 'increase';

  const goalPct = activeGoal
    ? Math.max(0, Math.min(100, Number(activeGoal.completionPercentage ?? activeGoal.progress ?? 0)))
    : 0;

  return (
    <Card
      stretch
      className="h-full"
      title={t('dashboard.environmentalImpact', { defaultValue: 'My Environmental Impact' })}
      subtitle={t('dashboard.environmentalImpactSub', { defaultValue: 'Personalized insights from your emissions data' })}
      icon={Leaf}
    >
      <div className="flex-1 flex flex-col gap-3">
      {/* A. Top Emission Source */}
      <div className="p-3.5 rounded-xl bg-slate-50 border border-slate-200/70 space-y-2">
        <div className="flex items-center justify-between gap-2">
          <span className="text-[11px] font-bold uppercase tracking-wider text-slate-500">
            {t('dashboard.topEmissionSource', { defaultValue: 'Top Emission Source' })}
          </span>
          {topSource && (
            <span className="text-[11px] font-bold px-2 py-0.5 rounded-full bg-emerald-100 text-emerald-800">
              {t('dashboard.impact.percentOfTotal', {
                percentage: topSource.percentage,
                defaultValue: `${topSource.percentage}% of total`,
              })}
            </span>
          )}
        </div>
        {topSource ? (
          <>
            <div className="flex items-center justify-between gap-3">
              <div className="flex items-center gap-2.5 min-w-0">
                <div
                  className="w-9 h-9 rounded-lg flex items-center justify-center text-white flex-shrink-0"
                  style={{ backgroundColor: topSource.color }}
                >
                  <TopIcon className="w-4 h-4" />
                </div>
                <div className="min-w-0">
                  <p className="text-sm font-bold text-slate-900 truncate">{topSource.label}</p>
                  <p className="text-[11px] text-slate-500">
                    {t('dashboard.impact.highestContributor', { defaultValue: 'Highest contributor' })}
                  </p>
                </div>
              </div>
              <p className="text-sm font-extrabold text-slate-900 whitespace-nowrap">
                {formatEmission(topSource.value)}
              </p>
            </div>
            <div className="w-full h-1.5 rounded-full bg-slate-200/80 overflow-hidden">
              <div
                className="h-full rounded-full"
                style={{ width: `${Math.min(100, Math.max(4, topSource.percentage))}%`, backgroundColor: topSource.color }}
              />
            </div>
          </>
        ) : (
          <p className="text-xs text-slate-500 py-1">
            {t('dashboard.impact.noEmissionsYet', {
              defaultValue: 'No emissions recorded yet. Log an activity to see your top emission source.',
            })}
          </p>
        )}
      </div>

      {/* B. Weekly Carbon Trend (7-day compact chart + previous 7-day comparison) */}
      <div className="p-3.5 rounded-xl bg-slate-50 border border-slate-200/70 space-y-2">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-1.5 text-[11px] font-bold uppercase tracking-wider text-slate-500">
            <BarChart3 className="w-3.5 h-3.5 text-emerald-600" />
            <span>{t('dashboard.weeklyCarbonTrend', { defaultValue: 'Weekly Carbon Trend' })}</span>
          </div>
          <span
            className={`inline-flex items-center gap-1 text-[11px] font-bold px-2 py-0.5 rounded-full ${
              isDecrease
                ? 'bg-emerald-100 text-emerald-800'
                : isIncrease
                ? 'bg-amber-100 text-amber-800'
                : 'bg-slate-200/70 text-slate-600'
            }`}
          >
            {isDecrease ? (
              <TrendingDown className="w-3 h-3" />
            ) : isIncrease ? (
              <TrendingUp className="w-3 h-3" />
            ) : (
              <Minus className="w-3 h-3" />
            )}
            {trend.hasPreviousWindow && trend.percentChange !== null
              ? `${trend.percentChange > 0 ? '+' : ''}${trend.percentChange}%`
              : isDecrease
              ? t('dashboard.impact.trendDown', { defaultValue: 'Down' })
              : isIncrease
              ? t('dashboard.impact.trendUp', { defaultValue: 'Up' })
              : t('dashboard.impact.sevenDays', { defaultValue: '7 days' })}
          </span>
        </div>

        <div className="flex items-end justify-between gap-3">
          <div className="min-w-0">
            <p className="text-lg font-extrabold text-slate-900 leading-tight">
              {formatEmission(trend.currentTotal)}
            </p>
            <p className="text-[11px] text-slate-500 mt-0.5">
              {trend.hasPreviousWindow
                ? t('dashboard.impact.vsPrior7Days', {
                    delta: `${trend.deltaKg > 0 ? '+' : ''}${trend.deltaKg.toFixed(1)}`,
                    defaultValue: `${trend.deltaKg > 0 ? '+' : ''}${trend.deltaKg.toFixed(1)} kg vs prior 7 days`,
                  })
                : t('dashboard.impact.noPriorBaseline', { defaultValue: 'No previous 7-day baseline yet' })}
            </p>
          </div>
          {trend.days.length > 0 && trend.currentTotal > 0 ? (
            <div className="w-32 h-12 flex-shrink-0">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={trend.days} margin={{ top: 2, right: 0, left: 0, bottom: 0 }}>
                  <XAxis dataKey="label" hide />
                  <Tooltip
                    cursor={{ fill: 'rgba(16, 185, 129, 0.12)' }}
                    formatter={(val) => [`${Number(val).toFixed(1)} ${t('common.kgCO2e')}`, t('charts.emissions')]}
                    labelFormatter={(label) => t('dashboard.impact.tooltipDate', { label, defaultValue: `Date: ${label}` })}
                    contentStyle={{ fontSize: '11px', borderRadius: '8px', padding: '4px 8px' }}
                  />
                  <Bar dataKey="emissions" fill={isIncrease ? '#d97706' : '#059669'} radius={[3, 3, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          ) : (
            <span className="text-[11px] text-slate-400">
              {t('dashboard.impact.noSevenDayLogs', { defaultValue: 'No 7-day logs' })}
            </span>
          )}
        </div>
      </div>

      {/* C. Reduction Goal Progress */}
      <div className="p-3.5 rounded-xl bg-slate-50 border border-slate-200/70 space-y-2">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-1.5 text-[11px] font-bold uppercase tracking-wider text-slate-500">
            <Target className="w-3.5 h-3.5 text-emerald-600" />
            <span>{t('dashboard.reductionGoalProgress', { defaultValue: 'Reduction Goal Progress' })}</span>
          </div>
          {activeGoal && (
            <span className="text-[11px] font-bold text-emerald-700">
              {goalPct.toFixed(0)}%
            </span>
          )}
        </div>

        {insightsLoading ? (
          <div className="h-10 rounded-lg bg-slate-200/60 animate-pulse" />
        ) : activeGoal ? (
          <>
            <div className="flex items-baseline justify-between gap-2">
              <p className="text-xs font-bold text-slate-900 truncate">{activeGoal.title}</p>
              <span className="text-[11px] text-slate-500 whitespace-nowrap">
                {activeGoal.daysRemaining > 0
                  ? t('dashboard.impact.daysLeftShort', { days: activeGoal.daysRemaining, defaultValue: `${activeGoal.daysRemaining}d left` })
                  : t('dashboard.impact.endingSoon', { defaultValue: 'Ending soon' })}
              </span>
            </div>
            <div className="w-full h-2 rounded-full bg-slate-200/80 overflow-hidden">
              <div
                className="h-full rounded-full bg-emerald-600 transition-all duration-300"
                style={{ width: `${goalPct}%` }}
              />
            </div>
            <div className="flex items-center justify-between text-[11px] text-slate-500">
              <span>
                {activeGoal.hasActivityData && activeGoal.currentKg !== null
                  ? t('dashboard.impact.currentLabel', { value: formatEmission(activeGoal.currentKg), defaultValue: `Current: ${formatEmission(activeGoal.currentKg)}` })
                  : t('goals.awaitingActivityData', { defaultValue: 'Awaiting activity data' })}
              </span>
              <span className="font-semibold text-slate-700">
                {t('dashboard.impact.targetLabel', { value: formatEmission(activeGoal.targetKg), defaultValue: `Target: ${formatEmission(activeGoal.targetKg)}` })}
              </span>
            </div>
          </>
        ) : (
          <div className="flex items-center justify-between gap-3">
            <p className="text-xs text-slate-500 leading-relaxed">
              {t('dashboard.impact.noActiveGoal', {
                defaultValue: 'No active reduction goal yet. Set a target to track your weekly progress.',
              })}
            </p>
            <button
              type="button"
              onClick={() => navigate('/goals')}
              className="inline-flex items-center gap-1 text-xs font-bold text-emerald-700 hover:text-emerald-800 whitespace-nowrap flex-shrink-0"
            >
              <span>{t('goals.createGoal', { defaultValue: 'Create Goal' })}</span>
              <ArrowRight className="w-3.5 h-3.5" />
            </button>
          </div>
        )}
      </div>

      {/* D. Personalized Eco Improvement Tip */}
      <div className="p-3.5 rounded-xl bg-gradient-to-br from-emerald-50 to-teal-50/70 border border-emerald-200/80 space-y-1.5 mt-auto">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-1.5 text-[11px] font-bold uppercase tracking-wider text-emerald-800">
            <Lightbulb className="w-3.5 h-3.5 text-emerald-600" />
            <span>{t('dashboard.ecoImprovementTip', { defaultValue: 'Personalized Eco Tip' })}</span>
          </div>
          {ecoTip.categoryLabel && (
            <span className="text-[10px] font-bold px-2 py-0.5 rounded-full bg-white/80 text-emerald-800 border border-emerald-200/80">
              {ecoTip.categoryLabel}
            </span>
          )}
        </div>
        <p className="text-xs font-bold text-slate-900">{ecoTip.title}</p>
        <p className="text-xs text-slate-700 leading-relaxed">{ecoTip.text}</p>
      </div>
      </div>
    </Card>
  );
};

export default MyEnvironmentalImpact;
