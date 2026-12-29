import React, { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Calendar as CalendarIcon,
  ChevronLeft,
  ChevronRight,
  Flame,
  Award,
  TrendingUp,
  CheckCircle2,
  Clock,
} from 'lucide-react';
import { translateCategory } from '../../utils/dynamicTranslation';

const StreakCalendar = ({ streakCalendar, onMonthChange, isLoadingMonth }) => {
  const { t, i18n } = useTranslation();
  const [selectedDate, setSelectedDate] = useState(null);

  const effectiveCalendar = streakCalendar || {
    year: new Date().getFullYear(),
    month: new Date().getMonth() + 1,
    currentStreak: 0,
    longestStreak: 0,
    activeDaysThisMonth: 0,
    daysInMonth: 30,
    consistencyPercentage: 0,
    activeDates: [],
    dateSummaries: {},
  };

  const {
    year = new Date().getFullYear(),
    month = new Date().getMonth() + 1,
    currentStreak = 0,
    longestStreak = 0,
    activeDaysThisMonth = 0,
    daysInMonth = 30,
    consistencyPercentage = 0,
    activeDates = [],
    dateSummaries = {},
  } = effectiveCalendar;

  const activeDatesSet = new Set(activeDates);

  // First day of month (0 = Sun, 1 = Mon...)
  const firstDayOfMonth = new Date(year, month - 1, 1).getDay();

  const handlePrevMonth = () => {
    if (isLoadingMonth) return;
    let prevYear = year;
    let prevMonth = month - 1;
    if (prevMonth < 1) {
      prevMonth = 12;
      prevYear--;
    }
    setSelectedDate(null);
    onMonthChange && onMonthChange(prevYear, prevMonth);
  };

  const handleNextMonth = () => {
    if (isLoadingMonth) return;
    let nextYear = year;
    let nextMonth = month + 1;
    if (nextMonth > 12) {
      nextMonth = 1;
      nextYear++;
    }
    setSelectedDate(null);
    onMonthChange && onMonthChange(nextYear, nextMonth);
  };

  const currentLang = i18n.language || 'en';
  let monthLabel = '';
  try {
    monthLabel = new Intl.DateTimeFormat(currentLang, { month: 'long', year: 'numeric' }).format(
      new Date(year, month - 1, 1)
    );
  } catch (e) {
    const monthNames = [
      'January', 'February', 'March', 'April', 'May', 'June',
      'July', 'August', 'September', 'October', 'November', 'December'
    ];
    monthLabel = `${monthNames[month - 1]} ${year}`;
  }

  const daysOfWeek = React.useMemo(() => {
    try {
      const formatter = new Intl.DateTimeFormat(currentLang, { weekday: 'short' });
      // 2021-08-01 was Sunday
      return Array.from({ length: 7 }).map((_, i) => formatter.format(new Date(2021, 7, 1 + i)));
    } catch (e) {
      return ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
    }
  }, [currentLang]);

  const selectedSummary = selectedDate ? dateSummaries[selectedDate] : null;

  return (
    <div className="bg-white rounded-3xl border border-slate-200/90 p-5 sm:p-6 shadow-sm space-y-6">
      {/* Calendar Header */}
      <div className="flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4">
        <div>
          <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-emerald-50 border border-emerald-200 text-emerald-800 text-xs font-bold mb-1.5">
            <CalendarIcon className="w-3.5 h-3.5 text-emerald-600" />
            <span>{t('badges.streakCalendarTitle', { defaultValue: 'Sustainability Streak Calendar' })}</span>
          </div>
          <h3 className="text-xl font-bold text-slate-900 tracking-tight">
            {t('badges.activityConsistency', { defaultValue: 'Habit Consistency & Daily Rhythm' })}
          </h3>
          <p className="text-xs text-slate-500">
            {t('badges.calendarSubtitle', { defaultValue: 'Track verified days where you logged carbon-reducing or mindful activities' })}
          </p>
        </div>

        {/* Month Navigation */}
        <div className="flex items-center gap-2 bg-slate-50 p-1.5 rounded-2xl border border-slate-200 self-end sm:self-center">
          <button
            onClick={handlePrevMonth}
            disabled={isLoadingMonth}
            className="p-1.5 rounded-xl hover:bg-white text-slate-600 hover:text-slate-900 transition-colors disabled:opacity-50"
            title={t('badges.calendar.prevMonth', { defaultValue: 'Previous Month' })}
          >
            <ChevronLeft className="w-4 h-4" />
          </button>
          <span className="text-xs font-bold text-slate-800 px-2 min-w-[110px] text-center">
            {monthLabel}
          </span>
          <button
            onClick={handleNextMonth}
            disabled={isLoadingMonth}
            className="p-1.5 rounded-xl hover:bg-white text-slate-600 hover:text-slate-900 transition-colors disabled:opacity-50"
            title={t('badges.calendar.nextMonth', { defaultValue: 'Next Month' })}
          >
            <ChevronRight className="w-4 h-4" />
          </button>
        </div>
      </div>

      {/* Streak Stat Badges */}
      <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
        <div className="bg-gradient-to-br from-amber-50 to-orange-50/50 p-3.5 rounded-2xl border border-amber-200/80 flex items-center gap-3">
          <div className="w-10 h-10 rounded-xl bg-gradient-to-tr from-amber-500 to-orange-500 text-white flex items-center justify-center flex-shrink-0 shadow-sm">
            <Flame className="w-5 h-5" />
          </div>
          <div>
            <span className="text-[10px] font-bold uppercase tracking-wider text-amber-800">
              {t('badges.currentStreak', { defaultValue: 'Current Streak' })}
            </span>
            <p className="text-lg font-black text-slate-900">
              {currentStreak} <span className="text-xs font-semibold text-amber-700">{t('badges.days', { defaultValue: 'Days' })}</span>
            </p>
          </div>
        </div>

        <div className="bg-gradient-to-br from-emerald-50 to-teal-50/50 p-3.5 rounded-2xl border border-emerald-200/80 flex items-center gap-3">
          <div className="w-10 h-10 rounded-xl bg-gradient-to-tr from-emerald-600 to-teal-600 text-white flex items-center justify-center flex-shrink-0 shadow-sm">
            <Award className="w-5 h-5" />
          </div>
          <div>
            <span className="text-[10px] font-bold uppercase tracking-wider text-emerald-800">
              {t('badges.longestStreak', { defaultValue: 'Longest Streak' })}
            </span>
            <p className="text-lg font-black text-slate-900">
              {longestStreak} <span className="text-xs font-semibold text-emerald-700">{t('badges.days', { defaultValue: 'Days' })}</span>
            </p>
          </div>
        </div>

        <div className="bg-gradient-to-br from-sky-50 to-blue-50/50 p-3.5 rounded-2xl border border-sky-200/80 flex items-center gap-3">
          <div className="w-10 h-10 rounded-xl bg-gradient-to-tr from-sky-500 to-blue-600 text-white flex items-center justify-center flex-shrink-0 shadow-sm">
            <TrendingUp className="w-5 h-5" />
          </div>
          <div>
            <span className="text-[10px] font-bold uppercase tracking-wider text-sky-800">
              {t('badges.monthlyConsistency', { defaultValue: 'Monthly Rhythm' })}
            </span>
            <p className="text-lg font-black text-slate-900">
              {consistencyPercentage.toFixed(0)}%{' '}
              <span className="text-xs font-normal text-slate-500">
                ({activeDaysThisMonth}/{daysInMonth} {t('badges.activeDays', { defaultValue: 'days' })})
              </span>
            </p>
          </div>
        </div>
      </div>

      {/* Calendar Grid */}
      <div className="border border-slate-200 rounded-2xl p-3 sm:p-4 bg-slate-50/50">
        {/* Day of Week Headers */}
        <div className="grid grid-cols-7 gap-1 sm:gap-2 mb-2 text-center">
          {daysOfWeek.map((day, idx) => (
            <div key={idx} className="text-[11px] font-bold uppercase tracking-wider text-slate-500 py-1">
              {day}
            </div>
          ))}
        </div>

        {/* Days cells */}
        <div className="grid grid-cols-7 gap-1 sm:gap-2">
          {/* Empty spacer cells before month start */}
          {Array.from({ length: firstDayOfMonth }).map((_, i) => (
            <div key={`empty-${i}`} className="h-10 sm:h-12 rounded-xl bg-transparent" />
          ))}

          {/* Actual days */}
          {Array.from({ length: daysInMonth }).map((_, i) => {
            const dayNum = i + 1;
            const dateStr = `${year}-${String(month).padStart(2, '0')}-${String(dayNum).padStart(2, '0')}`;
            const isActive = activeDatesSet.has(dateStr);
            const isSelected = selectedDate === dateStr;
            const summary = dateSummaries[dateStr];

            return (
              <button
                key={dateStr}
                type="button"
                onClick={() => setSelectedDate(isSelected ? null : dateStr)}
                className={`h-10 sm:h-12 rounded-xl text-xs font-bold transition-all duration-200 relative flex flex-col items-center justify-center p-1 ${
                  isSelected
                    ? 'ring-2 ring-emerald-600 shadow-md scale-105 z-10'
                    : 'hover:scale-102 hover:shadow-sm'
                } ${
                  isActive
                    ? 'bg-gradient-to-tr from-emerald-600 to-teal-500 text-white shadow-xs'
                    : 'bg-white text-slate-700 hover:bg-slate-100 border border-slate-200/60'
                }`}
              >
                <span>{dayNum}</span>

                {isActive && (
                  <span className="w-1.5 h-1.5 rounded-full bg-amber-300 mt-0.5 shadow-xs" />
                )}
              </button>
            );
          })}
        </div>
      </div>

      {/* Selected Date Tooltip / Detail Popover */}
      {selectedDate && (
        <div className="bg-emerald-50/90 border border-emerald-200 rounded-2xl p-4 flex flex-col sm:flex-row items-start sm:items-center justify-between gap-3 animate-fade-in">
          <div className="flex items-center gap-3">
            <div className={`w-10 h-10 rounded-xl flex items-center justify-center text-white ${
              selectedSummary ? 'bg-emerald-600' : 'bg-slate-400'
            }`}>
              {selectedSummary ? <CheckCircle2 className="w-5 h-5" /> : <Clock className="w-5 h-5" />}
            </div>
            <div>
              <p className="text-xs font-bold text-slate-900">
                {selectedDate}
              </p>
              {selectedSummary ? (
                <p className="text-xs text-emerald-900 mt-0.5">
                  <span className="font-bold">{selectedSummary.activityCount}</span> {t('badges.activitiesLogged', { defaultValue: 'activities logged' })}
                  {' · '}
                  <span className="font-bold">{selectedSummary.totalCo2eKg} {t('common.kgCO2e')}</span>
                  {selectedSummary.categories?.length > 0 && (
                    <span className="text-slate-600 font-medium">
                      {' · '}{selectedSummary.categories.map(translateCategory).join(', ')}
                    </span>
                  )}
                </p>
              ) : (
                <p className="text-xs text-slate-500 mt-0.5">
                  {t('badges.noActivityOnDate', { defaultValue: 'No activities logged on this date.' })}
                </p>
              )}
            </div>
          </div>

          <button
            onClick={() => setSelectedDate(null)}
            className="text-[11px] font-semibold text-emerald-700 hover:text-emerald-900 underline self-end sm:self-center"
          >
            {t('common.close', { defaultValue: 'Close' })}
          </button>
        </div>
      )}
    </div>
  );
};

export default StreakCalendar;
