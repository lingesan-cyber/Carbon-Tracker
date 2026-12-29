import React from 'react';
import { useTranslation } from 'react-i18next';
import {
  Calendar,
  Clock,
  Eye,
  TrendingDown,
  Layers,
  Sparkles,
  Inbox,
  RefreshCw,
} from 'lucide-react';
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

export const RecommendationHistoryTable = ({
  historyList = [],
  loading = false,
  onSelectHistory,
  currentLang = 'en',
}) => {
  const { t } = useTranslation();

  if (loading) {
    return (
      <div className="bg-white rounded-2xl border border-slate-200/80 p-8 text-center shadow-sm">
        <RefreshCw className="w-6 h-6 text-emerald-600 animate-spin mx-auto mb-2" />
        <p className="text-sm text-slate-500">{t('common.loading', { defaultValue: 'Loading history...' })}</p>
      </div>
    );
  }

  if (!historyList || historyList.length === 0) {
    return (
      <div className="bg-white rounded-2xl border border-slate-200/80 p-8 text-center shadow-sm">
        <div className="w-12 h-12 rounded-xl bg-slate-50 border border-slate-200 flex items-center justify-center mx-auto mb-3 text-slate-400">
          <Inbox className="w-6 h-6" />
        </div>
        <h4 className="text-sm font-bold text-slate-800">
          {t('aiRecommendations.historyEmpty', { defaultValue: 'No Historical Recommendations Found' })}
        </h4>
        <p className="text-xs text-slate-500 mt-1 max-w-md mx-auto">
          {t('aiRecommendations.historyEmptyDesc', {
            defaultValue: 'Generate your first AI recommendation above to start saving historical snapshots.',
          })}
        </p>
      </div>
    );
  }

  return (
    <div className="bg-white rounded-2xl border border-slate-200/80 shadow-sm overflow-hidden">
      <div className="overflow-x-auto">
        <table className="w-full text-left text-sm text-slate-600 border-collapse">
          <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500 border-b border-slate-200/80">
            <tr>
              <th className="py-3.5 px-4 sm:px-6">{t('aiRecommendations.date', { defaultValue: 'Generated At' })}</th>
              <th className="py-3.5 px-4">{t('aiRecommendations.analysisPeriod', { defaultValue: 'Analysis Window' })}</th>
              <th className="py-3.5 px-4">{t('aiRecommendations.thirtyDayEmissions', { defaultValue: 'Emissions' })}</th>
              <th className="py-3.5 px-4">{t('aiRecommendations.count', { defaultValue: 'Actions' })}</th>
              <th className="py-3.5 px-4">{t('aiRecommendations.potentialMonthlyReduction', { defaultValue: 'Potential Reduction' })}</th>
              <th className="py-3.5 px-4 sm:px-6 text-right">{t('aiRecommendations.actions', { defaultValue: 'Action' })}</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {historyList.map((item) => {
              const potentialKg = Number(item.totalPotentialReductionKg || 0);
              const potentialPct = Number(item.totalPotentialReductionPercentage || 0);
              const emissionsKg = Number(item.totalEmissionsKg || 0);

              return (
                <tr key={item.id} className="hover:bg-slate-50/70 transition-colors">
                  <td className="py-4 px-4 sm:px-6">
                    <div className="font-semibold text-slate-900 flex items-center gap-1.5">
                      <Clock className="w-3.5 h-3.5 text-slate-400" />
                      <span>{formatDateTime(item.createdAt, currentLang)}</span>
                    </div>
                    {item.language && (
                      <span className="text-[11px] text-slate-400 uppercase font-mono mt-0.5 block">
                        {item.language}
                      </span>
                    )}
                  </td>
                  <td className="py-4 px-4 text-xs text-slate-600 whitespace-nowrap">
                    {formatDateOnly(item.startDate, currentLang)} – {formatDateOnly(item.endDate, currentLang)}
                  </td>
                  <td className="py-4 px-4 font-semibold text-slate-800 whitespace-nowrap">
                    {emissionsKg.toFixed(1)} {t('common.kgCO2e', { defaultValue: 'kg CO₂e' })}
                  </td>
                  <td className="py-4 px-4">
                    <span className="inline-flex items-center gap-1 text-xs font-semibold px-2 py-0.5 rounded-full bg-slate-100 text-slate-700">
                      <Sparkles className="w-3 h-3 text-emerald-600" />
                      {item.recommendationsCount} {t('aiRecommendations.tips', { defaultValue: 'suggestions' })}
                    </span>
                  </td>
                  <td className="py-4 px-4 whitespace-nowrap">
                    {potentialKg > 0 ? (
                      <span className="inline-flex items-center gap-1 text-xs font-bold text-emerald-700 bg-emerald-50 px-2 py-0.5 rounded-full border border-emerald-200">
                        <TrendingDown className="w-3 h-3" />
                        {potentialKg.toFixed(1)} {t('units.kg')}{potentialPct > 0 ? ` (${potentialPct.toFixed(1)}%)` : ''}
                      </span>
                    ) : (
                      <span className="text-xs text-slate-400">0.0 {t('units.kg')}</span>
                    )}
                  </td>
                  <td className="py-4 px-4 sm:px-6 text-right whitespace-nowrap">
                    <Button
                      variant="outline"
                      size="sm"
                      icon={Eye}
                      onClick={() => onSelectHistory(item.id)}
                      className="hover:border-emerald-500 hover:text-emerald-700 text-xs py-1 px-2.5"
                    >
                      {t('aiRecommendations.viewSnapshot', { defaultValue: 'View Snapshot' })}
                    </Button>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    </div>
  );
};

export default RecommendationHistoryTable;
