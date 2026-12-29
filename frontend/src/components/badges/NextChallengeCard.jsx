import React from 'react';
import { useTranslation } from 'react-i18next';
import {
  Target,
  Award,
  Flame,
  Footprints,
  Train,
  Leaf,
  Recycle,
  SunMedium,
  ShieldCheck,
  Sparkles,
  ArrowRight,
  Compass,
} from 'lucide-react';
import ProgressBar from '../common/ProgressBar';
import { BADGE_TIERS } from '../../utils/constants';
import {
  translateBadge,
  translateTier,
  translateCriteriaUnit,
  translateMotivationalMessage,
} from '../../utils/dynamicTranslation';

const iconMap = {
  Footprints,
  Train,
  Leaf,
  Recycle,
  SunMedium,
  Award,
  Flame,
  ShieldCheck,
  Target,
};

const NextChallengeCard = ({ nextChallenge, onSelectBadge, totalBadgesCount = 0, allBadgesUnlocked = false }) => {
  const { t } = useTranslation();

  // Genuine all-unlocked state
  if (allBadgesUnlocked && totalBadgesCount > 0) {
    return (
      <div className="bg-gradient-to-r from-emerald-50 via-teal-50 to-emerald-100/60 p-6 rounded-3xl border border-emerald-200/80 shadow-sm flex items-center gap-4">
        <div className="w-12 h-12 rounded-2xl bg-emerald-600 text-white flex items-center justify-center flex-shrink-0 shadow-md">
          <Award className="w-6 h-6" />
        </div>
        <div>
          <h4 className="font-bold text-slate-800 text-base">
            {t('badges.allUnlockedTitle', { defaultValue: 'All Badges Unlocked!' })}
          </h4>
          <p className="text-xs text-slate-600 mt-0.5">
            {t('badges.allUnlockedDesc', { defaultValue: 'You have collected all available sustainability achievements. Keep logging to maintain your streak!' })}
          </p>
        </div>
      </div>
    );
  }

  // Welcome state if next challenge is not yet populated
  if (!nextChallenge || !nextChallenge.badge) {
    return (
      <div className="bg-white rounded-3xl border border-emerald-200/90 p-5 sm:p-6 shadow-sm flex flex-col justify-between space-y-4">
        <div className="flex items-center justify-between gap-3">
          <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-emerald-50 border border-emerald-200 text-emerald-800 text-xs font-bold">
            <Compass className="w-3.5 h-3.5 text-emerald-600" />
            <span>{t('badges.nextChallengeTitle', { defaultValue: 'Next Achievement Challenge' })}</span>
          </div>
          <span className="text-[11px] font-bold px-2.5 py-0.5 rounded-full bg-emerald-50 text-emerald-800 border border-emerald-200">
            {t('badges.getStarted', { defaultValue: 'Ready to Start' })}
          </span>
        </div>

        <div className="flex items-start gap-4">
          <div className="w-14 h-14 rounded-2xl bg-emerald-100 text-emerald-700 flex items-center justify-center flex-shrink-0 shadow-xs">
            <Footprints className="w-7 h-7" />
          </div>
          <div className="space-y-1">
            <h4 className="font-black text-slate-900 text-lg">
              {t('badges.startYourJourney', { defaultValue: 'Begin Your Sustainability Journey' })}
            </h4>
            <p className="text-xs text-slate-600 leading-relaxed">
              {t('badges.startDesc', { defaultValue: 'Log your everyday transportation, energy use, or food choices to unlock badges and earn verified XP.' })}
            </p>
          </div>
        </div>

        <div className="pt-2 border-t border-slate-100 text-[11px] text-emerald-800 font-semibold flex items-center gap-1">
          <Sparkles className="w-3.5 h-3.5 text-amber-500" />
          <span>{t('badges.firstStepTip', { defaultValue: 'Log your first activity today to unlock the "First Step" achievement (+50 XP)!' })}</span>
        </div>
      </div>
    );
  }

  const {
    badge,
    currentProgress = 0,
    requiredProgress = 1,
    remainingRequired = 1,
    progressPercentage = 0,
    remainingUnit = 'activities',
    motivationalMessage,
  } = nextChallenge;

  const Icon = iconMap[badge.icon] || Award;
  const tier = BADGE_TIERS[badge.tier] || BADGE_TIERS.BRONZE;
  const localizedTier = translateTier(badge.tier);
  const localizedUnit = translateCriteriaUnit(remainingUnit);
  const localizedMotivation = translateMotivationalMessage(
    motivationalMessage,
    badge,
    remainingRequired,
    remainingUnit
  );
  const localized = translateBadge(badge);
  const badgeTitle = localized.name || badge.name;
  const badgeDesc = localized.description || badge.description;

  return (
    <div className="bg-white rounded-3xl border border-emerald-200/90 p-5 sm:p-6 shadow-sm hover:shadow-md transition-all duration-300 relative overflow-hidden group">
      {/* Decorative background accent */}
      <div className="absolute top-0 right-0 w-36 h-36 bg-gradient-to-bl from-emerald-500/10 via-teal-500/5 to-transparent rounded-bl-full pointer-events-none" />

      <div className="flex items-center justify-between gap-3 mb-4">
        <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-emerald-50 border border-emerald-200 text-emerald-800 text-xs font-bold">
          <Target className="w-3.5 h-3.5 text-emerald-600 animate-spin-slow" />
          <span>{t('badges.nextChallengeTitle', { defaultValue: 'Next Achievement Challenge' })}</span>
        </div>

        <span className="text-[11px] font-bold px-2.5 py-0.5 rounded-full bg-amber-50 text-amber-800 border border-amber-200">
          +{badge.xpReward || 50} XP
        </span>
      </div>

      <div className="flex flex-col sm:flex-row items-start sm:items-center justify-between gap-5">
        {/* Badge Info */}
        <div className="flex items-start gap-4">
          <div
            className={`w-14 h-14 sm:w-16 sm:h-16 rounded-2xl bg-gradient-to-tr ${tier.color} text-white flex items-center justify-center flex-shrink-0 shadow-md ring-2 ring-emerald-400/30 group-hover:scale-105 transition-transform duration-300`}
          >
            <Icon className="w-7 h-7 sm:w-8 sm:h-8" />
          </div>

          <div className="space-y-1">
            <div className="flex items-center gap-2">
              <h3 className="font-black text-slate-900 text-lg sm:text-xl leading-snug">
                {badgeTitle}
              </h3>
              <span className={`text-[10px] uppercase font-bold tracking-wider px-2 py-0.5 rounded-full ${tier.badgeColor}`}>
                {localizedTier}
              </span>
            </div>
            <p className="text-xs text-slate-600 max-w-lg leading-relaxed">
              {badgeDesc}
            </p>
          </div>
        </div>

        {/* Action Button */}
        {onSelectBadge && (
          <button
            onClick={() => onSelectBadge(badge)}
            className="flex-shrink-0 inline-flex items-center gap-1.5 text-xs font-bold text-emerald-700 hover:text-emerald-800 bg-emerald-50 hover:bg-emerald-100/80 px-3.5 py-2 rounded-xl transition-colors border border-emerald-200"
          >
            <span>{t('badges.viewDetails', { defaultValue: 'Challenge Details' })}</span>
            <ArrowRight className="w-3.5 h-3.5" />
          </button>
        )}
      </div>

      {/* Progress & Remaining */}
      <div className="mt-5 pt-4 border-t border-slate-100 space-y-2">
        <div className="flex justify-between items-center text-xs">
          <span className="font-semibold text-slate-700">
            {t('badges.challengeProgress', { defaultValue: 'Current Progress' })}
          </span>
          <span className="font-bold text-emerald-800">
            {currentProgress} / {requiredProgress} {localizedUnit} ({progressPercentage.toFixed(0)}%)
          </span>
        </div>

        <ProgressBar
          progress={progressPercentage}
          max={100}
          size="md"
          showPercent={false}
          color="emerald"
        />

        <div className="flex items-center justify-between text-[11px] pt-1">
          <p className="text-emerald-800 font-medium flex items-center gap-1">
            <Sparkles className="w-3.5 h-3.5 text-amber-500" />
            <span>{localizedMotivation}</span>
          </p>
          <span className="text-slate-500 font-semibold whitespace-nowrap ml-2">
            {remainingRequired} {t('badges.remainingNeeded', { defaultValue: 'needed' })}
          </span>
        </div>
      </div>
    </div>
  );
};

export default NextChallengeCard;
