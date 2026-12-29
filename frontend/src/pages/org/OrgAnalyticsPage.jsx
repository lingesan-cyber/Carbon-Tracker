import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  BarChart3,
  Building2,
  Calendar,
  FileSpreadsheet,
  Filter,
  Leaf,
  RefreshCw,
  TrendingDown,
  TrendingUp,
  Users,
} from 'lucide-react';
import {
  Area,
  AreaChart,
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import StatCard from '../../components/common/StatCard';
import Card from '../../components/common/Card';
import Button from '../../components/common/Button';
import organizationService from '../../services/organizationService';
import reportExportService from '../../services/reportExportService';
import { useNotification } from '../../context/NotificationContext';
import { translateUnit } from '../../utils/dynamicTranslation';

const PERIODS = [
  { key: 'WEEKLY', labelKey: 'org.analytics.weekly', fallback: 'Weekly' },
  { key: 'MONTHLY', labelKey: 'org.analytics.monthly', fallback: 'Monthly' },
  { key: 'YEARLY', labelKey: 'org.analytics.yearly', fallback: 'Yearly' },
  { key: 'CUSTOM', labelKey: 'org.analytics.customRange', fallback: 'Custom Range' },
];

const BAR_COLORS = ['#10B981', '#059669', '#047857', '#065F46', '#022C22'];

const OrgAnalyticsPage = () => {
  const { t, i18n } = useTranslation();
  const { showNotification } = useNotification();

  const [period, setPeriod] = useState('MONTHLY');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [selectedEmployeeUserId, setSelectedEmployeeUserId] = useState('');
  const [employees, setEmployees] = useState([]);
  const [analytics, setAnalytics] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [exportingType, setExportingType] = useState(''); // '' | 'ALL' | 'EMPLOYEE'

  useEffect(() => {
    organizationService.getEmployees().then(setEmployees).catch(() => {});
  }, []);

  const loadAnalytics = useCallback(async () => {
    try {
      setLoading(true);
      setError('');
      const params = {
        period,
        employeeUserId: selectedEmployeeUserId || undefined,
      };
      if (period === 'CUSTOM' && fromDate && toDate) {
        params.from = fromDate;
        params.to = toDate;
      }
      const res = await organizationService.getAnalytics(params);
      setAnalytics(res);
    } catch (err) {
      setError(err.response?.data?.message || t('org.analytics.loadError', { defaultValue: 'Unable to load organization analytics.' }));
    } finally {
      setLoading(false);
    }
  }, [period, fromDate, toDate, selectedEmployeeUserId, t]);

  useEffect(() => {
    if (period === 'CUSTOM' && (!fromDate || !toDate)) {
      return;
    }
    loadAnalytics();
  }, [period, fromDate, toDate, selectedEmployeeUserId, loadAnalytics]);

  const formatTrendLabel = useCallback(
    (raw, isMonth = false) => {
      if (!raw) return '';
      const parsed = new Date(isMonth && /^\d{4}-\d{2}$/.test(String(raw)) ? `${raw}-01` : raw);
      if (Number.isNaN(parsed.getTime())) return String(raw);
      try {
        return new Intl.DateTimeFormat(
          i18n.language || 'en',
          isMonth ? { month: 'short', year: '2-digit' } : { month: 'short', day: 'numeric' }
        ).format(parsed);
      } catch {
        return String(raw);
      }
    },
    [i18n.language]
  );

  const formatNumber = useCallback(
    (value, maxFractionDigits = 2) =>
      Number(value || 0).toLocaleString(i18n.language || 'en', {
        maximumFractionDigits: maxFractionDigits,
      }),
    [i18n.language]
  );

  const trendData = useMemo(() => {
    if (!analytics) return [];
    if (period === 'YEARLY') {
      return (analytics.monthlyTrends || []).map((m) => ({
        label: formatTrendLabel(m.month, true),
        emissions: Number(m.totalCo2Kg || 0),
      }));
    }
    if (period === 'CUSTOM' && (analytics.dailyTrends || []).length > 45) {
      return (analytics.weeklyTrends || []).map((w) => ({
        label: formatTrendLabel(w.weekStart),
        emissions: Number(w.totalCo2Kg || 0),
      }));
    }
    return (analytics.dailyTrends || []).map((d) => ({
      label: formatTrendLabel(d.date),
      emissions: Number(d.totalCo2Kg || 0),
    }));
  }, [analytics, period, formatTrendLabel]);

  const categoryChartData = useMemo(() => {
    return (analytics?.categoryBreakdown || []).map((c) => {
      const catKey = String(c.category || '').trim().toUpperCase();
      return {
        name: t(`categories.${catKey}`, { defaultValue: c.category }),
        emissions: Number(c.totalCo2Kg || 0),
      };
    });
  }, [analytics, t]);

  const employeeComparisonData = useMemo(() => {
    return (analytics?.employeeEmissions || []).slice(0, 10).map((e) => ({
      name: e.name,
      emissions: Number(e.totalEmissionsKg || 0),
    }));
  }, [analytics]);

  const avgEmissions = Number(analytics?.averageEmissionsPerEmployeeKg || 0);

  const handleExportAllEmployees = async () => {
    if (exportingType) return;
    if (period === 'CUSTOM' && (!fromDate || !toDate)) {
      showNotification(t('org.analytics.export.customRangeRequired'), 'error');
      return;
    }
    try {
      setExportingType('ALL');
      await reportExportService.downloadOrgAllEmployeesReport({
        period,
        from: period === 'CUSTOM' ? fromDate : undefined,
        to: period === 'CUSTOM' ? toDate : undefined,
      });
      showNotification(t('org.analytics.export.allSuccess'), 'success');
    } catch (err) {
      showNotification(err.message || t('org.analytics.export.allError'), 'error');
    } finally {
      setExportingType('');
    }
  };

  const handleExportSelectedEmployee = async () => {
    if (exportingType) return;
    if (!selectedEmployeeUserId) {
      showNotification(t('org.analytics.export.selectEmployeeFirst'), 'error');
      return;
    }
    if (period === 'CUSTOM' && (!fromDate || !toDate)) {
      showNotification(t('org.analytics.export.customRangeRequired'), 'error');
      return;
    }
    try {
      setExportingType('EMPLOYEE');
      await reportExportService.downloadOrgEmployeeReport(selectedEmployeeUserId, {
        period,
        from: period === 'CUSTOM' ? fromDate : undefined,
        to: period === 'CUSTOM' ? toDate : undefined,
      });
      showNotification(t('org.analytics.export.employeeSuccess'), 'success');
    } catch (err) {
      showNotification(err.message || t('org.analytics.export.employeeError'), 'error');
    } finally {
      setExportingType('');
    }
  };

  return (
    <div className="space-y-6 pb-12 animate-fade-in">
      {/* Header + Filters */}
      <div className="bg-white rounded-2xl border border-slate-200/90 p-5 sm:p-6 shadow-sm space-y-4">
        <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4">
          <div>
            <p className="text-xs font-bold uppercase tracking-wider text-emerald-700 flex items-center gap-1.5">
              <Building2 className="w-3.5 h-3.5" />
              {analytics?.organizationName || t('org.portalBadge', { defaultValue: 'Organization Portal' })}
            </p>
            <h1 className="mt-1 text-xl sm:text-2xl font-extrabold tracking-tight text-slate-900">
              {t('org.nav.analytics', { defaultValue: 'Organization Analytics' })}
            </h1>
            <p className="mt-0.5 text-xs sm:text-sm text-slate-500">
              {t('org.analytics.subtitle')}
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2.5">
            <div className="inline-flex flex-wrap p-1 rounded-xl bg-slate-100 border border-slate-200/80">
              {PERIODS.map((p) => (
                <button
                  key={p.key}
                  type="button"
                  onClick={() => setPeriod(p.key)}
                  className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition-all ${
                    period === p.key
                      ? 'bg-emerald-600 text-white shadow-sm'
                      : 'text-slate-600 hover:text-emerald-800'
                  }`}
                >
                  {t(p.labelKey, { defaultValue: p.fallback })}
                </button>
              ))}
            </div>

            <button
              type="button"
              onClick={loadAnalytics}
              disabled={loading}
              className="p-2 rounded-xl border border-slate-200 bg-white text-emerald-700 hover:bg-emerald-50 transition-colors"
              title={t('common.refresh')}
            >
              <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
            </button>
          </div>
        </div>

        {/* Custom Date Range + Employee Selector */}
        <div className="flex flex-wrap items-end gap-4 pt-3 border-t border-slate-100">
          {period === 'CUSTOM' && (
            <>
              <div>
                <label className="block text-[11px] font-bold uppercase tracking-wider text-slate-500 mb-1">
                  {t('common.startDate')}
                </label>
                <div className="relative">
                  <Calendar className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 h-3.5 w-3.5 text-slate-400" />
                  <input
                    type="date"
                    value={fromDate}
                    onChange={(e) => setFromDate(e.target.value)}
                    className="rounded-xl border border-slate-200 pl-8 pr-3 py-1.5 text-xs sm:text-sm text-slate-800 focus:border-emerald-500 focus:outline-none"
                  />
                </div>
              </div>
              <div>
                <label className="block text-[11px] font-bold uppercase tracking-wider text-slate-500 mb-1">
                  {t('common.endDate')}
                </label>
                <div className="relative">
                  <Calendar className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 h-3.5 w-3.5 text-slate-400" />
                  <input
                    type="date"
                    value={toDate}
                    onChange={(e) => setToDate(e.target.value)}
                    className="rounded-xl border border-slate-200 pl-8 pr-3 py-1.5 text-xs sm:text-sm text-slate-800 focus:border-emerald-500 focus:outline-none"
                  />
                </div>
              </div>
            </>
          )}

          <div className="min-w-[220px]">
            <label className="block text-[11px] font-bold uppercase tracking-wider text-slate-500 mb-1">
              {t('org.analytics.filterEmployee', { defaultValue: 'Filter by Employee' })}
            </label>
            <div className="relative">
              <Filter className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 h-3.5 w-3.5 text-slate-400" />
              <select
                value={selectedEmployeeUserId}
                onChange={(e) => setSelectedEmployeeUserId(e.target.value)}
                className="w-full rounded-xl border border-slate-200 bg-white pl-8 pr-4 py-1.5 text-xs sm:text-sm text-slate-800 focus:border-emerald-500 focus:outline-none"
              >
                <option value="">
                  {t('org.analytics.allEmployees', { defaultValue: 'All Organization Employees' })}
                </option>
                {employees.map((emp) => (
                  <option key={emp.userId} value={emp.userId}>
                    {emp.name} ({emp.email})
                  </option>
                ))}
              </select>
            </div>
          </div>

          {analytics?.from && analytics?.to && (
            <div className="ml-auto text-xs font-medium text-slate-500">
              {t('common.dateRange')}:{' '}
              <span className="font-bold text-slate-800">
                {analytics.from} → {analytics.to}
              </span>
            </div>
          )}
        </div>

        {/* Excel Export Controls */}
        <div className="flex flex-wrap items-center justify-between gap-3 pt-3 border-t border-slate-100">
          <div className="flex items-center gap-2 text-xs font-semibold text-slate-600">
            <FileSpreadsheet className="h-4 w-4 text-emerald-600" />
            <span>{t('org.analytics.export.header')}</span>
          </div>
          <div className="flex flex-wrap items-center gap-2.5">
            <Button
              type="button"
              variant="primary"
              size="sm"
              icon={FileSpreadsheet}
              onClick={handleExportAllEmployees}
              isLoading={exportingType === 'ALL'}
              disabled={Boolean(exportingType)}
            >
              {exportingType === 'ALL'
                ? t('org.analytics.export.generating')
                : t('org.analytics.export.downloadAll')}
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              icon={FileSpreadsheet}
              onClick={handleExportSelectedEmployee}
              isLoading={exportingType === 'EMPLOYEE'}
              disabled={Boolean(exportingType) || !selectedEmployeeUserId}
              title={
                selectedEmployeeUserId
                  ? t('org.analytics.export.selectedTooltip')
                  : t('org.analytics.export.selectFirstTooltip')
              }
            >
              {exportingType === 'EMPLOYEE'
                ? t('org.analytics.export.generating')
                : t('org.analytics.export.downloadSelected')}
            </Button>
          </div>
        </div>
      </div>

      {error && (
        <div className="rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800 flex items-center justify-between">
          <span>{error}</span>
          <Button size="sm" variant="outline" onClick={loadAnalytics}>
            {t('common.refresh')}
          </Button>
        </div>
      )}

      {/* 5 Summary Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-4">
        <StatCard
          title={t('org.analytics.totalEmployees', { defaultValue: 'Total Employees' })}
          value={analytics?.totalEmployees ?? 0}
          unit={`${analytics?.activeEmployees ?? 0} ${t('common.active')}`}
          icon={Users}
          highlight
        />
        <StatCard
          title={t('org.analytics.totalOrgEmissions', { defaultValue: 'Total Org Emissions' })}
          value={Number(analytics?.totalEmissionsKg || 0).toFixed(1)}
          unit={t('common.kgCO2e')}
          icon={Leaf}
          iconColor="emerald"
        />
        <StatCard
          title={t('org.analytics.avgPerEmployee', { defaultValue: 'Avg / Employee' })}
          value={Number(analytics?.averageEmissionsPerEmployeeKg || 0).toFixed(1)}
          unit={t('common.kgCO2e')}
          icon={BarChart3}
          iconColor="forest"
        />
        <StatCard
          title={t('org.analytics.highestEmployee', { defaultValue: 'Highest Emitter' })}
          value={
            analytics?.highestEmissionEmployee
              ? Number(analytics.highestEmissionEmployee.totalEmissionsKg || 0).toFixed(1)
              : '0.0'
          }
          unit={analytics?.highestEmissionEmployee?.name || t('common.na')}
          icon={TrendingUp}
          iconColor="amber"
        />
        <StatCard
          title={t('org.analytics.lowestEmployee', { defaultValue: 'Lowest Emitter' })}
          value={
            analytics?.lowestEmissionEmployee
              ? Number(analytics.lowestEmissionEmployee.totalEmissionsKg || 0).toFixed(1)
              : '0.0'
          }
          unit={analytics?.lowestEmissionEmployee?.name || t('common.na')}
          icon={TrendingDown}
          iconColor="emerald"
        />
      </div>

      {/* Charts Row */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
        <Card
          className="lg:col-span-7"
          title={t('org.analytics.orgTrends', { defaultValue: 'Organization Emission Trend' })}
          subtitle={t('org.analytics.orgTrendsSub', { defaultValue: 'Real-time employee emission output over selected timeframe' })}
          icon={BarChart3}
        >
          <div className="h-72">
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={trendData} margin={{ top: 10, right: 15, left: -10, bottom: 0 }}>
                <defs>
                  <linearGradient id="orgAnalyticsArea" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#10B981" stopOpacity={0.35} />
                    <stop offset="95%" stopColor="#10B981" stopOpacity={0} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="3 3" stroke="#f1f5f9" vertical={false} />
                <XAxis dataKey="label" tick={{ fontSize: 11, fill: '#64748b' }} tickLine={false} />
                <YAxis tickFormatter={(v) => formatNumber(v, 1)} tick={{ fontSize: 11, fill: '#64748b' }} tickLine={false} axisLine={false} />
                <Tooltip formatter={(value) => [`${formatNumber(value, 2)} ${t('common.kgCO2e')}`, t('common.totalEmissions')]} />
                <Area
                  type="monotone"
                  dataKey="emissions"
                  name={t('common.kgCO2e')}
                  stroke="#059669"
                  strokeWidth={2.5}
                  fill="url(#orgAnalyticsArea)"
                />
              </AreaChart>
            </ResponsiveContainer>
          </div>
        </Card>

        <Card
          className="lg:col-span-5"
          title={t('org.analytics.categoryBreakdown', { defaultValue: 'Category-Wise Emissions' })}
          subtitle={t('org.analytics.categoryBreakdownSub', { defaultValue: 'Organization total across lifestyle & operational sectors' })}
          icon={Leaf}
        >
          <div className="h-72">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={categoryChartData} margin={{ top: 10, right: 15, left: -10, bottom: 0 }}>
                <CartesianGrid strokeDasharray="3 3" stroke="#f1f5f9" vertical={false} />
                <XAxis dataKey="name" tick={{ fontSize: 11, fill: '#64748b' }} tickLine={false} />
                <YAxis tickFormatter={(v) => formatNumber(v, 1)} tick={{ fontSize: 11, fill: '#64748b' }} tickLine={false} axisLine={false} />
                <Tooltip formatter={(value) => [`${formatNumber(value, 2)} ${t('common.kgCO2e')}`, t('common.totalEmissions')]} />
                <Bar dataKey="emissions" name={t('common.kgCO2e')} radius={[8, 8, 0, 0]} barSize={32}>
                  {categoryChartData.map((_, idx) => (
                    <Cell key={idx} fill={BAR_COLORS[idx % BAR_COLORS.length]} />
                  ))}
                </Bar>
              </BarChart>
            </ResponsiveContainer>
          </div>
        </Card>
      </div>

      {/* Employee Comparison Bar Chart */}
      {employeeComparisonData.length > 0 && (
        <Card
          title={t('org.analytics.employeeComparison', { defaultValue: 'Employee Emissions Comparison' })}
          subtitle={t('org.analytics.employeeComparisonSub', { defaultValue: 'Top employees ranked by total CO₂e output for the selected period' })}
          icon={Users}
        >
          <div className="h-64">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={employeeComparisonData} margin={{ top: 10, right: 15, left: -10, bottom: 0 }}>
                <CartesianGrid strokeDasharray="3 3" stroke="#f1f5f9" vertical={false} />
                <XAxis dataKey="name" tick={{ fontSize: 11, fill: '#475569' }} tickLine={false} />
                <YAxis tickFormatter={(v) => formatNumber(v, 1)} tick={{ fontSize: 11, fill: '#64748b' }} tickLine={false} axisLine={false} />
                <Tooltip formatter={(value) => [`${formatNumber(value, 2)} ${t('common.kgCO2e')}`, t('common.totalEmissions')]} />
                <Bar dataKey="emissions" name={t('common.kgCO2e')} fill="#10B981" radius={[8, 8, 0, 0]} barSize={36} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </Card>
      )}

      {/* Employee-Wise Emission Analytics Table */}
      <div className="bg-white rounded-2xl border border-slate-200/90 p-5 sm:p-6 shadow-sm space-y-4">
        <div>
          <h2 className="text-lg font-bold text-slate-900">
            {t('org.analytics.tableTitle', { defaultValue: 'Employee-Wise Emission Analytics' })}
          </h2>
          <p className="text-xs text-slate-500 mt-0.5">
            {t('org.analytics.tableSubtitle', {
              defaultValue: 'Detailed breakdown by category and relative share of total organization footprint',
            })}
          </p>
        </div>

        <div className="overflow-x-auto rounded-xl border border-slate-200/80">
          <table className="min-w-full divide-y divide-slate-200 text-left text-xs sm:text-sm">
            <thead className="bg-slate-50 text-[11px] font-bold uppercase tracking-wider text-slate-500">
              <tr>
                <th className="px-4 py-3.5">{t('org.employees.fields.name', { defaultValue: 'Employee Name' })}</th>
                <th className="px-4 py-3.5">{t('org.employees.fields.email', { defaultValue: 'Employee Email' })}</th>
                <th className="px-4 py-3.5">{t('org.analytics.cols.total')}</th>
                <th className="px-4 py-3.5">{t('categories.TRANSPORTATION')}</th>
                <th className="px-4 py-3.5">{t('org.analytics.cols.electricity')}</th>
                <th className="px-4 py-3.5">{t('categories.FOOD')}</th>
                <th className="px-4 py-3.5">{t('categories.SHOPPING')}</th>
                <th className="px-4 py-3.5">{t('org.analytics.cols.contribution')}</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 bg-white">
              {loading ? (
                [...Array(4)].map((_, i) => (
                  <tr key={i}>
                    <td colSpan={8} className="px-4 py-4">
                      <div className="h-6 rounded bg-slate-100 animate-pulse" />
                    </td>
                  </tr>
                ))
              ) : (analytics?.employeeEmissions || []).length === 0 ? (
                <tr>
                  <td colSpan={8} className="px-4 py-10 text-center text-slate-500">
                    {t('org.analytics.empty', { defaultValue: 'No employee emission records found for this filter.' })}
                  </td>
                </tr>
              ) : (
                analytics.employeeEmissions.map((row) => {
                  const total = Number(row.totalEmissionsKg || 0);
                  const aboveAvg = avgEmissions > 0 && total > avgEmissions;
                  return (
                    <tr key={row.userId} className="hover:bg-emerald-50/30 transition-colors">
                      <td className="px-4 py-3.5 font-bold text-slate-900 whitespace-nowrap">
                        {row.name}
                      </td>
                      <td className="px-4 py-3.5 text-slate-600 whitespace-nowrap">{row.email}</td>
                      <td className="px-4 py-3.5 font-extrabold text-emerald-700 whitespace-nowrap">
                        {total.toFixed(2)} {translateUnit('kg')}
                      </td>
                      <td className="px-4 py-3.5 text-slate-700 whitespace-nowrap">
                        {Number(row.transportEmissionsKg || 0).toFixed(2)} {translateUnit('kg')}
                      </td>
                      <td className="px-4 py-3.5 text-slate-700 whitespace-nowrap">
                        {Number(row.electricityEmissionsKg || 0).toFixed(2)} {translateUnit('kg')}
                      </td>
                      <td className="px-4 py-3.5 text-slate-700 whitespace-nowrap">
                        {Number(row.foodEmissionsKg || 0).toFixed(2)} {translateUnit('kg')}
                      </td>
                      <td className="px-4 py-3.5 text-slate-700 whitespace-nowrap">
                        {Number(row.shoppingEmissionsKg || 0).toFixed(2)} {translateUnit('kg')}
                      </td>
                      <td className="px-4 py-3.5 min-w-[180px]">
                        <div className="flex items-center justify-between text-xs mb-1">
                          <span className="font-bold text-slate-800">
                            {Number(row.contributionPercent || 0).toFixed(1)}%
                          </span>
                          <span
                            className={`text-[10px] font-bold px-2 py-0.5 rounded-full ${
                              aboveAvg
                                ? 'bg-slate-100 text-slate-700'
                                : 'bg-emerald-50 text-emerald-700'
                            }`}
                          >
                            {aboveAvg
                              ? t('org.analytics.aboveAvg', { defaultValue: 'Above Avg' })
                              : t('org.analytics.withinAvg', { defaultValue: 'Within Avg' })}
                          </span>
                        </div>
                        <div className="w-full h-2 rounded-full bg-slate-100 overflow-hidden">
                          <div
                            className="h-full bg-emerald-600 rounded-full"
                            style={{ width: `${Math.min(100, Number(row.contributionPercent || 0))}%` }}
                          />
                        </div>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
};

export default OrgAnalyticsPage;
