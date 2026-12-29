import React from 'react';
import { useTranslation } from 'react-i18next';
import { Award, Sparkles, CheckCircle2, TrendingDown } from 'lucide-react';
import Button from '../common/Button';

export const GoalCelebrationModal = ({ goal, onClose }) => {
  const { t } = useTranslation();

  if (!goal) return null;

  const reductionPct = Number(goal.targetReductionPercentage || 20);
  const baselineKg = Number(goal.baselineKg || 0);
  const targetKg = Number(goal.targetKg || 0);
  const savedKg = Math.max(0, baselineKg - targetKg);

  return (
    <div className="fixed inset-0 z-50 overflow-y-auto bg-slate-900/60 backdrop-blur-sm flex items-center justify-center p-4 animate-fade-in">
      <div className="relative bg-white rounded-3xl max-w-md w-full p-6 sm:p-8 text-center shadow-2xl border border-emerald-200">
        <div className="w-20 h-20 mx-auto mb-4 rounded-3xl bg-gradient-to-br from-emerald-500 to-teal-600 text-white flex items-center justify-center shadow-lg transform hover:scale-105 transition-transform">
          <Award className="w-10 h-10 animate-bounce" />
        </div>

        <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-xs font-bold bg-emerald-100 text-emerald-800 border border-emerald-200 mb-2">
          <Sparkles className="w-3.5 h-3.5 text-emerald-600" />
          {t('goals.goalAchievedBadge', { defaultValue: 'Goal Successfully Achieved!' })}
        </span>

        <h3 className="text-xl font-bold text-slate-900 tracking-tight mt-1">
          {goal.title}
        </h3>

        <p className="text-sm text-slate-600 mt-2 leading-relaxed">
          {t('goals.celebrationMessage', {
            reduction: reductionPct,
            defaultValue: `Congratulations! You successfully reached your ${reductionPct}% carbon reduction target.`,
          })}
        </p>

        <div className="my-5 p-4 rounded-2xl bg-emerald-50 border border-emerald-100 text-center">
          <span className="text-xs font-semibold text-emerald-800 uppercase tracking-wider block">
            {t('goals.totalCarbonPrevented', { defaultValue: 'Estimated Carbon Prevented' })}
          </span>
          <span className="text-2xl font-extrabold text-emerald-950 mt-1 block">
            ~{savedKg.toFixed(1)} {t('common.kgCO2e')}
          </span>
          <span className="text-[11px] text-emerald-700 mt-0.5 block">
            {t('goals.reducedFromBaseline', {
              baseline: baselineKg.toFixed(1),
              defaultValue: `Reduced from ${baselineKg.toFixed(1)} kg baseline`,
            })}
          </span>
        </div>

        <Button variant="primary" onClick={onClose} className="w-full justify-center">
          {t('goals.continueJourney', { defaultValue: 'Continue My Sustainability Journey' })}
        </Button>
      </div>
    </div>
  );
};

export default GoalCelebrationModal;
