import React, { useEffect, useMemo, useState } from 'react';
import { createPortal } from 'react-dom';
import { useTranslation } from 'react-i18next';
import {
  X,
  Mail,
  Calendar,
  Activity,
  FileSpreadsheet,
  Download,
  Car,
  Zap,
  Utensils,
  Trash2,
  ShoppingBag,
  Layers,
  TrendingUp,
} from 'lucide-react';
import {
  AreaChart,
  Area,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  ResponsiveContainer,
} from 'recharts';
import Button from '../common/Button';
import { CATEGORIES } from '../../utils/constants';
import { translateCategory, translateActivityType, translateUnit } from '../../utils/dynamicTranslation';
import { formatDate, formatEmission, parseLocalDate } from '../../utils/emissionCalculator';

const CATEGORY_ICON_MAP = {
  TRANSPORTATION: Car,
  ENERGY: Zap,
  FOOD: Utensils,
  WASTE: Trash2,
  SHOPPING: ShoppingBag,
};

const getInitials = (name, email) => {
  if (name && name.trim()) {
    const parts = name.trim().split(/\s+/);
    if (parts.length >= 2) return (parts[0][0] + parts[1][0]).toUpperCase();
    return name.slice(0, 2).toUpperCase();
  }
  return email ? email.slice(0, 2).toUpperCase() : 'U';
};

const csvEscape = (value) => {
  const str = String(value ?? '');
  if (/[",\n\r]/.test(str)) {
    return `"${str.replace(/"/g, '""')}"`;
  }
  return str;
};

const STATUS_BADGE = {
  ACTIVE: { labelKey: 'admin.userActivity.status.active', className: 'bg-emerald-50 text-emerald-800 border-emerald-200', dot: 'bg-emerald-600' },
  RECENT: { labelKey: 'admin.userActivity.status.recent', className: 'bg-slate-100 text-slate-700 border-slate-200', dot: 'bg-slate-500' },
  INACTIVE: { labelKey: 'admin.userActivity.status.inactive', className: 'bg-slate-50 text-slate-500 border-slate-200', dot: 'bg-slate-300' },
};

const UserActivityDrawer = ({
  user,
  onClose,
  onExportExcel,
  isExportingExcel = false,
  initialFrom = '',
  initialTo = '',
  initialCategory = 'ALL',
}) => {
  const { t } = useTranslation();
  const [fromDate, setFromDate] = useState(initialFrom);
  const [toDate, setToDate] = useState(initialTo);
  const [category, setCategory] = useState(initialCategory);

  const getActivityLabel = (activityType) => {
    if (!activityType) return t('admin.userActivity.unspecifiedActivity');
    return translateActivityType(activityType);
  };

  const getCategoryLabel = (catKey) => {
    const upper = (catKey || 'OTHER').toUpperCase();
    const fallback = translateCategory(upper) || (upper.charAt(0) + upper.slice(1).toLowerCase());
    return t(`categories.${upper}`, { defaultValue: fallback });
  };

  useEffect(() => {
    setFromDate(initialFrom);
    setToDate(initialTo);
    setCategory(initialCategory);
  }, [user?.userId, initialFrom, initialTo, initialCategory]);

  useEffect(() => {
    if (!user) return undefined;
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    const onKeyDown = (e) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => {
      document.body.style.overflow = prevOverflow;
      window.removeEventListener('keydown', onKeyDown);
    };
  }, [user, onClose]);

  const filteredActivities = useMemo(() => {
    if (!user?.allActivities) return [];
    const fromTime = fromDate ? parseLocalDate(fromDate)?.getTime() : null;
    const toTime = toDate ? parseLocalDate(toDate)?.getTime() : null;

    return user.allActivities
      .filter((act) => {
        if (category !== 'ALL' && (act.category || '').toUpperCase() !== category) return false;
        const dTime = act.logDate ? parseLocalDate(act.logDate)?.getTime() : null;
        if (fromTime != null && (dTime == null || dTime < fromTime)) return false;
        if (toTime != null && (dTime == null || dTime > toTime)) return false;
        return true;
      })
      .sort((a, b) => (parseLocalDate(b.logDate)?.getTime() || 0) - (parseLocalDate(a.logDate)?.getTime() || 0));
  }, [user, fromDate, toDate, category]);

  const summary = useMemo(() => {
    const totalEmissions = filteredActivities.reduce((sum, a) => sum + (Number(a.co2eKg) || 0), 0);
    const activeDays = new Set(filteredActivities.map((a) => a.logDate).filter(Boolean)).size;
    const byCategory = new Map();
    const byDate = new Map();

    filteredActivities.forEach((act) => {
      const cat = (act.category || 'OTHER').toUpperCase();
      const val = Number(act.co2eKg) || 0;
      const existingCat = byCategory.get(cat) || { key: cat, emissions: 0, count: 0 };
      existingCat.emissions += val;
      existingCat.count += 1;
      byCategory.set(cat, existingCat);

      if (act.logDate) {
        byDate.set(act.logDate, (byDate.get(act.logDate) || 0) + val);
      }
    });

    const categories = Array.from(byCategory.values()).sort((a, b) => b.emissions - a.emissions);
    const trend = Array.from(byDate.entries())
      .sort(([a], [b]) => a.localeCompare(b))
      .map(([date, emissions]) => ({
        date: date.slice(5), // MM-DD
        fullDate: date,
        emissions: Number(emissions.toFixed(2)),
      }));

    return {
      totalEmissions: Number(totalEmissions.toFixed(2)),
      totalActivities: filteredActivities.length,
      activeDays,
      avgPerActivity: filteredActivities.length > 0 ? totalEmissions / filteredActivities.length : 0,
      categories,
      trend,
    };
  }, [filteredActivities]);

  const handleExportCsv = () => {
    if (!user || filteredActivities.length === 0) return;
    const header = [
      t('admin.userActivity.drawer.csvHeaders.activityName'),
      t('admin.userActivity.drawer.csvHeaders.category'),
      t('admin.userActivity.drawer.csvHeaders.date'),
      t('admin.userActivity.drawer.csvHeaders.quantity'),
      t('admin.userActivity.drawer.csvHeaders.unit'),
      t('admin.userActivity.drawer.csvHeaders.co2eKg'),
    ];
    const rows = filteredActivities.map((act) => [
      getActivityLabel(act.activityType),
      getCategoryLabel(act.category),
      act.logDate || '',
      act.quantity ?? '',
      act.unit || '',
      Number(act.co2eKg || 0).toFixed(4),
    ]);
    const csv = [header, ...rows].map((row) => row.map(csvEscape).join(',')).join('\r\n');
    const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement('a');
    const safeName = (user.userName || 'user').replace(/[^a-z0-9_-]+/gi, '_');
    anchor.href = url;
    anchor.download = `${safeName}_activities.csv`;
    document.body.appendChild(anchor);
    anchor.click();
    anchor.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  };

  if (!user) return null;
  const badge = STATUS_BADGE[user.status] || STATUS_BADGE.INACTIVE;

  return createPortal(
    <div
      className="fixed inset-0 z-[9990] flex justify-end bg-slate-900/45 backdrop-blur-[2px] animate-fade-in"
      onClick={onClose}
    >
      <aside
        role="dialog"
        aria-modal="true"
        aria-label={t('admin.userActivity.drawer.ariaLabel', { name: user.userName })}
        className="relative flex h-full w-full max-w-3xl flex-col bg-white shadow-2xl border-l border-slate-200 overflow-hidden"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="border-b border-slate-200 bg-white px-6 py-4 flex-shrink-0">
          <div className="flex items-start justify-between gap-4">
            <div className="flex items-center gap-3.5 min-w-0">
              <div className="flex h-11 w-11 flex-shrink-0 items-center justify-center rounded-xl bg-slate-100 border border-slate-200 text-sm font-bold text-slate-700">
                {getInitials(user.userName, user.userEmail)}
              </div>
              <div className="min-w-0">
                <div className="flex flex-wrap items-center gap-2">
                  <h2 className="text-lg font-bold text-slate-900 truncate">{user.userName}</h2>
                  <span
                    className={`inline-flex items-center gap-1.5 rounded-full border px-2 py-0.5 text-[11px] font-semibold ${badge.className}`}
                  >
                    <span className={`h-1.5 w-1.5 rounded-full ${badge.dot}`} />
                    {t(badge.labelKey)}
                  </span>
                </div>
                <p className="mt-0.5 flex items-center gap-1.5 text-xs text-slate-500 truncate">
                  <Mail className="h-3.5 w-3.5 text-slate-400 flex-shrink-0" />
                  <span className="truncate">{user.userEmail}</span>
                </p>
              </div>
            </div>

            <button
              type="button"
              onClick={onClose}
              aria-label={t('admin.userActivity.drawer.closeAria')}
              className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-700 transition-colors"
            >
              <X className="h-5 w-5" />
            </button>
          </div>

          {/* Export Actions */}
          <div className="mt-4 flex flex-wrap items-center justify-between gap-2">
            <div className="flex flex-wrap items-center gap-2">
              <input
                type="date"
                value={fromDate}
                max={toDate || undefined}
                onChange={(e) => setFromDate(e.target.value)}
                aria-label={t('admin.userActivity.drawer.fromDateAria')}
                className="rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1.5 text-xs text-slate-700 focus:border-emerald-700 focus:bg-white focus:outline-none"
              />
              <span className="text-xs text-slate-400">{t('admin.userActivity.drawer.to')}</span>
              <input
                type="date"
                value={toDate}
                min={fromDate || undefined}
                onChange={(e) => setToDate(e.target.value)}
                aria-label={t('admin.userActivity.drawer.toDateAria')}
                className="rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1.5 text-xs text-slate-700 focus:border-emerald-700 focus:bg-white focus:outline-none"
              />
              <select
                value={category}
                onChange={(e) => setCategory(e.target.value)}
                aria-label={t('admin.userActivity.drawer.categoryAria')}
                className="rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1.5 text-xs font-medium text-slate-700 focus:border-emerald-700 focus:bg-white focus:outline-none"
              >
                <option value="ALL">{t('admin.allCategories')}</option>
                {Object.keys(CATEGORIES).map((key) => (
                  <option key={key} value={key}>{getCategoryLabel(key)}</option>
                ))}
              </select>
            </div>

            <div className="flex items-center gap-2">
              <Button
                type="button"
                variant="outline"
                size="sm"
                icon={Download}
                disabled={filteredActivities.length === 0}
                onClick={handleExportCsv}
                className="text-xs"
              >
                {t('admin.userActivity.drawer.csv')}
              </Button>
              {user.rawUserId != null && (
                <Button
                  type="button"
                  variant="primary"
                  size="sm"
                  icon={FileSpreadsheet}
                  isLoading={isExportingExcel}
                  disabled={isExportingExcel}
                  onClick={() =>
                    onExportExcel(user, {
                      from: fromDate || undefined,
                      to: toDate || undefined,
                      category: category !== 'ALL' ? category : undefined,
                    })
                  }
                  className="text-xs bg-emerald-800 hover:bg-emerald-900"
                >
                  {isExportingExcel ? t('admin.userActivity.drawer.exporting') : t('admin.userActivity.drawer.exportExcel')}
                </Button>
              )}
            </div>
          </div>
        </div>

        {/* Scrollable Body */}
        <div className="flex-1 overflow-y-auto bg-slate-50/60 p-6 space-y-6">
          {/* Summary Metrics */}
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <div className="rounded-xl border border-slate-200 bg-white p-4">
              <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">{t('common.totalEmissions')}</p>
              <p className="mt-1.5 text-2xl font-bold text-slate-900 tracking-tight">
                {summary.totalEmissions.toFixed(1)}{' '}
                <span className="text-xs font-medium text-slate-500">{t('common.kgCO2e')}</span>
              </p>
            </div>
            <div className="rounded-xl border border-slate-200 bg-white p-4">
              <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">{t('admin.userActivity.drawer.totalActivities')}</p>
              <p className="mt-1.5 text-2xl font-bold text-slate-900 tracking-tight">
                {summary.totalActivities}
              </p>
            </div>
            <div className="rounded-xl border border-slate-200 bg-white p-4">
              <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">{t('admin.userActivity.drawer.activeDays')}</p>
              <p className="mt-1.5 text-2xl font-bold text-slate-900 tracking-tight">
                {summary.activeDays}
                <span className="ml-2 text-xs font-medium text-slate-400">
                  {t('admin.userActivity.drawer.avgSuffix', { value: summary.avgPerActivity.toFixed(1) })}
                </span>
              </p>
            </div>
          </div>

          {/* Historical Emission Trend */}
          <div className="rounded-xl border border-slate-200 bg-white p-5">
            <div className="flex items-center gap-2 mb-3">
              <TrendingUp className="h-4 w-4 text-emerald-700" />
              <h3 className="text-sm font-bold text-slate-900">{t('admin.userActivity.drawer.trendTitle')}</h3>
            </div>
            {summary.trend.length === 0 ? (
              <p className="py-8 text-center text-xs text-slate-500">{t('admin.userActivity.drawer.noMatchingRecords')}</p>
            ) : (
              <div className="h-48 w-full">
                <ResponsiveContainer width="100%" height="100%">
                  <AreaChart data={summary.trend} margin={{ top: 6, right: 12, left: -16, bottom: 0 }}>
                    <defs>
                      <linearGradient id="drawerUserTrend" x1="0" y1="0" x2="0" y2="1">
                        <stop offset="5%" stopColor="#047857" stopOpacity={0.22} />
                        <stop offset="95%" stopColor="#047857" stopOpacity={0} />
                      </linearGradient>
                    </defs>
                    <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" vertical={false} />
                    <XAxis dataKey="date" tick={{ fontSize: 11, fill: '#64748b' }} tickLine={false} axisLine={false} />
                    <YAxis tick={{ fontSize: 11, fill: '#64748b' }} tickLine={false} axisLine={false} />
                    <Tooltip
                      formatter={(val) => [`${Number(val).toFixed(2)} ${t('common.kgCO2e')}`, t('admin.userActivity.drawer.emissionsLabel')]}
                      labelFormatter={(_label, payload) => payload?.[0]?.payload?.fullDate || ''}
                      contentStyle={{ fontSize: '12px', borderRadius: '8px', borderColor: '#cbd5e1' }}
                    />
                    <Area
                      type="monotone"
                      dataKey="emissions"
                      stroke="#065f46"
                      strokeWidth={2}
                      fill="url(#drawerUserTrend)"
                    />
                  </AreaChart>
                </ResponsiveContainer>
              </div>
            )}
          </div>

          {/* Category-wise Emission Summary (Clean Neutral + Dark Green) */}
          <div className="rounded-xl border border-slate-200 bg-white p-5">
            <div className="flex items-center gap-2 mb-3">
              <Layers className="h-4 w-4 text-emerald-700" />
              <h3 className="text-sm font-bold text-slate-900">{t('admin.userActivity.drawer.categoryBreakdown')}</h3>
            </div>
            {summary.categories.length === 0 ? (
              <p className="py-4 text-center text-xs text-slate-500">{t('admin.userActivity.drawer.noCategoryData')}</p>
            ) : (
              <div className="space-y-3">
                {summary.categories.map((cat) => {
                  const Icon = CATEGORY_ICON_MAP[cat.key] || Activity;
                  const share = summary.totalEmissions > 0 ? (cat.emissions / summary.totalEmissions) * 100 : 0;
                  return (
                    <div key={cat.key}>
                      <div className="flex items-center justify-between text-xs mb-1">
                        <span className="inline-flex items-center gap-1.5 font-medium text-slate-700">
                          <Icon className="h-3.5 w-3.5 text-slate-400" />
                          {getCategoryLabel(cat.key)}
                          <span className="text-slate-400">({cat.count})</span>
                        </span>
                        <span className="font-semibold text-slate-900">
                          {cat.emissions.toFixed(2)} {t('common.kgCO2e')}
                          <span className="ml-1.5 font-normal text-slate-400">{share.toFixed(0)}%</span>
                        </span>
                      </div>
                      <div className="h-1.5 w-full rounded-full bg-slate-100 overflow-hidden">
                        <div
                          className="h-full rounded-full bg-emerald-800 transition-all duration-300"
                          style={{ width: `${Math.min(100, Math.max(share > 0 ? 2 : 0, share))}%` }}
                        />
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>

          {/* Recent Activity History Table */}
          <div className="rounded-xl border border-slate-200 bg-white overflow-hidden">
            <div className="px-5 py-3.5 border-b border-slate-100 flex items-center justify-between">
              <h3 className="text-sm font-bold text-slate-900">{t('admin.userActivity.drawer.activityHistory')}</h3>
              <span className="text-xs text-slate-500">{t('admin.userActivity.drawer.recordCount', { count: filteredActivities.length })}</span>
            </div>
            {filteredActivities.length === 0 ? (
              <p className="py-10 text-center text-xs text-slate-500">{t('admin.userActivity.drawer.noActivityRecords')}</p>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full min-w-[540px] text-left text-xs">
                  <thead className="bg-slate-50 border-b border-slate-200 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                    <tr>
                      <th className="py-2.5 px-4">{t('admin.userActivity.drawer.colActivity')}</th>
                      <th className="py-2.5 px-4">{t('common.category')}</th>
                      <th className="py-2.5 px-4">{t('common.date')}</th>
                      <th className="py-2.5 px-4 text-right">{t('common.quantity')}</th>
                      <th className="py-2.5 px-4 text-right">{t('admin.userActivity.drawer.emissionsLabel')}</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {filteredActivities.map((act) => {
                      const Icon = CATEGORY_ICON_MAP[(act.category || '').toUpperCase()] || Activity;
                      return (
                        <tr key={act.id} className="hover:bg-slate-50/70">
                          <td className="py-2.5 px-4 font-medium text-slate-900">
                            {getActivityLabel(act.activityType)}
                          </td>
                          <td className="py-2.5 px-4 text-slate-600">
                            <span className="inline-flex items-center gap-1.5">
                              <Icon className="h-3.5 w-3.5 text-slate-400" />
                              {getCategoryLabel(act.category)}
                            </span>
                          </td>
                          <td className="py-2.5 px-4 text-slate-600 whitespace-nowrap">
                            <span className="inline-flex items-center gap-1">
                              <Calendar className="h-3 w-3 text-slate-400" />
                              {formatDate(act.logDate) || '—'}
                            </span>
                          </td>
                          <td className="py-2.5 px-4 text-right text-slate-700 whitespace-nowrap">
                            {act.quantity} <span className="text-slate-400">{translateUnit(act.unit)}</span>
                          </td>
                          <td className="py-2.5 px-4 text-right font-semibold text-emerald-800 whitespace-nowrap">
                            {formatEmission(act.co2eKg)}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </div>
      </aside>
    </div>,
    document.body
  );
};

export default UserActivityDrawer;
