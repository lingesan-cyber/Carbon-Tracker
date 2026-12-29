import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  AlertCircle,
  AlertTriangle,
  ArrowUpDown,
  Building2,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Eye,
  FileSpreadsheet,
  Flame,
  Loader2,
  Pencil,
  Power,
  RefreshCw,
  Save,
  Search,
  ShieldCheck,
  ShieldOff,
  Trash2,
  Users,
  X,
} from 'lucide-react';
import Card from '../../components/common/Card';
import Button from '../../components/common/Button';
import OrganizationLogo from '../../components/org/OrganizationLogo';
import { adminService } from '../../services/adminService';
import reportExportService from '../../services/reportExportService';
import { useNotification } from '../../context/NotificationContext';
import { formatDate, formatEmission } from '../../utils/emissionCalculator';

const AdminOrganizationsPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { showNotification } = useNotification();

  const [summary, setSummary] = useState(null);
  const [pageData, setPageData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [exportingOrgId, setExportingOrgId] = useState(null);

  // Filters & Pagination
  const [searchInput, setSearchInput] = useState('');
  const [search, setSearch] = useState('');
  const [status, setStatus] = useState('ALL');
  const [industry, setIndustry] = useState('');
  const [sortBy, setSortBy] = useState('createdAt');
  const [sortDir, setSortDir] = useState('desc');
  const [page, setPage] = useState(0);
  const pageSize = 10;

  // Edit Organization modal
  const [editOrg, setEditOrg] = useState(null);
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

  // Activate / Deactivate modal
  const [statusModalOrg, setStatusModalOrg] = useState(null);
  const [updatingStatus, setUpdatingStatus] = useState(false);

  // Permanent Delete modal
  const [deleteModalOrg, setDeleteModalOrg] = useState(null);
  const [deleteConfirmEmail, setDeleteConfirmEmail] = useState('');
  const [deleteError, setDeleteError] = useState('');
  const [deletingOrg, setDeletingOrg] = useState(false);

  const loadData = useCallback(async () => {
    try {
      setLoading(true);
      setError('');
      const [summaryRes, listRes] = await Promise.all([
        adminService.getOrganizationSummary(),
        adminService.getOrganizations({
          search,
          status: status === 'ALL' ? undefined : status,
          industry: industry || undefined,
          sortBy,
          sortDir,
          page,
          size: pageSize,
        }),
      ]);
      setSummary(summaryRes);
      setPageData(listRes);
    } catch (err) {
      setError(err.response?.data?.message || t('common.error'));
    } finally {
      setLoading(false);
    }
  }, [search, status, industry, sortBy, sortDir, page, t]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  // Debounce search input
  useEffect(() => {
    const timer = setTimeout(() => {
      setPage(0);
      setSearch(searchInput.trim());
    }, 300);
    return () => clearTimeout(timer);
  }, [searchInput]);

  const handleExportOrganizationExcel = async (org) => {
    if (exportingOrgId != null) return;
    try {
      setExportingOrgId(org.id);
      await reportExportService.downloadAdminOrganizationReport(org.id, { period: 'MONTHLY' });
      showNotification(
        t('admin.organizations.messages.reportDownloaded', { name: org.organizationName }),
        'success'
      );
    } catch (err) {
      showNotification(
        err.message || t('admin.organizations.messages.reportDownloadFailed', { name: org.organizationName }),
        'error'
      );
    } finally {
      setExportingOrgId(null);
    }
  };

  const openEditModal = async (orgItem) => {
    setEditError('');
    try {
      const details = await adminService.getOrganizationDetails(orgItem.id);
      const profile = details.profile;
      setEditOrg(profile);
      setEditForm({
        organizationName: profile.organizationName || '',
        contactEmail: profile.contactEmail || '',
        contactPhone: profile.contactPhone || '',
        website: profile.website || '',
        industry: profile.industry || '',
        address: profile.address || '',
      });
    } catch (err) {
      showNotification(err.response?.data?.message || t('common.error'), 'error');
    }
  };

  const handleSaveEdit = async (e) => {
    e.preventDefault();
    if (!editOrg) return;

    const trimmedName = editForm.organizationName.trim();
    if (trimmedName.length < 2 || trimmedName.length > 150) {
      setEditError(t('org.profile.validation.nameLength', {
        defaultValue: 'Organization name must be between 2 and 150 characters.',
      }));
      return;
    }

    const trimmedContactEmail = editForm.contactEmail.trim();
    if (trimmedContactEmail && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmedContactEmail)) {
      setEditError(t('org.profile.validation.contactEmail', {
        defaultValue: 'Please enter a valid contact email address.',
      }));
      return;
    }

    try {
      setSavingEdit(true);
      setEditError('');
      await adminService.updateOrganization(editOrg.id, {
        organizationName: trimmedName,
        contactEmail: trimmedContactEmail || null,
        contactPhone: editForm.contactPhone.trim() || null,
        website: editForm.website.trim() || null,
        industry: editForm.industry.trim() || null,
        address: editForm.address.trim() || null,
      });
      showNotification(
        t('admin.organizations.messages.updated', { defaultValue: 'Organization profile updated successfully.' }),
        'success'
      );
      setEditOrg(null);
      loadData();
    } catch (err) {
      const msg = err.response?.data?.message || t('common.error');
      setEditError(msg);
      showNotification(msg, 'error');
    } finally {
      setSavingEdit(false);
    }
  };

  const handleConfirmStatusChange = async () => {
    if (!statusModalOrg) return;
    const isActivating = statusModalOrg.status !== 'ACTIVE';
    try {
      setUpdatingStatus(true);
      if (isActivating) {
        await adminService.activateOrganization(statusModalOrg.id);
        showNotification(
          t('admin.organizations.messages.activated', {
            defaultValue: 'Organization account activated successfully.',
          }),
          'success'
        );
      } else {
        await adminService.deactivateOrganization(statusModalOrg.id);
        showNotification(
          t('admin.organizations.messages.deactivated', {
            defaultValue: 'Organization account deactivated successfully.',
          }),
          'success'
        );
      }
      setStatusModalOrg(null);
      loadData();
    } catch (err) {
      showNotification(err.response?.data?.message || t('common.error'), 'error');
    } finally {
      setUpdatingStatus(false);
    }
  };

  const openDeleteModal = (orgItem) => {
    setDeleteModalOrg(orgItem);
    setDeleteConfirmEmail('');
    setDeleteError('');
  };

  const closeDeleteModal = () => {
    if (deletingOrg) return;
    setDeleteModalOrg(null);
    setDeleteConfirmEmail('');
    setDeleteError('');
  };

  const isDeleteEmailMatched = Boolean(
    deleteModalOrg &&
      deleteConfirmEmail.trim().toLowerCase() === (deleteModalOrg.email || '').trim().toLowerCase()
  );

  const handleConfirmPermanentDelete = async (e) => {
    e.preventDefault();
    if (!deleteModalOrg || deletingOrg || !isDeleteEmailMatched) {
      return;
    }

    const targetOrg = deleteModalOrg;
    try {
      setDeletingOrg(true);
      setDeleteError('');
      const res = await adminService.deleteOrganization(targetOrg.id);

      setDeleteModalOrg(null);
      setDeleteConfirmEmail('');

      // Remove deleted organization immediately from current view before reloading summary & list
      const currentItems = pageData?.content || [];
      const remainingCount = currentItems.filter((item) => item.id !== targetOrg.id).length;
      setPageData((prev) =>
        prev
          ? {
              ...prev,
              content: (prev.content || []).filter((item) => item.id !== targetOrg.id),
              totalElements: Math.max(0, (prev.totalElements || 1) - 1),
            }
          : prev
      );

      showNotification(
        res?.message ||
          t('admin.organizations.messages.deleted', {
            name: targetOrg.organizationName,
            defaultValue: `Organization "${targetOrg.organizationName}" was permanently deleted.`,
          }),
        'success'
      );

      if (remainingCount === 0 && page > 0) {
        setPage((p) => Math.max(0, p - 1));
      } else {
        await loadData();
      }
    } catch (err) {
      const msg =
        err.response?.data?.message ||
        t('admin.organizations.messages.deleteFailed', {
          defaultValue: 'Failed to permanently delete organization. Please try again.',
        });
      setDeleteError(msg);
      showNotification(msg, 'error');
    } finally {
      setDeletingOrg(false);
    }
  };

  const organizations = pageData?.content || [];
  const totalPages = pageData?.totalPages || 0;

  const summaryCards = [
    {
      label: t('admin.organizations.summary.totalOrgs', { defaultValue: 'Total Organizations' }),
      value: summary?.totalOrganizations ?? 0,
      icon: Building2,
      tone: 'text-emerald-700 bg-emerald-50 border-emerald-200',
    },
    {
      label: t('admin.organizations.summary.activeOrgs', { defaultValue: 'Active Organizations' }),
      value: summary?.activeOrganizations ?? 0,
      icon: ShieldCheck,
      tone: 'text-emerald-700 bg-emerald-50 border-emerald-200',
    },
    {
      label: t('admin.organizations.summary.inactiveOrgs', { defaultValue: 'Inactive Organizations' }),
      value: summary?.inactiveOrganizations ?? 0,
      icon: ShieldOff,
      tone: 'text-amber-700 bg-amber-50 border-amber-200',
    },
    {
      label: t('admin.organizations.summary.totalEmployees', { defaultValue: 'Total Organization Employees' }),
      value: summary?.totalOrganizationEmployees ?? 0,
      icon: Users,
      tone: 'text-teal-700 bg-teal-50 border-teal-200',
    },
    {
      label: t('admin.organizations.summary.totalEmissions', { defaultValue: 'Total Organization Emissions' }),
      value: `${formatEmission(summary?.totalOrganizationEmissionsKg ?? 0)} kg`,
      icon: Flame,
      tone: 'text-emerald-800 bg-emerald-50 border-emerald-200',
    },
  ];

  const inputClass =
    'w-full rounded-xl border border-slate-300 bg-slate-50 px-3.5 py-2.5 text-sm font-medium text-slate-800 focus:bg-white focus:outline-none focus:ring-2 focus:ring-emerald-500';
  const labelClass = 'mb-1.5 block text-xs font-bold uppercase tracking-wider text-slate-700';

  return (
    <div className="space-y-6 pb-10 animate-fade-in">
      {/* Header Banner */}
      <div className="rounded-2xl border border-emerald-900/80 bg-gradient-to-br from-forest-950 via-emerald-950 to-forest-900 p-6 sm:p-8 text-white shadow-card flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl sm:text-3xl font-extrabold tracking-tight">
            {t('admin.organizations.title', { defaultValue: 'Organization Management' })}
          </h1>
          <p className="mt-1 text-sm text-emerald-100/80">
            {t('admin.organizations.subtitle', {
              defaultValue: 'Monitor registered enterprises, review workforce emissions, manage statuses, and inspect audit history.',
            })}
          </p>
        </div>
        <Button type="button" variant="secondary" icon={RefreshCw} onClick={loadData}>
          {t('common.refresh', { defaultValue: 'Refresh' })}
        </Button>
      </div>

      {/* Summary Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-4">
        {summaryCards.map(({ label, value, icon: Icon, tone }) => (
          <div key={label} className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
            <div className="flex items-center justify-between gap-2">
              <p className="text-xs font-bold uppercase tracking-wider text-slate-500">{label}</p>
              <span className={`inline-flex h-8 w-8 items-center justify-center rounded-xl border ${tone}`}>
                <Icon className="h-4 w-4" />
              </span>
            </div>
            <p className="mt-3 text-2xl font-extrabold text-slate-900">{value}</p>
          </div>
        ))}
      </div>

      {/* Filters & Listing Card */}
      <Card
        title={t('admin.organizations.listTitle', { defaultValue: 'Registered Organizations' })}
        subtitle={t('admin.organizations.listSubtitle', {
          defaultValue: 'Search, filter, sort, and administer every organization registered on Carbon Tracker.',
        })}
        icon={Building2}
      >
        <div className="mb-5 grid grid-cols-1 md:grid-cols-2 lg:grid-cols-5 gap-3">
          {/* Search */}
          <div className="relative lg:col-span-2">
            <Search className="pointer-events-none absolute left-3.5 top-3 h-4 w-4 text-slate-400" />
            <input
              type="text"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder={t('admin.organizations.searchPlaceholder', {
                defaultValue: 'Search by organization name or email...',
              })}
              className="w-full rounded-xl border border-slate-300 bg-slate-50 py-2.5 pl-10 pr-3.5 text-sm text-slate-800 focus:bg-white focus:outline-none focus:ring-2 focus:ring-emerald-500"
            />
          </div>

          {/* Status Filter */}
          <select
            value={status}
            onChange={(e) => {
              setPage(0);
              setStatus(e.target.value);
            }}
            className={inputClass}
          >
            <option value="ALL">{t('admin.organizations.filters.allStatuses', { defaultValue: 'All Statuses' })}</option>
            <option value="ACTIVE">{t('org.profile.statusActive', { defaultValue: 'Active' })}</option>
            <option value="INACTIVE">{t('org.profile.statusInactive', { defaultValue: 'Inactive' })}</option>
          </select>

          {/* Industry Filter */}
          <select
            value={industry}
            onChange={(e) => {
              setPage(0);
              setIndustry(e.target.value);
            }}
            className={inputClass}
          >
            <option value="">{t('admin.organizations.filters.allIndustries', { defaultValue: 'All Industries' })}</option>
            {(summary?.industries || []).map((ind) => (
              <option key={ind} value={ind}>
                {ind}
              </option>
            ))}
          </select>

          {/* Sort */}
          <div className="flex items-center gap-2">
            <select
              value={sortBy}
              onChange={(e) => {
                setPage(0);
                setSortBy(e.target.value);
              }}
              className={inputClass}
            >
              <option value="createdAt">{t('admin.organizations.sort.createdDate', { defaultValue: 'Sort: Created Date' })}</option>
              <option value="organizationName">{t('admin.organizations.sort.name', { defaultValue: 'Sort: Name' })}</option>
              <option value="employeeCount">{t('admin.organizations.sort.employees', { defaultValue: 'Sort: Employees' })}</option>
            </select>
            <button
              type="button"
              onClick={() => setSortDir((d) => (d === 'asc' ? 'desc' : 'asc'))}
              className="flex h-10 w-10 flex-shrink-0 items-center justify-center rounded-xl border border-slate-300 bg-white text-slate-600 hover:bg-emerald-50 hover:text-emerald-700"
              title={sortDir === 'asc' ? t('admin.organizations.sort.ascending') : t('admin.organizations.sort.descending')}
            >
              <ArrowUpDown className="h-4 w-4" />
            </button>
          </div>
        </div>

        {loading ? (
          <div className="space-y-3">
            {[...Array(4)].map((_, i) => (
              <div key={i} className="h-14 rounded-xl bg-slate-100 animate-pulse" />
            ))}
          </div>
        ) : error ? (
          <div className="py-12 text-center space-y-3">
            <p className="font-semibold text-rose-700">{error}</p>
            <Button type="button" onClick={loadData} icon={RefreshCw}>
              {t('common.refresh', { defaultValue: 'Retry' })}
            </Button>
          </div>
        ) : organizations.length === 0 ? (
          <div className="py-14 text-center space-y-2 rounded-2xl border border-dashed border-slate-300 bg-slate-50/70">
            <Building2 className="mx-auto h-10 w-10 text-slate-400" />
            <p className="font-bold text-slate-700">
              {t('admin.organizations.emptyTitle', { defaultValue: 'No organizations found' })}
            </p>
            <p className="text-xs text-slate-500">
              {t('admin.organizations.emptyHint', {
                defaultValue: 'Try adjusting your search query, status filter, or industry filter.',
              })}
            </p>
          </div>
        ) : (
          <>
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-sm">
                <thead className="bg-slate-50 text-left text-xs font-bold uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="px-4 py-3">{t('admin.organizations.cols.id', { defaultValue: 'Org ID' })}</th>
                    <th className="px-4 py-3">{t('admin.organizations.cols.name', { defaultValue: 'Organization Name' })}</th>
                    <th className="px-4 py-3">{t('admin.organizations.cols.email', { defaultValue: 'Organization Email' })}</th>
                    <th className="px-4 py-3">{t('admin.organizations.cols.industry', { defaultValue: 'Industry' })}</th>
                    <th className="px-4 py-3">{t('admin.organizations.cols.totalEmployees', { defaultValue: 'Total Employees' })}</th>
                    <th className="px-4 py-3">{t('admin.organizations.cols.activeEmployees', { defaultValue: 'Active Employees' })}</th>
                    <th className="px-4 py-3">{t('admin.organizations.cols.totalEmissions', { defaultValue: 'Total Emissions' })}</th>
                    <th className="px-4 py-3">{t('admin.organizations.cols.status', { defaultValue: 'Status' })}</th>
                    <th className="px-4 py-3">{t('admin.organizations.cols.createdDate', { defaultValue: 'Created Date' })}</th>
                    <th className="px-4 py-3 text-right">{t('common.actions', { defaultValue: 'Actions' })}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {organizations.map((org) => {
                    const isActive = org.status === 'ACTIVE';
                    return (
                      <tr key={org.id} className="hover:bg-emerald-50/40 transition-colors">
                        <td className="px-4 py-3.5 font-mono text-xs font-semibold text-slate-500">#{org.id}</td>
                        <td className="px-4 py-3.5">
                          <div className="flex items-center gap-3">
                            <OrganizationLogo
                              hasLogo={org.hasLogo}
                              fetcher={() => adminService.fetchOrganizationLogoBlob(org.id)}
                              organizationName={org.organizationName}
                              size="sm"
                            />
                            <span className="font-bold text-slate-900">{org.organizationName}</span>
                          </div>
                        </td>
                        <td className="px-4 py-3.5 text-slate-600">{org.email}</td>
                        <td className="px-4 py-3.5 text-slate-600">{org.industry || '—'}</td>
                        <td className="px-4 py-3.5 font-semibold text-slate-800">{org.employeeCount}</td>
                        <td className="px-4 py-3.5 font-semibold text-emerald-700">{org.activeEmployeeCount}</td>
                        <td className="px-4 py-3.5 font-bold text-slate-900">
                          {formatEmission(org.totalEmissionsKg)} kg CO₂e
                        </td>
                        <td className="px-4 py-3.5">
                          <span
                            className={`inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-xs font-bold ${
                              isActive
                                ? 'bg-emerald-50 text-emerald-700 border border-emerald-200'
                                : 'bg-amber-50 text-amber-700 border border-amber-200'
                            }`}
                          >
                            {isActive
                              ? t('org.profile.statusActive', { defaultValue: 'Active' })
                              : t('org.profile.statusInactive', { defaultValue: 'Inactive' })}
                          </span>
                        </td>
                        <td className="px-4 py-3.5 text-xs text-slate-500">{formatDate(org.createdAt)}</td>
                        <td className="px-4 py-3.5">
                          <div className="flex items-center justify-end gap-1.5">
                            <button
                              type="button"
                              onClick={() => handleExportOrganizationExcel(org)}
                              disabled={exportingOrgId != null}
                              className="inline-flex items-center gap-1 rounded-lg border border-emerald-200 bg-emerald-50 px-2.5 py-1.5 text-xs font-semibold text-emerald-700 hover:bg-emerald-100 hover:border-emerald-300 disabled:opacity-60 disabled:cursor-not-allowed transition-colors"
                              title={t('admin.organizations.actions.excelTitle', { name: org.organizationName })}
                              aria-label={t('admin.organizations.actions.excelAria', { name: org.organizationName })}
                            >
                              {exportingOrgId === org.id ? (
                                <Loader2 className="h-3.5 w-3.5 animate-spin" />
                              ) : (
                                <FileSpreadsheet className="h-3.5 w-3.5" />
                              )}
                              <span className="hidden xl:inline">
                                {exportingOrgId === org.id
                                  ? t('admin.organizations.actions.generating')
                                  : t('admin.organizations.actions.excel')}
                              </span>
                            </button>
                            <button
                              type="button"
                              onClick={() => navigate(`/admin/organizations/${org.id}`)}
                              className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-semibold text-slate-700 hover:bg-emerald-50 hover:text-emerald-700 hover:border-emerald-200"
                              title={t('admin.viewDetails', { defaultValue: 'View Details' })}
                            >
                              <Eye className="h-3.5 w-3.5" />
                              <span className="hidden xl:inline">{t('admin.viewDetails', { defaultValue: 'View' })}</span>
                            </button>
                            <button
                              type="button"
                              onClick={() => openEditModal(org)}
                              className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-semibold text-slate-700 hover:bg-emerald-50 hover:text-emerald-700 hover:border-emerald-200"
                              title={t('common.edit', { defaultValue: 'Edit' })}
                            >
                              <Pencil className="h-3.5 w-3.5" />
                            </button>
                            <button
                              type="button"
                              onClick={() => setStatusModalOrg(org)}
                              className={`inline-flex items-center gap-1 rounded-lg border px-2.5 py-1.5 text-xs font-semibold ${
                                isActive
                                  ? 'border-amber-200 bg-amber-50 text-amber-700 hover:bg-amber-100'
                                  : 'border-emerald-200 bg-emerald-50 text-emerald-700 hover:bg-emerald-100'
                              }`}
                              title={
                                isActive
                                  ? t('admin.organizations.actions.deactivate', { defaultValue: 'Deactivate' })
                                  : t('admin.organizations.actions.activate', { defaultValue: 'Activate' })
                              }
                            >
                              <Power className="h-3.5 w-3.5" />
                              <span className="hidden xl:inline">
                                {isActive
                                  ? t('admin.organizations.actions.deactivate', { defaultValue: 'Deactivate' })
                                  : t('admin.organizations.actions.activate', { defaultValue: 'Activate' })}
                              </span>
                            </button>
                            <button
                              type="button"
                              onClick={() => openDeleteModal(org)}
                              className="inline-flex items-center gap-1 rounded-lg border border-rose-200 bg-rose-50 px-2.5 py-1.5 text-xs font-semibold text-rose-700 hover:bg-rose-100 hover:border-rose-300 transition-colors"
                              title={t('admin.organizations.actions.delete', { defaultValue: 'Delete' })}
                              aria-label={`${t('admin.organizations.actions.delete', { defaultValue: 'Delete' })} ${org.organizationName}`}
                            >
                              <Trash2 className="h-3.5 w-3.5" />
                              <span className="hidden xl:inline">
                                {t('admin.organizations.actions.delete', { defaultValue: 'Delete' })}
                              </span>
                            </button>
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>

            {/* Pagination */}
            {totalPages > 1 && (
              <div className="mt-5 flex items-center justify-between border-t border-slate-100 pt-4 text-xs text-slate-500">
                <span>
                  {t('common.page', { defaultValue: 'Page' })} {page + 1} / {totalPages}
                </span>
                <div className="flex items-center gap-2">
                  <Button
                    type="button"
                    variant="outline"
                    icon={ChevronLeft}
                    disabled={page === 0}
                    onClick={() => setPage((p) => Math.max(0, p - 1))}
                  >
                    {t('common.previous', { defaultValue: 'Previous' })}
                  </Button>
                  <Button
                    type="button"
                    variant="outline"
                    icon={ChevronRight}
                    disabled={page + 1 >= totalPages}
                    onClick={() => setPage((p) => p + 1)}
                  >
                    {t('common.next', { defaultValue: 'Next' })}
                  </Button>
                </div>
              </div>
            )}
          </>
        )}
      </Card>

      {/* Edit Organization Modal */}
      {editOrg && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4 backdrop-blur-sm">
          <form
            onSubmit={handleSaveEdit}
            className="w-full max-w-2xl rounded-2xl border border-slate-200 bg-white p-6 shadow-2xl space-y-4 max-h-[90vh] overflow-y-auto"
          >
            <div className="flex items-center justify-between border-b border-slate-100 pb-3">
              <div>
                <h3 className="text-lg font-bold text-slate-900">
                  {t('admin.organizations.editTitle', { defaultValue: 'Edit Organization Profile' })}
                </h3>
                <p className="text-xs text-slate-500">
                  #{editOrg.id} · {editOrg.email}
                </p>
              </div>
              <button
                type="button"
                onClick={() => setEditOrg(null)}
                className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-700"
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
              <Button type="button" variant="outline" onClick={() => setEditOrg(null)} disabled={savingEdit}>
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
      {statusModalOrg && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4 backdrop-blur-sm">
          <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 shadow-2xl space-y-4">
            <div className="flex items-start gap-3">
              <div
                className={`flex h-10 w-10 flex-shrink-0 items-center justify-center rounded-xl ${
                  statusModalOrg.status === 'ACTIVE'
                    ? 'bg-amber-100 text-amber-700'
                    : 'bg-emerald-100 text-emerald-700'
                }`}
              >
                {statusModalOrg.status === 'ACTIVE' ? (
                  <AlertTriangle className="h-5 w-5" />
                ) : (
                  <CheckCircle2 className="h-5 w-5" />
                )}
              </div>
              <div>
                <h3 className="text-lg font-bold text-slate-900">
                  {statusModalOrg.status === 'ACTIVE'
                    ? t('admin.organizations.confirmDeactivateTitle', { defaultValue: 'Deactivate Organization?' })
                    : t('admin.organizations.confirmActivateTitle', { defaultValue: 'Activate Organization?' })}
                </h3>
                <p className="mt-1 text-sm font-semibold text-slate-800">{statusModalOrg.organizationName}</p>
                <p className="mt-1 text-xs text-slate-600">
                  {statusModalOrg.status === 'ACTIVE'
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
                onClick={() => setStatusModalOrg(null)}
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
                {statusModalOrg.status === 'ACTIVE'
                  ? t('admin.organizations.actions.deactivate', { defaultValue: 'Deactivate' })
                  : t('admin.organizations.actions.activate', { defaultValue: 'Activate' })}
              </Button>
            </div>
          </div>
        </div>
      )}

      {/* Permanent Delete Organization Confirmation Modal */}
      {deleteModalOrg && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4 backdrop-blur-sm">
          <form
            onSubmit={handleConfirmPermanentDelete}
            className="w-full max-w-lg rounded-2xl border border-rose-200 bg-white p-6 shadow-2xl space-y-4"
          >
            <div className="flex items-start justify-between gap-3">
              <div className="flex items-start gap-3">
                <div className="flex h-10 w-10 flex-shrink-0 items-center justify-center rounded-xl bg-rose-100 text-rose-700">
                  <Trash2 className="h-5 w-5" />
                </div>
                <div>
                  <h3 className="text-lg font-bold text-slate-900">
                    {t('admin.organizations.confirmDeleteTitle', {
                      defaultValue: 'Permanently Delete Organization?',
                    })}
                  </h3>
                  <p className="mt-1 text-sm font-semibold text-slate-800">{deleteModalOrg.organizationName}</p>
                  <p className="text-xs font-mono text-slate-500">{deleteModalOrg.email}</p>
                </div>
              </div>
              <button
                type="button"
                onClick={closeDeleteModal}
                disabled={deletingOrg}
                className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-700 disabled:opacity-50"
              >
                <X className="h-5 w-5" />
              </button>
            </div>

            <div className="rounded-xl border border-rose-200 bg-rose-50/90 p-3.5 text-xs text-rose-900 space-y-1.5">
              <p className="font-bold flex items-center gap-1.5">
                <AlertTriangle className="h-4 w-4 text-rose-600 flex-shrink-0" />
                {t('admin.organizations.confirmDeleteWarningHeader', {
                  defaultValue: 'This action is permanent and cannot be undone.',
                })}
              </p>
              <p className="leading-relaxed">
                {t('admin.organizations.confirmDeleteDesc', {
                  count: deleteModalOrg.employeeCount ?? 0,
                  defaultValue:
                    'Deleting this organization will permanently erase all {{count}} linked employee account(s) along with their activity logs, goals, badges, notifications, verification documents, settings, and organization audit records.',
                })}
              </p>
            </div>

            {deleteError && (
              <div className="flex items-center gap-2 rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs text-rose-700">
                <AlertCircle className="h-4 w-4 flex-shrink-0" />
                <span>{deleteError}</span>
              </div>
            )}

            <div>
              <label className={labelClass}>
                {t('admin.organizations.confirmDeleteEmailLabel', {
                  email: deleteModalOrg.email,
                  defaultValue: 'Type {{email}} to confirm permanent deletion',
                })}
              </label>
              <input
                type="email"
                autoFocus
                required
                disabled={deletingOrg}
                value={deleteConfirmEmail}
                onChange={(e) => setDeleteConfirmEmail(e.target.value)}
                placeholder={deleteModalOrg.email}
                className="w-full rounded-xl border border-slate-300 bg-slate-50 px-3.5 py-2.5 text-sm font-medium text-slate-800 focus:bg-white focus:outline-none focus:ring-2 focus:ring-rose-500 disabled:opacity-60"
              />
            </div>

            <div className="flex justify-end gap-3 pt-2">
              <Button
                type="button"
                variant="outline"
                onClick={closeDeleteModal}
                disabled={deletingOrg}
              >
                {t('common.cancel', { defaultValue: 'Cancel' })}
              </Button>
              <Button
                type="submit"
                variant="danger"
                icon={Trash2}
                disabled={!isDeleteEmailMatched || deletingOrg}
                isLoading={deletingOrg}
              >
                {t('admin.organizations.actions.permanentlyDelete', {
                  defaultValue: 'Permanently Delete',
                })}
              </Button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};

export default AdminOrganizationsPage;
