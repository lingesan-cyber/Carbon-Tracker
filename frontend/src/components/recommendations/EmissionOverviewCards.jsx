import React from 'react';
import { useTranslation } from 'react-i18next';
import {
  Flame,
  TrendingDown,
  Layers,
  Car,
  Zap,
  Utensils,
  Trash2,
  ShoppingBag,
  Leaf,
  AlertTriangle,
  Sparkles,
} from 'lucide-react';
import { translateCategory } from '../../utils/dynamicTranslation';

const CATEGORY_ICONS = {
  TRANSPORTATION: Car,
  ENERGY: Zap,
  FOOD: Utensils,
  WASTE: Trash2,
  SHOPPING: ShoppingBag,
};

export const EmissionOverviewCards = ({ overview, loading, currentLang = 'en' }) => {
  const { t } = useTranslation();

  if (loading && !overview) {
    return (
      <div className="grid grid-cols-1 md:grid-cols-3 gap-5">
        {[1, 2, 3].map((i) => (
          <div
            key={i}
            className="h-32 bg-white rounded-2xl border border-slate-200/80 p-5 animate-pulse shadow-sm"
          />
        ))}
      </div>
    );
  }

  const totalEmissions = Number(overview?.totalEmissions30DaysKg || 0);
  const totalActivities = overview?.totalActivitiesLogged || 0;

  const highestCat = overview?.highestEmissionCategory || 'TRANSPORTATION';
  const highestCatEmissions = Number(overview?.highestCategoryEmissionsKg || 0);
  const highestCatPercentage = Number(overview?.highestCategoryPercentage || 0);

  const rawPotentialReductionKg = Number(overview?.potentialMonthlyReductionKg || 0);
  const validReductionKg = Number.isFinite(rawPotentialReductionKg) && rawPotentialReductionKg > 0
    ? rawPotentialReductionKg
    : 0;
  const potentialReductionKg = totalEmissions > 0
    ? Math.min(validReductionKg, totalEmissions)
    : 0;

  const rawPotentialReductionPct = Number(overview?.potentialMonthlyReductionPercentage || 0);
  const potentialReductionPct = potentialReductionKg > 0 && totalEmissions > 0
    ? (Number.isFinite(rawPotentialReductionPct) && rawPotentialReductionPct > 0
        ? Math.min(100, rawPotentialReductionPct)
        : Math.min(100, (potentialReductionKg / totalEmissions) * 100))
    : 0;
  const projectedEmissions = Math.max(0, totalEmissions - potentialReductionKg);
  const hasGeneratedRecommendations = Boolean(overview?.hasGeneratedRecommendations);

  const CategoryIcon = CATEGORY_ICONS[highestCat] || Leaf;
  const isHighShare = highestCatPercentage >= 35;

  return (
    <div className="grid grid-cols-1 md:grid-cols-3 gap-5">
      {/* Card 1: 30-Day Footprint */}
      <div className="bg-white rounded-2xl border border-slate-200/80 p-5 shadow-sm hover:shadow-card transition-all">
        <div className="flex items-start justify-between">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
              {t('aiRecommendations.totalEmissionsPeriod', { defaultValue: '30-Day Carbon Footprint' })}
            </p>
            <div className="flex items-baseline gap-1.5 mt-2">
              <span className="text-3xl font-bold text-slate-900 tracking-tight">
                {totalEmissions.toFixed(1)}
              </span>
              <span className="text-xs font-semibold text-slate-500">{t('common.kgCO2e', { defaultValue: 'kg CO₂e' })}</span>
            </div>
            <p className="text-xs text-slate-500 mt-2 flex items-center gap-1.5">
              <Layers className="w-3.5 h-3.5 text-slate-400" />
              <span>
                {t('aiRecommendations.basedOnActivities', {
                  count: totalActivities,
                  defaultValue: `Based on ${totalActivities} logged activities`,
                })}{' '}
                ({t('aiRecommendations.thirtyDaySuffix', { defaultValue: '30-day' })})
              </span>
            </p>
          </div>
          <div className="p-3 bg-amber-50 text-amber-700 border border-amber-200 rounded-xl">
            <Flame className="w-5 h-5" />
          </div>
        </div>
      </div>

      {/* Card 2: Highest Emission Category */}
      <div className="bg-white rounded-2xl border border-slate-200/80 p-5 shadow-sm hover:shadow-card transition-all">
        <div className="flex items-start justify-between">
          <div className="space-y-1">
            <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
              {t('aiRecommendations.highestCategory', { defaultValue: 'Highest Emission Category' })}
            </p>
            <div className="flex items-center gap-2 mt-2">
              <h3 className="text-xl font-bold text-slate-900">
                {translateCategory(highestCat)}
              </h3>
              {highestCatPercentage > 0 && (
                <span
                  className={`text-xs font-bold px-2 py-0.5 rounded-full border ${
                    isHighShare
                      ? 'bg-red-50 text-red-700 border-red-200'
                      : 'bg-amber-50 text-amber-700 border-amber-200'
                  }`}
                >
                  {highestCatPercentage.toFixed(0)}%
                </span>
              )}
            </div>
            <p className="text-xs text-slate-500 mt-1 flex items-center gap-1">
              <span>{highestCatEmissions.toFixed(1)} {t('common.kgCO2e', { defaultValue: 'kg CO₂e' })}</span>
              <span className="text-slate-400">•</span>
              <span>{t('aiRecommendations.ofTotalEmissions', { percentage: highestCatPercentage.toFixed(0), defaultValue: 'of 30-day emissions' })}</span>
            </p>
          </div>
          <div
            className={`p-3 rounded-xl border ${
              isHighShare
                ? 'bg-red-50 text-red-700 border-red-200'
                : 'bg-amber-50 text-amber-700 border-amber-200'
            }`}
          >
            <CategoryIcon className="w-5 h-5" />
          </div>
        </div>
      </div>

      {/* Card 3: Potential Monthly (30-Day) Reduction */}
      <div className="bg-gradient-to-br from-emerald-950 via-emerald-900 to-emerald-950 text-white rounded-2xl border border-emerald-800 p-5 shadow-card hover:shadow-glow transition-all">
        <div className="flex items-start justify-between">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wider text-emerald-300/90">
              {t('aiRecommendations.potentialReduction', { defaultValue: 'Total Potential Monthly Reduction' })}
            </p>
            <div className="flex items-baseline gap-1.5 mt-2">
              <span className="text-3xl font-bold text-white tracking-tight">
                {potentialReductionKg.toFixed(1)}
              </span>
              <span className="text-xs font-semibold text-emerald-200/80">{t('common.kgCO2e', { defaultValue: 'kg CO₂e' })}</span>
            </div>
            <div className="flex flex-wrap items-center gap-2 mt-2">
              {potentialReductionKg > 0 && potentialReductionPct > 0 ? (
                <>
                  <span className="inline-flex items-center gap-1 text-xs font-bold px-2 py-0.5 rounded-full bg-emerald-800/90 text-emerald-200 border border-emerald-700/60">
                    <TrendingDown className="w-3 h-3 text-emerald-300" />
                    {potentialReductionPct.toFixed(1)}% {t('aiRecommendations.savingsLower', { defaultValue: 'lower carbon footprint' })}
                  </span>
                  <span className="text-[11px] text-emerald-200/75">
                    {t('aiRecommendations.projected30Day', {
                      value: projectedEmissions.toFixed(1),
                      defaultValue: `Projected: ${projectedEmissions.toFixed(1)} kg CO₂e (30-day)`,
                    })}
                  </span>
                </>
              ) : (
                <span className="text-xs text-emerald-200/70">
                  {hasGeneratedRecommendations
                    ? t('aiRecommendations.noAdditionalReduction', { defaultValue: 'No additional reduction opportunities estimated' })
                    : t('aiRecommendations.readyToReduce', { defaultValue: 'Achievable with recommended actions' })}
                </span>
              )}
            </div>
          </div>
          <div className="p-3 bg-emerald-800/60 border border-emerald-700/60 text-emerald-300 rounded-xl">
            <Sparkles className="w-5 h-5" />
          </div>
        </div>
      </div>
    </div>
  );
};

export default EmissionOverviewCards;
