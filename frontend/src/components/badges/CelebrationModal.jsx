import React, { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Sparkles,
  Award,
  CheckCircle2,
  Footprints,
  Train,
  Leaf,
  Recycle,
  SunMedium,
  Flame,
  ShieldCheck,
  Zap,
} from 'lucide-react';
import Modal from '../common/Modal';
import { BADGE_TIERS } from '../../utils/constants';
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

const CelebrationModal = ({ newBadge, isOpen, onClose, onViewCollection }) => {
  const { t } = useTranslation();
  const [reduceMotion, setReduceMotion] = useState(false);

  useEffect(() => {
    const mediaQuery = window.matchMedia('(prefers-reduced-motion: reduce)');
    setReduceMotion(mediaQuery.matches);

    const listener = (e) => setReduceMotion(e.matches);
    mediaQuery.addEventListener('change', listener);
    return () => mediaQuery.removeEventListener('change', listener);
  }, []);

  if (!newBadge) return null;

  const Icon = iconMap[newBadge.icon] || Award;
  const tier = BADGE_TIERS[newBadge.tier] || BADGE_TIERS.BRONZE;
  const localized = translateBadge(newBadge);
  const badgeTitle = localized.name || newBadge.name;
  const badgeDescription = localized.description || newBadge.description;

  return (
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      title={t('badges.celebrationHeader', { defaultValue: 'Achievement Unlocked!' })}
      maxWidth="max-w-md"
      footer={
        <div className="flex items-center justify-between w-full">
          <button
            type="button"
            onClick={onClose}
            className="px-3.5 py-2 text-xs font-semibold text-slate-600 hover:text-slate-800 transition-colors"
          >
            {t('common.dismiss', { defaultValue: 'Dismiss' })}
          </button>
          <button
            type="button"
            onClick={() => {
              onClose();
              if (onViewCollection) onViewCollection();
            }}
            className="px-5 py-2.5 text-xs font-bold text-white bg-gradient-to-r from-emerald-600 to-teal-600 hover:from-emerald-700 hover:to-teal-700 rounded-xl shadow-md hover:shadow-lg transition-all"
          >
            {t('badges.viewCollection', { defaultValue: 'View Badge Collection' })}
          </button>
        </div>
      }
    >
      <div className="relative flex flex-col items-center text-center space-y-4 py-4 overflow-hidden">
        {/* Subtle Confetti Particles (skipped if reduce motion) */}
        {!reduceMotion && (
          <div className="absolute inset-0 pointer-events-none overflow-hidden" aria-hidden="true">
            {Array.from({ length: 18 }).map((_, i) => {
              const left = `${(i * 19) % 100}%`;
              const delay = `${(i * 0.15).toFixed(2)}s`;
              const colors = ['bg-amber-400', 'bg-emerald-400', 'bg-teal-400', 'bg-yellow-300', 'bg-sky-400'];
              const color = colors[i % colors.length];
              return (
                <span
                  key={i}
                  className={`absolute w-2 h-2 rounded-full ${color} opacity-80 animate-bounce`}
                  style={{
                    left,
                    top: `${(i * 12) % 60}%`,
                    animationDelay: delay,
                    animationDuration: '2.5s',
                  }}
                />
              );
            })}
          </div>
        )}

        {/* Animated Badge Icon with Glowing Ring */}
        <div className="relative my-2">
          <div
            className={`w-28 h-28 rounded-3xl bg-gradient-to-tr ${tier.color} text-white flex items-center justify-center shadow-2xl relative z-10 ${
              reduceMotion ? '' : 'animate-bounce'
            } ring-4 ring-amber-400/60 shadow-glow`}
          >
            <Icon className="w-14 h-14" />
          </div>

          <div className="absolute -bottom-2.5 left-1/2 -translate-x-1/2 z-20">
            <span
              className={`px-3 py-0.5 rounded-full text-[10px] font-black uppercase tracking-wider shadow-md ${tier.badgeColor}`}
            >
              {translateTier(newBadge.tier)}
            </span>
          </div>
        </div>

        {/* Congratulations Banner */}
        <div className="space-y-1.5 pt-2 relative z-10">
          <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-amber-100 text-amber-900 text-xs font-black">
            <Sparkles className="w-3.5 h-3.5 text-amber-600" />
            <span>{t('badges.congratulations', { defaultValue: 'Congratulations!' })}</span>
          </div>
          <h3 className="text-2xl font-black text-slate-900 tracking-tight">
            {badgeTitle}
          </h3>
          <p className="text-xs text-slate-600 max-w-xs leading-relaxed">
            {badgeDescription}
          </p>
        </div>

        {/* XP Award Pill */}
        <div className="bg-gradient-to-r from-amber-50 to-yellow-50 border border-amber-200 px-5 py-3 rounded-2xl flex items-center gap-3 relative z-10 shadow-xs">
          <div className="w-9 h-9 rounded-xl bg-amber-400 text-amber-950 flex items-center justify-center font-black">
            <Zap className="w-5 h-5 fill-amber-950" />
          </div>
          <div className="text-left">
            <span className="text-[10px] font-bold uppercase tracking-wider text-amber-800">
              {t('badges.ecoXpEarned', { defaultValue: 'XP Reward Added' })}
            </span>
            <p className="text-base font-black text-slate-900">
              +{newBadge.xpReward || 50} <span className="text-xs font-bold text-amber-700">XP</span>
            </p>
          </div>
        </div>
      </div>
    </Modal>
  );
};

export default CelebrationModal;
