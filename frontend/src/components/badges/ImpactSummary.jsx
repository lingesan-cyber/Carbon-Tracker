import React from 'react';
import { useTranslation } from 'react-i18next';
import {
  Footprints,
  Leaf,
  Award,
  Flame,
  CheckCircle2,
  Sparkles,
  TrendingDown,
} from 'lucide-react';
import { translateMilestone } from '../../utils/dynamicTranslation';

const milestoneIcons = {
  Footprints,
  Flame,
  Award,
  Sparkles,
  CheckCircle2,
};

const defaultMilestones = [
  {
    title: 'First Activity Logged',
    description: 'Took the first step on the personal carbon reduction journey',
    achieved: false,
    icon: 'Footprints',
  },
  {
    title: '3-Day Logging Rhythm',
    description: 'Maintained 3 consecutive days of mindful environmental tracking',
    achieved: false,
    icon: 'Flame',
  },
  {
    title: 'Badge Collector (5+ Badges)',
    description: 'Earned 5 or more verified sustainability badges',
    achieved: false,
    icon: 'Award',
  },
  {
    title: 'Level 2: Eco Explorer',
    description: 'Accumulated 300+ XP through consistent sustainability actions',
    achieved: false,
    icon: 'Sparkles',
  },
  {
    title: 'Target Achieved',
    description: 'Successfully fulfilled a 30-day carbon reduction target',
    achieved: false,
    icon: 'CheckCircle2',
  },
];

const ImpactSummary = ({ stats }) => {
  const { t } = useTranslation();

  const effectiveStats = stats || {
    totalValidActivities: 0,
    totalCo2eReducedKg: 0,
    unlockedBadgesCount: 0,
    totalBadgesCount: 0,
    currentStreak: 0,
    milestones: defaultMilestones,
  };

  const {
    totalValidActivities = 0,
    totalCo2eReducedKg = 0,
    unlockedBadgesCount = 0,
    totalBadgesCount = 0,
    currentStreak = 0,
    milestones = defaultMilestones,
  } = effectiveStats;

  return (
    <div className="bg-white rounded-3xl border border-slate-200/90 p-5 sm:p-6 shadow-sm space-y-6">
      {/* Header */}
      <div>
        <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-emerald-50 border border-emerald-200 text-emerald-800 text-xs font-bold mb-1.5">
          <Leaf className="w-3.5 h-3.5 text-emerald-600" />
          <span>{t('badges.impactTitle', { defaultValue: 'Environmental Impact & Milestones' })}</span>
        </div>
        <h3 className="text-xl font-bold text-slate-900 tracking-tight">
          {t('badges.yourProgressRecord', { defaultValue: 'Verified Environmental Journey' })}
        </h3>
        <p className="text-xs text-slate-500">
          {t('badges.impactSubtitle', { defaultValue: 'Authentic metrics calculated directly from your logged activities and goals' })}
        </p>
      </div>

      {/* 4 Impact Metric Cards */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4">
        <div className="bg-slate-50/90 border border-slate-200 p-4 rounded-2xl space-y-1">
          <div className="flex items-center justify-between text-slate-500 mb-1">
            <span className="text-[11px] font-bold uppercase tracking-wider">
              {t('badges.validActivities', { defaultValue: 'Valid Activities' })}
            </span>
            <Footprints className="w-4 h-4 text-emerald-600" />
          </div>
          <p className="text-2xl font-black text-slate-900">{totalValidActivities}</p>
          <span className="text-[10px] text-slate-500 font-medium">
            {t('badges.verifiedLogs', { defaultValue: 'Verified logs' })}
          </span>
        </div>

        <div className="bg-slate-50/90 border border-slate-200 p-4 rounded-2xl space-y-1">
          <div className="flex items-center justify-between text-slate-500 mb-1">
            <span className="text-[11px] font-bold uppercase tracking-wider">
              {t('badges.co2eReduction', { defaultValue: 'CO2e Reduced' })}
            </span>
            <TrendingDown className="w-4 h-4 text-teal-600" />
          </div>
          <p className="text-2xl font-black text-slate-900">
            {Number(totalCo2eReducedKg || 0).toFixed(1)}{' '}
            <span className="text-xs font-bold text-teal-700">{t('units.kg')}</span>
          </p>
          <span className="text-[10px] text-slate-500 font-medium">
            {totalCo2eReducedKg > 0
              ? t('badges.goalSavings', { defaultValue: 'Verified goal savings' })
              : t('badges.noGoalSavingsYet', { defaultValue: 'Set goals to track savings' })}
          </span>
        </div>

        <div className="bg-slate-50/90 border border-slate-200 p-4 rounded-2xl space-y-1">
          <div className="flex items-center justify-between text-slate-500 mb-1">
            <span className="text-[11px] font-bold uppercase tracking-wider">
              {t('badges.badgesUnlocked', { defaultValue: 'Badges Earned' })}
            </span>
            <Award className="w-4 h-4 text-amber-500" />
          </div>
          <p className="text-2xl font-black text-slate-900">
            {unlockedBadgesCount}{' '}
            <span className="text-xs font-normal text-slate-500">/ {totalBadgesCount}</span>
          </p>
          <span className="text-[10px] text-slate-500 font-medium">
            {totalBadgesCount > 0
              ? `${Math.round((unlockedBadgesCount / totalBadgesCount) * 100)}% ${t('badges.unlockedRate', { defaultValue: 'unlocked' })}`
              : '0%'}
          </span>
        </div>

        <div className="bg-slate-50/90 border border-slate-200 p-4 rounded-2xl space-y-1">
          <div className="flex items-center justify-between text-slate-500 mb-1">
            <span className="text-[11px] font-bold uppercase tracking-wider">
              {t('badges.activeStreak', { defaultValue: 'Active Streak' })}
            </span>
            <Flame className="w-4 h-4 text-orange-500" />
          </div>
          <p className="text-2xl font-black text-slate-900">
            {currentStreak}{' '}
            <span className="text-xs font-bold text-orange-700">
              {t('badges.days', { defaultValue: 'Days' })}
            </span>
          </p>
          <span className="text-[10px] text-slate-500 font-medium">
            {t('badges.dailyConsistency', { defaultValue: 'Daily tracking rhythm' })}
          </span>
        </div>
      </div>

      {/* Personal Milestones Journey */}
      {milestones && milestones.length > 0 && (
        <div className="space-y-3 pt-2">
          <h4 className="font-bold text-xs uppercase tracking-wider text-slate-500">
            {t('badges.personalMilestones', { defaultValue: 'Personal Milestones' })}
          </h4>

          <div className="space-y-2">
            {milestones.map((m, idx) => {
              const Icon = milestoneIcons[m.icon] || CheckCircle2;
              const localized = translateMilestone(m);
              const mTitle = localized.title || m.title;
              const mDesc = localized.description || m.description;
              return (
                <div
                  key={idx}
                  className={`p-3 rounded-2xl border flex items-center justify-between gap-3 text-xs transition-colors ${
                    m.achieved
                      ? 'bg-emerald-50/40 border-emerald-200/80 text-slate-800'
                      : 'bg-slate-50/40 border-slate-200/60 text-slate-500 opacity-70'
                  }`}
                >
                  <div className="flex items-center gap-3">
                    <div
                      className={`w-8 h-8 rounded-xl flex items-center justify-center flex-shrink-0 ${
                        m.achieved ? 'bg-emerald-600 text-white' : 'bg-slate-200 text-slate-400'
                      }`}
                    >
                      <Icon className="w-4 h-4" />
                    </div>

                    <div>
                      <p className="font-bold text-slate-900">{mTitle}</p>
                      <p className="text-[11px] text-slate-500">{mDesc}</p>
                    </div>
                  </div>

                  <span
                    className={`text-[10px] font-bold px-2.5 py-0.5 rounded-full flex-shrink-0 ${
                      m.achieved
                        ? 'bg-emerald-100 text-emerald-800'
                        : 'bg-slate-200 text-slate-600'
                    }`}
                  >
                    {m.achieved
                      ? t('badges.statusAchieved', { defaultValue: 'Achieved' })
                      : t('badges.inProgress', { defaultValue: 'In Progress' })}
                  </span>
                </div>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
};

export default ImpactSummary;
