import React, { useEffect, useState, useCallback } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router-dom';
import {
  Activity,
  AlertCircle,
  AlertTriangle,
  ArrowRight,
  Bell,
  CalendarDays,
  CheckCircle2,
  Database,
  Info,
  Leaf,
  RefreshCw,
  Server,
  ShieldCheck,
  TrendingDown,
  UserCheck,
  UserPlus,
  Users,
  UserX,
  ClipboardList,
} from 'lucide-react';
import { Area, AreaChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import Card from '../../components/common/Card';
import StatCard from '../../components/common/StatCard';
import Button from '../../components/common/Button';
import { adminService } from '../../services/adminService';

const CHECK_ICONS = {
  'emission-factor-coverage': Leaf,
  'data-integrity': ShieldCheck,
  'emission-anomalies': Activity,
  'notification-health': Bell,
  'operational-queues': ClipboardList,
  'system-health': Server,
};

const STATUS_BADGE = {
  HEALTHY: {
    labelKey: 'admin.dashboard.status.healthy',
    className: 'bg-emerald-50 text-emerald-800 border-emerald-200',
    dot: 'bg-emerald-500',
    iconColor: 'text-emerald-600 bg-emerald-50 border-emerald-100',
  },
  WARNING: {
    labelKey: 'admin.dashboard.status.warning',
    className: 'bg-amber-50 text-amber-800 border-amber-200',
    dot: 'bg-amber-500',
    iconColor: 'text-amber-600 bg-amber-50 border-amber-100',
  },
  CRITICAL: {
    labelKey: 'admin.dashboard.status.critical',
    className: 'bg-rose-50 text-rose-800 border-rose-200',
    dot: 'bg-rose-500',
    iconColor: 'text-rose-600 bg-rose-50 border-rose-100',
  },
};

const SERVICE_BADGE = {
  UP: { labelKey: 'admin.dashboard.serviceStatus.up', className: 'bg-emerald-50 text-emerald-800 border-emerald-200', dot: 'bg-emerald-500' },
  CONFIGURED: { labelKey: 'admin.dashboard.serviceStatus.configured', className: 'bg-emerald-50 text-emerald-800 border-emerald-200', dot: 'bg-emerald-500' },
  DOWN: { labelKey: 'admin.dashboard.serviceStatus.down', className: 'bg-rose-50 text-rose-800 border-rose-200', dot: 'bg-rose-500' },
  NOT_CONFIGURED: { labelKey: 'admin.dashboard.serviceStatus.notConfigured', className: 'bg-amber-50 text-amber-800 border-amber-200', dot: 'bg-amber-500' },
};

const ALERT_STYLES = {
  CRITICAL: {
    row: 'bg-rose-50/70 border-rose-200/90 hover:bg-rose-50',
    badge: 'bg-rose-600 text-white',
    Icon: AlertCircle,
    iconColor: 'text-rose-600',
  },
  WARNING: {
    row: 'bg-amber-50/70 border-amber-200/90 hover:bg-amber-50',
    badge: 'bg-amber-500 text-white',
    Icon: AlertTriangle,
    iconColor: 'text-amber-600',
  },
  INFO: {
    row: 'bg-emerald-50/60 border-emerald-200/80 hover:bg-emerald-50',
    badge: 'bg-emerald-700 text-white',
    Icon: Info,
    iconColor: 'text-emerald-700',
  },
};

const AdminDashboardPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();

  const [data, setData] = useState(null);
  const [health, setHealth] = useState(null);
  const [healthError, setHealthError] = useState('');
  const [healthLoading, setHealthLoading] = useState(true);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);

  const loadHealth = useCallback(async () => {
    try {
      setHealthLoading(true);
      setHealthError('');
      const res = await adminService.getPlatformHealth();
      setHealth(res);
    } catch (err) {
      setHealthError(err.response?.data?.message || t('admin.dashboard.healthLoadError'));
    } finally {
      setHealthLoading(false);
    }
  }, [t]);

  const load = useCallback(async (isManual = false) => {
    try {
      if (isManual) setRefreshing(true);
      else setLoading(true);
      setError('');
      const overviewPromise = adminService.getOverview();
      const healthPromise = loadHealth();
      const overview = await overviewPromise;
      setData(overview);
      await healthPromise;
    } catch (err) {
      setError(err.response?.data?.message || t('common.error'));
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, [loadHealth, t]);

  useEffect(() => {
    load(false);
  }, [load]);

  const handleAction = (url) => {
    if (!url) return;
    if (url === '/admin/dashboard') {
      load(true);
    } else {
      navigate(url);
    }
  };

  if (loading) {
    return (
      <div className="flex min-h-[50vh] items-center justify-center gap-2 text-sm font-semibold text-slate-500">
        <RefreshCw className="w-5 h-5 text-emerald-600 animate-spin" />
        <span>{t('common.loading')}</span>
      </div>
    );
  }

  if (error || !data) {
    return (
      <div className="py-16 text-center">
        <p className="font-semibold text-rose-700">{error || t('common.error')}</p>
        <Button className="mt-4" onClick={() => load(false)} icon={RefreshCw}>
          {t('common.refresh')}
        </Button>
      </div>
    );
  }

  const stats = [
    [t('admin.registeredUsers'), data.totalRegisteredUsers, Users, 'emerald', ''],
    [t('admin.activeUsers'), data.activeUsers, UserCheck, 'sky', ''],
    [t('admin.inactiveUsers'), data.inactiveUsers, UserX, 'amber', ''],
    [t('admin.activitiesRecorded'), data.totalActivities, Activity, 'purple', ''],
    [t('admin.totalEmissions'), `${Number(data.totalEmissions || 0).toFixed(1)}`, Leaf, 'emerald', t('common.kgCO2e')],
    [t('admin.averageUser'), `${Number(data.averageEmissionsPerUser || 0).toFixed(1)}`, TrendingDown, 'sky', t('common.kgCO2e')],
    [t('admin.activitiesToday'), data.activitiesToday, CalendarDays, 'amber', ''],
    [t('admin.newThisMonth'), data.newUsersThisMonth, UserPlus, 'purple', ''],
  ];

  const overallBadge = STATUS_BADGE[health?.overallStatus] || STATUS_BADGE.HEALTHY;
  const checks = health?.checks || [];
  const alerts = health?.priorityAlerts || [];
  const services = health?.services || [];
  const checkedTime = health?.checkedAt
    ? new Date(health.checkedAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
    : null;

  return (
    <div className="space-y-6 animate-fade-in pb-10">
      {/* Page Header */}
      <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-end">
        <div>
          <p className="text-xs font-bold uppercase tracking-wider text-emerald-700">
            {t('nav.administration')}
          </p>
          <h1 className="mt-1 text-2xl font-extrabold tracking-tight text-slate-900">
            {t('admin.overviewTitle')}
          </h1>
          <p className="mt-1 text-sm text-slate-500">{t('admin.overviewSubtitle')}</p>
        </div>
        <div className="flex flex-wrap items-center gap-2.5">
          {health && (
            <span
              className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full border text-xs font-bold ${overallBadge.className}`}
            >
              <span className={`w-2 h-2 rounded-full ${overallBadge.dot}`} />
              <span>{t('admin.dashboard.platformStatusLabel', { status: t(overallBadge.labelKey) })}</span>
              {checkedTime && (
                <span className="font-normal opacity-75">· {checkedTime}</span>
              )}
            </span>
          )}
          <Button
            variant="outline"
            onClick={() => load(true)}
            icon={RefreshCw}
            isLoading={refreshing}
            disabled={refreshing}
          >
            {t('admin.refreshData')}
          </Button>
        </div>
      </div>

      {/* 8 Platform KPI Cards */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4 items-stretch">
        {stats.map(([title, value, icon, color, unit]) => (
          <StatCard
            key={title}
            title={title}
            value={value}
            unit={unit}
            icon={icon}
            iconColor={color}
          />
        ))}
      </div>

      {/* Full-Width Carbon Emission Trend Chart */}
      <Card
        stretch
        title={t('admin.carbonTrend')}
        subtitle={t('admin.dashboard.dailyActivityTitle')}
        icon={TrendingDown}
      >
        <div className="h-72 w-full">
          <ResponsiveContainer width="100%" height="100%">
            <AreaChart data={data.emissionTrend || []} margin={{ top: 10, right: 16, left: -12, bottom: 0 }}>
              <defs>
                <linearGradient id="adminTrend" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="5%" stopColor="#059669" stopOpacity={0.35} />
                  <stop offset="95%" stopColor="#059669" stopOpacity={0} />
                </linearGradient>
              </defs>
              <CartesianGrid strokeDasharray="3 3" stroke="#f1f5f9" vertical={false} />
              <XAxis
                dataKey="date"
                tick={{ fontSize: 11, fill: '#64748b' }}
                tickLine={false}
                axisLine={{ stroke: '#e2e8f0' }}
              />
              <YAxis
                tick={{ fontSize: 11, fill: '#64748b' }}
                tickLine={false}
                axisLine={false}
              />
              <Tooltip formatter={(val) => [`${Number(val).toFixed(2)} ${t('common.kgCO2e')}`, t('admin.dashboard.emissionsLabel')]} />
              <Area type="monotone" dataKey="emissions" stroke="#059669" strokeWidth={2.5} fill="url(#adminTrend)" />
            </AreaChart>
          </ResponsiveContainer>
        </div>
      </Card>

      {/* Non-blocking Health Error Banner */}
      {healthError && (
        <div className="p-4 rounded-2xl bg-rose-50 border border-rose-200 flex flex-wrap items-center justify-between gap-3 text-xs sm:text-sm text-rose-800">
          <div className="flex items-center gap-2">
            <AlertCircle className="w-4 h-4 text-rose-600 flex-shrink-0" />
            <span>{healthError}</span>
          </div>
          <Button variant="outline" size="sm" onClick={loadHealth} icon={RefreshCw}>
            {t('admin.dashboard.retryHealthCheck')}
          </Button>
        </div>
      )}

      {/* Priority Actions & Alerts Center */}
      <Card
        stretch
        title={t('admin.dashboard.priorityAlertsTitle')}
        subtitle={t('admin.dashboard.priorityAlertsSubtitle')}
        icon={AlertTriangle}
        action={
          health && (
            <span className="text-xs font-semibold px-2.5 py-1 rounded-full bg-slate-100 text-slate-700 border border-slate-200">
              {t('admin.dashboard.alertCount', { count: alerts.length })}
            </span>
          )
        }
      >
        {healthLoading && !health ? (
          <div className="space-y-2.5">
            {[1, 2].map((i) => (
              <div key={i} className="h-16 rounded-xl bg-slate-100 animate-pulse" />
            ))}
          </div>
        ) : alerts.length === 0 ? (
          <div className="p-5 rounded-xl bg-emerald-50/70 border border-emerald-200/80 flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-emerald-100 text-emerald-700 flex items-center justify-center flex-shrink-0">
              <CheckCircle2 className="w-5 h-5" />
            </div>
            <div>
              <p className="text-sm font-bold text-emerald-950">{t('admin.dashboard.allSystemsHealthy')}</p>
              <p className="text-xs text-emerald-800/80 mt-0.5">
                {t('admin.dashboard.allSystemsHealthyDesc')}
              </p>
            </div>
          </div>
        ) : (
          <div className="space-y-2.5">
            {alerts.map((alert) => {
              const style = ALERT_STYLES[alert.severity] || ALERT_STYLES.INFO;
              const AlertIcon = style.Icon;
              return (
                <div
                  key={alert.id}
                  className={`p-4 rounded-xl border transition-colors flex flex-col sm:flex-row sm:items-center justify-between gap-3 ${style.row}`}
                >
                  <div className="flex items-start gap-3 min-w-0">
                    <AlertIcon className={`w-5 h-5 flex-shrink-0 mt-0.5 ${style.iconColor}`} />
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className={`text-[10px] font-bold uppercase tracking-wider px-2 py-0.5 rounded-full ${style.badge}`}>
                          {t(`admin.dashboard.severity.${alert.severity}`, { defaultValue: alert.severity })}
                        </span>
                        <h3 className="text-sm font-bold text-slate-900">{alert.title}</h3>
                        {alert.affectedCount > 0 && (
                          <span className="text-xs font-semibold text-slate-600">
                            {t('admin.dashboard.affectedCount', { count: alert.affectedCount })}
                          </span>
                        )}
                      </div>
                      <p className="text-xs text-slate-600 mt-1 leading-relaxed">{alert.description}</p>
                    </div>
                  </div>

                  {alert.actionUrl && (
                    <Button
                      variant="outline"
                      size="sm"
                      onClick={() => handleAction(alert.actionUrl)}
                      className="flex-shrink-0 bg-white whitespace-nowrap"
                    >
                      <span>{alert.actionLabel || t('admin.dashboard.reviewAction')}</span>
                      <ArrowRight className="w-3.5 h-3.5 ml-1" />
                    </Button>
                  )}
                </div>
              );
            })}
          </div>
        )}
      </Card>

      {/* Platform Health & Data Integrity Monitor */}
      <div className="space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
          <div>
            <h2 className="text-lg font-bold text-slate-900 flex items-center gap-2">
              <ShieldCheck className="w-5 h-5 text-emerald-600" />
              {t('admin.dashboard.healthMonitorTitle')}
            </h2>
            <p className="text-xs text-slate-500 mt-0.5">
              {t('admin.dashboard.healthMonitorSubtitle')}
            </p>
          </div>
        </div>

        {healthLoading && !health ? (
          <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-5">
            {[1, 2, 3, 4, 5, 6].map((i) => (
              <div key={i} className="h-44 rounded-2xl bg-white border border-slate-200/80 animate-pulse shadow-sm" />
            ))}
          </div>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-5 items-stretch">
            {checks.map((check) => {
              const Icon = CHECK_ICONS[check.key] || Server;
              const badge = STATUS_BADGE[check.status] || STATUS_BADGE.HEALTHY;
              return (
                <div
                  key={check.key}
                  className="bg-white rounded-2xl border border-slate-200/90 p-5 shadow-sm hover:shadow-card transition-all flex flex-col h-full min-w-0"
                >
                  <div className="flex items-start justify-between gap-2 mb-3">
                    <div className="flex items-center gap-2.5 min-w-0">
                      <div className={`p-2 rounded-xl border flex-shrink-0 ${badge.iconColor}`}>
                        <Icon className="w-4 h-4" />
                      </div>
                      <h3 className="text-sm font-bold text-slate-900 truncate">{check.title}</h3>
                    </div>
                    <span
                      className={`inline-flex items-center gap-1.5 text-[10px] font-bold uppercase tracking-wider px-2 py-0.5 rounded-full border flex-shrink-0 whitespace-nowrap ${badge.className}`}
                    >
                      <span className={`w-1.5 h-1.5 rounded-full ${badge.dot}`} />
                      {t(badge.labelKey)}
                    </span>
                  </div>

                  <div className="mb-2.5 flex items-baseline gap-2">
                    <span className="text-2xl font-extrabold text-slate-900 tracking-tight">
                      {check.affectedCount}
                    </span>
                    <span className="text-xs font-medium text-slate-500">
                      {check.key === 'system-health'
                        ? t('admin.dashboard.serviceIssuesCount')
                        : check.key === 'emission-anomalies'
                        ? t('admin.dashboard.anomalyDaysCount')
                        : check.key === 'operational-queues'
                        ? t('admin.dashboard.pendingItemsCount')
                        : t('admin.dashboard.affectedRecordsCount')}
                    </span>
                  </div>

                  <p className="text-xs text-slate-600 leading-relaxed flex-1">
                    {check.summary}
                  </p>

                  {check.actionUrl && (
                    <div className="mt-4 pt-3 border-t border-slate-100 flex justify-end">
                      <button
                        type="button"
                        onClick={() => handleAction(check.actionUrl)}
                        className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-700 hover:text-emerald-900 transition-colors"
                      >
                        <span>{check.actionLabel || t('admin.dashboard.openAction')}</span>
                        <ArrowRight className="w-3.5 h-3.5" />
                      </button>
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* Core Platform Services Strip */}
      {services.length > 0 && (
        <div className="bg-white rounded-2xl border border-slate-200/90 p-5 shadow-sm space-y-3">
          <div className="flex items-center gap-2 text-sm font-bold text-slate-900">
            <Database className="w-4 h-4 text-emerald-600" />
            <span>{t('admin.dashboard.coreServicesTitle')}</span>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
            {services.map((svc) => {
              const badge = SERVICE_BADGE[svc.status] || SERVICE_BADGE.NOT_CONFIGURED;
              return (
                <div
                  key={svc.key}
                  className="p-3.5 rounded-xl bg-slate-50/80 border border-slate-200/70 flex flex-col justify-between gap-2"
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-xs font-bold text-slate-800 truncate">{svc.name}</span>
                    <span
                      className={`inline-flex items-center gap-1 text-[10px] font-bold uppercase tracking-wider px-2 py-0.5 rounded-full border whitespace-nowrap ${badge.className}`}
                    >
                      <span className={`w-1.5 h-1.5 rounded-full ${badge.dot}`} />
                      {t(badge.labelKey)}
                    </span>
                  </div>
                  <p className="text-[11px] text-slate-500">{svc.detail}</p>
                </div>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
};

export default AdminDashboardPage;
