import React, { useState, useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { Target, CheckCircle2, TrendingDown, AlertTriangle, AlertCircle, TrendingUp } from 'lucide-react';

const AnimatedCounter = ({ value, decimals = 0, suffix = '', prefix = '' }) => {
  const [displayValue, setDisplayValue] = useState(0);

  useEffect(() => {
    const num = Number(value) || 0;
    if (num === 0) {
      setDisplayValue(0);
      return;
    }

    let start = 0;
    const duration = 800;
    const startTime = performance.now();

    const update = (now) => {
      const elapsed = now - startTime;
      const progress = Math.min(1, elapsed / duration);
      // Ease out quad
      const ease = 1 - (1 - progress) * (1 - progress);
      const current = start + (num - start) * ease;
      setDisplayValue(current);

      if (progress < 1) {
        requestAnimationFrame(update);
      } else {
        setDisplayValue(num);
      }
    };

    requestAnimationFrame(update);
  }, [value]);

  return (
    <span>
      {prefix}
      {displayValue.toFixed(decimals)}
      {suffix}
    </span>
  );
};

export const GoalOverviewCards = ({ stats, loading }) => {
  const { t } = useTranslation();

  if (loading && !stats) {
    return (
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        {[1, 2, 3, 4].map((i) => (
          <div key={i} className="h-28 bg-white rounded-2xl border border-slate-200/80 p-5 animate-pulse shadow-sm" />
        ))}
      </div>
    );
  }

  const activeGoals = stats?.activeGoals || 0;
  const completedGoals = stats?.completedGoals || 0;
  const goalsAtRisk = stats?.goalsAtRisk || 0;
  const avgReduction = Number(stats?.averageReductionPercentage || 0);
  const isNetReduction = stats?.isNetReduction ?? (avgReduction >= 0);

  return (
    <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
      {/* Active Goals */}
      <div className="bg-white rounded-2xl border border-slate-200/80 p-5 shadow-sm hover:shadow-card transition-all">
        <div className="flex items-center justify-between">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
              {t('goals.activeGoals', { defaultValue: 'Active Goals' })}
            </p>
            <h3 className="text-3xl font-bold text-slate-900 mt-2 tracking-tight">
              <AnimatedCounter value={activeGoals} />
            </h3>
            <p className="text-xs text-slate-500 mt-1">
              {t('goals.currentlyTracking', { defaultValue: 'Currently in progress' })}
            </p>
          </div>
          <div className="p-3 rounded-xl bg-emerald-50 text-emerald-700 border border-emerald-100">
            <Target className="w-5 h-5" />
          </div>
        </div>
      </div>

      {/* Goals Achieved */}
      <div className="bg-white rounded-2xl border border-slate-200/80 p-5 shadow-sm hover:shadow-card transition-all">
        <div className="flex items-center justify-between">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
              {t('goals.goalsAchieved', { defaultValue: 'Goals Achieved' })}
            </p>
            <h3 className="text-3xl font-bold text-slate-900 mt-2 tracking-tight">
              <AnimatedCounter value={completedGoals} />
            </h3>
            <p className="text-xs text-slate-500 mt-1">
              {t('goals.targetsCompleted', { defaultValue: 'Successfully reached' })}
            </p>
          </div>
          <div className="p-3 rounded-xl bg-emerald-50 text-emerald-700 border border-emerald-100">
            <CheckCircle2 className="w-5 h-5" />
          </div>
        </div>
      </div>

      {/* Average Reduction */}
      <div className="bg-white rounded-2xl border border-slate-200/80 p-5 shadow-sm hover:shadow-card transition-all">
        <div className="flex items-center justify-between">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
              {isNetReduction
                ? t('goals.averageReduction', { defaultValue: 'Average Reduction' })
                : t('goals.emissionIncrease', { defaultValue: 'Emission Increase' })}
            </p>
            <div className="flex items-baseline gap-1 mt-2">
              <h3
                className={`text-3xl font-bold tracking-tight ${
                  isNetReduction ? 'text-emerald-700' : 'text-amber-700'
                }`}
              >
                <AnimatedCounter
                  value={Math.abs(avgReduction)}
                  decimals={1}
                  prefix={isNetReduction ? '+' : '+'}
                  suffix="%"
                />
              </h3>
            </div>
            <p className="text-xs text-slate-500 mt-1">
              {isNetReduction
                ? t('goals.vsBaseline', { defaultValue: 'Lower than baseline pace' })
                : t('goals.aboveBaselinePace', { defaultValue: 'Running above baseline' })}
            </p>
          </div>
          <div
            className={`p-3 rounded-xl border ${
              isNetReduction
                ? 'bg-emerald-50 text-emerald-700 border-emerald-100'
                : 'bg-amber-50 text-amber-700 border-amber-100'
            }`}
          >
            {isNetReduction ? (
              <TrendingDown className="w-5 h-5" />
            ) : (
              <TrendingUp className="w-5 h-5" />
            )}
          </div>
        </div>
      </div>

      {/* Goals At Risk */}
      <div className="bg-white rounded-2xl border border-slate-200/80 p-5 shadow-sm hover:shadow-card transition-all">
        <div className="flex items-center justify-between">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
              {t('goals.goalsAtRisk', { defaultValue: 'Goals At Risk' })}
            </p>
            <h3 className="text-3xl font-bold text-slate-900 mt-2 tracking-tight">
              <AnimatedCounter value={goalsAtRisk} />
            </h3>
            <p className="text-xs text-slate-500 mt-1">
              {goalsAtRisk > 0
                ? t('goals.needsAttention', { defaultValue: 'Action recommended' })
                : t('goals.allOnTrack', { defaultValue: 'All on healthy track' })}
            </p>
          </div>
          <div
            className={`p-3 rounded-xl border ${
              goalsAtRisk > 0
                ? 'bg-amber-50 text-amber-700 border-amber-100'
                : 'bg-emerald-50 text-emerald-700 border-emerald-100'
            }`}
          >
            {goalsAtRisk > 0 ? (
              <AlertTriangle className="w-5 h-5" />
            ) : (
              <CheckCircle2 className="w-5 h-5" />
            )}
          </div>
        </div>
      </div>
    </div>
  );
};

export default GoalOverviewCards;
