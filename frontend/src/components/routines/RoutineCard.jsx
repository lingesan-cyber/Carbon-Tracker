import React from 'react';
import { useTranslation } from 'react-i18next';
import {
  Car,
  Zap,
  Utensils,
  Trash2,
  ShoppingBag,
  Calendar,
  Clock,
  Pause,
  Play,
  Edit2,
  SkipForward,
  CheckCircle2,
  AlertCircle,
  Sparkles,
} from 'lucide-react';
import { CATEGORIES } from '../../utils/constants';
import { translateCategory, translateActivityType, translateUnit } from '../../utils/dynamicTranslation';

const iconMap = {
  TRANSPORTATION: Car,
  ENERGY: Zap,
  FOOD: Utensils,
  WASTE: Trash2,
  SHOPPING: ShoppingBag,
};

const WEEKDAY_ORDER = [
  { key: 'MONDAY', short: 'M' },
  { key: 'TUESDAY', short: 'T' },
  { key: 'WEDNESDAY', short: 'W' },
  { key: 'THURSDAY', short: 'T' },
  { key: 'FRIDAY', short: 'F' },
  { key: 'SATURDAY', short: 'S' },
  { key: 'SUNDAY', short: 'S' },
];

const statusBadge = (status, t) => {
  switch (status) {
    case 'ACTIVE':
      return {
        label: t('routines.status.active', { defaultValue: 'Active' }),
        className: 'bg-emerald-50 text-emerald-800 border-emerald-200',
        dot: 'bg-emerald-500',
      };
    case 'PAUSED':
      return {
        label: t('routines.status.paused', { defaultValue: 'Paused' }),
        className: 'bg-amber-50 text-amber-800 border-amber-200',
        dot: 'bg-amber-500',
      };
    default:
      return {
        label: t('routines.status.completed', { defaultValue: 'Completed' }),
        className: 'bg-slate-100 text-slate-600 border-slate-200',
        dot: 'bg-slate-400',
      };
  }
};

const RoutineCard = ({
  routine,
  onEdit,
  onTogglePause,
  onDelete,
  onSkipToday,
  busyId,
}) => {
  const { t } = useTranslation();
  const cat = CATEGORIES[routine.category] || CATEGORIES.TRANSPORTATION;
  const Icon = iconMap[routine.category] || Sparkles;
  const badge = statusBadge(routine.status, t);
  const isBusy = busyId === routine.id;
  const isPaused = routine.status === 'PAUSED';
  const isCompleted = routine.status === 'COMPLETED';
  const activeDays = new Set(routine.daysOfWeek || []);
  const canSkipToday =
    routine.status === 'ACTIVE' &&
    routine.scheduledToday &&
    routine.todayStatus !== 'LOGGED' &&
    routine.todayStatus !== 'SKIPPED';

  return (
    <div className="bg-white rounded-2xl border border-slate-200/90 p-5 shadow-sm hover:shadow-card transition-all flex flex-col h-full min-w-0">
      {/* Top Row: Category + Status */}
      <div className="flex items-start justify-between gap-2 mb-3">
        <div className="flex items-center gap-2.5 min-w-0">
          <div className={`p-2 rounded-xl border flex-shrink-0 ${cat.bgColor}`}>
            <Icon className="w-4 h-4" />
          </div>
          <div className="min-w-0">
            <h3 className="font-bold text-slate-900 text-sm sm:text-base truncate">
              {routine.routineName}
            </h3>
            <p className="text-[11px] font-medium text-slate-500 truncate">
              {translateCategory(routine.category)} · {translateActivityType(routine.activityType)}
            </p>
          </div>
        </div>

        <span className={`inline-flex items-center gap-1.5 text-[11px] font-bold px-2.5 py-0.5 rounded-full border flex-shrink-0 whitespace-nowrap ${badge.className}`}>
          <span className={`w-1.5 h-1.5 rounded-full ${badge.dot}`} />
          {badge.label}
        </span>
      </div>

      {/* Quantity + Today Status */}
      <div className="flex flex-wrap items-center justify-between gap-2 py-2.5 px-3 rounded-xl bg-slate-50 border border-slate-100 mb-3">
        <div className="text-sm font-extrabold text-slate-900">
          {Number(routine.quantity).toString()}{' '}
          <span className="text-xs font-semibold text-slate-500">{translateUnit(routine.unit)}</span>
        </div>

        <div className="flex items-center gap-1.5">
          {!routine.autoLogEnabled && (
            <span className="text-[10px] font-bold uppercase tracking-wider px-2 py-0.5 rounded-full bg-slate-200 text-slate-700">
              {t('routines.autoLogOff', { defaultValue: 'Auto-log Off' })}
            </span>
          )}
          {routine.todayStatus === 'LOGGED' && (
            <span className="inline-flex items-center gap-1 text-[10px] font-bold px-2 py-0.5 rounded-full bg-emerald-100 text-emerald-800 border border-emerald-200">
              <CheckCircle2 className="w-3 h-3" />
              {t('routines.historyStatus.logged', { defaultValue: 'Logged' })}
            </span>
          )}
          {routine.todayStatus === 'SKIPPED' && (
            <span className="inline-flex items-center gap-1 text-[10px] font-bold px-2 py-0.5 rounded-full bg-amber-100 text-amber-800 border border-amber-200">
              <SkipForward className="w-3 h-3" />
              {t('routines.historyStatus.skipped', { defaultValue: 'Skipped' })}
            </span>
          )}
          {routine.todayStatus === 'FAILED' && (
            <span className="inline-flex items-center gap-1 text-[10px] font-bold px-2 py-0.5 rounded-full bg-rose-100 text-rose-800 border border-rose-200">
              <AlertCircle className="w-3 h-3" />
              {t('routines.historyStatus.failed', { defaultValue: 'Failed' })}
            </span>
          )}
        </div>
      </div>

      {/* Selected Weekdays */}
      <div className="grid grid-cols-7 gap-1 mb-3">
        {WEEKDAY_ORDER.map((d) => {
          const isOn = activeDays.has(d.key);
          const dayKey = d.key.toLowerCase();
          return (
            <div
              key={d.key}
              title={t(`routines.weekdays.${dayKey}`, { defaultValue: d.key })}
              className={`h-7 rounded-lg flex items-center justify-center text-[11px] font-bold border ${
                isOn
                  ? 'bg-emerald-600 text-white border-emerald-600'
                  : 'bg-slate-50 text-slate-300 border-slate-100'
              }`}
            >
              {t(`routines.weekdaysShort.${dayKey}`, { defaultValue: d.short })}
            </div>
          );
        })}
      </div>

      {/* Dates & Next Scheduled */}
      <div className="space-y-1.5 text-xs text-slate-600 flex-1">
        <div className="flex items-center justify-between gap-2">
          <span className="inline-flex items-center gap-1.5 text-slate-500">
            <Calendar className="w-3.5 h-3.5 text-emerald-600" />
            {t('routines.dateRange', { defaultValue: 'Schedule' })}
          </span>
          <span className="font-semibold text-slate-800 truncate">
            {routine.startDate} → {routine.endDate || t('routines.ongoing', { defaultValue: 'Ongoing' })}
          </span>
        </div>

        <div className="flex items-center justify-between gap-2">
          <span className="inline-flex items-center gap-1.5 text-slate-500">
            <Clock className="w-3.5 h-3.5 text-emerald-600" />
            {t('routines.nextScheduled', { defaultValue: 'Next run' })}
          </span>
          <span className="font-semibold text-emerald-700 truncate">
            {routine.nextScheduledDate
              ? `${routine.nextScheduledDate}${routine.loggingTime ? ` · ${String(routine.loggingTime).slice(0, 5)}` : ''}`
              : '—'}
          </span>
        </div>
      </div>

      {/* Action Footer */}
      <div className="mt-4 pt-3 border-t border-slate-100 flex items-center justify-between gap-2">
        {canSkipToday ? (
          <button
            type="button"
            disabled={isBusy}
            onClick={() => onSkipToday(routine)}
            className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg bg-amber-50 hover:bg-amber-100 text-amber-800 border border-amber-200 text-xs font-semibold transition-colors disabled:opacity-50"
          >
            <SkipForward className="w-3.5 h-3.5" />
            <span>{t('routines.skipToday', { defaultValue: 'Skip Today' })}</span>
          </button>
        ) : (
          <span className="text-[11px] font-medium text-slate-400">
            {routine.repeatFrequency === 'DAILY'
              ? t('routines.frequency.daily', { defaultValue: 'Daily' })
              : t('routines.frequency.weekly', { defaultValue: 'Weekly' })}
          </span>
        )}

        <div className="flex items-center gap-1">
          {!isCompleted && (
            <button
              type="button"
              disabled={isBusy}
              onClick={() => onTogglePause(routine)}
              title={isPaused ? t('routines.resume', { defaultValue: 'Resume' }) : t('routines.pause', { defaultValue: 'Pause' })}
              className="p-1.5 rounded-lg text-slate-400 hover:text-emerald-700 hover:bg-emerald-50 transition-colors disabled:opacity-50"
            >
              {isPaused ? <Play className="w-4 h-4 text-emerald-600" /> : <Pause className="w-4 h-4" />}
            </button>
          )}
          <button
            type="button"
            disabled={isBusy}
            onClick={() => onEdit(routine)}
            title={t('common.edit', { defaultValue: 'Edit' })}
            className="p-1.5 rounded-lg text-slate-400 hover:text-slate-700 hover:bg-slate-100 transition-colors disabled:opacity-50"
          >
            <Edit2 className="w-4 h-4" />
          </button>
          <button
            type="button"
            disabled={isBusy}
            onClick={() => onDelete(routine)}
            title={t('common.delete', { defaultValue: 'Delete' })}
            className="p-1.5 rounded-lg text-slate-400 hover:text-rose-600 hover:bg-rose-50 transition-colors disabled:opacity-50"
          >
            <Trash2 className="w-4 h-4" />
          </button>
        </div>
      </div>
    </div>
  );
};

export default RoutineCard;
