import React from 'react';
import { useTranslation } from 'react-i18next';
import { Sparkles, Trophy, Award, ShieldCheck, Flame } from 'lucide-react';
import { translateEcoLevel } from '../../utils/dynamicTranslation';

const levelIcons = {
  1: Award,
  2: Sparkles,
  3: Trophy,
  4: Flame,
  5: ShieldCheck,
};

const EcoLevelCard = ({ ecoLevel, stats }) => {
  const { t } = useTranslation();

  const effectiveEcoLevel = ecoLevel || {
    levelNumber: 1,
    levelName: 'Eco Beginner',
    currentXp: stats?.totalXp || 0,
    nextLevelXp: 300,
    prevLevelXp: 0,
    progressPercentage: 0,
    nextLevelName: 'Eco Explorer',
    xpToNextLevel: 300,
    isMaxLevel: false,
  };

  const {
    levelNumber = 1,
    levelName = 'Eco Beginner',
    currentXp = 0,
    nextLevelXp = 300,
    prevLevelXp = 0,
    progressPercentage = 0,
    nextLevelName = 'Eco Explorer',
    xpToNextLevel = 0,
    isMaxLevel = false,
  } = effectiveEcoLevel;

  const Icon = levelIcons[levelNumber] || Award;
  const localizedLevelName = translateEcoLevel(levelName);
  const localizedNextLevelName = translateEcoLevel(nextLevelName);

  return (
    <div className="bg-gradient-to-br from-emerald-950 via-emerald-900 to-forest-900 text-white p-6 sm:p-7 rounded-3xl border border-emerald-800 shadow-xl relative overflow-hidden">
      {/* Decorative background glow */}
      <div className="absolute -right-12 -top-12 w-56 h-56 bg-emerald-500/15 rounded-full blur-3xl pointer-events-none" />
      <div className="absolute right-1/3 -bottom-16 w-48 h-48 bg-teal-500/10 rounded-full blur-2xl pointer-events-none" />

      <div className="relative z-10 flex flex-col lg:flex-row items-start lg:items-center justify-between gap-6">
        {/* Left: User Level & Title */}
        <div className="flex items-center gap-4 sm:gap-5">
          <div className="relative flex-shrink-0">
            <div className="w-16 h-16 sm:w-20 sm:h-20 rounded-2xl bg-gradient-to-tr from-amber-400 via-amber-300 to-yellow-500 p-0.5 shadow-glow ring-4 ring-emerald-500/20 flex items-center justify-center">
              <div className="w-full h-full bg-emerald-950 rounded-2xl flex items-center justify-center text-amber-400">
                <Icon className="w-8 h-8 sm:w-10 sm:h-10 animate-pulse" />
              </div>
            </div>
            <span className="absolute -bottom-2 -right-1.5 px-2 py-0.5 bg-amber-400 text-amber-950 text-[11px] font-black rounded-full shadow-md uppercase tracking-wider">
              Lv. {levelNumber}
            </span>
          </div>

          <div className="space-y-1">
            <div className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full bg-emerald-800/80 border border-emerald-700/60 text-emerald-300 text-xs font-semibold">
              <Sparkles className="w-3.5 h-3.5 text-amber-300" />
              <span>{t('badges.ecoRank', { defaultValue: 'Sustainability Rank' })}</span>
            </div>
            <h2 className="text-2xl sm:text-3xl font-black tracking-tight text-white flex items-center gap-2">
              {localizedLevelName}
            </h2>
            <p className="text-xs text-emerald-200/80 max-w-md">
              {isMaxLevel
                ? t('badges.maxLevelAchieved', { defaultValue: 'Maximum rank reached! You are an inspiring eco leader.' })
                : t('badges.nextRankHint', {
                    next: localizedNextLevelName,
                    xp: xpToNextLevel,
                    defaultValue: `Earn ${xpToNextLevel} more XP to reach ${localizedNextLevelName}`,
                  })}
            </p>
          </div>
        </div>

        {/* Right: XP Progress Bar & Total XP Counters */}
        <div className="w-full lg:max-w-md bg-emerald-900/60 p-4 sm:p-5 rounded-2xl border border-emerald-700/50 backdrop-blur-md space-y-3">
          <div className="flex items-center justify-between">
            <div>
              <span className="text-[11px] font-semibold uppercase tracking-wider text-emerald-300">
                {t('badges.ecoPoints', { defaultValue: 'Verified Eco XP' })}
              </span>
              <p className="text-2xl sm:text-3xl font-black text-white">
                {currentXp.toLocaleString()}{' '}
                <span className="text-sm font-bold text-amber-300">XP</span>
              </p>
            </div>

            <div className="text-right">
              <span className="text-[11px] font-medium text-emerald-300/80">
                {isMaxLevel
                  ? t('badges.maxTier', { defaultValue: 'Legendary' })
                  : t('badges.nextRankTarget', { defaultValue: 'Next Rank' })}
              </span>
              <p className="text-sm font-bold text-emerald-100">
                {isMaxLevel ? localizedLevelName : `${nextLevelXp.toLocaleString()} XP`}
              </p>
            </div>
          </div>

          <div className="space-y-1">
            <div className="w-full bg-emerald-950/80 rounded-full h-3 p-0.5 border border-emerald-700/60 overflow-hidden">
              <div
                className="bg-gradient-to-r from-amber-400 via-amber-300 to-emerald-400 h-full rounded-full transition-all duration-1000 ease-out shadow-sm"
                style={{ width: `${Math.min(100, Math.max(0, progressPercentage))}%` }}
              />
            </div>

            <div className="flex justify-between items-center text-[11px] text-emerald-300/80 pt-0.5">
              <span>{progressPercentage.toFixed(1)}% {t('badges.progress', { defaultValue: 'Progress' })}</span>
              {!isMaxLevel && (
                <span>
                  {currentXp - prevLevelXp} / {nextLevelXp - prevLevelXp} XP
                </span>
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};

export default EcoLevelCard;
