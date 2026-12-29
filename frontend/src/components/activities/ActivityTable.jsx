import React from 'react';
import { useTranslation } from 'react-i18next';
import {
  Car,
  Zap,
  Utensils,
  Trash2,
  ShoppingBag,
  Edit2,
  Trash,
  Calendar,
  Sparkles,
  ArrowUpRight,
  ArrowDownRight,
} from 'lucide-react';
import { formatDate } from '../../utils/emissionCalculator';
import { translateCategory, translateUnit } from '../../utils/dynamicTranslation';

const iconMap = {
  TRANSPORTATION: Car,
  ENERGY: Zap,
  FOOD: Utensils,
  WASTE: Trash2,
  SHOPPING: ShoppingBag,
};

// Strict green, amber and neutral styling (No blue, purple or pink)
const categoryStyleMap = {
  TRANSPORTATION: {
    bg: 'bg-emerald-50 text-emerald-800 border-emerald-200/80',
    iconBg: 'bg-emerald-100/80 text-emerald-700',
  },
  ENERGY: {
    bg: 'bg-teal-50 text-teal-800 border-teal-200/80',
    iconBg: 'bg-teal-100/80 text-teal-700',
  },
  FOOD: {
    bg: 'bg-amber-50 text-amber-800 border-amber-200/80',
    iconBg: 'bg-amber-100/80 text-amber-700',
  },
  WASTE: {
    bg: 'bg-slate-100 text-slate-800 border-slate-200/80',
    iconBg: 'bg-slate-200/80 text-slate-700',
  },
  SHOPPING: {
    bg: 'bg-stone-100 text-stone-800 border-stone-200/80',
    iconBg: 'bg-stone-200/80 text-stone-700',
  },
};

const ActivityTable = ({
  activities,
  onEdit,
  onDelete,
  activeDateLabel,
  isDateFiltered = false,
}) => {
  const { t } = useTranslation();
  const displayDateLabel = activeDateLabel || t('activityTracking.allDates');

  if (!activities || activities.length === 0) {
    return (
      <div className="text-center py-14 px-4 rounded-2xl bg-white border border-slate-200/90 shadow-sm animate-fade-in">
        <div className="w-12 h-12 rounded-2xl bg-emerald-50 text-emerald-700 mx-auto flex items-center justify-center mb-3 shadow-inner">
          <Calendar className="w-6 h-6" />
        </div>
        <h3 className="text-sm font-bold text-slate-800">
          {isDateFiltered
            ? `${t('activityTracking.noActivitiesFound')} (${displayDateLabel})`
            : t('activityTracking.noActivitiesFound')}
        </h3>
        <p className="text-xs text-slate-400 max-w-sm mx-auto mt-1">
          {t('activityTracking.noActivitiesDesc')}
        </p>
      </div>
    );
  }

  return (
    <div className="bg-white rounded-2xl border border-slate-200/90 shadow-sm overflow-hidden flex flex-col animate-fade-in">
      {/* Table Information & Sticky Scroll Status Bar */}
      <div className="px-6 py-3.5 bg-gradient-to-r from-slate-50/90 via-white to-emerald-50/20 border-b border-slate-200/80 flex items-center justify-between text-xs text-slate-500 font-medium">
        <div className="flex items-center gap-2 flex-wrap">
          <span className="font-bold text-slate-800 text-sm">
            {activities.length}
          </span>
          <span className="text-slate-500 font-normal">
            {t('activityTracking.activityLoggedCount', {
              count: activities.length,
              defaultValue: activities.length === 1 ? 'activity logged' : 'activities logged',
            })}
          </span>
          <span className="text-slate-300">•</span>
          <span className="inline-flex items-center gap-1 text-emerald-800 bg-emerald-50 px-2.5 py-0.5 rounded-full border border-emerald-200/70 font-semibold text-[11px]">
            <Calendar className="w-3 h-3 text-emerald-600" />
            {displayDateLabel}
          </span>
        </div>

        <div className="hidden sm:flex items-center gap-1.5 text-[11px] text-slate-400">
          <span className="w-1.5 h-1.5 rounded-full bg-emerald-500 animate-pulse" />
          <span>{t('activityTracking.scrollHint', { defaultValue: 'Sticky header • Scrollable list' })}</span>
        </div>
      </div>

      {/* Fixed Table Container with Internal Vertical Scroll & Sticky Header */}
      <div className="hidden md:block overflow-x-auto overflow-y-auto max-h-[460px] scrollbar-thin scrollbar-thumb-emerald-200/80 hover:scrollbar-thumb-emerald-300 scrollbar-track-slate-50">
        <table className="w-full text-left border-collapse min-w-[720px]">
          <thead className="sticky top-0 z-10 bg-slate-100/95 backdrop-blur-md shadow-[0_1px_3px_rgba(0,0,0,0.04)] border-b border-slate-200/90">
            <tr>
              <th className="py-3 px-6 text-[11px] font-bold text-slate-600 uppercase tracking-wider w-[15%]">
                {t('activityTracking.colDate')}
              </th>
              <th className="py-3 px-6 text-[11px] font-bold text-slate-600 uppercase tracking-wider w-[33%]">
                {t('activityTracking.colActivity')}
              </th>
              <th className="py-3 px-6 text-[11px] font-bold text-slate-600 uppercase tracking-wider w-[18%]">
                {t('activityTracking.colCategory')}
              </th>
              <th className="py-3 px-6 text-[11px] font-bold text-slate-600 uppercase tracking-wider text-right w-[12%]">
                {t('activityTracking.colQuantity')}
              </th>
              <th className="py-3 px-6 text-[11px] font-bold text-slate-600 uppercase tracking-wider text-right w-[14%]">
                {t('activityTracking.colEmissions')}
              </th>
              <th className="py-3 px-6 text-[11px] font-bold text-slate-600 uppercase tracking-wider text-center w-[8%]">
                {t('activityTracking.colActions')}
              </th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100 font-medium bg-white">
            {activities.map((activity) => {
              const catStyle = categoryStyleMap[activity.category] || categoryStyleMap.TRANSPORTATION;
              const Icon = iconMap[activity.category] || Sparkles;
              const emission = Number(activity.emission) || 0;
              const isNegative = emission < 0;

              // Strict color styling: Green/Emerald for savings/low, Amber for high, Slate for neutral (NO blue/purple/pink)
              const emissionPillStyle = isNegative
                ? 'bg-emerald-100 text-emerald-950 border-emerald-300 font-bold'
                : emission > 10
                ? 'bg-amber-100 text-amber-950 border-amber-300 font-bold'
                : emission > 3
                ? 'bg-emerald-50 text-emerald-900 border-emerald-200/90 font-semibold'
                : 'bg-slate-100 text-slate-800 border-slate-200/90 font-medium';

              return (
                <tr
                  key={activity.id}
                  className="hover:bg-emerald-50/30 transition-colors duration-150 group"
                >
                  {/* Date Column */}
                  <td className="py-3.5 px-6 text-slate-600 text-xs whitespace-nowrap">
                    <div className="flex items-center gap-1.5">
                      <Calendar className="w-3.5 h-3.5 text-slate-400 group-hover:text-emerald-600 transition-colors" />
                      <span className="font-medium text-slate-700">{formatDate(activity.date)}</span>
                    </div>
                  </td>

                  {/* Activity Name & Notes */}
                  <td className="py-3.5 px-6">
                    <div className="min-w-0">
                      <span className="font-semibold text-slate-900 block truncate group-hover:text-emerald-900 transition-colors">
                        {activity.name}
                      </span>
                      {activity.notes && (
                        <span className="text-[11px] text-slate-400 block truncate max-w-xs mt-0.5">
                          {activity.notes}
                        </span>
                      )}
                    </div>
                  </td>

                  {/* Category Column */}
                  <td className="py-3.5 px-6 whitespace-nowrap">
                    <span
                      className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-semibold border ${catStyle.bg}`}
                    >
                      <span className={`p-0.5 rounded-full ${catStyle.iconBg}`}>
                        <Icon className="w-3 h-3" />
                      </span>
                      {translateCategory(activity.category)}
                    </span>
                  </td>

                  {/* Quantity Column */}
                  <td className="py-3.5 px-6 text-right whitespace-nowrap">
                    <span className="font-bold text-slate-800">{activity.quantity}</span>{' '}
                    <span className="text-xs text-slate-400 font-normal">
                      {translateUnit(activity.unit)}
                    </span>
                  </td>

                  {/* Emissions Column */}
                  <td className="py-3.5 px-6 text-right whitespace-nowrap">
                    <span
                      className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-lg text-xs border shadow-2xs ${emissionPillStyle}`}
                    >
                      {isNegative ? (
                        <ArrowDownRight className="w-3 h-3 text-emerald-700" />
                      ) : (
                        <ArrowUpRight className="w-3 h-3 text-amber-700" />
                      )}
                      <span>
                        {isNegative ? emission : `+${emission.toFixed(2)}`}
                      </span>
                      <span className="text-[10px] opacity-75 font-normal">{t('units.kg')}</span>
                    </span>
                  </td>

                  {/* Actions Column */}
                  <td className="py-3.5 px-6 text-center whitespace-nowrap">
                    <div className="flex items-center justify-center gap-1">
                      <button
                        onClick={() => onEdit(activity)}
                        title={t('common.edit')}
                        className="p-1.5 rounded-lg text-slate-400 hover:text-emerald-700 hover:bg-emerald-50 transition-colors"
                        aria-label={t('common.edit')}
                      >
                        <Edit2 className="w-4 h-4" />
                      </button>
                      <button
                        onClick={() => onDelete(activity.id)}
                        title={t('common.delete')}
                        className="p-1.5 rounded-lg text-slate-400 hover:text-red-600 hover:bg-red-50 transition-colors"
                        aria-label={t('common.delete')}
                      >
                        <Trash className="w-4 h-4" />
                      </button>
                    </div>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>

      {/* Mobile Card List View (Also internally scrollable with fixed max-height) */}
      <div className="md:hidden overflow-y-auto max-h-[460px] divide-y divide-slate-100">
        {activities.map((activity) => {
          const catStyle = categoryStyleMap[activity.category] || categoryStyleMap.TRANSPORTATION;
          const Icon = iconMap[activity.category] || Sparkles;
          const emission = Number(activity.emission) || 0;
          const isNegative = emission < 0;

          const emissionPillStyle = isNegative
            ? 'bg-emerald-100 text-emerald-950 border-emerald-300 font-bold'
            : emission > 10
            ? 'bg-amber-100 text-amber-950 border-amber-300 font-bold'
            : 'bg-emerald-50 text-emerald-900 border-emerald-200/90 font-semibold';

          return (
            <div key={activity.id} className="p-4 space-y-2.5 hover:bg-slate-50/50 transition-colors">
              <div className="flex items-start justify-between gap-2">
                <div className="min-w-0">
                  <span className="font-semibold text-slate-900 text-sm block truncate">
                    {activity.name}
                  </span>
                  <div className="flex items-center gap-2 mt-1 flex-wrap">
                    <span
                      className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[10px] font-semibold border ${catStyle.bg}`}
                    >
                      <Icon className="w-3 h-3" />
                      {translateCategory(activity.category)}
                    </span>
                    <span className="text-[11px] text-slate-400 flex items-center gap-1">
                      <Calendar className="w-3 h-3" />
                      {formatDate(activity.date)}
                    </span>
                  </div>
                </div>

                <span
                  className={`px-2.5 py-1 rounded-lg text-xs border shadow-2xs whitespace-nowrap ${emissionPillStyle}`}
                >
                  {isNegative ? emission : `+${emission.toFixed(2)}`} {t('units.kg')}
                </span>
              </div>

              {activity.notes && (
                <p className="text-xs text-slate-500 bg-slate-50 p-2 rounded-lg border border-slate-100">
                  {activity.notes}
                </p>
              )}

              <div className="flex items-center justify-between pt-1 text-xs text-slate-500">
                <span>
                  {t('activityTracking.qtyLabel', { defaultValue: 'Qty:' })}{' '}
                  <strong className="text-slate-800">{activity.quantity}</strong> {translateUnit(activity.unit)}
                </span>
                <div className="flex items-center gap-2">
                  <button
                    onClick={() => onEdit(activity)}
                    className="p-1.5 rounded-lg text-slate-500 hover:text-emerald-700 hover:bg-emerald-50 transition-colors"
                  >
                    <Edit2 className="w-4 h-4" />
                  </button>
                  <button
                    onClick={() => onDelete(activity.id)}
                    className="p-1.5 rounded-lg text-slate-500 hover:text-red-600 hover:bg-red-50 transition-colors"
                  >
                    <Trash className="w-4 h-4" />
                  </button>
                </div>
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
};

export default ActivityTable;
