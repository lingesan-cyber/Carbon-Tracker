import React from 'react';
import { useTranslation } from 'react-i18next';
import { ArrowDownRight, ArrowUpRight, Minus } from 'lucide-react';

const StatCard = ({
  title,
  value,
  unit,
  change,
  changeType = 'decrease', // 'decrease' is good (green), 'increase' is warning (red)
  changeText,
  icon: Icon,
  iconColor = 'emerald',
  highlight = false,
}) => {
  const { t } = useTranslation();
  const resolvedUnit = unit !== undefined ? unit : t('common.kgCO2e');
  const resolvedChangeText = changeText !== undefined ? changeText : t('common.vsLastPeriod');
  const isGood = changeType === 'decrease';
  const isNeutral = changeType === 'neutral';

  const colorMap = {
    emerald: 'bg-emerald-50 text-emerald-700 border-emerald-100',
    forest: 'bg-emerald-900 text-emerald-200 border-emerald-800',
    sky: 'bg-sky-50 text-sky-700 border-sky-100',
    amber: 'bg-amber-50 text-amber-700 border-amber-100',
    purple: 'bg-purple-50 text-purple-700 border-purple-100',
  };

  return (
    <div
      className={`relative flex h-full min-h-[144px] min-w-0 flex-col overflow-hidden rounded-2xl border p-5 transition-all duration-300 hover:shadow-card hover:-translate-y-0.5 ${
        highlight
          ? 'bg-gradient-to-br from-emerald-950 via-emerald-900 to-forest-900 border-emerald-800 text-white shadow-card'
          : 'bg-white border-slate-200/80 text-slate-900 shadow-sm'
      }`}
    >
      <div className="flex min-h-0 flex-1 items-start justify-between gap-3">
        <div className="min-w-0">
          <p
            className={`overflow-visible text-xs font-semibold uppercase leading-5 tracking-wider ${
              highlight ? 'text-emerald-300/80' : 'text-slate-500'
            }`}
          >
            {title}
          </p>
          <div className="mt-2 flex min-w-0 items-baseline gap-1.5">
            <span
              className={`text-3xl font-bold leading-none tracking-tight ${
                highlight ? 'text-white' : 'text-slate-900'
              }`}
            >
              {value}
            </span>
            {resolvedUnit && (
              <span
                className={`whitespace-nowrap text-xs font-medium ${
                  highlight ? 'text-emerald-200/70' : 'text-slate-500'
                }`}
              >
                {resolvedUnit}
              </span>
            )}
          </div>
        </div>

        {Icon && (
          <div
            className={`flex-shrink-0 rounded-xl border p-3 ${
              highlight
                ? 'bg-emerald-800/60 border-emerald-700/60 text-emerald-300'
                : colorMap[iconColor] || colorMap.emerald
            }`}
          >
            <Icon className="w-5 h-5" />
          </div>
        )}
      </div>

      {change !== undefined && (
        <div className="mt-4 flex min-h-[31px] items-center gap-2 border-t border-slate-100 pt-3.5 text-xs dark:border-emerald-800/40">
          <div
            className={`flex items-center gap-0.5 font-semibold px-1.5 py-0.5 rounded-md ${
              isNeutral
                ? 'bg-slate-100 text-slate-600'
                : isGood
                ? highlight
                  ? 'bg-emerald-800 text-emerald-200'
                  : 'bg-emerald-50 text-emerald-700'
                : highlight
                ? 'bg-rose-950/80 text-rose-300'
                : 'bg-rose-50 text-rose-700'
            }`}
          >
            {isNeutral ? (
              <Minus className="w-3.5 h-3.5" />
            ) : isGood ? (
              <ArrowDownRight className="w-3.5 h-3.5" />
            ) : (
              <ArrowUpRight className="w-3.5 h-3.5" />
            )}
            <span>{change}</span>
          </div>
          <span className={highlight ? 'text-emerald-200/60' : 'text-slate-400'}>
            {resolvedChangeText}
          </span>
        </div>
      )}
    </div>
  );
};

export default StatCard;
