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
  Calendar,
  Zap,
} from 'lucide-react';
import Modal from '../common/Modal';
import ProgressBar from '../common/ProgressBar';
import { BADGE_TIERS } from '../../utils/constants';
import { formatDate } from '../../utils/emissionCalculator';
import {
  translateBadge,
  translateCategory,
  translateTier,
  translateCriteriaUnit,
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
};

const BadgeDetailModal = ({ badge, isOpen, onClose }) => {
  const { t } = useTranslation();

  if (!badge) return null;

  const Icon = iconMap[badge.icon] || Award;
  const tier = BADGE_TIERS[badge.tier] || BADGE_TIERS.BRONZE;
  const isUnlocked = badge.unlocked;
  const localized = translateBadge(badge);
  const badgeTitle = localized.name || badge.name;
  const badgeDescription = localized.description || badge.description;

  const currentProg = badge.currentProgress !== undefined ? badge.currentProgress : (isUnlocked ? badge.criteriaValue : 0);
  const requiredProg = badge.requiredProgress !== undefined ? badge.requiredProgress : badge.criteriaValue;
  const progressPct = badge.progressPercentage !== undefined ? badge.progressPercentage : (isUnlocked ? 100 : 0);
  const remaining = badge.remainingProgress !== undefined ? badge.remainingProgress : Math.max(0, requiredProg - currentProg);

  return (
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      title={t('badges.badgeDetailsModalTitle', { defaultValue: 'Achievement Details' })}
      maxWidth="max-w-md"
      footer={
        <button
          type="button"
          onClick={onClose}
          className="px-4 py-2 text-xs font-bold text-slate-700 bg-slate-100 hover:bg-slate-200 rounded-xl transition-colors"
        >
          {t('common.close', { defaultValue: 'Close' })}
        </button>
      }
    >
      <div className="space-y-6">
        {/* Top Hero Badge Display */}
        <div className="flex flex-col items-center text-center space-y-3 pt-2">
          <div
            className={`w-24 h-24 rounded-3xl flex items-center justify-center shadow-lg relative ${
              isUnlocked
                ? `bg-gradient-to-tr ${tier.color} text-white ring-4 ring-emerald-400/30 shadow-glow`
                : 'bg-slate-200 text-slate-400'
            }`}
          >
            <Icon className="w-12 h-12" />

            <span
              className={`absolute -bottom-2 px-3 py-0.5 rounded-full text-[10px] font-black uppercase tracking-wider shadow-sm ${tier.badgeColor}`}
            >
              {translateTier(badge.tier)}
            </span>
          </div>

          <div className="pt-2">
            <h3 className="font-black text-xl text-slate-900">{badgeTitle}</h3>
            <p className="text-xs text-slate-500 mt-1 max-w-xs">{badgeDescription}</p>
          </div>
        </div>

        {/* Status & XP Tags */}
        <div className="grid grid-cols-2 gap-2 text-xs">
          <div className="bg-slate-50 p-3 rounded-2xl border border-slate-200/80 flex items-center gap-2.5">
            <div className="w-8 h-8 rounded-xl bg-amber-100 text-amber-800 flex items-center justify-center flex-shrink-0">
              <Zap className="w-4 h-4" />
            </div>
            <div>
              <span className="text-[10px] font-semibold uppercase text-slate-500">
                {t('badges.xpReward', { defaultValue: 'XP Reward' })}
              </span>
              <p className="font-black text-slate-800">+{badge.xpReward || 50} XP</p>
            </div>
          </div>

          <div className="bg-slate-50 p-3 rounded-2xl border border-slate-200/80 flex items-center gap-2.5">
            <div
              className={`w-8 h-8 rounded-xl flex items-center justify-center flex-shrink-0 text-white ${
                isUnlocked ? 'bg-emerald-600' : 'bg-slate-400'
              }`}
            >
              {isUnlocked ? <CheckCircle2 className="w-4 h-4" /> : <Lock className="w-4 h-4" />}
            </div>
            <div>
              <span className="text-[10px] font-semibold uppercase text-slate-500">
                {t('badges.status', { defaultValue: 'Status' })}
              </span>
              <p className={`font-black ${isUnlocked ? 'text-emerald-700' : 'text-slate-700'}`}>
                {isUnlocked ? t('badges.unlocked', { defaultValue: 'Unlocked' }) : t('badges.locked', { defaultValue: 'Locked' })}
              </p>
            </div>
          </div>
        </div>

        {/* Unlock Requirements Section */}
        <div className="bg-slate-50/80 p-4 rounded-2xl border border-slate-200 space-y-2">
          <h4 className="font-bold text-xs text-slate-800 flex items-center gap-1.5">
            <Sparkles className="w-3.5 h-3.5 text-emerald-600" />
            <span>{t('badges.requirementsTitle', { defaultValue: 'Unlock Requirements' })}</span>
          </h4>
          <p className="text-xs text-slate-600 leading-relaxed">
            {badgeDescription}
          </p>

          <div className="pt-2 text-[11px] text-slate-500 flex items-center justify-between">
            <span>{t('badges.criteriaTarget', { defaultValue: 'Required threshold' })}:</span>
            <span className="font-bold text-slate-800">
              {badge.criteriaValue} {translateCriteriaUnit(badge.criteriaType)}
            </span>
          </div>
        </div>

        {/* Progress Section */}
        <div className="space-y-2">
          <div className="flex justify-between items-center text-xs">
            <span className="font-bold text-slate-700">
              {t('badges.progress', { defaultValue: 'Progress' })}
            </span>
            <span className="font-bold text-emerald-800">
              {isUnlocked ? '100%' : `${currentProg} / ${requiredProg} (${progressPct.toFixed(0)}%)`}
            </span>
          </div>

          <ProgressBar
            progress={progressPct}
            max={100}
            size="md"
            showPercent={false}
            color="emerald"
          />

          {!isUnlocked && remaining > 0 && (
            <p className="text-[11px] text-amber-800 font-semibold text-right pt-0.5">
              {remaining} {t('badges.remainingNeeded', { defaultValue: 'more required to unlock' })}
            </p>
          )}

          {isUnlocked && badge.unlockedAt && (
            <p className="text-[11px] text-emerald-800 font-semibold flex items-center justify-end gap-1 pt-1">
              <Calendar className="w-3.5 h-3.5" />
              <span>{t('badges.unlockedOn', { defaultValue: 'Unlocked on' })} {formatDate(badge.unlockedAt)}</span>
            </p>
          )}
        </div>
      </div>
    </Modal>
  );
};

export default BadgeDetailModal;
