import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  ArrowRight,
  BarChart3,
  Building2,
  Leaf,
  RefreshCw,
  TrendingDown,
  TrendingUp,
  UserCheck,
  Users,
} from 'lucide-react';
import {
  Area,
  AreaChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import StatCard from '../../components/common/StatCard';
import Card from '../../components/common/Card';
import Button from '../../components/common/Button';
import SustainabilityActionCenter from '../../components/org/SustainabilityActionCenter';
import organizationService from '../../services/organizationService';

import { translateUnit } from '../../utils/dynamicTranslation';

const OrgDashboardPage = () => {
  const { t, i18n } = useTranslation();
  const [analytics, setAnalytics] = useState(null);
  const [employees, setEmployees] = useState([]);
  const [actionCenter, setActionCenter] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadOverview = async () => {
    try {
      setLoading(true);
      setError('');
      const [analyticsRes, employeesRes, actionCenterRes] = await Promise.all([
        organizationService.getAnalytics({ period: 'MONTHLY' }),
        organizationService.getEmployees(),
        organizationService.getActionCenter({ period: 'MONTHLY' }),
      ]);
      setAnalytics(analyticsRes);
      setEmployees(employeesRes);
      setActionCenter(actionCenterRes);
    } catch (err) {
      setError(err.response?.data?.message || t('common.error'));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadOverview();
  }, []);

  if (loading) {
    return (
      <div className="space-y-6 animate-fade-in">
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          {[...Array(4)].map((_, i) => (
            <div key={i} className="h-36 rounded-2xl bg-white border border-slate-200 animate-pulse" />
          ))}
        </div>
        <div className="h-80 rounded-2xl bg-white border border-slate-200 animate-pulse" />
      </div>
    );
  }

  if (error) {
    return (
      <div className="py-16 text-center space-y-4">
        <p className="font-semibold text-rose-700">{error}</p>
        <Button onClick={loadOverview} icon={RefreshCw}>
          {t('common.refresh')}
        </Button>
      </div>
    );
  }

  const formatShortDate = (value) => {
    if (!value) return '';
    const parsed = new Date(value);
    if (Number.isNaN(parsed.getTime())) return String(value);
    try {
      return new Intl.DateTimeFormat(i18n.language || 'en', {
        month: 'short',
        day: 'numeric',
      }).format(parsed);
    } catch {
      return String(value);
    }
  };

  const formatNumber = (value, maxFractionDigits = 2) =>
    Number(value || 0).toLocaleString(i18n.language || 'en', {
      maximumFractionDigits: maxFractionDigits,
    });

  return (
    <div className="space-y-7 pb-10 animate-fade-in">
      {/* Executive Banner */}
      <div className="relative overflow-hidden rounded-2xl border border-emerald-900/80 bg-gradient-to-br from-forest-950 via-emerald-950 to-forest-900 p-6 sm:p-8 text-white shadow-card">
        <div className="absolute -right-12 -top-12 h-48 w-48 rounded-full bg-emerald-500/15 blur-2xl pointer-events-none" />
        <div className="relative z-10 flex flex-col lg:flex-row lg:items-center justify-between gap-5">
          <div className="space-y-2">
            <div className="inline-flex items-center gap-2 rounded-full border border-emerald-500/30 bg-emerald-900/50 px-3 py-1 text-xs font-semibold text-emerald-300">
              <Building2 className="h-3.5 w-3.5 text-emerald-400" />
              <span>{t('org.portalBadge', { defaultValue: 'Organization Portal' })}</span>
            </div>
            <h1 className="text-2xl sm:text-3xl font-extrabold tracking-tight text-white">
              {analytics?.organizationName || t('org.nav.dashboard', { defaultValue: 'Organization Dashboard' })}
            </h1>
            <p className="text-sm text-emerald-100/80 max-w-2xl">
              {t('org.dashboard.subtitle')}
            </p>
          </div>

          <div className="flex flex-wrap gap-3">
            <Link
              to="/org/employees"
              className="inline-flex items-center gap-2 rounded-xl bg-emerald-500 hover:bg-emerald-400 px-4 py-2.5 text-xs sm:text-sm font-bold text-white shadow-lg transition-all"
            >
              <Users className="h-4 w-4" />
              <span>{t('org.nav.employees', { defaultValue: 'Employee Management' })}</span>
            </Link>
            <Link
              to="/org/analytics"
              className="inline-flex items-center gap-2 rounded-xl border border-emerald-400/40 bg-emerald-900/60 hover:bg-emerald-800/70 px-4 py-2.5 text-xs sm:text-sm font-bold text-white transition-all"
            >
              <BarChart3 className="h-4 w-4 text-emerald-300" />
              <span>{t('org.nav.analytics', { defaultValue: 'Organization Analytics' })}</span>
            </Link>
          </div>
        </div>
      </div>

      {/* KPI Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        <StatCard
          title={t('org.analytics.totalEmployees', { defaultValue: 'Total Employees' })}
          value={analytics?.totalEmployees ?? 0}
          unit={`${analytics?.activeEmployees ?? 0} ${t('common.active')}`}
          icon={Users}
          highlight
        />
        <StatCard
          title={t('org.analytics.totalEmissions', { defaultValue: 'Total Org Emissions' })}
          value={Number(analytics?.totalEmissionsKg || 0).toFixed(1)}
          unit={t('common.kgCO2e')}
          icon={Leaf}
          iconColor="emerald"
        />
        <StatCard
          title={t('org.analytics.avgPerEmployee', { defaultValue: 'Avg / Employee' })}
          value={Number(analytics?.averageEmissionsPerEmployeeKg || 0).toFixed(1)}
          unit={t('common.kgCO2e')}
          icon={TrendingDown}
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
      </div>

      {/* Organization Sustainability Action Center */}
      <SustainabilityActionCenter
        data={actionCenter}
        onTargetUpdated={setActionCenter}
      />

      {/* Main Modules & Quick Trend */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
        <Card
          className="lg:col-span-7"
          title={t('org.analytics.trendTitle', { defaultValue: 'Organization 30-Day Emission Trend' })}
          subtitle={t('org.analytics.trendSubtitle', { defaultValue: 'Aggregated strictly from employees associated with your organization' })}
          icon={BarChart3}
        >
          <div className="h-72">
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart
                data={analytics?.dailyTrends || []}
                margin={{ top: 10, right: 10, left: -15, bottom: 0 }}
              >
                <defs>
                  <linearGradient id="orgOverviewGrad" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#10B981" stopOpacity={0.35} />
                    <stop offset="95%" stopColor="#10B981" stopOpacity={0} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="3 3" stroke="#f1f5f9" vertical={false} />
                <XAxis
                  dataKey="date"
                  tickFormatter={formatShortDate}
                  tick={{ fontSize: 11, fill: '#64748b' }}
                  tickLine={false}
                  axisLine={{ stroke: '#e2e8f0' }}
                />
                <YAxis
                  tickFormatter={(v) => formatNumber(v, 1)}
                  tick={{ fontSize: 11, fill: '#64748b' }}
                  tickLine={false}
                  axisLine={false}
                />
                <Tooltip
                  labelFormatter={formatShortDate}
                  formatter={(value) => [`${formatNumber(value, 2)} ${t('common.kgCO2e')}`, t('common.totalEmissions')]}
                />
                <Area
                  type="monotone"
                  dataKey="totalCo2Kg"
                  name={t('common.kgCO2e')}
                  stroke="#059669"
                  strokeWidth={2.5}
                  fill="url(#orgOverviewGrad)"
                />
              </AreaChart>
            </ResponsiveContainer>
          </div>
        </Card>

        <div className="lg:col-span-5 space-y-5">
          {/* Quick Modules */}
          <div className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm space-y-4">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-3">
                <div className="w-10 h-10 rounded-xl bg-emerald-50 border border-emerald-100 flex items-center justify-center text-emerald-700">
                  <UserCheck className="w-5 h-5" />
                </div>
                <div>
                  <h3 className="font-bold text-slate-900">
                    {t('org.nav.employees', { defaultValue: 'Employee Management' })}
                  </h3>
                  <p className="text-xs text-slate-500">
                    {employees.length}{' '}
                    {t('org.employees.associatedAccounts', { defaultValue: 'associated employee accounts' })}
                  </p>
                </div>
              </div>
              <Link
                to="/org/employees"
                className="inline-flex items-center gap-1 text-xs font-bold text-emerald-700 hover:text-emerald-900"
              >
                <span>{t('common.view')}</span>
                <ArrowRight className="w-3.5 h-3.5" />
              </Link>
            </div>

            {employees.length === 0 ? (
              <p className="text-xs text-slate-400 py-3">
                {t('org.employees.emptyHint')}
              </p>
            ) : (
              <div className="space-y-2 pt-2 border-t border-slate-100">
                {employees.slice(0, 4).map((emp) => (
                  <div
                    key={emp.id}
                    className="flex items-center justify-between rounded-xl bg-slate-50 px-3 py-2 text-xs"
                  >
                    <div className="min-w-0">
                      <p className="font-semibold text-slate-900 truncate">{emp.name}</p>
                      <p className="text-[11px] text-slate-500 truncate">{emp.email}</p>
                    </div>
                    <span className="font-bold text-emerald-700 whitespace-nowrap ml-2">
                      {Number(emp.totalEmissionsKg || 0).toFixed(1)} {translateUnit('kg')}
                    </span>
                  </div>
                ))}
              </div>
            )}
          </div>

          <div className="rounded-2xl border border-emerald-200 bg-emerald-50/70 p-6 shadow-sm space-y-3">
            <h3 className="font-bold text-emerald-950 flex items-center gap-2">
              <BarChart3 className="w-5 h-5 text-emerald-600" />
              {t('org.nav.analytics', { defaultValue: 'Organization Analytics' })}
            </h3>
            <p className="text-xs text-emerald-900/80 leading-relaxed">
              {t('org.dashboard.analyticsDesc')}
            </p>
            <Link
              to="/org/analytics"
              className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 hover:bg-emerald-700 px-4 py-2 text-xs font-bold text-white transition-colors"
            >
              <span>{t('org.dashboard.openAnalytics')}</span>
              <ArrowRight className="w-3.5 h-3.5" />
            </Link>
          </div>
        </div>
      </div>
    </div>
  );
};

export default OrgDashboardPage;
