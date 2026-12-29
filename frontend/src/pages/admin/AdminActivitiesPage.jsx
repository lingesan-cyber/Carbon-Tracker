import React, { useEffect, useState, useMemo, useCallback } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Activity,
  RefreshCw,
  Search,
  Calendar,
  Leaf,
  Users,
  X,
  FileSpreadsheet,
  AlertCircle,
  AlertTriangle,
  ChevronLeft,
  ChevronRight,
  Eye,
  TrendingUp,
  Layers,
  BarChart3,
} from 'lucide-react';
import Button from '../../components/common/Button';
import UserActivityDrawer from '../../components/admin/UserActivityDrawer';
import { adminService } from '../../services/adminService';
import reportExportService from '../../services/reportExportService';
import { useNotification } from '../../context/NotificationContext';
import { CATEGORIES } from '../../utils/constants';
import { translateCategory, translateActivityType } from '../../utils/dynamicTranslation';
import { formatDate, getLocalDateString, parseLocalDate } from '../../utils/emissionCalculator';

const DATE_PRESETS = [
  { id: 'ALL', labelKey: 'admin.userActivity.presets.all' },
  { id: 'LAST_7_DAYS', labelKey: 'admin.userActivity.presets.last7' },
  { id: 'LAST_30_DAYS', labelKey: 'admin.userActivity.presets.last30' },
  { id: 'LAST_90_DAYS', labelKey: 'admin.userActivity.presets.last90' },
  { id: 'CUSTOM', labelKey: 'admin.userActivity.presets.custom' },
];

const STATUS_BADGE = {
  ACTIVE: { labelKey: 'admin.userActivity.status.active', className: 'bg-emerald-50 text-emerald-800 border-emerald-200', dot: 'bg-emerald-600' },
  RECENT: { labelKey: 'admin.userActivity.status.recent', className: 'bg-slate-100 text-slate-700 border-slate-200', dot: 'bg-slate-500' },
  INACTIVE: { labelKey: 'admin.userActivity.status.inactive', className: 'bg-slate-50 text-slate-500 border-slate-200', dot: 'bg-slate-300' },
};

const getUserInitials = (name, email) => {
  if (name && name.trim()) {
    const parts = name.trim().split(/\s+/);
    if (parts.length >= 2) return (parts[0][0] + parts[1][0]).toUpperCase();
    return name.slice(0, 2).toUpperCase();
  }
  return email ? email.slice(0, 2).toUpperCase() : 'U';
};

const getDaysSince = (dateStr) => {
  const parsed = parseLocalDate(dateStr);
  if (!parsed) return null;
  const today = new Date();
  today.setHours(0, 0, 0, 0);
  parsed.setHours(0, 0, 0, 0);
  return Math.round((today.getTime() - parsed.getTime()) / (1000 * 60 * 60 * 24));
};

const deriveStatus = (lastDateStr) => {
  const days = getDaysSince(lastDateStr);
  if (days == null) return 'INACTIVE';
  if (days <= 7) return 'ACTIVE';
  if (days <= 30) return 'RECENT';
  return 'INACTIVE';
};

const AdminActivitiesPage = () => {
  const { t } = useTranslation();
  const { showNotification } = useNotification();

  const getActivityLabel = useCallback(
    (activityType) => {
      if (!activityType) return t('admin.userActivity.unspecifiedActivity');
      return translateActivityType(activityType);
    },
    [t]
  );

  const getCategoryLabel = useCallback(
    (catKey) => {
      const upper = (catKey || 'OTHER').toUpperCase();
      const fallback = translateCategory(upper) || (upper.charAt(0) + upper.slice(1).toLowerCase());
      return t(`categories.${upper}`, { defaultValue: fallback });
    },
    [t]
  );

  const formatRelative = useCallback(
    (dateStr) => {
      const days = getDaysSince(dateStr);
      if (days == null) return '';
      if (days <= 0) return t('admin.userActivity.relative.today');
      if (days === 1) return t('admin.userActivity.relative.yesterday');
      if (days < 30) return t('admin.userActivity.relative.daysAgo', { count: days });
      const months = Math.floor(days / 30);
      return months === 1
        ? t('admin.userActivity.relative.oneMonthAgo')
        : t('admin.userActivity.relative.monthsAgo', { count: months });
    },
    [t]
  );

  const [rawActivities, setRawActivities] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [exportingUserId, setExportingUserId] = useState(null);

  // Filters & table controls
  const [searchQuery, setSearchQuery] = useState('');
  const [selectedCategory, setSelectedCategory] = useState('ALL');
  const [sortBy, setSortBy] = useState('emissions_desc');
  const [datePreset, setDatePreset] = useState('ALL');
  const [customFrom, setCustomFrom] = useState('');
  const [customTo, setCustomTo] = useState('');
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(10);

  // Details drawer
  const [selectedUserId, setSelectedUserId] = useState(null);

  const loadActivities = useCallback(async () => {
    try {
      setLoading(true);
      setError('');

      const firstPage = await adminService.getActivities({ page: 0, size: 100 });
      const firstContent = firstPage?.content || [];
      const totalPages = firstPage?.totalPages || 1;

      let remainingPages = [];
      if (totalPages > 1) {
        const requests = [];
        for (let p = 1; p < Math.min(totalPages, 20); p++) {
          requests.push(adminService.getActivities({ page: p, size: 100 }));
        }
        remainingPages = await Promise.all(requests);
      }

      setRawActivities([
        ...firstContent,
        ...remainingPages.flatMap((res) => res?.content || []),
      ]);
    } catch (err) {
      setError(
        err.response?.status === 403
          ? t('admin.userActivity.errors.forbidden')
          : err.response?.data?.message || t('admin.userActivity.errors.loadFailed')
      );
    } finally {
      setLoading(false);
    }
  }, [t]);

  useEffect(() => {
    loadActivities();
  }, [loadActivities]);

  // Compute active date range bounds (exact local calendar dates)
  const dateBounds = useMemo(() => {
    if (datePreset === 'ALL') return { from: '', to: '' };
    if (datePreset === 'CUSTOM') return { from: customFrom, to: customTo };
    const now = new Date();
    const daysBack = datePreset === 'LAST_7_DAYS' ? 6 : datePreset === 'LAST_90_DAYS' ? 89 : 29;
    const start = new Date(now);
    start.setDate(now.getDate() - daysBack);
    return { from: getLocalDateString(start), to: getLocalDateString(now) };
  }, [datePreset, customFrom, customTo]);

  // Reset pagination whenever filters change
  useEffect(() => {
    setPage(0);
  }, [searchQuery, selectedCategory, sortBy, dateBounds.from, dateBounds.to, pageSize]);

  // Activities scoped by selected date range (and optional category for table)
  const dateFilteredActivities = useMemo(() => {
    const fromTime = dateBounds.from ? parseLocalDate(dateBounds.from)?.getTime() : null;
    const toTime = dateBounds.to ? parseLocalDate(dateBounds.to)?.getTime() : null;

    return rawActivities.filter((act) => {
      if (fromTime == null && toTime == null) return true;
      const t = act.logDate ? parseLocalDate(act.logDate)?.getTime() : null;
      if (t == null) return false;
      if (fromTime != null && t < fromTime) return false;
      if (toTime != null && t > toTime) return false;
      return true;
    });
  }, [rawActivities, dateBounds.from, dateBounds.to]);

  // Group ALL activities by user (used so drawer has full history for user-level filtering)
  const allUsersByKey = useMemo(() => {
    const map = new Map();
    rawActivities.forEach((act) => {
      const key = act.userId != null
        ? String(act.userId)
        : act.userEmail || act.userName || `anonymous_${act.id}`;
      if (!map.has(key)) {
        map.set(key, {
          userId: key,
          rawUserId: act.userId,
          userName: act.userName || t('admin.userActivity.unnamedUser'),
          userEmail: act.userEmail || t('admin.userActivity.noEmail'),
          allActivities: [],
          lastOverallDate: null,
        });
      }
      const entry = map.get(key);
      entry.allActivities.push(act);
      if (act.logDate) {
        const cur = parseLocalDate(act.logDate)?.getTime() || 0;
        const prev = parseLocalDate(entry.lastOverallDate)?.getTime() || 0;
        if (cur >= prev) entry.lastOverallDate = act.logDate;
      }
    });
    return map;
  }, [rawActivities, t]);

  // Aggregate metrics per user within selected date range (+ optional category)
  const groupedUsers = useMemo(() => {
    const map = new Map();

    dateFilteredActivities.forEach((act) => {
      if (selectedCategory !== 'ALL' && (act.category || '').toUpperCase() !== selectedCategory) {
        return;
      }
      const key = act.userId != null
        ? String(act.userId)
        : act.userEmail || act.userName || `anonymous_${act.id}`;

      if (!map.has(key)) {
        const full = allUsersByKey.get(key);
        map.set(key, {
          userId: key,
          rawUserId: act.userId,
          userName: act.userName || t('admin.userActivity.unnamedUser'),
          userEmail: act.userEmail || t('admin.userActivity.noEmail'),
          activities: [],
          allActivities: full?.allActivities || [],
          totalEmissions: 0,
          lastActivityDate: null,
          status: deriveStatus(full?.lastOverallDate),
        });
      }

      const u = map.get(key);
      u.activities.push(act);
      u.totalEmissions += Number(act.co2eKg) || 0;

      if (act.logDate) {
        const cur = parseLocalDate(act.logDate)?.getTime() || 0;
        const prev = parseLocalDate(u.lastActivityDate)?.getTime() || 0;
        if (cur >= prev) u.lastActivityDate = act.logDate;
      }
    });

    return Array.from(map.values()).map((u) => ({
      ...u,
      totalActivities: u.activities.length,
      totalEmissions: Number(u.totalEmissions.toFixed(2)),
    }));
  }, [dateFilteredActivities, selectedCategory, allUsersByKey, t]);

  // Dashboard summary KPI cards
  const summaryStats = useMemo(() => {
    const totalRegisteredWithActivity = allUsersByKey.size;
    const totalActivitiesInRange = dateFilteredActivities.length;
    const totalEmissionsInRange = dateFilteredActivities.reduce(
      (sum, a) => sum + (Number(a.co2eKg) || 0),
      0
    );
    const activeUsersInRange = new Set(
      dateFilteredActivities.map((a) => (a.userId != null ? String(a.userId) : a.userEmail || a.userName))
    ).size;

    return {
      totalRegisteredWithActivity,
      totalActivitiesInRange,
      totalEmissionsInRange: Number(totalEmissionsInRange.toFixed(2)),
      activeUsersInRange,
    };
  }, [allUsersByKey, dateFilteredActivities]);

  // Real data-driven Activity Insights
  const insights = useMemo(() => {
    // 1. Top contributing category in selected range
    const catTotals = new Map();
    dateFilteredActivities.forEach((act) => {
      const cat = (act.category || 'OTHER').toUpperCase();
      catTotals.set(cat, (catTotals.get(cat) || 0) + (Number(act.co2eKg) || 0));
    });
    const topCategoryEntry = Array.from(catTotals.entries()).sort((a, b) => b[1] - a[1])[0] || null;
    const topCategoryShare = topCategoryEntry && summaryStats.totalEmissionsInRange > 0
      ? (topCategoryEntry[1] / summaryStats.totalEmissionsInRange) * 100
      : 0;

    // 2. Most active user (highest logging frequency) in selected range
    const userLogCounts = new Map();
    dateFilteredActivities.forEach((act) => {
      const key = act.userId != null ? String(act.userId) : act.userEmail || act.userName;
      const cur = userLogCounts.get(key) || { userId: key, name: act.userName || t('admin.userActivity.unnamedUser'), count: 0 };
      cur.count += 1;
      userLogCounts.set(key, cur);
    });
    const mostFrequentUser = Array.from(userLogCounts.values()).sort((a, b) => b.count - a.count)[0] || null;

    // 3. Users with >= 2x emission increase (recent 7d vs prior 7d, min 10 kg baseline)
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    const msPerDay = 86400000;
    const spikeUsers = [];

    allUsersByKey.forEach((u) => {
      let recent7 = 0;
      let prior7 = 0;
      u.allActivities.forEach((act) => {
        const d = parseLocalDate(act.logDate);
        if (!d) return;
        d.setHours(0, 0, 0, 0);
        const diffDays = Math.round((today.getTime() - d.getTime()) / msPerDay);
        const val = Number(act.co2eKg) || 0;
        if (diffDays >= 0 && diffDays <= 6) recent7 += val;
        else if (diffDays >= 7 && diffDays <= 13) prior7 += val;
      });
      if (prior7 >= 10 && recent7 >= prior7 * 2) {
        spikeUsers.push({
          userId: u.userId,
          name: u.userName,
          recent7,
          prior7,
          ratio: recent7 / prior7,
        });
      }
    });
    spikeUsers.sort((a, b) => b.ratio - a.ratio);

    // 4. Average activities per active user
    const avgActivitiesPerUser = summaryStats.activeUsersInRange > 0
      ? summaryStats.totalActivitiesInRange / summaryStats.activeUsersInRange
      : 0;

    return {
      topCategory: topCategoryEntry
        ? { label: getCategoryLabel(topCategoryEntry[0]), emissions: topCategoryEntry[1], share: topCategoryShare }
        : null,
      mostFrequentUser,
      spikeUsers,
      avgActivitiesPerUser,
    };
  }, [dateFilteredActivities, allUsersByKey, summaryStats, getCategoryLabel, t]);

  // Apply search + sort
  const filteredUsers = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    const list = q
      ? groupedUsers.filter(
          (u) =>
            u.userName.toLowerCase().includes(q) ||
            u.userEmail.toLowerCase().includes(q) ||
            u.activities.some((act) => getActivityLabel(act.activityType).toLowerCase().includes(q))
        )
      : [...groupedUsers];

    list.sort((a, b) => {
      switch (sortBy) {
        case 'emissions_asc':
          return a.totalEmissions - b.totalEmissions;
        case 'activities_desc':
          return b.totalActivities - a.totalActivities;
        case 'latest_activity':
          return (parseLocalDate(b.lastActivityDate)?.getTime() || 0) - (parseLocalDate(a.lastActivityDate)?.getTime() || 0);
        case 'name_asc':
          return a.userName.localeCompare(b.userName, undefined, { sensitivity: 'base' });
        case 'emissions_desc':
        default:
          return b.totalEmissions - a.totalEmissions;
      }
    });
    return list;
  }, [groupedUsers, searchQuery, sortBy, getActivityLabel]);

  // Pagination slice
  const totalPages = Math.max(1, Math.ceil(filteredUsers.length / pageSize));
  const safePage = Math.min(page, totalPages - 1);
  const paginatedUsers = filteredUsers.slice(safePage * pageSize, safePage * pageSize + pageSize);

  const selectedDrawerUser = useMemo(() => {
    if (!selectedUserId) return null;
    const fromFiltered = groupedUsers.find((u) => u.userId === selectedUserId);
    if (fromFiltered) return fromFiltered;
    const full = allUsersByKey.get(selectedUserId);
    if (!full) return null;
    return {
      ...full,
      status: deriveStatus(full.lastOverallDate),
    };
  }, [selectedUserId, groupedUsers, allUsersByKey]);

  const handleExportUserExcel = async (user, overrideParams = {}) => {
    if (exportingUserId != null || user?.rawUserId == null) return;
    try {
      setExportingUserId(user.userId);
      const params = {
        from: overrideParams.from !== undefined ? overrideParams.from : (dateBounds.from || undefined),
        to: overrideParams.to !== undefined ? overrideParams.to : (dateBounds.to || undefined),
        category: overrideParams.category !== undefined
          ? overrideParams.category
          : (selectedCategory !== 'ALL' ? selectedCategory : undefined),
      };
      await reportExportService.downloadAdminUserReport(user.rawUserId, params);
      showNotification(t('admin.userActivity.messages.exportSuccess', { name: user.userName }), 'success');
    } catch (err) {
      showNotification(err.message || t('admin.userActivity.messages.exportFailed', { name: user.userName }), 'error');
    } finally {
      setExportingUserId(null);
    }
  };

  const resetFilters = () => {
    setSearchQuery('');
    setSelectedCategory('ALL');
    setSortBy('emissions_desc');
    setDatePreset('ALL');
    setCustomFrom('');
    setCustomTo('');
  };

  const hasActiveFilters = Boolean(searchQuery || selectedCategory !== 'ALL' || sortBy !== 'emissions_desc' || datePreset !== 'ALL');

  return (
    <div className="space-y-6 animate-fade-in pb-10">
      {/* Page Header */}
      <div className="flex flex-col gap-4 lg:flex-row lg:items-end lg:justify-between">
        <div>
          <p className="text-xs font-semibold uppercase tracking-wider text-emerald-800">
            {t('nav.administration')}
          </p>
          <h1 className="mt-1 text-2xl font-bold tracking-tight text-slate-900">
            {t('admin.activityMonitoring')}
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            {t('admin.userActivity.subtitle')}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <div className="inline-flex flex-wrap rounded-lg border border-slate-200 bg-white p-0.5 shadow-xs">
            {DATE_PRESETS.map((preset) => (
              <button
                key={preset.id}
                type="button"
                onClick={() => setDatePreset(preset.id)}
                className={`rounded-md px-2.5 py-1.5 text-xs font-medium transition-colors whitespace-nowrap ${
                  datePreset === preset.id
                    ? 'bg-emerald-800 text-white shadow-xs'
                    : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
                }`}
              >
                {t(preset.labelKey)}
              </button>
            ))}
          </div>

          <Button
            variant="outline"
            size="sm"
            icon={RefreshCw}
            onClick={loadActivities}
            disabled={loading}
            className="text-xs"
          >
            {t('common.refresh')}
          </Button>
        </div>
      </div>

      {/* Custom Date Inputs */}
      {datePreset === 'CUSTOM' && (
        <div className="flex flex-wrap items-center gap-3 rounded-xl border border-slate-200 bg-white px-4 py-3 text-xs">
          <Calendar className="h-4 w-4 text-slate-400" />
          <span className="font-medium text-slate-600">{t('admin.userActivity.dateRangeLabel')}</span>
          <input
            type="date"
            value={customFrom}
            max={customTo || undefined}
            onChange={(e) => setCustomFrom(e.target.value)}
            className="rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1.5 text-xs text-slate-800 focus:border-emerald-700 focus:bg-white focus:outline-none"
          />
          <span className="text-slate-400">{t('admin.userActivity.drawer.to')}</span>
          <input
            type="date"
            value={customTo}
            min={customFrom || undefined}
            onChange={(e) => setCustomTo(e.target.value)}
            className="rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1.5 text-xs text-slate-800 focus:border-emerald-700 focus:bg-white focus:outline-none"
          />
        </div>
      )}

      {/* Error Banner */}
      {error && (
        <div className="flex items-center gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800">
          <AlertCircle className="h-4 w-4 flex-shrink-0 text-rose-600" />
          <span className="flex-1 text-xs sm:text-sm font-medium">{error}</span>
          <Button size="sm" variant="outline" onClick={loadActivities}>{t('common.retry')}</Button>
        </div>
      )}

      {/* 4 Compact Summary KPI Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4 items-stretch">
        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs flex flex-col justify-between">
          <div className="flex items-center justify-between">
            <span className="text-xs font-medium text-slate-500">{t('admin.userActivity.kpi.usersWithActivity')}</span>
            <Users className="h-4 w-4 text-slate-400" />
          </div>
          <p className="mt-2 text-2xl font-bold tracking-tight text-slate-900">
            {loading ? '—' : summaryStats.totalRegisteredWithActivity}
          </p>
          <p className="mt-1 text-[11px] text-slate-400">{t('admin.userActivity.kpi.usersWithActivitySub')}</p>
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs flex flex-col justify-between">
          <div className="flex items-center justify-between">
            <span className="text-xs font-medium text-slate-500">{t('admin.activitiesRecorded')}</span>
            <Activity className="h-4 w-4 text-slate-400" />
          </div>
          <p className="mt-2 text-2xl font-bold tracking-tight text-slate-900">
            {loading ? '—' : summaryStats.totalActivitiesInRange.toLocaleString()}
          </p>
          <p className="mt-1 text-[11px] text-slate-400">
            {datePreset === 'ALL'
              ? t('admin.userActivity.kpi.activitiesRecordedSubAll')
              : t('admin.userActivity.kpi.activitiesRecordedSubRange')}
          </p>
        </div>

        <div className="rounded-xl border border-emerald-900/15 bg-white p-5 shadow-xs flex flex-col justify-between">
          <div className="flex items-center justify-between">
            <span className="text-xs font-medium text-slate-500">{t('admin.userActivity.kpi.totalEmissions')}</span>
            <Leaf className="h-4 w-4 text-emerald-700" />
          </div>
          <p className="mt-2 text-2xl font-bold tracking-tight text-emerald-900">
            {loading ? '—' : summaryStats.totalEmissionsInRange.toLocaleString(undefined, { minimumFractionDigits: 1, maximumFractionDigits: 1 })}{' '}
            <span className="text-xs font-medium text-slate-500">{t('common.kgCO2e')}</span>
          </p>
          <p className="mt-1 text-[11px] text-slate-400">
            {datePreset === 'ALL'
              ? t('admin.userActivity.kpi.totalEmissionsSubAll')
              : t('admin.userActivity.kpi.totalEmissionsSubRange')}
          </p>
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs flex flex-col justify-between">
          <div className="flex items-center justify-between">
            <span className="text-xs font-medium text-slate-500">{t('admin.userActivity.kpi.activeInRange')}</span>
            <Calendar className="h-4 w-4 text-slate-400" />
          </div>
          <p className="mt-2 text-2xl font-bold tracking-tight text-slate-900">
            {loading ? '—' : summaryStats.activeUsersInRange}
          </p>
          <p className="mt-1 text-[11px] text-slate-400">{t('admin.userActivity.kpi.activeInRangeSub')}</p>
        </div>
      </div>

      {/* Activity Insights (Compact Enterprise Intelligence Strip) */}
      {!loading && rawActivities.length > 0 && (
        <div className="rounded-xl border border-slate-200 bg-white shadow-xs overflow-hidden">
          <div className="border-b border-slate-100 px-5 py-3 flex items-center justify-between">
            <h2 className="text-xs font-bold uppercase tracking-wider text-slate-700 inline-flex items-center gap-2">
              <BarChart3 className="h-4 w-4 text-emerald-700" />
              {t('admin.userActivity.insights.title')}
            </h2>
            <span className="text-[11px] text-slate-400">{t('admin.userActivity.insights.subtitle')}</span>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 divide-y sm:divide-y-0 sm:divide-x divide-slate-100">
            <div className="p-4">
              <p className="text-[11px] font-medium text-slate-500 flex items-center gap-1.5">
                <Layers className="h-3.5 w-3.5 text-slate-400" />
                {t('admin.userActivity.insights.topCategory')}
              </p>
              {insights.topCategory ? (
                <>
                  <p className="mt-1.5 text-sm font-bold text-slate-900">{insights.topCategory.label}</p>
                  <p className="text-[11px] text-slate-500 mt-0.5">
                    {t('admin.userActivity.insights.topCategoryMeta', {
                      emissions: insights.topCategory.emissions.toFixed(1),
                      share: insights.topCategory.share.toFixed(0),
                    })}
                  </p>
                </>
              ) : (
                <p className="mt-1.5 text-xs text-slate-400">{t('admin.userActivity.insights.noDataInRange')}</p>
              )}
            </div>

            <div className="p-4">
              <p className="text-[11px] font-medium text-slate-500 flex items-center gap-1.5">
                <Activity className="h-3.5 w-3.5 text-slate-400" />
                {t('admin.userActivity.insights.mostFrequentLogger')}
              </p>
              {insights.mostFrequentUser ? (
                <>
                  <button
                    type="button"
                    onClick={() => setSelectedUserId(insights.mostFrequentUser.userId)}
                    className="mt-1.5 text-sm font-bold text-emerald-800 hover:underline truncate block max-w-full text-left"
                  >
                    {insights.mostFrequentUser.name}
                  </button>
                  <p className="text-[11px] text-slate-500 mt-0.5">
                    {t('admin.userActivity.insights.loggedCount', { count: insights.mostFrequentUser.count })}
                  </p>
                </>
              ) : (
                <p className="mt-1.5 text-xs text-slate-400">{t('admin.userActivity.insights.noDataInRange')}</p>
              )}
            </div>

            <div className="p-4">
              <p className="text-[11px] font-medium text-slate-500 flex items-center gap-1.5">
                <AlertTriangle className={`h-3.5 w-3.5 ${insights.spikeUsers.length > 0 ? 'text-amber-600' : 'text-slate-400'}`} />
                {t('admin.userActivity.insights.spikeWatch')}
              </p>
              {insights.spikeUsers.length > 0 ? (
                <>
                  <button
                    type="button"
                    onClick={() => setSelectedUserId(insights.spikeUsers[0].userId)}
                    className="mt-1.5 text-sm font-bold text-amber-800 hover:underline truncate block max-w-full text-left"
                  >
                    {t('admin.userActivity.insights.usersFlagged', { count: insights.spikeUsers.length })}
                  </button>
                  <p className="text-[11px] text-slate-500 mt-0.5 truncate">
                    {t('admin.userActivity.insights.topSpike', {
                      name: insights.spikeUsers[0].name,
                      ratio: insights.spikeUsers[0].ratio.toFixed(1),
                    })}
                  </p>
                </>
              ) : (
                <>
                  <p className="mt-1.5 text-sm font-semibold text-slate-800">{t('admin.userActivity.insights.normalPattern')}</p>
                  <p className="text-[11px] text-slate-500 mt-0.5">{t('admin.userActivity.insights.noSpikes')}</p>
                </>
              )}
            </div>

            <div className="p-4">
              <p className="text-[11px] font-medium text-slate-500 flex items-center gap-1.5">
                <TrendingUp className="h-3.5 w-3.5 text-slate-400" />
                {t('admin.userActivity.insights.avgLogsPerUser')}
              </p>
              <p className="mt-1.5 text-sm font-bold text-slate-900">
                {t('admin.userActivity.insights.avgActivitiesValue', { value: insights.avgActivitiesPerUser.toFixed(1) })}
              </p>
              <p className="text-[11px] text-slate-500 mt-0.5">
                {t('admin.userActivity.insights.acrossActiveUsers', { count: summaryStats.activeUsersInRange })}
              </p>
            </div>
          </div>
        </div>
      )}

      {/* User Activity Management Table Card */}
      <div className="rounded-xl border border-slate-200 bg-white shadow-xs overflow-hidden">
        {/* Table Toolbar */}
        <div className="border-b border-slate-200 p-4 flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
          <div className="relative flex-1 max-w-md">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder={t('admin.userActivity.searchPlaceholder')}
              className="w-full rounded-lg border border-slate-200 bg-slate-50/70 py-2 pl-9 pr-8 text-sm text-slate-800 placeholder-slate-400 focus:border-emerald-700 focus:bg-white focus:outline-none focus:ring-2 focus:ring-emerald-700/15"
            />
            {searchQuery && (
              <button
                type="button"
                onClick={() => setSearchQuery('')}
                className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
                aria-label={t('admin.clearSearch')}
              >
                <X className="h-3.5 w-3.5" />
              </button>
            )}
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <select
              value={selectedCategory}
              onChange={(e) => setSelectedCategory(e.target.value)}
              aria-label={t('admin.userActivity.filterCategoryAria')}
              className="rounded-lg border border-slate-200 bg-white py-2 pl-3 pr-7 text-xs font-medium text-slate-700 focus:border-emerald-700 focus:outline-none"
            >
              <option value="ALL">{t('admin.allCategories')}</option>
              {Object.keys(CATEGORIES).map((key) => (
                <option key={key} value={key}>{getCategoryLabel(key)}</option>
              ))}
            </select>

            <select
              value={sortBy}
              onChange={(e) => setSortBy(e.target.value)}
              aria-label={t('admin.userActivity.sortAria')}
              className="rounded-lg border border-slate-200 bg-white py-2 pl-3 pr-7 text-xs font-medium text-slate-700 focus:border-emerald-700 focus:outline-none"
            >
              <option value="emissions_desc">{t('admin.sort.highestEmissions')}</option>
              <option value="emissions_asc">{t('admin.sort.lowestEmissions')}</option>
              <option value="activities_desc">{t('admin.sort.mostActivities')}</option>
              <option value="latest_activity">{t('admin.userActivity.sort.recentActivity')}</option>
              <option value="name_asc">{t('admin.userActivity.sort.nameAZ')}</option>
            </select>

            {hasActiveFilters && (
              <button
                type="button"
                onClick={resetFilters}
                className="rounded-lg px-2.5 py-2 text-xs font-medium text-slate-500 hover:bg-slate-100 hover:text-slate-800 transition-colors"
              >
                {t('admin.userActivity.reset')}
              </button>
            )}
          </div>
        </div>

        {/* Data Table */}
        {loading ? (
          <div className="p-12 text-center">
            <RefreshCw className="mx-auto h-5 w-5 animate-spin text-emerald-700" />
            <p className="mt-2.5 text-xs font-medium text-slate-500">{t('admin.activities.loadingRecords')}</p>
          </div>
        ) : paginatedUsers.length === 0 ? (
          <div className="p-12 text-center">
            <Users className="mx-auto h-8 w-8 text-slate-300" />
            <p className="mt-3 text-sm font-semibold text-slate-800">
              {rawActivities.length === 0 ? t('admin.userActivity.emptyTitle') : t('admin.userActivity.emptyFilteredTitle')}
            </p>
            <p className="mt-1 text-xs text-slate-500">
              {rawActivities.length === 0
                ? t('admin.userActivity.emptyDesc')
                : t('admin.userActivity.emptyFilteredDesc')}
            </p>
            {hasActiveFilters && (
              <Button variant="outline" size="sm" onClick={resetFilters} className="mt-4">
                {t('admin.userActivity.clearFilters')}
              </Button>
            )}
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[780px] text-left text-sm">
              <thead className="border-b border-slate-200 bg-slate-50/80 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                <tr>
                  <th className="py-3 px-5">{t('admin.dashboard.userColumn')}</th>
                  <th className="py-3 px-4 text-right">{t('admin.userActivity.table.activities')}</th>
                  <th className="py-3 px-4 text-right">{t('admin.totalEmissions')}</th>
                  <th className="py-3 px-4">{t('admin.userActivity.table.lastActive')}</th>
                  <th className="py-3 px-4">{t('common.status')}</th>
                  <th className="py-3 px-5 text-right">{t('common.actions')}</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {paginatedUsers.map((user) => {
                  const badge = STATUS_BADGE[user.status] || STATUS_BADGE.INACTIVE;
                  const isExporting = exportingUserId === user.userId;

                  return (
                    <tr
                      key={user.userId}
                      onClick={() => setSelectedUserId(user.userId)}
                      className="cursor-pointer transition-colors hover:bg-slate-50/80"
                    >
                      <td className="py-3.5 px-5">
                        <div className="flex items-center gap-3 min-w-0">
                          <div className="flex h-9 w-9 flex-shrink-0 items-center justify-center rounded-lg border border-slate-200 bg-slate-100 text-xs font-bold text-slate-700">
                            {getUserInitials(user.userName, user.userEmail)}
                          </div>
                          <div className="min-w-0">
                            <p className="truncate text-sm font-semibold text-slate-900">{user.userName}</p>
                            <p className="truncate text-xs text-slate-500">{user.userEmail}</p>
                          </div>
                        </div>
                      </td>

                      <td className="py-3.5 px-4 text-right font-medium text-slate-700 tabular-nums">
                        {user.totalActivities}
                      </td>

                      <td className="py-3.5 px-4 text-right font-semibold text-slate-900 tabular-nums whitespace-nowrap">
                        {user.totalEmissions.toLocaleString(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 })}{' '}
                        <span className="text-xs font-normal text-slate-500">{t('common.kgCO2e')}</span>
                      </td>

                      <td className="py-3.5 px-4 whitespace-nowrap">
                        <p className="text-xs font-medium text-slate-800">{formatDate(user.lastActivityDate) || '—'}</p>
                        <p className="text-[11px] text-slate-400">{formatRelative(user.lastActivityDate)}</p>
                      </td>

                      <td className="py-3.5 px-4 whitespace-nowrap">
                        <span
                          className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-[11px] font-semibold ${badge.className}`}
                        >
                          <span className={`h-1.5 w-1.5 rounded-full ${badge.dot}`} />
                          {t(badge.labelKey)}
                        </span>
                      </td>

                      <td
                        className="py-3.5 px-5 text-right whitespace-nowrap"
                        onClick={(e) => e.stopPropagation()}
                      >
                        <div className="inline-flex items-center gap-1.5">
                          <button
                            type="button"
                            onClick={() => setSelectedUserId(user.userId)}
                            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:border-emerald-700/40 hover:text-emerald-800 transition-colors"
                          >
                            <Eye className="h-3.5 w-3.5" />
                            {t('admin.viewDetails')}
                          </button>

                          {user.rawUserId != null && (
                            <button
                              type="button"
                              disabled={exportingUserId != null}
                              onClick={() => handleExportUserExcel(user)}
                              title={t('admin.userActivity.table.exportExcelTitle', { name: user.userName })}
                              className="inline-flex items-center justify-center rounded-lg border border-slate-200 bg-white p-1.5 text-slate-500 hover:border-emerald-700/40 hover:text-emerald-800 disabled:opacity-40 transition-colors"
                            >
                              {isExporting ? (
                                <RefreshCw className="h-3.5 w-3.5 animate-spin text-emerald-700" />
                              ) : (
                                <FileSpreadsheet className="h-3.5 w-3.5" />
                              )}
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}

        {/* Pagination Footer */}
        {!loading && filteredUsers.length > 0 && (
          <div className="border-t border-slate-200 bg-slate-50/50 px-5 py-3 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 text-xs text-slate-600">
            <div className="flex items-center gap-3">
              <span>
                {t('admin.userActivity.pagination.showing', {
                  start: safePage * pageSize + 1,
                  end: Math.min((safePage + 1) * pageSize, filteredUsers.length),
                  total: filteredUsers.length,
                })}
              </span>
              <select
                value={pageSize}
                onChange={(e) => setPageSize(Number(e.target.value))}
                aria-label={t('admin.userActivity.pagination.rowsPerPageAria')}
                className="rounded-md border border-slate-200 bg-white px-2 py-1 text-xs text-slate-700 focus:border-emerald-700 focus:outline-none"
              >
                <option value={10}>{t('admin.userActivity.pagination.perPage', { count: 10 })}</option>
                <option value={25}>{t('admin.userActivity.pagination.perPage', { count: 25 })}</option>
                <option value={50}>{t('admin.userActivity.pagination.perPage', { count: 50 })}</option>
              </select>
            </div>

            <div className="flex items-center gap-2">
              <span className="text-slate-500">
                {t('admin.userActivity.pagination.pageOf', { current: safePage + 1, total: totalPages })}
              </span>
              <button
                type="button"
                disabled={safePage <= 0}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                className="rounded-lg border border-slate-200 bg-white p-1.5 text-slate-600 hover:bg-slate-100 disabled:opacity-40"
                aria-label={t('admin.userActivity.pagination.prevAria')}
              >
                <ChevronLeft className="h-4 w-4" />
              </button>
              <button
                type="button"
                disabled={safePage >= totalPages - 1}
                onClick={() => setPage((p) => Math.min(totalPages - 1, p + 1))}
                className="rounded-lg border border-slate-200 bg-white p-1.5 text-slate-600 hover:bg-slate-100 disabled:opacity-40"
                aria-label={t('admin.userActivity.pagination.nextAria')}
              >
                <ChevronRight className="h-4 w-4" />
              </button>
            </div>
          </div>
        )}
      </div>

      {/* Individual User Activity Details Slide-Over Drawer */}
      <UserActivityDrawer
        user={selectedDrawerUser}
        onClose={() => setSelectedUserId(null)}
        onExportExcel={handleExportUserExcel}
        isExportingExcel={selectedDrawerUser != null && exportingUserId === selectedDrawerUser.userId}
        initialFrom={dateBounds.from}
        initialTo={dateBounds.to}
        initialCategory={selectedCategory}
      />
    </div>
  );
};

export default AdminActivitiesPage;
