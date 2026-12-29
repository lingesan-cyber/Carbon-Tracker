import React from 'react';
import { useTranslation } from 'react-i18next';
import {
  Search,
  CheckCircle2,
  Lock,
  Award,
  Filter,
  X,
  Sparkles,
} from 'lucide-react';
import { translateTier, translateCategory } from '../../utils/dynamicTranslation';

const TIERS = ['ALL', 'BRONZE', 'SILVER', 'GOLD', 'PLATINUM'];
const CATEGORIES = [
  'ALL',
  'GENERAL',
  'TRANSPORTATION',
  'ENERGY',
  'FOOD',
  'WASTE',
  'STREAK',
];

const BadgeFilterBar = ({
  statusFilter,
  setStatusFilter,
  tierFilter,
  setTierFilter,
  categoryFilter,
  setCategoryFilter,
  searchQuery,
  setSearchQuery,
  totalCount,
  unlockedCount,
  lockedCount,
}) => {
  const { t } = useTranslation();

  return (
    <div className="bg-white rounded-3xl border border-slate-200/90 p-5 shadow-sm space-y-4">
      {/* Top Row: Status Pills & Search Box */}
      <div className="flex flex-col md:flex-row items-stretch md:items-center justify-between gap-3">
        {/* Status Filters */}
        <div className="flex items-center gap-1.5 overflow-x-auto pb-1 md:pb-0">
          <button
            onClick={() => setStatusFilter('ALL')}
            className={`px-3.5 py-2 rounded-xl text-xs font-bold transition-all flex items-center gap-1.5 whitespace-nowrap ${
              statusFilter === 'ALL'
                ? 'bg-emerald-800 text-white shadow-sm'
                : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
            }`}
          >
            <span>{t('common.all', { defaultValue: 'All' })}</span>
            <span className={`text-[10px] px-1.5 py-0.2 rounded-full ${
              statusFilter === 'ALL' ? 'bg-emerald-950/60 text-emerald-200' : 'bg-slate-200 text-slate-700'
            }`}>
              {totalCount}
            </span>
          </button>

          <button
            onClick={() => setStatusFilter('UNLOCKED')}
            className={`px-3.5 py-2 rounded-xl text-xs font-bold transition-all flex items-center gap-1.5 whitespace-nowrap ${
              statusFilter === 'UNLOCKED'
                ? 'bg-emerald-600 text-white shadow-sm'
                : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
            }`}
          >
            <CheckCircle2 className="w-3.5 h-3.5 text-emerald-300" />
            <span>{t('badges.unlocked', { defaultValue: 'Unlocked' })}</span>
            <span className={`text-[10px] px-1.5 py-0.2 rounded-full ${
              statusFilter === 'UNLOCKED' ? 'bg-emerald-700 text-white' : 'bg-slate-200 text-slate-700'
            }`}>
              {unlockedCount}
            </span>
          </button>

          <button
            onClick={() => setStatusFilter('LOCKED')}
            className={`px-3.5 py-2 rounded-xl text-xs font-bold transition-all flex items-center gap-1.5 whitespace-nowrap ${
              statusFilter === 'LOCKED'
                ? 'bg-slate-700 text-white shadow-sm'
                : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
            }`}
          >
            <Lock className="w-3.5 h-3.5 text-slate-400" />
            <span>{t('badges.locked', { defaultValue: 'Locked' })}</span>
            <span className={`text-[10px] px-1.5 py-0.2 rounded-full ${
              statusFilter === 'LOCKED' ? 'bg-slate-800 text-slate-300' : 'bg-slate-200 text-slate-700'
            }`}>
              {lockedCount}
            </span>
          </button>
        </div>

        {/* Search Input */}
        <div className="relative min-w-[220px] md:max-w-xs">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
          <input
            type="text"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder={t('badges.searchPlaceholder', { defaultValue: 'Search achievements...' })}
            className="w-full pl-9 pr-8 py-2 text-xs bg-slate-50 border border-slate-200 rounded-xl focus:bg-white focus:outline-none focus:ring-2 focus:ring-emerald-500/20 focus:border-emerald-500 text-slate-800 placeholder-slate-400 transition-colors"
          />
          {searchQuery && (
            <button
              onClick={() => setSearchQuery('')}
              className="absolute right-2.5 top-1/2 -translate-y-1/2 p-0.5 text-slate-400 hover:text-slate-600 rounded-md"
            >
              <X className="w-3.5 h-3.5" />
            </button>
          )}
        </div>
      </div>

      {/* Second Row: Tier and Category Pills */}
      <div className="pt-3 border-t border-slate-100 flex flex-wrap items-center justify-between gap-3 text-xs">
        {/* Tier Tabs */}
        <div className="flex items-center gap-1 overflow-x-auto pb-1 sm:pb-0">
          <span className="text-[11px] font-bold text-slate-400 uppercase tracking-wider mr-1">
            {t('badges.tier', { defaultValue: 'Tier' })}:
          </span>
          {TIERS.map((tier) => (
            <button
              key={tier}
              onClick={() => setTierFilter(tier)}
              className={`px-2.5 py-1 rounded-lg font-bold text-[11px] transition-colors whitespace-nowrap ${
                tierFilter === tier
                  ? 'bg-slate-900 text-white'
                  : 'bg-slate-100/80 text-slate-600 hover:bg-slate-200/70'
              }`}
            >
              {tier === 'ALL' ? t('badges.allTiers', { defaultValue: 'All Tiers' }) : translateTier(tier)}
            </button>
          ))}
        </div>

        {/* Category Dropdown or Pills */}
        <div className="flex items-center gap-1 overflow-x-auto">
          <span className="text-[11px] font-bold text-slate-400 uppercase tracking-wider mr-1">
            {t('badges.category', { defaultValue: 'Category' })}:
          </span>
          {CATEGORIES.map((cat) => (
            <button
              key={cat}
              onClick={() => setCategoryFilter(cat)}
              className={`px-2.5 py-1 rounded-lg font-semibold text-[11px] transition-colors whitespace-nowrap ${
                categoryFilter === cat
                  ? 'bg-emerald-700 text-white'
                  : 'bg-slate-100/80 text-slate-600 hover:bg-slate-200/70'
              }`}
            >
              {cat === 'ALL' ? t('common.all', { defaultValue: 'All' }) : translateCategory(cat)}
            </button>
          ))}
        </div>
      </div>
    </div>
  );
};

export default BadgeFilterBar;
