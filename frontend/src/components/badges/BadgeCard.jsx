import React from 'react';
import { useTranslation } from 'react-i18next';
import {
  Award,
  Lock,
  CheckCircle2,
  Footprints,
  Train,
  Leaf,
  Recycle,
  SunMedium,
  Flame,
  ShieldCheck,
  Sparkles,
} from 'lucide-react';
import ProgressBar from '../common/ProgressBar';
import { BADGE_TIERS } from '../../utils/constants';
import { formatDate } from '../../utils/emissionCalculator';
import { translateBadge, translateTier } from '../../utils/dynamicTranslation';

const iconMap = {
  Footprints,
  Train,
  Leaf,
  Recycle,
  SunMedium,
  Award,
  Flame,
  ShieldCheck,
};

const BadgeCard = ({ badge, onSelect }) => {
  const { t } = useTranslation();
  const Icon = iconMap[badge.icon] || Award;
  const tier = BADGE_TIERS[badge.tier] || BADGE_TIERS.BRONZE;
  const isUnlocked = badge.unlocked;
  const localized = translateBadge(badge);
  const badgeTitle = localized.name || badge.name;
  const badgeDescription = localized.description || badge.description;

  const currentProg = badge.currentProgress !== undefined ? badge.currentProgress : (isUnlocked ? badge.criteriaValue : 0);
  const requiredProg = badge.requiredProgress !== undefined ? badge.requiredProgress : badge.criteriaValue;
  const progressPct = badge.progressPercentage !== undefined ? badge.progressPercentage : (isUnlocked ? 100 : 0);

  return (
    <div
      role="button"
      tabIndex={0}
      onClick={() => onSelect && onSelect(badge)}
      onKeyDown={(e) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault();
          onSelect && onSelect(badge);
        }
      }}
      className={`relative overflow-hidden rounded-3xl border p-5 transition-all duration-300 hover:shadow-card hover:-translate-y-0.5 flex flex-col justify-between cursor-pointer focus:outline-none focus:ring-2 focus:ring-emerald-500/40 select-none group ${
        isUnlocked
          ? 'bg-white border-emerald-300/80 shadow-xs'
          : 'bg-slate-50/80 border-slate-200/90 hover:bg-white'
      }`}
    >
      {/* Top Header: Tier & Status Pills */}
      <div className="flex items-center justify-between mb-4">
        <span
          className={`text-[10px] uppercase font-black tracking-wider px-2.5 py-0.5 rounded-full ${tier.badgeColor}`}
        >
          {translateTier(badge.tier)}
        </span>

        <div className="flex items-center gap-1.5">
          <span className="text-[11px] font-bold text-amber-900 bg-amber-100/80 px-2 py-0.5 rounded-full">
            +{badge.xpReward || 50} XP
          </span>

          {isUnlocked ? (
            <span className="inline-flex items-center gap-1 text-[11px] font-bold text-emerald-800 bg-emerald-100/90 px-2 py-0.5 rounded-full border border-emerald-200">
              <CheckCircle2 className="w-3.5 h-3.5 text-emerald-600" />
              <span>{t('badges.unlocked', { defaultValue: 'Unlocked' })}</span>
            </span>
          ) : (
            <span className="inline-flex items-center gap-1 text-[11px] font-semibold text-slate-500 bg-slate-200/70 px-2 py-0.5 rounded-full">
              <Lock className="w-3 h-3 text-slate-400" />
              <span>{t('badges.locked', { defaultValue: 'Locked' })}</span>
            </span>
          )}
        </div>
      </div>

      {/* Main Content: Icon & Title/Description */}
      <div className="flex items-start gap-4 mb-4">
        <div
          className={`w-14 h-14 rounded-2xl flex items-center justify-center flex-shrink-0 shadow-sm transition-transform duration-300 group-hover:scale-105 ${
            isUnlocked
              ? `bg-gradient-to-tr ${tier.color} text-white shadow-glow ring-2 ring-emerald-300/40`
              : 'bg-slate-200 text-slate-400'
          }`}
        >
          <Icon className="w-7 h-7" />
        </div>

        <div className="flex-1 min-w-0">
          <h4
            className={`font-black text-base leading-snug truncate ${
              isUnlocked ? 'text-slate-900' : 'text-slate-700'
            }`}
          >
            {badgeTitle}
          </h4>
          <p className="text-xs text-slate-500 mt-1 leading-relaxed line-clamp-2">
            {badgeDescription}
          </p>
        </div>
      </div>

      {/* Criteria & Progress Indicator */}
      <div className="pt-3 border-t border-slate-100 mt-auto space-y-2">
        <div className="flex items-center justify-between text-[11px]">
          <span className="font-semibold text-slate-500">
            {isUnlocked ? t('badges.statusCompleted', { defaultValue: 'Completed' }) : t('badges.progress', { defaultValue: 'Progress' })}
          </span>
          <span className="font-bold text-slate-800">
            {isUnlocked
              ? '100%'
              : `${currentProg} / ${requiredProg} (${progressPct.toFixed(0)}%)`}
          </span>
        </div>

        <ProgressBar
          progress={progressPct}
          max={100}
          size="sm"
          showPercent={false}
          color={isUnlocked ? 'emerald' : 'emerald'}
        />

        {isUnlocked && badge.unlockedAt ? (
          <p className="text-[10px] text-emerald-800 font-semibold text-right pt-0.5">
            {t('badges.earnedLabel', { defaultValue: 'Earned' })}: {formatDate(badge.unlockedAt)}
          </p>
        ) : (
          <p className="text-[10px] text-slate-500 font-medium text-right pt-0.5">
            {badge.remainingProgress !== undefined && badge.remainingProgress > 0
              ? `${badge.remainingProgress} ${t('badges.remainingNeeded', { defaultValue: 'remaining' })}`
              : t('badges.clickToViewRequirements', { defaultValue: 'Click to view unlock details' })}
          </p>
        )}
      </div>
    </div>
  );
};

export default BadgeCard;
