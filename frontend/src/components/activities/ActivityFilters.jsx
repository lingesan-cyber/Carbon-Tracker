import React, { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Search, ArrowUpDown, Calendar, X } from 'lucide-react';
import Button from '../common/Button';
import { CATEGORIES } from '../../utils/constants';
import { DATE_FILTER_PRESETS } from '../../utils/emissionCalculator';

const ActivityFilters = ({
  searchQuery,
  onSearchChange,
  selectedCategory,
  onCategoryChange,
  sortBy,
  onSortChange,
  dateFilter = 'ALL',
  onDateFilterChange,
  customRange = { startDate: '', endDate: '' },
  onApplyCustomRange,
  onClearDateFilter,
  activeDateLabel,
}) => {
  const { t } = useTranslation();
  const displayDateLabel = activeDateLabel || t('activityTracking.allDates');
  const [draftStart, setDraftStart] = useState(customRange?.startDate || '');
  const [draftEnd, setDraftEnd] = useState(customRange?.endDate || '');

  const handleApplyCustom = (e) => {
    e.preventDefault();
    if (onApplyCustomRange) {
      onApplyCustomRange({ startDate: draftStart, endDate: draftEnd });
    }
  };

  const handleClearCustom = () => {
    setDraftStart('');
    setDraftEnd('');
    if (onClearDateFilter) {
      onClearDateFilter();
    }
  };

  return (
    <div className="bg-white p-4 sm:p-5 rounded-2xl border border-slate-200/90 shadow-sm space-y-4">
      {/* 1. Search & Sort Row */}
      <div className="flex flex-col sm:flex-row items-stretch sm:items-center justify-between gap-3">
        {/* Search input */}
        <div className="relative flex-1">
          <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            placeholder={t('activityTracking.searchPlaceholder')}
            value={searchQuery}
            onChange={(e) => onSearchChange(e.target.value)}
            className="w-full pl-10 pr-4 py-2.5 bg-slate-50 border border-slate-200 rounded-xl text-sm focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:bg-white transition-all placeholder:text-slate-400"
          />
        </div>

        {/* Sort selector */}
        <div className="flex items-center gap-2">
          <ArrowUpDown className="w-4 h-4 text-slate-400 hidden sm:block" />
          <select
            value={sortBy}
            onChange={(e) => onSortChange(e.target.value)}
            className="px-3.5 py-2.5 bg-slate-50 border border-slate-200 rounded-xl text-xs sm:text-sm font-semibold text-slate-700 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:bg-white transition-all cursor-pointer"
          >
            <option value="date_desc">{t('activityTracking.newestFirst')}</option>
            <option value="date_asc">{t('activityTracking.oldestFirst')}</option>
            <option value="emission_desc">{t('activityTracking.highestCarbon')}</option>
            <option value="emission_asc">{t('activityTracking.lowestCarbon')}</option>
          </select>
        </div>
      </div>

      {/* 2. Category Filter Pills Row */}
      <div className="space-y-1.5">
        <div className="text-[11px] font-bold uppercase tracking-wider text-slate-400 px-1">
          {t('common.category')}
        </div>
        <div className="flex items-center gap-1.5 overflow-x-auto pb-1 text-xs">
          <button
            type="button"
            onClick={() => onCategoryChange('ALL')}
            className={`px-3 py-1.5 rounded-full font-semibold whitespace-nowrap transition-all ${
              selectedCategory === 'ALL'
                ? 'bg-emerald-800 text-white shadow-sm'
                : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
            }`}
          >
            {t('common.all')}
          </button>

          {Object.entries(CATEGORIES).map(([catKey, cat]) => {
            const isSelected = selectedCategory === catKey;
            return (
              <button
                type="button"
                key={catKey}
                onClick={() => onCategoryChange(catKey)}
                className={`px-3 py-1.5 rounded-full font-semibold whitespace-nowrap transition-all border ${
                  isSelected
                    ? 'bg-emerald-600 text-white border-emerald-600 shadow-sm'
                    : 'bg-white text-slate-600 border-slate-200 hover:border-slate-300'
                }`}
              >
                {t(`categories.${catKey}`, cat.label)}
              </button>
            );
          })}
        </div>
      </div>

      {/* 3. Date Filter Section */}
      <div className="pt-3 border-t border-slate-100 space-y-2.5">
        <div className="flex flex-wrap items-center justify-between gap-2 px-1">
          <div className="flex items-center gap-1.5 text-xs font-bold text-slate-700 uppercase tracking-wider">
            <Calendar className="w-3.5 h-3.5 text-emerald-600" />
            <span>{t('activityTracking.filterByDate')}</span>
          </div>

          {/* Active Date Badge */}
          {dateFilter !== 'ALL' && (
            <div className="flex items-center gap-1.5 px-2.5 py-0.5 rounded-full bg-emerald-50 text-emerald-800 border border-emerald-200 text-xs font-semibold animate-fade-in">
              <span>{t('common.active')}: {displayDateLabel}</span>
              <button
                type="button"
                onClick={handleClearCustom}
                className="text-emerald-600 hover:text-emerald-900 ml-1 p-0.5 rounded-full hover:bg-emerald-100 transition-colors"
                title={t('activityTracking.resetAllDates')}
              >
                <X className="w-3 h-3" />
              </button>
            </div>
          )}
        </div>

        {/* Date Preset Pills */}
        <div className="flex items-center gap-1.5 overflow-x-auto pb-1 text-xs">
          {DATE_FILTER_PRESETS.map((opt) => {
            const isSelected = dateFilter === opt.id;
            const labelMap = {
              ALL: t('activityTracking.allDates'),
              TODAY: t('activityTracking.today'),
              YESTERDAY: t('activityTracking.yesterday'),
              THIS_WEEK: t('activityTracking.thisWeek'),
              THIS_MONTH: t('activityTracking.thisMonth'),
              CUSTOM: t('activityTracking.customRange'),
            };
            return (
              <button
                type="button"
                key={opt.id}
                onClick={() => onDateFilterChange(opt.id)}
                className={`px-3 py-1.5 rounded-full font-semibold whitespace-nowrap transition-all border ${
                  isSelected
                    ? 'bg-emerald-700 text-white border-emerald-700 shadow-sm'
                    : 'bg-slate-50 text-slate-600 border-slate-200 hover:border-slate-300 hover:bg-slate-100'
                }`}
              >
                {labelMap[opt.id] || opt.label}
              </button>
            );
          })}
        </div>

        {/* Custom Date Range Box */}
        {dateFilter === 'CUSTOM' && (
          <form
            onSubmit={handleApplyCustom}
            className="p-4 rounded-2xl bg-slate-50 border border-slate-200 space-y-3 animate-fade-in"
          >
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="block text-[11px] font-bold text-slate-600 uppercase tracking-wider mb-1">
                  {t('common.startDate')}
                </label>
                <input
                  type="date"
                  value={draftStart}
                  onChange={(e) => setDraftStart(e.target.value)}
                  className="w-full px-3.5 py-2 bg-white border border-slate-300 rounded-xl text-xs sm:text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 transition-all cursor-pointer"
                />
              </div>

              <div>
                <label className="block text-[11px] font-bold text-slate-600 uppercase tracking-wider mb-1">
                  {t('common.endDate')}
                </label>
                <input
                  type="date"
                  value={draftEnd}
                  onChange={(e) => setDraftEnd(e.target.value)}
                  className="w-full px-3.5 py-2 bg-white border border-slate-300 rounded-xl text-xs sm:text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 transition-all cursor-pointer"
                />
              </div>
            </div>

            <div className="flex items-center justify-end gap-2 pt-1 border-t border-slate-200/60">
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={handleClearCustom}
              >
                {t('activityTracking.clearFilter')}
              </Button>

              <Button
                type="submit"
                variant="primary"
                size="sm"
                disabled={!draftStart && !draftEnd}
              >
                {t('activityTracking.applyFilter')}
              </Button>
            </div>
          </form>
        )}
      </div>
    </div>
  );
};

export default ActivityFilters;
