import React from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router-dom';
import {
  CheckCircle2,
  SkipForward,
  AlertCircle,
  ChevronLeft,
  ChevronRight,
  ExternalLink,
  History,
  RefreshCw,
} from 'lucide-react';
import { translateUnit } from '../../utils/dynamicTranslation';

const STATUS_BADGE = {
  LOGGED: {
    labelKey: 'routines.historyStatus.autoLogged',
    defaultLabel: 'Automatically Logged',
    className: 'bg-emerald-50 text-emerald-800 border-emerald-200',
    Icon: CheckCircle2,
  },
  SKIPPED: {
    labelKey: 'routines.historyStatus.skipped',
    defaultLabel: 'Skipped',
    className: 'bg-amber-50 text-amber-800 border-amber-200',
    Icon: SkipForward,
  },
  FAILED: {
    labelKey: 'routines.historyStatus.failed',
    defaultLabel: 'Failed',
    className: 'bg-rose-50 text-rose-800 border-rose-200',
    Icon: AlertCircle,
  },
};

const RoutineHistoryTable = ({
  history,
  loading,
  statusFilter,
  onStatusFilterChange,
  onPageChange,
}) => {
  const { t } = useTranslation();
  const items = history?.items || [];
  const totalPages = history?.totalPages || 0;
  const page = history?.page || 0;

  return (
    <div className="bg-white rounded-2xl border border-slate-200/90 shadow-sm overflow-hidden">
      <div className="px-6 py-4 border-b border-slate-100 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div className="flex items-center gap-2.5">
          <div className="p-2 rounded-xl bg-emerald-50 text-emerald-700 border border-emerald-100">
            <History className="w-4 h-4" />
          </div>
          <div>
            <h2 className="text-base font-bold text-slate-900">
              {t('routines.historyTitle', { defaultValue: 'Routine Execution History' })}
            </h2>
            <p className="text-xs text-slate-500">
              {t('routines.historySubtitle', {
                defaultValue: 'Track automatically logged, skipped, and failed scheduled activities.',
              })}
            </p>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-1.5">
          {['ALL', 'LOGGED', 'SKIPPED', 'FAILED'].map((st) => (
            <button
              key={st}
              type="button"
              onClick={() => onStatusFilterChange(st)}
              className={`px-3 py-1 rounded-lg text-xs font-semibold transition-all border ${
                statusFilter === st
                  ? 'bg-emerald-700 text-white border-emerald-700 shadow-xs'
                  : 'bg-slate-50 text-slate-600 border-slate-200 hover:bg-slate-100'
              }`}
            >
              {st === 'ALL'
                ? t('common.all', { defaultValue: 'All' })
                : t(STATUS_BADGE[st].labelKey, { defaultValue: STATUS_BADGE[st].defaultLabel })}
            </button>
          ))}
        </div>
      </div>

      {loading ? (
        <div className="py-12 flex flex-col items-center gap-2 text-slate-500 text-xs">
          <RefreshCw className="w-5 h-5 text-emerald-600 animate-spin" />
          <span>{t('common.loading')}</span>
        </div>
      ) : items.length === 0 ? (
        <div className="py-12 px-4 text-center text-sm text-slate-500">
          {t('routines.noHistory', {
            defaultValue: 'No routine executions recorded yet. Scheduled logs will appear here automatically.',
          })}
        </div>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs sm:text-sm border-collapse">
            <thead className="bg-slate-50 text-[11px] font-bold uppercase tracking-wider text-slate-500 border-b border-slate-200/80">
              <tr>
                <th className="py-3 px-4 sm:px-6">{t('routines.fields.name', { defaultValue: 'Routine Name' })}</th>
                <th className="py-3 px-4">{t('common.date', { defaultValue: 'Date' })}</th>
                <th className="py-3 px-4">{t('routines.fields.quantity', { defaultValue: 'Quantity' })}</th>
                <th className="py-3 px-4">{t('common.kgCO2e', { defaultValue: 'CO₂e' })}</th>
                <th className="py-3 px-4">{t('common.status', { defaultValue: 'Status' })}</th>
                <th className="py-3 px-4 sm:px-6 text-right">{t('common.view', { defaultValue: 'Activity' })}</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {items.map((item) => {
                const meta = STATUS_BADGE[item.status] || STATUS_BADGE.LOGGED;
                const StatusIcon = meta.Icon;
                return (
                  <tr key={item.id} className="hover:bg-slate-50/70 transition-colors">
                    <td className="py-3.5 px-4 sm:px-6 font-semibold text-slate-900">
                      <div>{item.routineName}</div>
                      {item.errorMessage && (
                        <p className="text-[11px] text-rose-600 font-normal mt-0.5 max-w-xs truncate" title={item.errorMessage}>
                          {item.errorMessage}
                        </p>
                      )}
                    </td>
                    <td className="py-3.5 px-4 text-slate-600 whitespace-nowrap">{item.scheduledDate}</td>
                    <td className="py-3.5 px-4 text-slate-700 whitespace-nowrap">
                      {Number(item.quantity).toString()} {translateUnit(item.unit)}
                    </td>
                    <td className="py-3.5 px-4 font-bold text-slate-900 whitespace-nowrap">
                      {item.co2eKg != null ? `${Number(item.co2eKg).toFixed(2)} ${t('units.kg')}` : '—'}
                    </td>
                    <td className="py-3.5 px-4 whitespace-nowrap">
                      <span className={`inline-flex items-center gap-1 text-[11px] font-bold px-2.5 py-0.5 rounded-full border ${meta.className}`}>
                        <StatusIcon className="w-3 h-3" />
                        {t(meta.labelKey, { defaultValue: meta.defaultLabel })}
                      </span>
                    </td>
                    <td className="py-3.5 px-4 sm:px-6 text-right whitespace-nowrap">
                      {item.activityLogId ? (
                        <Link
                          to="/activities"
                          className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-700 hover:text-emerald-900 hover:underline"
                        >
                          <span>{t('routines.manageInActivities', { defaultValue: 'View / Edit' })}</span>
                          <ExternalLink className="w-3 h-3" />
                        </Link>
                      ) : (
                        <span className="text-xs text-slate-400">—</span>
                      )}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      {/* Pagination */}
      {totalPages > 1 && (
        <div className="px-6 py-3 border-t border-slate-100 bg-slate-50/50 flex items-center justify-between text-xs text-slate-600">
          <span>
            {t('routines.pagination', {
              page: page + 1,
              totalPages,
              count: history.totalElements,
              defaultValue: `Page ${page + 1} of ${totalPages} (${history.totalElements} records)`,
            })}
          </span>
          <div className="flex items-center gap-2">
            <button
              type="button"
              disabled={page <= 0 || loading}
              onClick={() => onPageChange(page - 1)}
              className="p-1.5 rounded-lg border border-slate-200 bg-white hover:bg-slate-100 disabled:opacity-40"
            >
              <ChevronLeft className="w-4 h-4" />
            </button>
            <button
              type="button"
              disabled={page >= totalPages - 1 || loading}
              onClick={() => onPageChange(page + 1)}
              className="p-1.5 rounded-lg border border-slate-200 bg-white hover:bg-slate-100 disabled:opacity-40"
            >
              <ChevronRight className="w-4 h-4" />
            </button>
          </div>
        </div>
      )}
    </div>
  );
};

export default RoutineHistoryTable;
