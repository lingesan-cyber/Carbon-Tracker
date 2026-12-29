import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  Activity,
  AlertCircle,
  AlertTriangle,
  ArrowLeft,
  Award,
  BarChart3,
  Briefcase,
  Building2,
  Calendar,
  CheckCircle2,
  Eye,
  FileSpreadsheet,
  Flame,
  Globe,
  Hash,
  History,
  Image as ImageIcon,
  Mail,
  MapPin,
  Pencil,
  Phone,
  Power,
  RefreshCw,
  Save,
  ShieldCheck,
  Target,
  TrendingDown,
  TrendingUp,
  Upload,
  UserCheck,
  Users,
  UserX,
  X,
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
import Card from '../../components/common/Card';
import Button from '../../components/common/Button';
import OrganizationLogo from '../../components/org/OrganizationLogo';
import { adminService } from '../../services/adminService';
import reportExportService from '../../services/reportExportService';
import { useNotification } from '../../context/NotificationContext';
import { translateCategory } from '../../utils/dynamicTranslation';
import { formatDate, formatEmission } from '../../utils/emissionCalculator';

const PERIODS = [
  { key: 'WEEKLY', labelKey: 'org.analytics.weekly', fallback: 'Weekly' },
  { key: 'MONTHLY', labelKey: 'org.analytics.monthly', fallback: 'Monthly' },
  { key: 'YEARLY', labelKey: 'org.analytics.yearly', fallback: 'Yearly' },
  { key: 'CUSTOM', labelKey: 'org.analytics.customRange', fallback: 'Custom Range' },
];

const BAR_COLORS = ['#10B981', '#059669', '#047857', '#065F46', '#022C22'];
const ALLOWED_LOGO_TYPES = ['image/png', 'image/jpeg', 'image/jpg', 'image/webp'];
const MAX_LOGO_SIZE_BYTES = 2 * 1024 * 1024;

const AdminOrganizationDetailsPage = () => {
  const { organizationId } = useParams();
  const { t } = useTranslation();
  const { showNotification } = useNotification();

  const [activeTab, setActiveTab] = useState('profile');
  const [details, setDetails] = useState(null);
  const [employees, setEmployees] = useState([]);
  const [auditLogs, setAuditLogs] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // Analytics filter state
  const [period, setPeriod] = useState('MONTHLY');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [selectedEmployeeUserId, setSelectedEmployeeUserId] = useState('');
  const [analytics, setAnalytics] = useState(null);
  const [analyticsLoading, setAnalyticsLoading] = useState(false);
  const [exportingReport, setExportingReport] = useState(false);

  // Edit modal
  const [editOpen, setEditOpen] = useState(false);
  const [editForm, setEditForm] = useState({
    organizationName: '',
    contactEmail: '',
    contactPhone: '',
    website: '',
    industry: '',
    address: '',
  });
  const [editError, setEditError] = useState('');
  const [savingEdit, setSavingEdit] = useState(false);

  // Logo upload
  const fileInputRef = useRef(null);
  const [uploadingLogo, setUploadingLogo] = useState(false);

  // Activate / Deactivate confirmation
  const [statusModalOpen, setStatusModalOpen] = useState(false);
  const [updatingStatus, setUpdatingStatus] = useState(false);

  // Read-only Employee Details modal
  const [viewingEmployee, setViewingEmployee] = useState(null);
  const [employeeDetailsLoading, setEmployeeDetailsLoading] = useState(false);

  const loadOrganizationBundle = useCallback(async () => {
    try {
      setLoading(true);
      setError('');
      const [detailsRes, empRes, auditRes] = await Promise.all([
        adminService.getOrganizationDetails(organizationId, { period: 'MONTHLY' }),
        adminService.getOrganizationEmployees(organizationId),
        adminService.getOrganizationAuditLogs(organizationId),
      ]);
      setDetails(detailsRes);
      setAnalytics(detailsRes.analytics);
      setEmployees(empRes);
      setAuditLogs(auditRes);
    } catch (err) {
      setError(err.response?.data?.message || t('common.error'));
    } finally {
      setLoading(false);
    }
  }, [organizationId, t]);

  useEffect(() => {
    loadOrganizationBundle();
  }, [loadOrganizationBundle]);

  const loadFilteredAnalytics = useCallback(async () => {
    if (period === 'CUSTOM' && (!fromDate || !toDate)) return;
    try {
      setAnalyticsLoading(true);
      const params = {
        period,
        employeeUserId: selectedEmployeeUserId || undefined,
      };
      if (period === 'CUSTOM' && fromDate && toDate) {
        params.from = fromDate;
        params.to = toDate;
      }
      const res = await adminService.getOrganizationAnalytics(organizationId, params);
      setAnalytics(res);
    } catch (err) {
      showNotification(err.response?.data?.message || t('common.error'), 'error');
    } finally {
      setAnalyticsLoading(false);
    }
  }, [organizationId, period, fromDate, toDate, selectedEmployeeUserId, showNotification, t]);

  useEffect(() => {
    if (!loading && details) {
      loadFilteredAnalytics();
    }
  }, [period, fromDate, toDate, selectedEmployeeUserId, loading, details, loadFilteredAnalytics]);

  const handleExportOrgAnalytics = async () => {
    if (exportingReport) return;
    if (period === 'CUSTOM' && (!fromDate || !toDate)) {
      showNotification(t('admin.organizations.messages.customRangeRequired'), 'error');
      return;
    }
    try {
      setExportingReport(true);
      await reportExportService.downloadAdminOrganizationReport(organizationId, {
        period,
        from: period === 'CUSTOM' ? fromDate : undefined,
        to: period === 'CUSTOM' ? toDate : undefined,
        employeeUserId: selectedEmployeeUserId || undefined,
      });
      showNotification(
        selectedEmployeeUserId
          ? t('admin.organizations.messages.employeeReportDownloaded')
          : t('admin.organizations.messages.orgReportDownloaded'),
        'success'
      );
    } catch (err) {
      showNotification(err.message || t('admin.organizations.messages.reportGenericFailed'), 'error');
    } finally {
      setExportingReport(false);
    }
  };

  const openEditModal = () => {
    if (!details?.profile) return;
    const p = details.profile;
    setEditError('');
    setEditForm({
      organizationName: p.organizationName || '',
      contactEmail: p.contactEmail || '',
      contactPhone: p.contactPhone || '',
      website: p.website || '',
      industry: p.industry || '',
      address: p.address || '',
    });
    setEditOpen(true);
  };

  const handleSaveProfile = async (e) => {
    e.preventDefault();
    const trimmedName = editForm.organizationName.trim();
    if (trimmedName.length < 2 || trimmedName.length > 150) {
      setEditError(t('org.profile.validation.nameLength', {
        defaultValue: 'Organization name must be between 2 and 150 characters.',
      }));
      return;
    }
    const trimmedEmail = editForm.contactEmail.trim();
    if (trimmedEmail && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmedEmail)) {
      setEditError(t('org.profile.validation.contactEmail', {
        defaultValue: 'Please enter a valid contact email address.',
      }));
      return;
    }
    try {
      setSavingEdit(true);
      setEditError('');
      await adminService.updateOrganization(organizationId, {
        organizationName: trimmedName,
        contactEmail: trimmedEmail || null,
        contactPhone: editForm.contactPhone.trim() || null,
        website: editForm.website.trim() || null,
        industry: editForm.industry.trim() || null,
        address: editForm.address.trim() || null,
      });
      showNotification(
        t('admin.organizations.messages.updated', { defaultValue: 'Organization profile updated successfully.' }),
        'success'
      );
      setEditOpen(false);
      await loadOrganizationBundle();
    } catch (err) {
      const msg = err.response?.data?.message || t('common.error');
      setEditError(msg);
      showNotification(msg, 'error');
    } finally {
      setSavingEdit(false);
    }
  };

  const handleLogoFileSelected = async (event) => {
    const file = event.target.files?.[0];
    if (!file) return;
    const mime = String(file.type || '').toLowerCase();
    if (!ALLOWED_LOGO_TYPES.includes(mime)) {
      showNotification(
        t('org.profile.logo.invalidFormat', {
          defaultValue: 'Please select a valid PNG, JPG, JPEG, or WebP image file.',
        }),
        'error'
      );
      event.target.value = '';
      return;
    }
    if (file.size > MAX_LOGO_SIZE_BYTES) {
      showNotification(
        t('org.profile.logo.tooLarge', { defaultValue: 'Logo file size must not exceed 2 MB.' }),
        'error'
      );
      event.target.value = '';
      return;
    }
    try {
      setUploadingLogo(true);
      await adminService.uploadOrganizationLogo(organizationId, file);
      showNotification(
        t('org.profile.logo.uploadSuccess', { defaultValue: 'Organization logo updated successfully.' }),
        'success'
      );
      await loadOrganizationBundle();
    } catch (err) {
      showNotification(err.response?.data?.message || t('common.error'), 'error');
    } finally {
      setUploadingLogo(false);
      event.target.value = '';
    }
  };

  const handleConfirmStatusChange = async () => {
    if (!details?.profile) return;
    const isActivating = details.profile.status !== 'ACTIVE';
    try {
      setUpdatingStatus(true);
      if (isActivating) {
        await adminService.activateOrganization(organizationId);
        showNotification(
          t('admin.organizations.messages.activated', {
            defaultValue: 'Organization account activated successfully.',
          }),
          'success'
        );
      } else {
        await adminService.deactivateOrganization(organizationId);
        showNotification(
          t('admin.organizations.messages.deactivated', {
            defaultValue: 'Organization account deactivated successfully.',
          }),
          'success'
        );
      }
      setStatusModalOpen(false);
      await loadOrganizationBundle();
    } catch (err) {
      showNotification(err.response?.data?.message || t('common.error'), 'error');
    } finally {
      setUpdatingStatus(false);
    }
  };

  const handleOpenEmployeeDetails = async (userId) => {
    try {
      setEmployeeDetailsLoading(true);
      const data = await adminService.getOrganizationEmployeeDetails(organizationId, userId);
      setViewingEmployee(data);
    } catch (err) {
      showNotification(err.response?.data?.message || t('common.error'), 'error');
    } finally {
      setEmployeeDetailsLoading(false);
    }
  };

  const trendData = useMemo(() => {
    if (!analytics) return [];
    if (period === 'YEARLY') {
      return (analytics.monthlyTrends || []).map((m) => ({
        label: String(m.month),
        emissions: Number(m.totalCo2Kg || 0),
      }));
    }
    if (period === 'CUSTOM' && (analytics.dailyTrends || []).length > 45) {
      return (analytics.weeklyTrends || []).map((w) => ({
        label: String(w.weekStart),
        emissions: Number(w.totalCo2Kg || 0),
      }));
    }
    return (analytics.dailyTrends || []).map((d) => ({
      label: String(d.date),
      emissions: Number(d.totalCo2Kg || 0),
    }));
  }, [analytics, period]);

  const categoryChartData = useMemo(() => {
    return (analytics?.categoryBreakdown || []).map((c) => ({
      name: translateCategory(c.category),
      emissions: Number(c.totalCo2Kg || 0),
    }));
  }, [analytics]);

  const logoFetcher = useCallback(
    () => adminService.fetchOrganizationLogoBlob(organizationId),
    [organizationId]
  );

  if (loading) {
    return (
      <div className="space-y-6 animate-fade-in">
        <div className="h-44 rounded-2xl bg-white border border-slate-200 animate-pulse" />
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          {[...Array(4)].map((_, i) => (
            <div key={i} className="h-28 rounded-2xl bg-white border border-slate-200 animate-pulse" />
          ))}
        </div>
      </div>
    );
  }

  if (error && !details) {
    return (
      <div className="py-16 text-center space-y-4">
        <p className="font-semibold text-rose-700">{error}</p>
        <Button onClick={loadOrganizationBundle} icon={RefreshCw}>
          {t('common.refresh', { defaultValue: 'Retry' })}
        </Button>
      </div>
    );
  }

  const profile = details?.profile;
  const stats = details?.analytics;
  const isActive = profile?.status === 'ACTIVE';

  const tabs = [
    { key: 'profile', label: t('admin.organizations.tabs.profile', { defaultValue: 'Organization Profile' }), icon: Building2 },
    { key: 'employees', label: t('admin.organizations.tabs.employees', { defaultValue: 'Employees' }), icon: Users },
    { key: 'analytics', label: t('admin.organizations.tabs.analytics', { defaultValue: 'Organization Analytics' }), icon: BarChart3 },
    { key: 'audit', label: t('admin.organizations.tabs.audit', { defaultValue: 'Audit History' }), icon: History },
  ];

  const inputClass =
    'w-full rounded-xl border border-slate-300 bg-slate-50 px-3.5 py-2.5 text-sm font-medium text-slate-800 focus:bg-white focus:outline-none focus:ring-2 focus:ring-emerald-500';
  const labelClass = 'mb-1.5 block text-xs font-bold uppercase tracking-wider text-slate-700';

  return (
    <div className="space-y-6 pb-10 animate-fade-in">
      <div>
        <Link
          to="/admin/organizations"
          className="inline-flex items-center gap-2 text-sm font-semibold text-emerald-700 hover:text-emerald-900"
        >
          <ArrowLeft className="h-4 w-4" />
          <span>{t('admin.organizations.backToList', { defaultValue: 'Back to Organization Management' })}</span>
        </Link>
      </div>

      {/* Organization Header Banner */}
      <div className="relative overflow-hidden rounded-2xl border border-emerald-900/80 bg-gradient-to-br from-forest-950 via-emerald-950 to-forest-900 p-6 sm:p-8 text-white shadow-card">
        <div className="relative z-10 flex flex-col lg:flex-row lg:items-center justify-between gap-6">
          <div className="flex items-center gap-5">
            <OrganizationLogo
              hasLogo={profile?.hasLogo}
              logoUrl={profile?.logoUrl}
              fetcher={logoFetcher}
              organizationName={profile?.organizationName}
              size="xl"
              dark
            />
            <div className="space-y-1.5 min-w-0">
              <div className="flex flex-wrap items-center gap-2">
                <span className="inline-flex items-center gap-1 rounded-full border border-emerald-500/30 bg-emerald-900/60 px-2.5 py-0.5 text-xs font-semibold text-emerald-200">
                  <Hash className="h-3.5 w-3.5" />
                  {t('org.profile.orgIdLabel', { defaultValue: 'Org ID' })}: #{profile?.id}
                </span>
                <span
                  className={`inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-xs font-semibold ${
                    isActive
                      ? 'bg-emerald-500/20 text-emerald-200 border border-emerald-400/30'
                      : 'bg-amber-500/20 text-amber-200 border border-amber-400/30'
                  }`}
                >
                  <ShieldCheck className="h-3.5 w-3.5" />
                  {isActive
                    ? t('org.profile.statusActive', { defaultValue: 'Active' })
                    : t('org.profile.statusInactive', { defaultValue: 'Inactive' })}
                </span>
              </div>
              <h1 className="text-2xl sm:text-3xl font-extrabold tracking-tight truncate">
                {profile?.organizationName}
              </h1>
              <p className="text-sm text-emerald-100/80 flex items-center gap-1.5 truncate">
                <Mail className="h-4 w-4 text-emerald-300 flex-shrink-0" />
                {profile?.email}
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2.5">
            <input
              ref={fileInputRef}
              type="file"
              accept=".png,.jpg,.jpeg,.webp,image/png,image/jpeg,image/webp"
              onChange={handleLogoFileSelected}
              className="hidden"
            />
            <Button
              type="button"
              variant="primary"
              icon={FileSpreadsheet}
              onClick={handleExportOrgAnalytics}
              isLoading={exportingReport}
              disabled={exportingReport}
            >
              {exportingReport
                ? t('admin.organizations.actions.generating')
                : t('admin.organizations.actions.downloadOrgExcel')}
            </Button>
            <Button
              type="button"
              variant="secondary"
              icon={Upload}
              onClick={() => fileInputRef.current?.click()}
              isLoading={uploadingLogo}
            >
              {t('org.profile.logo.replace', { defaultValue: 'Replace Logo' })}
            </Button>
            <Button type="button" variant="secondary" icon={Pencil} onClick={openEditModal}>
              {t('admin.organizations.actions.editInfo', { defaultValue: 'Edit Info' })}
            </Button>
            <Button
              type="button"
              variant="outline"
              icon={Power}
              onClick={() => setStatusModalOpen(true)}
            >
              {isActive
                ? t('admin.organizations.actions.deactivate', { defaultValue: 'Deactivate' })
                : t('admin.organizations.actions.activate', { defaultValue: 'Activate' })}
            </Button>
          </div>
        </div>
      </div>

      {/* Organization Statistics Summary Grid */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-slate-500">
            <span>{t('org.profile.metrics.totalEmployees', { defaultValue: 'Total Employees' })}</span>
            <Users className="h-4 w-4 text-emerald-600" />
          </div>
          <p className="mt-2 text-2xl font-extrabold text-slate-900">{profile?.employeeCount ?? 0}</p>
          <p className="mt-1 text-xs text-slate-500">
            {profile?.activeEmployeeCount ?? 0} {t('org.profile.statusActive', { defaultValue: 'Active' })} · {details?.inactiveEmployeeCount ?? 0}{' '}
            {t('org.profile.statusInactive', { defaultValue: 'Inactive' })}
          </p>
        </div>

        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-slate-500">
            <span>{t('org.analytics.totalOrgEmissions', { defaultValue: 'Total Org Emissions' })}</span>
            <Flame className="h-4 w-4 text-emerald-600" />
          </div>
          <p className="mt-2 text-2xl font-extrabold text-slate-900">
            {formatEmission(stats?.totalEmissionsKg ?? 0)} kg
          </p>
          <p className="mt-1 text-xs text-slate-500">
            {t('org.analytics.avgPerEmployee', { defaultValue: 'Avg / Employee' })}: {formatEmission(stats?.averageEmissionsPerEmployeeKg ?? 0)} kg
          </p>
        </div>

        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-slate-500">
            <span>{t('org.analytics.highestEmployee', { defaultValue: 'Highest Emitter' })}</span>
            <TrendingUp className="h-4 w-4 text-amber-600" />
          </div>
          <p className="mt-2 text-base font-extrabold text-slate-900 truncate">
            {stats?.highestEmissionEmployee?.name || '—'}
          </p>
          <p className="mt-1 text-xs text-slate-500">
            {stats?.highestEmissionEmployee
              ? `${formatEmission(stats.highestEmissionEmployee.totalEmissionsKg)} kg CO₂e`
              : t('admin.organizations.noDataYet', { defaultValue: 'No emission data yet' })}
          </p>
        </div>

        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-slate-500">
            <span>{t('org.analytics.lowestEmployee', { defaultValue: 'Lowest Emitter' })}</span>
            <TrendingDown className="h-4 w-4 text-emerald-600" />
          </div>
          <p className="mt-2 text-base font-extrabold text-slate-900 truncate">
            {stats?.lowestEmissionEmployee?.name || '—'}
          </p>
          <p className="mt-1 text-xs text-slate-500">
            {stats?.lowestEmissionEmployee
              ? `${formatEmission(stats.lowestEmissionEmployee.totalEmissionsKg)} kg CO₂e`
              : t('admin.organizations.noDataYet', { defaultValue: 'No emission data yet' })}
          </p>
        </div>
      </div>

      {/* Navigation Tabs */}
      <div className="flex flex-wrap gap-2 border-b border-slate-200 pb-2">
        {tabs.map(({ key, label, icon: Icon }) => {
          const active = activeTab === key;
          return (
            <button
              key={key}
              type="button"
              onClick={() => setActiveTab(key)}
              className={`inline-flex items-center gap-2 rounded-xl px-4 py-2.5 text-sm font-semibold transition-all cursor-pointer ${
                active
                  ? 'bg-emerald-600 text-white shadow-sm'
                  : 'bg-white text-slate-600 border border-slate-200 hover:bg-emerald-50 hover:text-emerald-700'
              }`}
            >
              <Icon className="h-4 w-4" />
              <span>{label}</span>
            </button>
          );
        })}
      </div>

      {/* Tab 1: Organization Profile */}
      {activeTab === 'profile' && (
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
          <Card
            title={t('org.profile.logo.title', { defaultValue: 'Organization Logo' })}
            subtitle={t('admin.organizations.logoHint', { defaultValue: 'Displayed across Organization Portal & Admin Console' })}
            icon={ImageIcon}
          >
            <div className="flex flex-col items-center text-center space-y-4">
              <OrganizationLogo
                hasLogo={profile?.hasLogo}
                logoUrl={profile?.logoUrl}
                fetcher={logoFetcher}
                organizationName={profile?.organizationName}
                size="xl"
              />
              <Button
                type="button"
                variant="outline"
                icon={Upload}
                onClick={() => fileInputRef.current?.click()}
                isLoading={uploadingLogo}
              >
                {t('org.profile.logo.replace', { defaultValue: 'Replace Logo' })}
              </Button>
            </div>
          </Card>

          <div className="lg:col-span-2">
            <Card
              title={t('org.profile.detailsTitle', { defaultValue: 'Organization Information' })}
              subtitle={t('org.profile.detailsSubtitle', { defaultValue: 'Verified organization profile stored in PostgreSQL' })}
              icon={Building2}
            >
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-sm">
                <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-4">
                  <p className="text-xs font-bold uppercase tracking-wider text-slate-500">
                    {t('org.profile.fields.organizationName', { defaultValue: 'Organization Name' })}
                  </p>
                  <p className="mt-1 font-semibold text-slate-900">{profile?.organizationName || '—'}</p>
                </div>
                <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-4">
                  <p className="text-xs font-bold uppercase tracking-wider text-slate-500">
                    {t('org.profile.fields.organizationEmail', { defaultValue: 'Organization Email' })}
                  </p>
                  <p className="mt-1 font-semibold text-slate-900 break-all">{profile?.email || '—'}</p>
                </div>
                <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-4">
                  <p className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
                    <Briefcase className="h-3.5 w-3.5 text-emerald-600" />
                    {t('org.profile.fields.industry', { defaultValue: 'Industry' })}
                  </p>
                  <p className="mt-1 font-medium text-slate-800">{profile?.industry || '—'}</p>
                </div>
                <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-4">
                  <p className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
                    <Mail className="h-3.5 w-3.5 text-emerald-600" />
                    {t('org.profile.fields.contactEmail', { defaultValue: 'Contact Email' })}
                  </p>
                  <p className="mt-1 font-medium text-slate-800 break-all">{profile?.contactEmail || '—'}</p>
                </div>
                <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-4">
                  <p className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
                    <Phone className="h-3.5 w-3.5 text-emerald-600" />
                    {t('org.profile.fields.contactPhone', { defaultValue: 'Contact Phone' })}
                  </p>
                  <p className="mt-1 font-medium text-slate-800">{profile?.contactPhone || '—'}</p>
                </div>
                <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-4">
                  <p className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
                    <Globe className="h-3.5 w-3.5 text-emerald-600" />
                    {t('org.profile.fields.website', { defaultValue: 'Website' })}
                  </p>
                  <p className="mt-1 font-medium text-slate-800 break-all">{profile?.website || '—'}</p>
                </div>
                <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-4">
                  <p className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
                    <MapPin className="h-3.5 w-3.5 text-emerald-600" />
                    {t('org.profile.fields.address', { defaultValue: 'Office Address' })}
                  </p>
                  <p className="mt-1 font-medium text-slate-800">{profile?.address || '—'}</p>
                </div>
                <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-4">
                  <p className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
                    <Calendar className="h-3.5 w-3.5 text-emerald-600" />
                    {t('org.profile.metrics.createdDate', { defaultValue: 'Created On' })}
                  </p>
                  <p className="mt-1 font-medium text-slate-800">{formatDate(profile?.createdAt)}</p>
                </div>
              </div>
            </Card>
          </div>
        </div>
      )}

      {/* Tab 2: Read-Only Employee Overview */}
      {activeTab === 'employees' && (
        <Card
          title={t('admin.organizations.employeesTitle', { defaultValue: 'Organization Employee Overview' })}
          subtitle={t('admin.organizations.employeesSubtitle', {
            defaultValue: 'Read-only workforce roster linked to this organization.',
          })}
          icon={Users}
        >
          {employees.length === 0 ? (
            <div className="py-12 text-center text-sm text-slate-500">
              {t('org.employees.emptyTitle', { defaultValue: 'No employees found' })}
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-sm">
                <thead className="bg-slate-50 text-left text-xs font-bold uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="px-4 py-3">{t('org.employees.fields.name', { defaultValue: 'Employee Name' })}</th>
                    <th className="px-4 py-3">{t('org.employees.fields.email', { defaultValue: 'Email' })}</th>
                    <th className="px-4 py-3">{t('org.employees.fields.employeeCode', { defaultValue: 'Employee ID' })}</th>
                    <th className="px-4 py-3">{t('org.employees.fields.department', { defaultValue: 'Department' })}</th>
                    <th className="px-4 py-3">{t('admin.organizations.cols.status', { defaultValue: 'Status' })}</th>
                    <th className="px-4 py-3">{t('admin.organizations.cols.createdDate', { defaultValue: 'Created Date' })}</th>
                    <th className="px-4 py-3">{t('org.employees.table.emissions', { defaultValue: 'Total CO₂e' })}</th>
                    <th className="px-4 py-3 text-right">{t('common.actions', { defaultValue: 'Actions' })}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {employees.map((emp) => (
                    <tr key={emp.id} className="hover:bg-emerald-50/30">
                      <td className="px-4 py-3 font-bold text-slate-900">{emp.name}</td>
                      <td className="px-4 py-3 text-slate-600">{emp.email}</td>
                      <td className="px-4 py-3 font-mono text-xs text-slate-600">{emp.employeeCode || `#${emp.userId}`}</td>
                      <td className="px-4 py-3 text-slate-600">{emp.department || '—'}</td>
                      <td className="px-4 py-3">
                        <span
                          className={`inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-xs font-bold ${
                            emp.active
                              ? 'bg-emerald-50 text-emerald-700 border border-emerald-200'
                              : 'bg-slate-100 text-slate-600 border border-slate-200'
                          }`}
                        >
                          {emp.active
                            ? t('org.profile.statusActive', { defaultValue: 'Active' })
                            : t('org.profile.statusInactive', { defaultValue: 'Inactive' })}
                        </span>
                      </td>
                      <td className="px-4 py-3 text-xs text-slate-500">{formatDate(emp.createdAt)}</td>
                      <td className="px-4 py-3 font-semibold text-slate-900">
                        {formatEmission(emp.totalEmissionsKg)} kg CO₂e
                      </td>
                      <td className="px-4 py-3 text-right">
                        <Button
                          type="button"
                          variant="outline"
                          icon={Eye}
                          onClick={() => handleOpenEmployeeDetails(emp.userId)}
                        >
                          {t('admin.viewDetails', { defaultValue: 'View Details' })}
                        </Button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </Card>
      )}

      {/* Tab 3: Organization Analytics */}
      {activeTab === 'analytics' && (
        <div className="space-y-6">
          {/* Analytics Filters */}
          <Card
            title={t('org.nav.analytics', { defaultValue: 'Organization Analytics' })}
            subtitle={t('org.analytics.subtitle', {
              defaultValue: 'Scoped emission trends and employee breakdowns computed directly from activity logs.',
            })}
            icon={BarChart3}
          >
            <div className="flex flex-wrap items-center gap-3">
              <div className="flex flex-wrap gap-2">
                {PERIODS.map((p) => (
                  <button
                    key={p.key}
                    type="button"
                    onClick={() => setPeriod(p.key)}
                    className={`rounded-xl px-3.5 py-2 text-xs font-bold transition-colors cursor-pointer ${
                      period === p.key
                        ? 'bg-emerald-600 text-white'
                        : 'bg-slate-100 text-slate-700 hover:bg-emerald-50 hover:text-emerald-700'
                    }`}
                  >
                    {t(p.labelKey, { defaultValue: p.fallback })}
                  </button>
                ))}
              </div>

              {period === 'CUSTOM' && (
                <div className="flex flex-wrap items-center gap-2">
                  <input
                    type="date"
                    value={fromDate}
                    onChange={(e) => setFromDate(e.target.value)}
                    className="rounded-xl border border-slate-300 px-3 py-1.5 text-xs"
                  />
                  <span className="text-xs text-slate-400">→</span>
                  <input
                    type="date"
                    value={toDate}
                    onChange={(e) => setToDate(e.target.value)}
                    className="rounded-xl border border-slate-300 px-3 py-1.5 text-xs"
                  />
                </div>
              )}

              <select
                value={selectedEmployeeUserId}
                onChange={(e) => setSelectedEmployeeUserId(e.target.value)}
                className="ml-auto rounded-xl border border-slate-300 bg-slate-50 px-3.5 py-2 text-xs font-semibold text-slate-800"
              >
                <option value="">{t('admin.organizations.allEmployees', { defaultValue: 'All Employees' })}</option>
                {employees.map((e) => (
                  <option key={e.userId} value={e.userId}>
                    {e.name}
                  </option>
                ))}
              </select>

              <Button
                type="button"
                variant="primary"
                size="sm"
                icon={FileSpreadsheet}
                onClick={handleExportOrgAnalytics}
                isLoading={exportingReport}
                disabled={exportingReport}
              >
                {exportingReport
                  ? t('admin.organizations.actions.generating')
                  : selectedEmployeeUserId
                    ? t('admin.organizations.actions.downloadEmployeeExcel')
                    : t('admin.organizations.actions.downloadExcel')}
              </Button>
            </div>
          </Card>

          {analyticsLoading ? (
            <div className="h-64 rounded-2xl bg-white border border-slate-200 animate-pulse" />
          ) : (
            <>
              <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
                <Card
                  title={t('admin.organizations.analyticsTrend', { defaultValue: 'Emission Trend' })}
                  icon={TrendingUp}
                >
                  <div className="h-72">
                    <ResponsiveContainer width="100%" height="100%">
                      <AreaChart data={trendData}>
                        <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                        <XAxis dataKey="label" tick={{ fontSize: 11 }} />
                        <YAxis tick={{ fontSize: 11 }} />
                        <Tooltip formatter={(val) => [`${formatEmission(val)} ${t('common.kgCO2e')}`, t('admin.organizations.chartCo2e')]} />
                        <Area
                          type="monotone"
                          dataKey="emissions"
                          stroke="#059669"
                          fill="#10B981"
                          fillOpacity={0.2}
                          strokeWidth={2}
                        />
                      </AreaChart>
                    </ResponsiveContainer>
                  </div>
                </Card>

                <Card
                  title={t('admin.organizations.analyticsCategory', { defaultValue: 'Category Breakdown' })}
                  icon={BarChart3}
                >
                  <div className="h-72">
                    <ResponsiveContainer width="100%" height="100%">
                      <BarChart data={categoryChartData}>
                        <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                        <XAxis dataKey="name" tick={{ fontSize: 11 }} />
                        <YAxis tick={{ fontSize: 11 }} />
                        <Tooltip formatter={(val) => [`${formatEmission(val)} ${t('common.kgCO2e')}`, t('admin.organizations.chartCo2e')]} />
                        <Bar dataKey="emissions" radius={[8, 8, 0, 0]}>
                          {categoryChartData.map((_, idx) => (
                            <Cell key={idx} fill={BAR_COLORS[idx % BAR_COLORS.length]} />
                          ))}
                        </Bar>
                      </BarChart>
                    </ResponsiveContainer>
                  </div>
                </Card>
              </div>

              <Card
                title={t('admin.organizations.employeeBreakdownTitle', { defaultValue: 'Employee-wise Emissions' })}
                icon={Users}
              >
                <div className="overflow-x-auto">
                  <table className="min-w-full divide-y divide-slate-200 text-sm">
                    <thead className="bg-slate-50 text-left text-xs font-bold uppercase tracking-wider text-slate-500">
                      <tr>
                        <th className="px-4 py-3">{t('org.employees.table.employee', { defaultValue: 'Employee' })}</th>
                        <th className="px-4 py-3">{t('org.employees.fields.department', { defaultValue: 'Department' })}</th>
                        <th className="px-4 py-3">{t('categories.TRANSPORTATION', { defaultValue: 'Transport' })}</th>
                        <th className="px-4 py-3">{t('org.analytics.cols.electricity', { defaultValue: 'Electricity' })}</th>
                        <th className="px-4 py-3">{t('categories.FOOD', { defaultValue: 'Food' })}</th>
                        <th className="px-4 py-3">{t('categories.SHOPPING', { defaultValue: 'Shopping' })}</th>
                        <th className="px-4 py-3">{t('org.analytics.cols.total', { defaultValue: 'Total' })}</th>
                        <th className="px-4 py-3">{t('org.analytics.cols.contribution', { defaultValue: 'Contribution' })}</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100 bg-white">
                      {(analytics?.employeeEmissions || []).map((row) => (
                        <tr key={row.userId} className="hover:bg-emerald-50/30">
                          <td className="px-4 py-3 font-bold text-slate-900">{row.name}</td>
                          <td className="px-4 py-3 text-slate-600">{row.department || '—'}</td>
                          <td className="px-4 py-3">{formatEmission(row.transportEmissionsKg)} kg</td>
                          <td className="px-4 py-3">{formatEmission(row.electricityEmissionsKg)} kg</td>
                          <td className="px-4 py-3">{formatEmission(row.foodEmissionsKg)} kg</td>
                          <td className="px-4 py-3">{formatEmission(row.shoppingEmissionsKg)} kg</td>
                          <td className="px-4 py-3 font-bold text-slate-900">{formatEmission(row.totalEmissionsKg)} kg</td>
                          <td className="px-4 py-3 font-semibold text-emerald-700">{row.contributionPercent}%</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </Card>
            </>
          )}
        </div>
      )}

      {/* Tab 4: Admin Audit History */}
      {activeTab === 'audit' && (
        <Card
          title={t('admin.organizations.auditTitle', { defaultValue: 'Organization Audit History' })}
          subtitle={t('admin.organizations.auditSubtitle', {
            defaultValue: 'Immutable log of organization creation, profile updates, and account status changes.',
          })}
          icon={History}
        >
          {auditLogs.length === 0 ? (
            <div className="py-12 text-center text-sm text-slate-500">
              {t('admin.organizations.auditEmpty', { defaultValue: 'No audit history recorded yet.' })}
            </div>
          ) : (
            <div className="space-y-3">
              {auditLogs.map((log) => (
                <div
                  key={log.id}
                  className="flex flex-col sm:flex-row sm:items-center justify-between gap-2 rounded-xl border border-slate-200 bg-slate-50/70 p-4"
                >
                  <div className="space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="rounded-full border border-emerald-200 bg-emerald-50 px-2.5 py-0.5 text-[11px] font-bold text-emerald-800">
                        {t(`admin.organizations.auditActions.${log.actionType}`, { defaultValue: log.actionType })}
                      </span>
                      {log.actorAdminId && (
                        <span className="text-xs font-mono text-slate-500">
                          {t('admin.organizations.auditAdminLabel', { id: log.actorAdminId })}
                        </span>
                      )}
                      {log.actorEmail && (
                        <span className="text-xs text-slate-500">{log.actorEmail}</span>
                      )}
                    </div>
                    <p className="text-sm font-medium text-slate-800">{log.summary}</p>
                  </div>
                  <span className="text-xs text-slate-500 flex-shrink-0">
                    {log.createdAt ? new Date(log.createdAt).toLocaleString() : '—'}
                  </span>
                </div>
              ))}
            </div>
          )}
        </Card>
      )}

      {/* Edit Organization Modal */}
      {editOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4 backdrop-blur-sm">
          <form
            onSubmit={handleSaveProfile}
            className="w-full max-w-2xl rounded-2xl border border-slate-200 bg-white p-6 shadow-2xl space-y-4 max-h-[90vh] overflow-y-auto"
          >
            <div className="flex items-center justify-between border-b border-slate-100 pb-3">
              <h3 className="text-lg font-bold text-slate-900">
                {t('admin.organizations.editTitle', { defaultValue: 'Edit Organization Profile' })}
              </h3>
              <button
                type="button"
                onClick={() => setEditOpen(false)}
                className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            {editError && (
              <div className="flex items-center gap-2 rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs text-rose-700">
                <AlertCircle className="h-4 w-4 flex-shrink-0" />
                <span>{editError}</span>
              </div>
            )}
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <label className={labelClass}>{t('org.profile.fields.organizationName', { defaultValue: 'Organization Name' })} *</label>
                <input
                  required
                  maxLength={150}
                  value={editForm.organizationName}
                  onChange={(e) => setEditForm((f) => ({ ...f, organizationName: e.target.value }))}
                  className={inputClass}
                />
              </div>
              <div>
                <label className={labelClass}>{t('org.profile.fields.industry', { defaultValue: 'Industry' })}</label>
                <input
                  maxLength={100}
                  value={editForm.industry}
                  onChange={(e) => setEditForm((f) => ({ ...f, industry: e.target.value }))}
                  className={inputClass}
                />
              </div>
              <div>
                <label className={labelClass}>{t('org.profile.fields.contactEmail', { defaultValue: 'Contact Email' })}</label>
                <input
                  type="email"
                  maxLength={255}
                  value={editForm.contactEmail}
                  onChange={(e) => setEditForm((f) => ({ ...f, contactEmail: e.target.value }))}
                  className={inputClass}
                />
              </div>
              <div>
                <label className={labelClass}>{t('org.profile.fields.contactPhone', { defaultValue: 'Contact Phone' })}</label>
                <input
                  maxLength={40}
                  value={editForm.contactPhone}
                  onChange={(e) => setEditForm((f) => ({ ...f, contactPhone: e.target.value }))}
                  className={inputClass}
                />
              </div>
              <div>
                <label className={labelClass}>{t('org.profile.fields.website', { defaultValue: 'Website' })}</label>
                <input
                  maxLength={255}
                  value={editForm.website}
                  onChange={(e) => setEditForm((f) => ({ ...f, website: e.target.value }))}
                  className={inputClass}
                />
              </div>
              <div>
                <label className={labelClass}>{t('org.profile.fields.address', { defaultValue: 'Office Address' })}</label>
                <input
                  maxLength={255}
                  value={editForm.address}
                  onChange={(e) => setEditForm((f) => ({ ...f, address: e.target.value }))}
                  className={inputClass}
                />
              </div>
            </div>
            <div className="flex justify-end gap-3 pt-2">
              <Button type="button" variant="outline" onClick={() => setEditOpen(false)} disabled={savingEdit}>
                {t('common.cancel', { defaultValue: 'Cancel' })}
              </Button>
              <Button type="submit" variant="primary" icon={Save} isLoading={savingEdit}>
                {t('org.profile.actions.saveChanges', { defaultValue: 'Save Changes' })}
              </Button>
            </div>
          </form>
        </div>
      )}

      {/* Activate / Deactivate Confirmation Modal */}
      {statusModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4 backdrop-blur-sm">
          <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 shadow-2xl space-y-4">
            <div className="flex items-start gap-3">
              <div
                className={`flex h-10 w-10 flex-shrink-0 items-center justify-center rounded-xl ${
                  isActive ? 'bg-amber-100 text-amber-700' : 'bg-emerald-100 text-emerald-700'
                }`}
              >
                {isActive ? <AlertTriangle className="h-5 w-5" /> : <CheckCircle2 className="h-5 w-5" />}
              </div>
              <div>
                <h3 className="text-lg font-bold text-slate-900">
                  {isActive
                    ? t('admin.organizations.confirmDeactivateTitle', { defaultValue: 'Deactivate Organization?' })
                    : t('admin.organizations.confirmActivateTitle', { defaultValue: 'Activate Organization?' })}
                </h3>
                <p className="mt-1 text-sm font-semibold text-slate-800">{profile?.organizationName}</p>
                <p className="mt-1 text-xs text-slate-600">
                  {isActive
                    ? t('admin.organizations.confirmDeactivateDesc', {
                        defaultValue:
                          'Setting this organization to INACTIVE will block organization admin and linked employee sign-in while preserving all accounts, associations, activity logs, goals, and badges.',
                      })
                    : t('admin.organizations.confirmActivateDesc', {
                        defaultValue:
                          'Activating this organization restores access for the organization administrator and active employees according to their individual account statuses.',
                      })}
                </p>
              </div>
            </div>
            <div className="flex justify-end gap-3 pt-2">
              <Button
                type="button"
                variant="outline"
                onClick={() => setStatusModalOpen(false)}
                disabled={updatingStatus}
              >
                {t('common.cancel', { defaultValue: 'Cancel' })}
              </Button>
              <Button
                type="button"
                variant="primary"
                onClick={handleConfirmStatusChange}
                isLoading={updatingStatus}
              >
                {isActive
                  ? t('admin.organizations.actions.deactivate', { defaultValue: 'Deactivate' })
                  : t('admin.organizations.actions.activate', { defaultValue: 'Activate' })}
              </Button>
            </div>
          </div>
        </div>
      )}

      {/* Read-Only Employee Details Modal */}
      {(viewingEmployee || employeeDetailsLoading) && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4 backdrop-blur-sm">
          <div className="w-full max-w-2xl rounded-2xl border border-slate-200 bg-white p-6 shadow-2xl space-y-5 max-h-[85vh] overflow-y-auto">
            {employeeDetailsLoading ? (
              <div className="py-12 text-center text-sm text-slate-500">
                {t('common.loading', { defaultValue: 'Loading employee details...' })}
              </div>
            ) : (
              <>
                <div className="flex items-start justify-between border-b border-slate-100 pb-3">
                  <div>
                    <h3 className="text-lg font-bold text-slate-900">{viewingEmployee?.user?.name}</h3>
                    <p className="text-xs text-slate-500">{viewingEmployee?.user?.email}</p>
                  </div>
                  <button
                    type="button"
                    onClick={() => setViewingEmployee(null)}
                    className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100"
                  >
                    <X className="h-5 w-5" />
                  </button>
                </div>

                <div className="grid grid-cols-3 gap-3 text-center">
                  <div className="rounded-xl border border-slate-200 bg-slate-50 p-3">
                    <Activity className="mx-auto h-4 w-4 text-emerald-600" />
                    <p className="mt-1 text-lg font-extrabold text-slate-900">
                      {viewingEmployee?.activities?.length ?? 0}
                    </p>
                    <p className="text-[11px] font-semibold text-slate-500">
                      {t('org.employees.table.activities', { defaultValue: 'Activities' })}
                    </p>
                  </div>
                  <div className="rounded-xl border border-slate-200 bg-slate-50 p-3">
                    <Target className="mx-auto h-4 w-4 text-emerald-600" />
                    <p className="mt-1 text-lg font-extrabold text-slate-900">
                      {viewingEmployee?.goals?.length ?? 0}
                    </p>
                    <p className="text-[11px] font-semibold text-slate-500">
                      {t('nav.goals', { defaultValue: 'Goals' })}
                    </p>
                  </div>
                  <div className="rounded-xl border border-slate-200 bg-slate-50 p-3">
                    <Award className="mx-auto h-4 w-4 text-emerald-600" />
                    <p className="mt-1 text-lg font-extrabold text-slate-900">
                      {viewingEmployee?.badges?.length ?? 0}
                    </p>
                    <p className="text-[11px] font-semibold text-slate-500">
                      {t('nav.badges', { defaultValue: 'Badges' })}
                    </p>
                  </div>
                </div>

                <div className="space-y-2">
                  <p className="text-xs font-bold uppercase tracking-wider text-slate-500">
                    {t('admin.organizations.recentActivities', { defaultValue: 'Recent Activity Logs (Read-only)' })}
                  </p>
                  {(viewingEmployee?.activities || []).length === 0 ? (
                    <p className="text-xs text-slate-500">
                      {t('admin.organizations.noDataYet', { defaultValue: 'No emission data yet' })}
                    </p>
                  ) : (
                    <div className="divide-y divide-slate-100 rounded-xl border border-slate-200 max-h-60 overflow-y-auto">
                      {viewingEmployee.activities.slice(0, 10).map((act) => (
                        <div key={act.id} className="flex items-center justify-between px-4 py-2.5 text-xs">
                          <div>
                            <p className="font-semibold text-slate-800">{translateCategory(act.category)}</p>
                            <p className="text-slate-500">{formatDate(act.logDate)}</p>
                          </div>
                          <span className="font-bold text-slate-900">{formatEmission(act.co2eKg)} kg CO₂e</span>
                        </div>
                      ))}
                    </div>
                  )}
                </div>

                <div className="flex justify-end">
                  <Button type="button" variant="outline" onClick={() => setViewingEmployee(null)}>
                    {t('common.close', { defaultValue: 'Close' })}
                  </Button>
                </div>
              </>
            )}
          </div>
        </div>
      )}
    </div>
  );
};

export default AdminOrganizationDetailsPage;
