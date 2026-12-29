import React from 'react';
import { useTranslation } from 'react-i18next';
import Card from '../common/Card';
import ProgressBar from '../common/ProgressBar';
import {
  Trees,
  Car,
  Smartphone,
  Fuel,
  Award,
  Sparkles,
  TrendingDown,
  ShieldCheck,
} from 'lucide-react';

const EcoProgress = ({
  ecoScore = 88,
  reductionPercent = 28,
  equivalents = {},
  totalEmissions = 0,
}) => {
  const { t } = useTranslation();

  return (
    <div className="space-y-6">
      {/* Environmental Progress Header Card */}
      <Card
        variant="forest"
        className="relative overflow-hidden"
      >
        {/* Decorative background glow */}
        <div className="absolute -right-12 -top-12 w-48 h-48 rounded-full bg-emerald-500/20 blur-3xl pointer-events-none" />

        <div className="flex flex-col md:flex-row items-start md:items-center justify-between gap-6">
          <div className="space-y-2 max-w-md">
            <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-emerald-800/80 border border-emerald-700/60 text-emerald-300 text-xs font-semibold">
              <Sparkles className="w-3.5 h-3.5" />
              <span>{t('ecoProgress.environmentalPerformance')}</span>
            </div>
            <h2 className="text-2xl font-bold text-white tracking-tight">
              {t('ecoProgress.reducingFaster', { percent: reductionPercent })}
            </h2>
            <p className="text-xs text-emerald-200/80 leading-relaxed">
              {t('ecoProgress.paceDescription')}
            </p>
          </div>

          {/* Eco Score Circular Widget */}
          <div className="flex items-center gap-4 bg-emerald-900/60 border border-emerald-700/50 p-4 rounded-2xl backdrop-blur-md">
            <div className="w-16 h-16 rounded-2xl bg-gradient-to-tr from-emerald-500 to-teal-400 flex flex-col items-center justify-center text-white shadow-glow">
              <span className="text-2xl font-black">{ecoScore}</span>
              <span className="text-[9px] uppercase font-bold tracking-widest text-emerald-950">
                {t('ecoProgress.score')}
              </span>
            </div>
            <div>
              <div className="flex items-center gap-1.5 text-emerald-300 font-semibold text-sm">
                <ShieldCheck className="w-4 h-4 text-emerald-400" />
                <span>{t('ecoProgress.tierGuardian')}</span>
              </div>
              <p className="text-[11px] text-emerald-200/70 mt-0.5">
                {t('ecoProgress.topCommunity')}
              </p>
            </div>
          </div>
        </div>

        {/* Milestone Progress Bar */}
        <div className="mt-6 pt-5 border-t border-emerald-800/60">
          <div className="flex items-center justify-between text-xs font-semibold text-emerald-200 mb-2">
            <span>{t('ecoProgress.milestoneTitle')}</span>
            <span className="text-emerald-300">{t('ecoProgress.milestoneCompleted')}</span>
          </div>
          <div className="w-full bg-emerald-950/80 rounded-full h-3 overflow-hidden p-0.5 border border-emerald-800/60">
            <div
              className="h-full rounded-full bg-gradient-to-r from-emerald-500 via-teal-400 to-emerald-300 transition-all duration-1000"
              style={{ width: '72%' }}
            />
          </div>
          <div className="flex justify-between items-center text-[11px] text-emerald-300/60 mt-1.5">
            <span>{t('ecoProgress.baseline')}</span>
            <span>{t('ecoProgress.target')}</span>
          </div>
        </div>
      </Card>

      {/* Tangible Carbon Equivalencies Grid */}
      <div>
        <div className="flex items-center justify-between mb-3 px-1">
          <h3 className="text-sm font-bold uppercase tracking-wider text-slate-700">
            {t('ecoProgress.realWorldImpact')}
          </h3>
          <span className="text-xs text-slate-400">
            {t('ecoProgress.basedOnEmissions')} ({totalEmissions} {t('common.kgCO2e')})
          </span>
        </div>

        <div className="grid grid-cols-2 lg:grid-cols-4 gap-3.5">
          {/* Trees needed */}
          <div className="bg-white p-4 rounded-2xl border border-slate-200/80 shadow-sm flex items-start gap-3 hover:shadow-card transition-all">
            <div className="p-2.5 rounded-xl bg-emerald-50 text-emerald-700 border border-emerald-100">
              <Trees className="w-5 h-5" />
            </div>
            <div>
              <p className="text-xs text-slate-500 font-medium">{t('ecoProgress.treesToOffset')}</p>
              <p className="text-lg font-bold text-slate-900 mt-0.5">
                {equivalents.treesNeeded || 1.8}{' '}
                <span className="text-xs font-normal text-slate-500">{t('ecoProgress.treesPerYear')}</span>
              </p>
              <p className="text-[10px] text-slate-400 mt-0.5">{t('ecoProgress.forestAbsorption')}</p>
            </div>
          </div>

          {/* Car km */}
          <div className="bg-white p-4 rounded-2xl border border-slate-200/80 shadow-sm flex items-start gap-3 hover:shadow-card transition-all">
            <div className="p-2.5 rounded-xl bg-sky-50 text-sky-700 border border-sky-100">
              <Car className="w-5 h-5" />
            </div>
            <div>
              <p className="text-xs text-slate-500 font-medium">{t('ecoProgress.carTravel')}</p>
              <p className="text-lg font-bold text-slate-900 mt-0.5">
                {equivalents.carKmEquivalent || 205}{' '}
                <span className="text-xs font-normal text-slate-500">{t('units.km')}</span>
              </p>
              <p className="text-[10px] text-slate-400 mt-0.5">{t('ecoProgress.standardDrive')}</p>
            </div>
          </div>

          {/* Phone charges */}
          <div className="bg-white p-4 rounded-2xl border border-slate-200/80 shadow-sm flex items-start gap-3 hover:shadow-card transition-all">
            <div className="p-2.5 rounded-xl bg-amber-50 text-amber-700 border border-amber-100">
              <Smartphone className="w-5 h-5" />
            </div>
            <div>
              <p className="text-xs text-slate-500 font-medium">{t('ecoProgress.phoneCharges')}</p>
              <p className="text-lg font-bold text-slate-900 mt-0.5">
                {(equivalents.smartphoneCharges || 4800).toLocaleString()}{' '}
                <span className="text-xs font-normal text-slate-500">{t('ecoProgress.times')}</span>
              </p>
              <p className="text-[10px] text-slate-400 mt-0.5">{t('ecoProgress.phoneFullCharge')}</p>
            </div>
          </div>

          {/* Gasoline */}
          <div className="bg-white p-4 rounded-2xl border border-slate-200/80 shadow-sm flex items-start gap-3 hover:shadow-card transition-all">
            <div className="p-2.5 rounded-xl bg-purple-50 text-purple-700 border border-purple-100">
              <Fuel className="w-5 h-5" />
            </div>
            <div>
              <p className="text-xs text-slate-500 font-medium">{t('ecoProgress.gasolineEq')}</p>
              <p className="text-lg font-bold text-slate-900 mt-0.5">
                {equivalents.gasolineLiters || 17.2}{' '}
                <span className="text-xs font-normal text-slate-500">{t('ecoProgress.liters')}</span>
              </p>
              <p className="text-[10px] text-slate-400 mt-0.5">{t('ecoProgress.fossilFuelBurned')}</p>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};

export default EcoProgress;
