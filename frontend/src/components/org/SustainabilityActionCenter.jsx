import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  AlertCircle,
  AlertTriangle,
  ArrowRight,
  Car,
  CheckCircle2,
  Compass,
  Info,
  Leaf,
  Lightbulb,
  Pencil,
  ShieldCheck,
  ShoppingBag,
  Target,
  Trash2,
  TrendingDown,
  TrendingUp,
  UserCheck,
  UserMinus,
  Users,
  Utensils,
  Zap,
} from 'lucide-react';
import Button from '../common/Button';
import Modal from '../common/Modal';
import organizationService from '../../services/organizationService';
import { useNotification } from '../../context/NotificationContext';
import { formatLocalizedDate, translateCategory } from '../../utils/dynamicTranslation';

const TARGET_STATUS_STYLES = {
  ON_TRACK: {
    badge: 'bg-emerald-50 text-emerald-700 border-emerald-200',
    bar: 'bg-emerald-600',
    Icon: CheckCircle2,
    key: 'org.actionCenter.target.status.ON_TRACK',
    fallback: 'On Track',
  },
  AT_RISK: {
    badge: 'bg-amber-50 text-amber-700 border-amber-200',
    bar: 'bg-amber-500',
    Icon: AlertTriangle,
    key: 'org.actionCenter.target.status.AT_RISK',
    fallback: 'At Risk',
  },
  TARGET_EXCEEDED: {
    badge: 'bg-rose-50 text-rose-700 border-rose-200',
    bar: 'bg-rose-600',
    Icon: AlertCircle,
    key: 'org.actionCenter.target.status.TARGET_EXCEEDED',
    fallback: 'Target Exceeded',
  },
};

const ALERT_STYLES = {
  CRITICAL: {
    wrap: 'bg-rose-50/70 border-rose-200',
    iconWrap: 'bg-rose-100 text-rose-700',
    badge: 'bg-rose-100 text-rose-700',
    Icon: AlertCircle,
  },
  WARNING: {
    wrap: 'bg-amber-50/70 border-amber-200',
    iconWrap: 'bg-amber-100 text-amber-700',
    badge: 'bg-amber-100 text-amber-800',
    Icon: AlertTriangle,
  },
  INFO: {
    wrap: 'bg-sky-50/70 border-sky-200',
    iconWrap: 'bg-sky-100 text-sky-700',
    badge: 'bg-sky-100 text-sky-700',
    Icon: Info,
  },
  POSITIVE: {
    wrap: 'bg-emerald-50/70 border-emerald-200',
    iconWrap: 'bg-emerald-100 text-emerald-700',
    badge: 'bg-emerald-100 text-emerald-800',
    Icon: CheckCircle2,
  },
};

const ACTION_ICON_MAP = {
  TRANSPORTATION: Car,
  ENERGY: Zap,
  FOOD: Utensils,
  SHOPPING: ShoppingBag,
  WASTE: Trash2,
  PARTICIPATION: Users,
  TARGET: Target,
  MOMENTUM: TrendingDown,
  ANALYTICS: Compass,
};

const PRIORITY_STYLES = {
  HIGH: 'bg-rose-50 text-rose-700 border-rose-200',
  MEDIUM: 'bg-amber-50 text-amber-700 border-amber-200',
  LOW: 'bg-emerald-50 text-emerald-700 border-emerald-200',
};

const SustainabilityActionCenter = ({ data, onTargetUpdated }) => {
  const { t, i18n } = useTranslation();
  const { showNotification } = useNotification();

  const [isTargetModalOpen, setIsTargetModalOpen] = useState(false);
  const [targetInput, setTargetInput] = useState('');
  const [targetError, setTargetError] = useState('');
  const [savingTarget, setSavingTarget] = useState(false);

  if (!data) return null;

  const participation = data.participation || {
    totalEmployees: 0,
    activeEmployees: 0,
    loggedCount: 0,
    notLoggedCount: 0,
    participationPercent: 0,
  };
  const target = data.target || { configured: false, status: 'NOT_CONFIGURED' };
  const comparison = data.periodComparison || null;
  const alerts = Array.isArray(data.alerts) ? data.alerts : [];
  const actions = Array.isArray(data.recommendedActions) ? data.recommendedActions : [];

  const formatNum = (val, digits = 1) =>
    Number(val || 0).toLocaleString(i18n.language || 'en', {
      minimumFractionDigits: digits,
      maximumFractionDigits: digits,
    });

  const openTargetModal = () => {
    setTargetInput(
      target.configured && target.monthlyTargetKg != null
        ? String(target.monthlyTargetKg)
        : ''
    );
    setTargetError('');
    setIsTargetModalOpen(true);
  };

  const closeTargetModal = () => {
    if (savingTarget) return;
    setIsTargetModalOpen(false);
    setTargetError('');
  };

  const handleSaveTarget = async (e) => {
    e.preventDefault();
    if (savingTarget) return;

    const trimmed = targetInput.trim();
    if (trimmed === '') {
      setTargetError(
        t('org.actionCenter.target.validationRequired', {
          defaultValue: 'Please enter a monthly emission target in kg CO₂e.',
        })
      );
      return;
    }

    const parsed = Number(trimmed);
    if (!Number.isFinite(parsed) || parsed <= 0) {
      setTargetError(
        t('org.actionCenter.target.validationPositive', {
          defaultValue: 'Target must be a positive number greater than 0.',
        })
      );
      return;
    }

    try {
      setSavingTarget(true);
      setTargetError('');
      const updated = await organizationService.updateMonthlyTarget(parsed);
      onTargetUpdated?.(updated);
      setIsTargetModalOpen(false);
      showNotification(
        t('org.actionCenter.target.savedSuccess', {
          defaultValue: 'Monthly emission target updated successfully.',
        }),
        'success'
      );
    } catch (err) {
      setTargetError(
        err.response?.data?.message ||
          t('org.actionCenter.target.saveError', {
            defaultValue: 'Unable to save monthly emission target.',
          })
      );
    } finally {
      setSavingTarget(false);
    }
  };

  const handleClearTarget = async () => {
    if (savingTarget) return;
    try {
      setSavingTarget(true);
      setTargetError('');
      const updated = await organizationService.updateMonthlyTarget(null);
      onTargetUpdated?.(updated);
      setIsTargetModalOpen(false);
      showNotification(
        t('org.actionCenter.target.clearedSuccess', {
          defaultValue: 'Monthly emission target removed.',
        }),
        'success'
      );
    } catch (err) {
      setTargetError(
        err.response?.data?.message ||
          t('org.actionCenter.target.saveError', {
            defaultValue: 'Unable to save monthly emission target.',
          })
      );
    } finally {
      setSavingTarget(false);
    }
  };

  const formatParams = (params = {}) => {
    const out = { ...params };
    if (out.category) {
      out.category = translateCategory(out.category);
    }
    for (const numKey of [
      'exceededKg',
      'remainingKg',
      'previousKg',
      'currentKg',
      'emissionsKg',
      'usedPercent',
      'changePercent',
      'reductionPercent',
      'participationPercent',
      'sharePercent',
      'ratio',
    ]) {
      if (out[numKey] !== undefined && out[numKey] !== null) {
        out[numKey] = formatNum(out[numKey], 1);
      }
    }
    return out;
  };

  const targetStatus = TARGET_STATUS_STYLES[target.status] || TARGET_STATUS_STYLES.ON_TRACK;
  const TargetStatusIcon = targetStatus.Icon;
  const participationPct = Math.max(0, Math.min(100, Number(participation.participationPercent || 0)));
  const targetBarPct = Math.max(0, Math.min(100, Number(target.usedPercent || 0)));

  const dateRangeText =
    data.from && data.to
      ? `${formatLocalizedDate(data.from, { month: 'short', day: 'numeric' })} – ${formatLocalizedDate(data.to, { month: 'short', day: 'numeric' })}`
      : '';

  return (
    <section
      aria-labelledby="org-action-center-title"
      className="space-y-4"
    >
      {/* Section Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div className="flex items-start gap-3">
          <div className="w-10 h-10 rounded-xl bg-emerald-800 text-white flex items-center justify-center shadow-sm flex-shrink-0">
            <ShieldCheck className="w-5 h-5" />
          </div>
          <div>
            <h2
              id="org-action-center-title"
              className="text-lg sm:text-xl font-bold text-slate-900 tracking-tight"
            >
              {t('org.actionCenter.title', {
                defaultValue: 'Organization Sustainability Action Center',
              })}
            </h2>
            <p className="text-xs sm:text-sm text-slate-500">
              {t('org.actionCenter.subtitle', {
                defaultValue: 'Track employee engagement, monitor monthly targets, review alerts, and prioritize next steps.',
              })}
            </p>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2 self-start sm:self-center">
          {dateRangeText && (
            <span className="inline-flex items-center rounded-full border border-slate-200 bg-white px-3 py-1 text-xs font-medium text-slate-600 shadow-2xs">
              {dateRangeText}
            </span>
          )}
          {comparison?.hasPreviousData && (
            <span
              className={`inline-flex items-center gap-1 rounded-full border px-3 py-1 text-xs font-semibold ${
                comparison.changePercent <= 0
                  ? 'border-emerald-200 bg-emerald-50 text-emerald-700'
                  : 'border-amber-200 bg-amber-50 text-amber-800'
              }`}
            >
              {comparison.changePercent <= 0 ? (
                <TrendingDown className="w-3.5 h-3.5" />
              ) : (
                <TrendingUp className="w-3.5 h-3.5" />
              )}
              <span>
                {comparison.changePercent > 0 ? '+' : ''}
                {formatNum(comparison.changePercent, 1)}%{' '}
                {t('org.actionCenter.vsPriorPeriod', { defaultValue: 'vs prior 30d' })}
              </span>
            </span>
          )}
        </div>
      </div>

      {/* Row 1: Participation Overview & Sustainability Target Tracker */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-5 items-stretch">
        {/* A. Employee Participation Overview */}
        <div className="flex flex-col rounded-2xl border border-slate-200 bg-white p-5 sm:p-6 shadow-sm">
          <div className="flex items-start justify-between gap-3 mb-4">
            <div className="flex items-center gap-2.5 min-w-0">
              <div className="w-9 h-9 rounded-xl bg-emerald-50 border border-emerald-100 text-emerald-700 flex items-center justify-center flex-shrink-0">
                <UserCheck className="w-4.5 h-4.5" />
              </div>
              <div className="min-w-0">
                <h3 className="font-bold text-slate-900 text-sm sm:text-base">
                  {t('org.actionCenter.participation.title', {
                    defaultValue: 'Employee Participation Overview',
                  })}
                </h3>
                <p className="text-xs text-slate-500">
                  {t('org.actionCenter.participation.subtitle', {
                    defaultValue: 'Employees logging activities during the current 30-day period',
                  })}
                </p>
              </div>
            </div>

            <Link
              to="/org/employees"
              className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-700 hover:text-emerald-900 whitespace-nowrap flex-shrink-0"
            >
              <span>{t('org.actionCenter.participation.manageLink', { defaultValue: 'Employees' })}</span>
              <ArrowRight className="w-3.5 h-3.5" />
            </Link>
          </div>

          {participation.totalEmployees === 0 ? (
            <div className="flex-1 flex flex-col items-center justify-center rounded-xl border border-dashed border-slate-200 bg-slate-50/70 px-4 py-6 text-center space-y-2.5">
              <Users className="w-7 h-7 text-slate-400" />
              <p className="text-sm font-semibold text-slate-800">
                {t('org.actionCenter.participation.emptyTitle', {
                  defaultValue: 'No employees added yet',
                })}
              </p>
              <p className="text-xs text-slate-500 max-w-xs">
                {t('org.actionCenter.participation.emptyDesc', {
                  defaultValue: 'Add your team members to track participation and organization-wide emissions.',
                })}
              </p>
              <Link
                to="/org/employees"
                className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-800 hover:bg-emerald-900 px-3.5 py-2 text-xs font-semibold text-white transition-colors"
              >
                <span>{t('org.employees.addEmployee', { defaultValue: 'Add Employee' })}</span>
                <ArrowRight className="w-3.5 h-3.5" />
              </Link>
            </div>
          ) : (
            <div className="flex-1 flex flex-col justify-between gap-4">
              <div className="flex items-end justify-between gap-3">
                <div>
                  <span className="text-3xl font-extrabold tracking-tight text-slate-900">
                    {formatNum(participationPct, 1)}%
                  </span>
                  <p className="text-xs text-slate-500 mt-0.5">
                    {t('org.actionCenter.participation.rateLabel', {
                      defaultValue: 'Workforce participation rate',
                    })}
                  </p>
                </div>
                <span
                  className={`inline-flex items-center rounded-full border px-2.5 py-1 text-xs font-semibold ${
                    participationPct >= 70
                      ? 'bg-emerald-50 text-emerald-700 border-emerald-200'
                      : participationPct >= 50
                      ? 'bg-amber-50 text-amber-800 border-amber-200'
                      : 'bg-rose-50 text-rose-700 border-rose-200'
                  }`}
                >
                  {participationPct >= 70
                    ? t('org.actionCenter.participation.strong', { defaultValue: 'Strong' })
                    : participationPct >= 50
                    ? t('org.actionCenter.participation.moderate', { defaultValue: 'Moderate' })
                    : t('org.actionCenter.participation.needsAttention', { defaultValue: 'Low' })}
                </span>
              </div>

              {/* Progress Bar */}
              <div
                className="h-3 w-full rounded-full bg-slate-100 overflow-hidden"
                role="progressbar"
                aria-valuenow={Math.round(participationPct)}
                aria-valuemin={0}
                aria-valuemax={100}
              >
                <div
                  className={`h-full rounded-full transition-all duration-500 ${
                    participationPct >= 70
                      ? 'bg-emerald-600'
                      : participationPct >= 50
                      ? 'bg-amber-500'
                      : 'bg-rose-500'
                  }`}
                  style={{ width: `${participationPct}%` }}
                />
              </div>

              {/* Breakdown Metrics */}
              <div className="grid grid-cols-3 gap-3 pt-1">
                <div className="rounded-xl border border-slate-100 bg-slate-50/80 px-3 py-2.5">
                  <div className="flex items-center gap-1.5 text-[11px] font-medium text-slate-500">
                    <Users className="w-3.5 h-3.5 text-slate-400" />
                    <span className="truncate">
                      {t('org.actionCenter.participation.total', { defaultValue: 'Total' })}
                    </span>
                  </div>
                  <p className="mt-1 text-lg font-bold text-slate-900">
                    {participation.totalEmployees}
                  </p>
                </div>

                <div className="rounded-xl border border-emerald-100 bg-emerald-50/60 px-3 py-2.5">
                  <div className="flex items-center gap-1.5 text-[11px] font-medium text-emerald-700">
                    <UserCheck className="w-3.5 h-3.5 text-emerald-600" />
                    <span className="truncate">
                      {t('org.actionCenter.participation.logged', { defaultValue: 'Active' })}
                    </span>
                  </div>
                  <p className="mt-1 text-lg font-bold text-emerald-800">
                    {participation.loggedCount}
                  </p>
                </div>

                <div className="rounded-xl border border-amber-100 bg-amber-50/60 px-3 py-2.5">
                  <div className="flex items-center gap-1.5 text-[11px] font-medium text-amber-800">
                    <UserMinus className="w-3.5 h-3.5 text-amber-600" />
                    <span className="truncate">
                      {t('org.actionCenter.participation.notLogged', { defaultValue: 'No Logs' })}
                    </span>
                  </div>
                  <p className="mt-1 text-lg font-bold text-amber-900">
                    {participation.notLoggedCount}
                  </p>
                </div>
              </div>
            </div>
          )}
        </div>

        {/* B. Sustainability Target Tracker */}
        <div className="flex flex-col rounded-2xl border border-slate-200 bg-white p-5 sm:p-6 shadow-sm">
          <div className="flex items-start justify-between gap-3 mb-4">
            <div className="flex items-center gap-2.5 min-w-0">
              <div className="w-9 h-9 rounded-xl bg-emerald-50 border border-emerald-100 text-emerald-700 flex items-center justify-center flex-shrink-0">
                <Target className="w-4.5 h-4.5" />
              </div>
              <div className="min-w-0">
                <h3 className="font-bold text-slate-900 text-sm sm:text-base">
                  {t('org.actionCenter.target.title', {
                    defaultValue: 'Sustainability Target Tracker',
                  })}
                </h3>
                <p className="text-xs text-slate-500">
                  {t('org.actionCenter.target.subtitle', {
                    defaultValue: '30-day organization emissions budget and status',
                  })}
                </p>
              </div>
            </div>

            {target.configured && (
              <button
                type="button"
                onClick={openTargetModal}
                className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white hover:bg-slate-50 px-2.5 py-1.5 text-xs font-semibold text-slate-700 transition-colors flex-shrink-0"
              >
                <Pencil className="w-3 h-3" />
                <span>{t('org.actionCenter.target.edit', { defaultValue: 'Edit' })}</span>
              </button>
            )}
          </div>

          {!target.configured ? (
            <div className="flex-1 flex flex-col items-center justify-center rounded-xl border border-dashed border-emerald-200 bg-emerald-50/40 px-4 py-6 text-center space-y-2.5">
              <Target className="w-7 h-7 text-emerald-600" />
              <p className="text-sm font-semibold text-slate-900">
                {t('org.actionCenter.target.notConfiguredTitle', {
                  defaultValue: 'No monthly emission target set',
                })}
              </p>
              <p className="text-xs text-slate-600 max-w-sm">
                {t('org.actionCenter.target.notConfiguredDesc', {
                  emissions: formatNum(target.currentEmissionsKg, 1),
                  defaultValue: 'Current 30-day footprint is {{emissions}} kg CO₂e. Configure a monthly budget to monitor On Track, At Risk, or Exceeded status.',
                })}
              </p>
              <Button
                size="sm"
                variant="secondary"
                icon={Target}
                onClick={openTargetModal}
              >
                {t('org.actionCenter.target.setButton', {
                  defaultValue: 'Set Monthly Target',
                })}
              </Button>
            </div>
          ) : (
            <div className="flex-1 flex flex-col justify-between gap-4">
              <div className="flex items-start justify-between gap-3">
                <div>
                  <div className="flex items-baseline gap-1.5 flex-wrap">
                    <span className="text-2xl sm:text-3xl font-extrabold tracking-tight text-slate-900">
                      {formatNum(target.currentEmissionsKg, 1)}
                    </span>
                    <span className="text-sm font-semibold text-slate-500">
                      / {formatNum(target.monthlyTargetKg, 1)} {t('common.kgCO2e')}
                    </span>
                  </div>
                  <p className="text-xs text-slate-500 mt-0.5">
                    {t('org.actionCenter.target.usedLabel', {
                      percent: formatNum(target.usedPercent, 1),
                      defaultValue: '{{percent}}% of monthly budget used',
                    })}
                  </p>
                </div>

                <span
                  className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-1 text-xs font-semibold whitespace-nowrap ${targetStatus.badge}`}
                >
                  <TargetStatusIcon className="w-3.5 h-3.5" />
                  <span>{t(targetStatus.key, { defaultValue: targetStatus.fallback })}</span>
                </span>
              </div>

              {/* Progress Bar */}
              <div
                className="h-3 w-full rounded-full bg-slate-100 overflow-hidden"
                role="progressbar"
                aria-valuenow={Math.round(targetBarPct)}
                aria-valuemin={0}
                aria-valuemax={100}
              >
                <div
                  className={`h-full rounded-full transition-all duration-500 ${targetStatus.bar}`}
                  style={{ width: `${targetBarPct}%` }}
                />
              </div>

              {/* Target Breakdown */}
              <div className="grid grid-cols-2 gap-3 pt-1">
                <div
                  className={`rounded-xl border px-3.5 py-2.5 ${
                    target.status === 'TARGET_EXCEEDED'
                      ? 'border-rose-100 bg-rose-50/70'
                      : 'border-emerald-100 bg-emerald-50/60'
                  }`}
                >
                  <p className="text-[11px] font-medium text-slate-600">
                    {target.status === 'TARGET_EXCEEDED'
                      ? t('org.actionCenter.target.exceededBy', { defaultValue: 'Exceeded By' })
                      : t('org.actionCenter.target.remainingBudget', { defaultValue: 'Remaining Budget' })}
                  </p>
                  <p
                    className={`mt-1 text-base sm:text-lg font-bold ${
                      target.status === 'TARGET_EXCEEDED' ? 'text-rose-700' : 'text-emerald-800'
                    }`}
                  >
                    {formatNum(
                      target.status === 'TARGET_EXCEEDED'
                        ? target.exceededByKg
                        : target.remainingBudgetKg,
                      1
                    )}{' '}
                    <span className="text-xs font-semibold">{t('common.kgCO2e')}</span>
                  </p>
                </div>

                <div className="rounded-xl border border-slate-100 bg-slate-50/80 px-3.5 py-2.5">
                  <p className="text-[11px] font-medium text-slate-600">
                    {t('org.actionCenter.target.achievement', {
                      defaultValue: 'Target Adherence',
                    })}
                  </p>
                  <p className="mt-1 text-base sm:text-lg font-bold text-slate-900">
                    {formatNum(target.achievementPercent, 1)}%
                  </p>
                </div>
              </div>
            </div>
          )}
        </div>
      </div>

      {/* Row 2: Environmental Alerts & Recommended Actions */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-5 items-stretch">
        {/* C. Environmental Alerts */}
        <div className="flex flex-col rounded-2xl border border-slate-200 bg-white p-5 sm:p-6 shadow-sm">
          <div className="flex items-center justify-between gap-3 mb-4">
            <div className="flex items-center gap-2.5 min-w-0">
              <div className="w-9 h-9 rounded-xl bg-amber-50 border border-amber-100 text-amber-700 flex items-center justify-center flex-shrink-0">
                <AlertTriangle className="w-4.5 h-4.5" />
              </div>
              <div className="min-w-0">
                <h3 className="font-bold text-slate-900 text-sm sm:text-base">
                  {t('org.actionCenter.alerts.title', {
                    defaultValue: 'Environmental Alerts',
                  })}
                </h3>
                <p className="text-xs text-slate-500">
                  {t('org.actionCenter.alerts.subtitle', {
                    defaultValue: 'Real-time signals derived from your organization data',
                  })}
                </p>
              </div>
            </div>
            {alerts.length > 0 && (
              <span className="inline-flex items-center rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-semibold text-slate-700 flex-shrink-0">
                {alerts.length}
              </span>
            )}
          </div>

          {alerts.length === 0 ? (
            <div className="flex-1 flex flex-col items-center justify-center rounded-xl border border-dashed border-emerald-200 bg-emerald-50/40 px-4 py-6 text-center space-y-1.5">
              <CheckCircle2 className="w-7 h-7 text-emerald-600" />
              <p className="text-sm font-semibold text-slate-800">
                {t('org.actionCenter.alerts.emptyTitle', {
                  defaultValue: 'No active environmental alerts',
                })}
              </p>
              <p className="text-xs text-slate-500 max-w-xs">
                {t('org.actionCenter.alerts.emptyDesc', {
                  defaultValue: 'Alerts appear automatically when spikes, high emitters, low participation, or target risks are detected.',
                })}
              </p>
            </div>
          ) : (
            <div className="space-y-2.5 flex-1">
              {alerts.map((alert) => {
                const style = ALERT_STYLES[alert.severity] || ALERT_STYLES.INFO;
                const AlertIcon = style.Icon;
                const params = formatParams(alert.params);
                return (
                  <div
                    key={alert.code}
                    className={`flex items-start gap-3 rounded-xl border p-3.5 ${style.wrap}`}
                  >
                    <div
                      className={`w-8 h-8 rounded-lg flex items-center justify-center flex-shrink-0 mt-0.5 ${style.iconWrap}`}
                    >
                      <AlertIcon className="w-4 h-4" />
                    </div>
                    <div className="min-w-0 flex-1 space-y-1">
                      <div className="flex items-start justify-between gap-2">
                        <p className="text-xs sm:text-sm font-bold text-slate-900 leading-snug">
                          {t(`org.actionCenter.alerts.items.${alert.code}.title`, params)}
                        </p>
                        <span
                          className={`rounded-full px-2 py-0.5 text-[10px] font-bold uppercase tracking-wide flex-shrink-0 ${style.badge}`}
                        >
                          {t(`org.actionCenter.severity.${alert.severity}`, {
                            defaultValue: alert.severity,
                          })}
                        </span>
                      </div>
                      <p className="text-xs text-slate-600 leading-relaxed">
                        {t(`org.actionCenter.alerts.items.${alert.code}.desc`, params)}
                      </p>
                      {alert.actionPath && (
                        <Link
                          to={alert.actionPath}
                          className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-800 hover:text-emerald-950 pt-0.5"
                        >
                          <span>
                            {t(
                              alert.actionPath === '/org/employees'
                                ? 'org.actionCenter.alerts.viewEmployees'
                                : 'org.actionCenter.alerts.reviewAnalytics',
                              {
                                defaultValue:
                                  alert.actionPath === '/org/employees'
                                    ? 'Manage Employees'
                                    : 'Review Analytics',
                              }
                            )}
                          </span>
                          <ArrowRight className="w-3 h-3" />
                        </Link>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>

        {/* D. Recommended Actions */}
        <div className="flex flex-col rounded-2xl border border-slate-200 bg-white p-5 sm:p-6 shadow-sm">
          <div className="flex items-center gap-2.5 mb-4">
            <div className="w-9 h-9 rounded-xl bg-emerald-50 border border-emerald-100 text-emerald-700 flex items-center justify-center flex-shrink-0">
              <Lightbulb className="w-4.5 h-4.5" />
            </div>
            <div className="min-w-0">
              <h3 className="font-bold text-slate-900 text-sm sm:text-base">
                {t('org.actionCenter.actions.title', {
                  defaultValue: 'Recommended Actions',
                })}
              </h3>
              <p className="text-xs text-slate-500">
                {t('org.actionCenter.actions.subtitle', {
                  defaultValue: 'Practical steps tailored to your organization footprint',
                })}
              </p>
            </div>
          </div>

          {actions.length === 0 ? (
            <div className="flex-1 flex flex-col items-center justify-center rounded-xl border border-dashed border-slate-200 bg-slate-50/70 px-4 py-6 text-center space-y-1.5">
              <Leaf className="w-7 h-7 text-emerald-600" />
              <p className="text-sm font-semibold text-slate-800">
                {t('org.actionCenter.actions.emptyTitle', {
                  defaultValue: 'Great sustainability posture',
                })}
              </p>
              <p className="text-xs text-slate-500 max-w-xs">
                {t('org.actionCenter.actions.emptyDesc', {
                  defaultValue: 'Continue monitoring employee trends and monthly targets to keep emissions on track.',
                })}
              </p>
            </div>
          ) : (
            <div className="space-y-2.5 flex-1">
              {actions.map((action) => {
                const ActionIcon = ACTION_ICON_MAP[action.category] || Lightbulb;
                const params = formatParams(action.params);
                const priorityClass =
                  PRIORITY_STYLES[action.priority] || PRIORITY_STYLES.MEDIUM;
                const isSetTargetAction = action.code === 'SET_MONTHLY_TARGET';

                return (
                  <div
                    key={action.code}
                    className="flex items-start gap-3 rounded-xl border border-slate-200/90 bg-slate-50/60 p-3.5 hover:border-emerald-200 hover:bg-emerald-50/30 transition-colors"
                  >
                    <div className="w-8 h-8 rounded-lg bg-white border border-slate-200 text-emerald-700 flex items-center justify-center flex-shrink-0 mt-0.5 shadow-2xs">
                      <ActionIcon className="w-4 h-4" />
                    </div>
                    <div className="min-w-0 flex-1 space-y-1">
                      <div className="flex items-start justify-between gap-2">
                        <p className="text-xs sm:text-sm font-bold text-slate-900 leading-snug">
                          {t(`org.actionCenter.actions.items.${action.code}.title`, params)}
                        </p>
                        <span
                          className={`rounded-full border px-2 py-0.5 text-[10px] font-bold uppercase tracking-wide flex-shrink-0 ${priorityClass}`}
                        >
                          {t(`org.actionCenter.priority.${action.priority}`, {
                            defaultValue: action.priority,
                          })}
                        </span>
                      </div>
                      <p className="text-xs text-slate-600 leading-relaxed">
                        {t(`org.actionCenter.actions.items.${action.code}.desc`, params)}
                      </p>

                      {isSetTargetAction ? (
                        <button
                          type="button"
                          onClick={openTargetModal}
                          className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-800 hover:text-emerald-950 pt-0.5"
                        >
                          <span>
                            {t('org.actionCenter.target.setButton', {
                              defaultValue: 'Set Monthly Target',
                            })}
                          </span>
                          <ArrowRight className="w-3 h-3" />
                        </button>
                      ) : action.actionPath ? (
                        <Link
                          to={action.actionPath}
                          className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-800 hover:text-emerald-950 pt-0.5"
                        >
                          <span>
                            {t(`org.actionCenter.actions.items.${action.code}.cta`, {
                              defaultValue: 'Take Action',
                            })}
                          </span>
                          <ArrowRight className="w-3 h-3" />
                        </Link>
                      ) : null}
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </div>

      {/* Set / Edit Monthly Emission Target Modal */}
      <Modal
        isOpen={isTargetModalOpen}
        onClose={closeTargetModal}
        centered
        disableClose={savingTarget}
        maxWidth="max-w-md"
        icon={Target}
        title={
          target.configured
            ? t('org.actionCenter.target.modalEditTitle', {
                defaultValue: 'Edit Monthly Emission Target',
              })
            : t('org.actionCenter.target.modalSetTitle', {
                defaultValue: 'Set Monthly Emission Target',
              })
        }
        subtitle={t('org.actionCenter.target.modalSubtitle', {
          defaultValue: 'Define your 30-day organization carbon budget in kg CO₂e.',
        })}
        footer={
          <div className="flex flex-col-reverse sm:flex-row sm:items-center sm:justify-between gap-2.5 w-full">
            <div>
              {target.configured && (
                <button
                  type="button"
                  disabled={savingTarget}
                  onClick={handleClearTarget}
                  className="text-xs font-semibold text-rose-600 hover:text-rose-700 disabled:opacity-50"
                >
                  {t('org.actionCenter.target.removeTarget', {
                    defaultValue: 'Remove Target',
                  })}
                </button>
              )}
            </div>
            <div className="flex flex-col-reverse sm:flex-row sm:items-center gap-2.5">
              <Button
                type="button"
                variant="outline"
                disabled={savingTarget}
                onClick={closeTargetModal}
              >
                {t('common.cancel')}
              </Button>
              <Button
                type="submit"
                form="org-target-form"
                variant="secondary"
                isLoading={savingTarget}
                disabled={savingTarget}
              >
                {savingTarget
                  ? t('org.actionCenter.target.saving', { defaultValue: 'Saving...' })
                  : t('common.save')}
              </Button>
            </div>
          </div>
        }
      >
        <form id="org-target-form" onSubmit={handleSaveTarget} className="space-y-4">
          {targetError && (
            <div
              role="alert"
              className="flex items-start gap-2 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs font-medium text-rose-700"
            >
              <AlertCircle className="w-4 h-4 mt-0.5 flex-shrink-0" />
              <span>{targetError}</span>
            </div>
          )}

          <div>
            <label
              htmlFor="org-monthly-target-input"
              className="block text-xs font-semibold text-slate-700 mb-1.5"
            >
              {t('org.actionCenter.target.inputLabel', {
                defaultValue: 'Monthly Emission Budget (kg CO₂e)',
              })}{' '}
              <span className="text-rose-600">*</span>
            </label>
            <div className="relative">
              <input
                id="org-monthly-target-input"
                type="number"
                step="0.01"
                min="0.01"
                disabled={savingTarget}
                value={targetInput}
                onChange={(e) => {
                  setTargetInput(e.target.value);
                  if (targetError) setTargetError('');
                }}
                placeholder="500.00"
                className="h-11 w-full rounded-xl border border-slate-300 bg-white pl-3.5 pr-20 text-sm font-semibold text-slate-900 focus:border-emerald-700 focus:outline-none focus:ring-2 focus:ring-emerald-700/15 disabled:bg-slate-50"
              />
              <span className="pointer-events-none absolute right-3.5 top-1/2 -translate-y-1/2 text-xs font-medium text-slate-400">
                {t('common.kgCO2e')}
              </span>
            </div>
            <p className="mt-2 text-xs text-slate-500">
              {t('org.actionCenter.target.currentReference', {
                emissions: formatNum(target.currentEmissionsKg, 1),
                defaultValue: 'Current 30-day emissions: {{emissions}} kg CO₂e.',
              })}
            </p>
          </div>
        </form>
      </Modal>
    </section>
  );
};

export default SustainabilityActionCenter;
