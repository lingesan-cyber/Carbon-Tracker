import React, { useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router-dom';
import {
  X,
  Clock,
  Calendar,
  Sparkles,
  Flame,
  TrendingDown,
  Layers,
} from 'lucide-react';
import RecommendationCard from './RecommendationCard';
import Button from '../common/Button';
import { formatLocalizedDate } from '../../utils/dynamicTranslation';

const formatDateTime = (dateString) => {
  if (!dateString) return '';
  return formatLocalizedDate(dateString, {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
};

const formatDateOnly = (dateString) => {
  if (!dateString) return '';
  return formatLocalizedDate(dateString, {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
  });
};

export const HistoryDetailModal = ({
  snapshot,
  onClose,
  currentLang = 'en',
  onCreateGoal,
  isGoalCreated,
  creatingGoalTitle,
}) => {
  const { t } = useTranslation();
  const navigate = useNavigate();

  useEffect(() => {
    const handleKeyDown = (e) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [onClose]);

  if (!snapshot) return null;

  const totalEmissions = Number(snapshot.totalEmissionsKg || 0);
  const rawReductionKg = Number(snapshot.totalPotentialReductionKg || 0);
  const potentialReductionKg = Number.isFinite(rawReductionKg) && rawReductionKg > 0
    ? (totalEmissions > 0 ? Math.min(rawReductionKg, totalEmissions) : 0)
    : 0;
  const rawReductionPct = Number(snapshot.totalPotentialReductionPercentage || 0);
  const potentialReductionPct = potentialReductionKg > 0 && Number.isFinite(rawReductionPct) && rawReductionPct > 0
    ? Math.min(100, rawReductionPct)
    : 0;
  const recommendations = snapshot.recommendations || [];

  return (
    <div className="fixed inset-0 z-50 overflow-y-auto bg-slate-900/60 backdrop-blur-sm flex items-center justify-center p-4 sm:p-6 animate-fade-in">
      <div
        className="relative bg-white rounded-3xl max-w-5xl w-full max-h-[90vh] overflow-y-auto shadow-2xl border border-slate-200"
        role="dialog"
        aria-modal="true"
      >
        {/* Modal Sticky Header */}
        <div className="sticky top-0 z-10 bg-white/95 backdrop-blur-md px-6 py-5 border-b border-slate-200/80 flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-2xl bg-emerald-50 text-emerald-700 border border-emerald-200 flex items-center justify-center shadow-sm">
              <Sparkles className="w-5 h-5 text-emerald-600" />
            </div>
            <div>
              <h3 className="text-lg font-bold text-slate-900">
                {t('aiRecommendations.modalTitle', { defaultValue: 'Historical Recommendation Snapshot' })}
              </h3>
              <p className="text-xs text-slate-500 flex items-center gap-1.5 mt-0.5">
                <Clock className="w-3.5 h-3.5 text-slate-400" />
                <span>
                  {t('aiRecommendations.recordedAt', { defaultValue: 'Recorded on' })}{' '}
                  {formatDateTime(snapshot.generatedAt || snapshot.createdAt, currentLang)}
                </span>
              </p>
            </div>
          </div>

          <button
            type="button"
            onClick={onClose}
            className="p-2 rounded-xl text-slate-400 hover:text-slate-600 hover:bg-slate-100 transition-colors"
            aria-label={t('common.close', { defaultValue: 'Close' })}
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Modal Content */}
        <div className="p-6 sm:p-8 space-y-6">
          {/* Key Metrics Row */}
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <div className="p-4 rounded-2xl bg-slate-50 border border-slate-200/80">
              <span className="text-xs font-semibold uppercase tracking-wider text-slate-500 block">
                {t('aiRecommendations.analysisPeriod', { defaultValue: 'Analysis Window' })}
              </span>
              <p className="text-sm font-bold text-slate-900 mt-1 flex items-center gap-1.5">
                <Calendar className="w-4 h-4 text-emerald-600" />
                {formatDateOnly(snapshot.analysisStartDate || snapshot.startDate, currentLang)} –{' '}
                {formatDateOnly(snapshot.analysisEndDate || snapshot.endDate, currentLang)}
              </p>
            </div>

            <div className="p-4 rounded-2xl bg-slate-50 border border-slate-200/80">
              <span className="text-xs font-semibold uppercase tracking-wider text-slate-500 block">
                {t('aiRecommendations.totalEmissionsPeriod', { defaultValue: 'Total Footprint' })}
              </span>
              <p className="text-lg font-bold text-slate-900 mt-1 flex items-baseline gap-1">
                <Flame className="w-4 h-4 text-amber-600 self-center" />
                <span>{totalEmissions.toFixed(1)}</span>
                <span className="text-xs font-semibold text-slate-500">{t('common.kgCO2e', { defaultValue: 'kg CO₂e' })}</span>
              </p>
            </div>

            <div className="p-4 rounded-2xl bg-emerald-50 border border-emerald-200">
              <span className="text-xs font-semibold uppercase tracking-wider text-emerald-800 block">
                {t('aiRecommendations.potentialReduction', { defaultValue: 'Potential Monthly Reduction' })}
              </span>
              <p className="text-lg font-bold text-emerald-950 mt-1 flex items-baseline gap-1">
                <TrendingDown className="w-4 h-4 text-emerald-600 self-center" />
                <span>{potentialReductionKg.toFixed(1)}</span>
                <span className="text-xs font-semibold text-emerald-800">
                  {t('common.kgCO2e', { defaultValue: 'kg CO₂e' })}
                  {potentialReductionKg > 0 && potentialReductionPct > 0 ? ` (${potentialReductionPct.toFixed(1)}%)` : ''}
                </span>
              </p>
            </div>
          </div>

          {/* AI Summary */}
          {snapshot.aiSummary && (
            <div className="p-4 rounded-2xl bg-emerald-50/70 border border-emerald-200/80 text-sm text-slate-700 leading-relaxed">
              <span className="font-bold text-emerald-950 block mb-1">
                {t('aiRecommendations.aiSummary', { defaultValue: 'AI Analysis Summary:' })}
              </span>
              <p>{snapshot.aiSummary}</p>
            </div>
          )}

          {/* Recommendations Grid */}
          <div className="space-y-3">
            <h4 className="text-sm font-bold text-slate-900 uppercase tracking-wider text-slate-500">
              {t('aiRecommendations.personalizedInsights', { defaultValue: 'Recommendations Stored in Snapshot' })} ({recommendations.length})
            </h4>

            {recommendations.length > 0 ? (
              <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
                {recommendations.map((rec, idx) => (
                  <RecommendationCard
                    key={idx}
                    recommendation={rec}
                    isGoalCreated={isGoalCreated ? isGoalCreated(rec) : false}
                    isCreating={creatingGoalTitle === rec.activityName}
                    onCreateGoal={onCreateGoal}
                    onViewGoals={() => {
                      onClose();
                      navigate('/goals');
                    }}
                  />
                ))}
              </div>
            ) : (
              <p className="text-sm text-slate-500 italic">
                {t('aiRecommendations.noRecommendationsYet', { defaultValue: 'No recommendations found in this snapshot.' })}
              </p>
            )}
          </div>
        </div>

        {/* Modal Footer */}
        <div className="px-6 py-4 bg-slate-50 border-t border-slate-200/80 flex justify-end">
          <Button variant="outline" onClick={onClose}>
            {t('common.close', { defaultValue: 'Close' })}
          </Button>
        </div>
      </div>
    </div>
  );
};

export default HistoryDetailModal;
