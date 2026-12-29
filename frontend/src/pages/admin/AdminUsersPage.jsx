import React, { useEffect, useState, useCallback } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Search,
  Trash2,
  UserCheck,
  UserX,
  Eye,
  Pencil,
  X,
  Mail,
  User as UserIcon,
  Calendar,
  Activity,
  Leaf,
  AlertCircle,
  EyeOff,
  Save,
  RefreshCw,
  Award,
  Target,
  Layers,
  Car,
  Zap,
  Utensils,
  Trash2 as TrashIcon,
  ShoppingBag,
  Sparkles,
  Lock,
  Building2,
  Briefcase,
} from 'lucide-react';
import Card from '../../components/common/Card';
import Button from '../../components/common/Button';
import { adminService } from '../../services/adminService';
import { useNotification } from '../../context/NotificationContext';
import { CATEGORIES } from '../../utils/constants';
import { translateCategory, translateActivityType, translateUnit } from '../../utils/dynamicTranslation';
import { formatDate, formatEmission } from '../../utils/emissionCalculator';

const categoryIconMap = {
  TRANSPORTATION: Car,
  ENERGY: Zap,
  FOOD: Utensils,
  WASTE: TrashIcon,
  SHOPPING: ShoppingBag,
};

const getUserInitials = (name, email) => {
  if (name && name.trim()) {
    const parts = name.trim().split(/\s+/);
    if (parts.length >= 2) {
      return (parts[0][0] + parts[1][0]).toUpperCase();
    }
    return name.slice(0, 2).toUpperCase();
  }
  if (email && email.trim()) {
    return email.slice(0, 2).toUpperCase();
  }
  return 'U';
};

const AdminUsersPage = () => {
  const { t } = useTranslation();
  const { showNotification } = useNotification();

  const getActivityName = useCallback(
    (activityType) => {
      if (!activityType) return t('admin.userActivity.unspecifiedActivity');
      return translateActivityType(activityType);
    },
    [t]
  );

  const getCategoryConfig = useCallback(
    (catKey) => {
      const upper = (catKey || '').toUpperCase();
      const base = CATEGORIES[upper] || {
        id: upper,
        color: '#059669',
        bgColor: 'bg-emerald-50 text-emerald-700 border-emerald-200',
      };
      const fallback = translateCategory(upper) || (upper ? upper.charAt(0) + upper.slice(1).toLowerCase() : '');
      return {
        ...base,
        label: upper ? t(`categories.${upper}`, { defaultValue: fallback }) : t('support.categories.OTHER'),
      };
    },
    [t]
  );

  const renderIdentityBadge = useCallback(
    (user) => {
      const accountType = (user?.accountType || 'INDIVIDUAL').toUpperCase();
      if (accountType === 'ORGANIZATION') {
        return (
          <span className="inline-flex items-center gap-1 rounded-full border border-emerald-200 bg-emerald-50 px-2 py-0.5 text-[11px] font-semibold text-emerald-700 whitespace-nowrap">
            <Building2 className="h-3 w-3 flex-shrink-0" />
            <span>{t('admin.users.identity.organization', { defaultValue: 'Organization' })}</span>
          </span>
        );
      }
      if (accountType === 'EMPLOYEE') {
        return (
          <span className="inline-flex items-center gap-1 rounded-full border border-blue-200 bg-blue-50 px-2 py-0.5 text-[11px] font-semibold text-blue-700 whitespace-nowrap">
            <Briefcase className="h-3 w-3 flex-shrink-0" />
            <span>
              {user.organizationName
                ? t('admin.users.identity.employeeOf', {
                    organization: user.organizationName,
                    defaultValue: 'Employee of {{organization}}',
                  })
                : t('admin.users.identity.employee', { defaultValue: 'Employee' })}
            </span>
          </span>
        );
      }
      return (
        <span className="inline-flex items-center gap-1 rounded-full border border-slate-200 bg-slate-100 px-2 py-0.5 text-[11px] font-semibold text-slate-600 whitespace-nowrap">
          <UserIcon className="h-3 w-3 flex-shrink-0" />
          <span>{t('admin.users.identity.individual', { defaultValue: 'Individual User' })}</span>
        </span>
      );
    },
    [t]
  );

  // Table Data & Filters
  const [data, setData] = useState({ content: [], totalPages: 0, totalElements: 0, number: 0 });
  const [filters, setFilters] = useState({ search: '', role: '', active: '' });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // View Details Modal State
  const [selected, setSelected] = useState(null);
  const [detailsLoading, setDetailsLoading] = useState(false);
  const [detailsError, setDetailsError] = useState('');

  // Edit User Modal State
  const [editingUser, setEditingUser] = useState(null);
  const [editForm, setEditForm] = useState({ name: '', email: '', password: '' });
  const [showPassword, setShowPassword] = useState(false);
  const [editLoading, setEditLoading] = useState(false);
  const [editError, setEditError] = useState('');
  const [validationErrors, setValidationErrors] = useState({});

  const load = useCallback(
    async (page = data.number) => {
      try {
        setLoading(true);
        setError('');
        const res = await adminService.getUsers({
          ...filters,
          role: filters.role || undefined,
          active: filters.active === '' ? undefined : filters.active,
          page,
          size: 15,
        });
        setData(res);
      } catch (err) {
        setError(err.response?.data?.message || t('admin.users.errors.loadFailed'));
      } finally {
        setLoading(false);
      }
    },
    [filters, data.number, t]
  );

  useEffect(() => {
    load(0);
  }, [load]);

  const action = async (callback) => {
    try {
      await callback();
      await load();
    } catch (err) {
      setError(err.response?.data?.message || t('admin.users.errors.actionFailed'));
    }
  };

  // Inspect: View user details
  const inspect = async (id) => {
    try {
      setDetailsLoading(true);
      setDetailsError('');
      setSelected({ loading: true, id }); // Open modal in loading state
      const details = await adminService.getUserDetails(id);
      setSelected(details);
    } catch (err) {
      setDetailsError(err.response?.data?.message || t('admin.users.unableToLoadDetails'));
    } finally {
      setDetailsLoading(false);
    }
  };

  // Open Edit User Modal
  const openEditModal = (user) => {
    setEditingUser(user);
    setEditForm({
      name: user.name || '',
      email: user.email || '',
      password: '',
    });
    setShowPassword(false);
    setEditError('');
    setValidationErrors({});
  };

  // Validate Edit Form Fields
  const validateEditForm = () => {
    const errors = {};
    if (!editForm.name.trim()) {
      errors.name = t('admin.users.validation.nameRequired');
    } else if (editForm.name.trim().length > 100) {
      errors.name = t('admin.users.validation.nameMax');
    }

    const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
    if (!editForm.email.trim()) {
      errors.email = t('admin.users.validation.emailRequired');
    } else if (!emailRegex.test(editForm.email.trim())) {
      errors.email = t('admin.users.validation.emailInvalid');
    }

    if (editForm.password && editForm.password.length < 8) {
      errors.password = t('admin.users.validation.passwordMin');
    } else if (editForm.password && editForm.password.length > 72) {
      errors.password = t('admin.users.validation.passwordMax');
    }

    setValidationErrors(errors);
    return Object.keys(errors).length === 0;
  };

  // Submit User Update
  const handleSaveUser = async (e) => {
    e.preventDefault();
    if (!validateEditForm()) return;

    try {
      setEditLoading(true);
      setEditError('');

      const payload = {
        name: editForm.name.trim(),
        email: editForm.email.trim(),
        password: editForm.password ? editForm.password : null,
      };

      const updatedUser = await adminService.updateUser(editingUser.id, payload);

      showNotification(t('admin.users.messages.updated', { name: updatedUser.name }), 'success');
      const updatedId = editingUser.id;
      setEditingUser(null);

      // Refresh table data
      await load(data.number);

      // If user details modal is open for this user, refresh it
      if (selected && selected.user && selected.user.id === updatedId) {
        await inspect(updatedId);
      }
    } catch (err) {
      const errorMsg =
        err.response?.status === 409
          ? err.response?.data?.message || t('admin.users.errors.emailExists')
          : err.response?.data?.message || t('admin.users.errors.updateFailed');
      setEditError(errorMsg);
    } finally {
      setEditLoading(false);
    }
  };

  return (
    <div className="space-y-6 animate-fade-in pb-12">
      {/* Header */}
      <div className="flex flex-col gap-2 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <p className="text-xs font-bold uppercase tracking-wider text-emerald-700">
            {t('nav.administration')}
          </p>
          <h1 className="mt-1 text-2xl font-extrabold tracking-tight text-slate-900">
            {t('admin.userManagement')}
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            {t('admin.users.subtitle')}
          </p>
        </div>
        <Button variant="outline" icon={RefreshCw} onClick={() => load(data.number)}>
          {t('common.refresh')}
        </Button>
      </div>

      {error && (
        <div className="flex items-center gap-2 rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-700">
          <AlertCircle className="h-5 w-5 flex-shrink-0 text-rose-600" />
          <span>{error}</span>
        </div>
      )}

      {/* Main Table Card */}
      <Card>
        {/* Search & Filters */}
        <div className="mb-5 grid gap-3 md:grid-cols-[1fr_180px_180px]">
          <div className="relative">
            <Search className="absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              value={filters.search}
              onChange={(e) => setFilters({ ...filters, search: e.target.value })}
              placeholder={t('admin.searchUsers')}
              className="w-full rounded-xl border border-slate-300 py-2.5 pl-10 pr-3 text-sm focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-500/20"
            />
          </div>
          <select
            value={filters.role}
            onChange={(e) => setFilters({ ...filters, role: e.target.value })}
            className="rounded-xl border border-slate-300 bg-white px-3 text-sm focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-500/20"
          >
            <option value="">{t('common.all')} {t('admin.role').toLowerCase()}</option>
            <option value="USER">{t('admin.users.usersTab')}</option>
            <option value="ADMIN">{t('admin.users.adminsTab')}</option>
          </select>
          <select
            value={filters.active}
            onChange={(e) => setFilters({ ...filters, active: e.target.value })}
            className="rounded-xl border border-slate-300 bg-white px-3 text-sm focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-500/20"
          >
            <option value="">{t('common.all')} {t('common.status').toLowerCase()}</option>
            <option value="true">{t('common.active')}</option>
            <option value="false">{t('admin.inactiveUsers')}</option>
          </select>
        </div>

        {/* Users Table */}
        {loading ? (
          <div className="py-16 text-center text-sm font-semibold text-slate-500">
            <RefreshCw className="mx-auto h-6 w-6 animate-spin text-emerald-600 mb-2" />
            {t('common.loading')}
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[900px] text-left text-sm">
              <thead className="border-b border-slate-100 text-xs uppercase tracking-wider text-slate-500">
                <tr>
                  <th className="pb-3 px-3">{t('admin.dashboard.userColumn')}</th>
                  <th className="pb-3 px-3">{t('admin.role')}</th>
                  <th className="pb-3 px-3">{t('common.startDate')}</th>
                  <th className="pb-3 px-3">{t('common.status')}</th>
                  <th className="pb-3 px-3">{t('admin.activitiesRecorded')}</th>
                  <th className="pb-3 px-3">{t('admin.totalEmissions')}</th>
                  <th className="pb-3 px-3 text-right">{t('common.actions')}</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {data.content.map((user) => (
                  <tr key={user.id} className="hover:bg-slate-50/70 transition-colors">
                    {/* User Identity */}
                    <td className="py-3.5 px-3">
                      <div className="flex items-center gap-3">
                        <div className="flex h-9 w-9 flex-shrink-0 items-center justify-center rounded-xl bg-gradient-to-tr from-emerald-600 to-teal-500 text-xs font-bold text-white shadow-xs">
                          {getUserInitials(user.name, user.email)}
                        </div>
                        <div className="min-w-0">
                          <p className="font-semibold text-slate-900 truncate">{user.name}</p>
                          <div className="mt-0.5 flex flex-wrap items-center gap-x-1.5 gap-y-1 text-xs text-slate-400">
                            <span className="truncate max-w-[200px]">{user.email}</span>
                            <span aria-hidden="true">·</span>
                            <span className="font-medium text-slate-500 whitespace-nowrap">#{user.id}</span>
                            <span aria-hidden="true">·</span>
                            {renderIdentityBadge(user)}
                          </div>
                        </div>
                      </div>
                    </td>

                    {/* Role */}
                    <td className="py-3.5 px-3">
                      <select
                        value={user.role}
                        onChange={(e) =>
                          action(() => adminService.setUserRole(user.id, e.target.value))
                        }
                        className="rounded-lg border border-slate-200 bg-white px-2.5 py-1 text-xs font-bold text-emerald-700 focus:outline-none focus:ring-1 focus:ring-emerald-500"
                      >
                        <option value="USER">{t('admin.users.roles.USER')}</option>
                        <option value="ADMIN">{t('admin.users.roles.ADMIN')}</option>
                      </select>
                    </td>

                    {/* Registered Date */}
                    <td className="py-3.5 px-3 text-xs text-slate-500">
                      {user.registeredAt ? formatDate(user.registeredAt) : '—'}
                    </td>

                    {/* Status */}
                    <td className="py-3.5 px-3">
                      <span
                        className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-bold ${
                          user.active
                            ? 'bg-emerald-50 text-emerald-700 border border-emerald-200'
                            : 'bg-slate-100 text-slate-500 border border-slate-200'
                        }`}
                      >
                        {user.active ? t('common.active') : t('common.inactive')}
                      </span>
                    </td>

                    {/* Total Activities */}
                    <td className="py-3.5 px-3 text-slate-700 font-medium">
                      {user.totalActivities || 0}
                    </td>

                    {/* Total Emissions */}
                    <td className="py-3.5 px-3 font-semibold text-emerald-700">
                      {Number(user.totalEmissions || 0).toFixed(2)} {t('units.kg')}
                    </td>

                    {/* Actions: Eye, Pencil, Status Toggle, Delete */}
                    <td className="py-3.5 px-3">
                      <div className="flex justify-end items-center gap-1">
                        {/* Eye: View Details */}
                        <button
                          title={t('admin.users.viewDetails')}
                          aria-label={t('admin.users.viewDetails')}
                          onClick={() => inspect(user.id)}
                          className="rounded-lg p-2 text-slate-500 hover:bg-emerald-50 hover:text-emerald-700 transition-colors"
                        >
                          <Eye className="h-4 w-4" />
                        </button>

                        {/* Pencil: Edit User */}
                        <button
                          title={t('admin.users.editUser')}
                          aria-label={t('admin.users.editUser')}
                          onClick={() => openEditModal(user)}
                          className="rounded-lg p-2 text-slate-500 hover:bg-emerald-50 hover:text-emerald-700 transition-colors"
                        >
                          <Pencil className="h-4 w-4" />
                        </button>

                        {/* Activate / Deactivate */}
                        <button
                          title={user.active ? t('admin.inactiveUsers') : t('common.active')}
                          aria-label={user.active ? t('admin.inactiveUsers') : t('common.active')}
                          onClick={() =>
                            action(() => adminService.setUserStatus(user.id, !user.active))
                          }
                          className="rounded-lg p-2 text-slate-500 hover:bg-slate-100 hover:text-emerald-700 transition-colors"
                        >
                          {user.active ? <UserX className="h-4 w-4" /> : <UserCheck className="h-4 w-4" />}
                        </button>

                        {/* Delete User */}
                        <button
                          title={t('admin.users.deleteUser')}
                          aria-label={t('admin.users.deleteUser')}
                          onClick={() =>
                            window.confirm(t('admin.users.confirmDelete', { name: user.name })) &&
                            action(() => adminService.deleteUser(user.id))
                          }
                          className="rounded-lg p-2 text-slate-500 hover:bg-rose-50 hover:text-rose-700 transition-colors"
                        >
                          <Trash2 className="h-4 w-4" />
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        {/* Pagination Bar */}
        <div className="mt-5 flex items-center justify-between border-t border-slate-100 pt-4 text-xs text-slate-500">
          <span>{t('admin.users.totalRegistered', { count: data.totalElements || 0 })}</span>
          <div className="flex gap-2">
            <Button
              size="sm"
              variant="outline"
              disabled={!data.number}
              onClick={() => load(data.number - 1)}
            >
              {t('common.previous')}
            </Button>
            <span className="px-2 py-1.5 font-medium">
              {t('admin.users.pageOf', {
                current: (data.number || 0) + 1,
                total: Math.max(data.totalPages || 1, 1),
              })}
            </span>
            <Button
              size="sm"
              variant="outline"
              disabled={data.number >= (data.totalPages || 1) - 1}
              onClick={() => load(data.number + 1)}
            >
              {t('common.next')}
            </Button>
          </div>
        </div>
      </Card>

      {/* 1. VIEW USER DETAILS MODAL */}
      {selected && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4 backdrop-blur-xs animate-fade-in"
          onClick={() => setSelected(null)}
        >
          <div
            className="max-h-[90vh] w-full max-w-3xl overflow-y-auto rounded-2xl bg-white p-6 shadow-2xl transition-all border border-slate-100"
            onClick={(e) => e.stopPropagation()}
          >
            {detailsLoading || selected.loading ? (
              <div className="py-20 text-center">
                <RefreshCw className="mx-auto h-8 w-8 animate-spin text-emerald-600 mb-3" />
                <h3 className="text-base font-bold text-slate-800">{t('admin.users.loadingDetails')}</h3>
                <p className="text-xs text-slate-500 mt-1">
                  {t('admin.users.loadingDetailsDesc')}
                </p>
              </div>
            ) : detailsError ? (
              <div className="py-12 text-center">
                <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-rose-50 text-rose-600 mb-3">
                  <AlertCircle className="h-6 w-6" />
                </div>
                <h3 className="text-base font-bold text-slate-800">{t('admin.users.unableToLoadDetails')}</h3>
                <p className="text-xs text-rose-600 mt-1 max-w-md mx-auto">{detailsError}</p>
                <div className="mt-5 flex justify-center gap-3">
                  <Button variant="outline" size="sm" onClick={() => setSelected(null)}>
                    {t('common.close')}
                  </Button>
                  <Button size="sm" onClick={() => inspect(selected.id || selected.user?.id)}>
                    {t('common.retry')}
                  </Button>
                </div>
              </div>
            ) : (
              selected.user && (
                <div className="space-y-6">
                  {/* Modal Header */}
                  <div className="flex items-start justify-between border-b border-slate-100 pb-4">
                    <div className="flex items-center gap-3.5">
                      <div className="flex h-14 w-14 items-center justify-center rounded-2xl bg-gradient-to-tr from-emerald-600 via-emerald-700 to-teal-600 text-lg font-extrabold text-white shadow-sm">
                        {getUserInitials(selected.user.name, selected.user.email)}
                      </div>
                      <div>
                        <div className="flex flex-wrap items-center gap-2">
                          <h2 className="text-xl font-extrabold text-slate-900">
                            {selected.user.name}
                          </h2>
                          <span className="rounded-md bg-slate-100 px-2 py-0.5 text-xs font-bold text-slate-600">
                            #{selected.user.id}
                          </span>
                          {renderIdentityBadge(selected.user)}
                          <span
                            className={`rounded-full px-2.5 py-0.5 text-xs font-bold ${
                              selected.user.active
                                ? 'bg-emerald-50 text-emerald-700 border border-emerald-200'
                                : 'bg-slate-100 text-slate-500'
                            }`}
                          >
                            {selected.user.active ? t('common.active') : t('common.inactive')}
                          </span>
                          <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-bold text-slate-700">
                            {t(`admin.users.roles.${selected.user.role}`, { defaultValue: selected.user.role })}
                          </span>
                        </div>
                        <p className="mt-1 flex items-center gap-1.5 text-xs text-slate-500">
                          <Mail className="h-3.5 w-3.5 text-slate-400" />
                          <span>{selected.user.email}</span>
                          <span className="text-slate-300">•</span>
                          <Calendar className="h-3.5 w-3.5 text-slate-400" />
                          <span>
                            {t('admin.users.joined')}{' '}
                            {selected.user.registeredAt
                              ? formatDate(selected.user.registeredAt)
                              : '—'}
                          </span>
                        </p>
                      </div>
                    </div>

                    <div className="flex items-center gap-2">
                      <Button
                        size="sm"
                        variant="outline"
                        icon={Pencil}
                        onClick={() => openEditModal(selected.user)}
                      >
                        {t('admin.users.editUser')}
                      </Button>
                      <button
                        onClick={() => setSelected(null)}
                        className="rounded-xl p-2 text-slate-400 hover:bg-slate-100 hover:text-slate-600 transition-colors"
                        aria-label={t('admin.users.closeModal')}
                      >
                        <X className="h-5 w-5" />
                      </button>
                    </div>
                  </div>

                  {/* Summary Metric Cards */}
                  <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
                    <div className="rounded-2xl border border-slate-100 bg-slate-50/80 p-4">
                      <p className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wider text-slate-500">
                        <Activity className="h-3.5 w-3.5 text-slate-400" />
                        {t('admin.users.totalActivities')}
                      </p>
                      <p className="mt-2 text-2xl font-black text-slate-900">
                        {selected.user.totalActivities || 0}
                      </p>
                    </div>

                    <div className="rounded-2xl border border-emerald-100 bg-emerald-50/60 p-4">
                      <p className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wider text-emerald-700">
                        <Leaf className="h-3.5 w-3.5 text-emerald-600" />
                        {t('admin.users.totalFootprint')}
                      </p>
                      <p className="mt-2 text-2xl font-black text-emerald-800">
                        {formatEmission(selected.user.totalEmissions || 0)}
                      </p>
                    </div>

                    <div className="rounded-2xl border border-slate-100 bg-slate-50/80 p-4">
                      <p className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wider text-slate-500">
                        <Calendar className="h-3.5 w-3.5 text-slate-400" />
                        {t('admin.users.dailyAverage')}
                      </p>
                      <p className="mt-2 text-2xl font-black text-slate-900">
                        {Number(selected.dailyEmissions || 0).toFixed(1)} {t('units.kg')}
                      </p>
                    </div>

                    <div className="rounded-2xl border border-slate-100 bg-slate-50/80 p-4">
                      <p className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wider text-slate-500">
                        <Target className="h-3.5 w-3.5 text-slate-400" />
                        {t('admin.users.activeGoals')}
                      </p>
                      <p className="mt-2 text-2xl font-black text-slate-900">
                        {selected.goals?.length || 0}
                      </p>
                    </div>
                  </div>

                  {/* Category-wise Summary Breakdown */}
                  <div>
                    <h3 className="flex items-center gap-2 text-sm font-bold text-slate-900 mb-2.5">
                      <Layers className="h-4 w-4 text-emerald-600" />
                      {t('admin.users.categoryBreakdown')}
                    </h3>
                    <div className="flex flex-wrap gap-2">
                      {selected.categoryCounts && Object.keys(selected.categoryCounts).length > 0 ? (
                        Object.entries(selected.categoryCounts).map(([catKey, count]) => {
                          const catConfig = getCategoryConfig(catKey);
                          const CatIcon = categoryIconMap[catKey] || Sparkles;
                          const emission = selected.categoryEmissions?.[catKey] || 0;
                          return (
                            <div
                              key={catKey}
                              className={`flex items-center gap-2 rounded-xl border px-3 py-2 text-xs font-semibold ${catConfig.bgColor}`}
                            >
                              <CatIcon className="h-4 w-4" />
                              <span>{catConfig.label}:</span>
                              <span className="font-extrabold">{t('admin.users.activitiesCount', { count })}</span>
                              <span className="text-[11px] opacity-80">
                                ({Number(emission).toFixed(2)} {t('common.kgCO2e')})
                              </span>
                            </div>
                          );
                        })
                      ) : (
                        <p className="text-xs text-slate-400 italic">
                          {t('admin.users.noCategoryRecords')}
                        </p>
                      )}
                    </div>
                  </div>

                  {/* Recent Activity Table */}
                  <div>
                    <div className="flex items-center justify-between mb-2.5">
                      <h3 className="flex items-center gap-2 text-sm font-bold text-slate-900">
                        <Activity className="h-4 w-4 text-emerald-600" />
                        {t('admin.users.recentActivitiesTitle', { count: selected.activities?.length || 0 })}
                      </h3>
                    </div>

                    {!selected.activities || selected.activities.length === 0 ? (
                      <p className="rounded-xl border border-dashed border-slate-200 py-6 text-center text-xs text-slate-400">
                        {t('admin.users.noActivitiesFound')}
                      </p>
                    ) : (
                      <div className="overflow-x-auto rounded-xl border border-slate-100 bg-slate-50/50">
                        <table className="w-full text-left text-xs">
                          <thead className="border-b border-slate-200 bg-slate-100/70 text-[11px] uppercase tracking-wider text-slate-500">
                            <tr>
                              <th className="py-2.5 px-3">{t('admin.users.colActivity')}</th>
                              <th className="py-2.5 px-3">{t('common.category')}</th>
                              <th className="py-2.5 px-3">{t('common.quantity')}</th>
                              <th className="py-2.5 px-3">{t('common.date')}</th>
                              <th className="py-2.5 px-3 text-right">{t('admin.users.colEmissions')}</th>
                            </tr>
                          </thead>
                          <tbody className="divide-y divide-slate-100 bg-white">
                            {selected.activities.slice(0, 8).map((act) => {
                              const catConfig = getCategoryConfig(act.category);
                              const CatIcon =
                                categoryIconMap[(act.category || '').toUpperCase()] || Sparkles;
                              return (
                                <tr key={act.id} className="hover:bg-slate-50/80">
                                  <td className="py-2.5 px-3 font-semibold text-slate-800">
                                    {getActivityName(act.activityType)}
                                  </td>
                                  <td className="py-2.5 px-3">
                                    <span
                                      className={`inline-flex items-center gap-1 rounded-md px-2 py-0.5 text-[11px] font-medium ${catConfig.bgColor}`}
                                    >
                                      <CatIcon className="h-3 w-3" />
                                      {catConfig.label}
                                    </span>
                                  </td>
                                  <td className="py-2.5 px-3 text-slate-600">
                                    {act.quantity} {translateUnit(act.unit)}
                                  </td>
                                  <td className="py-2.5 px-3 text-slate-500">
                                    {act.logDate ? formatDate(act.logDate) : '—'}
                                  </td>
                                  <td className="py-2.5 px-3 text-right font-bold text-emerald-700">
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

                  {/* Badges Earned (if any) */}
                  {selected.badges && selected.badges.length > 0 && (
                    <div>
                      <h3 className="flex items-center gap-2 text-sm font-bold text-slate-900 mb-2">
                        <Award className="h-4 w-4 text-amber-500" />
                        {t('admin.users.badgesEarned', { count: selected.badges.length })}
                      </h3>
                      <div className="flex flex-wrap gap-2">
                        {selected.badges.map((b) => (
                          <span
                            key={b.id}
                            className="inline-flex items-center gap-1.5 rounded-xl border border-amber-200 bg-amber-50 px-3 py-1.5 text-xs font-bold text-amber-800"
                          >
                            <Award className="h-3.5 w-3.5 text-amber-600" />
                            {b.name}
                          </span>
                        ))}
                      </div>
                    </div>
                  )}

                  {/* Footer */}
                  <div className="flex justify-end pt-3 border-t border-slate-100">
                    <Button variant="outline" size="sm" onClick={() => setSelected(null)}>
                      {t('admin.users.closeDetails')}
                    </Button>
                  </div>
                </div>
              )
            )}
          </div>
        </div>
      )}

      {/* 2. EDIT USER MODAL */}
      {editingUser && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4 backdrop-blur-xs animate-fade-in"
          onClick={() => !editLoading && setEditingUser(null)}
        >
          <div
            className="w-full max-w-lg overflow-hidden rounded-2xl bg-white shadow-2xl transition-all border border-slate-100"
            onClick={(e) => e.stopPropagation()}
          >
            {/* Modal Header */}
            <div className="flex items-center justify-between border-b border-slate-100 px-6 py-5">
              <div className="flex items-center gap-3">
                <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-emerald-50 text-emerald-700">
                  <Pencil className="h-5 w-5" />
                </div>
                <div>
                  <h2 className="text-lg font-bold text-slate-900">{t('admin.users.editModalTitle')}</h2>
                  <p className="text-xs text-slate-500">
                    {t('admin.users.editModalSubtitle', { id: editingUser.id, name: editingUser.name })}
                  </p>
                </div>
              </div>
              <button
                disabled={editLoading}
                onClick={() => setEditingUser(null)}
                className="rounded-lg p-2 text-slate-400 hover:bg-slate-100 hover:text-slate-600 transition-colors disabled:opacity-50"
                aria-label={t('admin.users.closeModal')}
              >
                <X className="h-5 w-5" />
              </button>
            </div>

            {/* Modal Body / Form */}
            <form onSubmit={handleSaveUser}>
              <div className="p-6 space-y-4">
                {/* Error Banner */}
                {editError && (
                  <div className="flex items-center gap-2.5 rounded-xl border border-rose-200 bg-rose-50 p-3.5 text-xs text-rose-700">
                    <AlertCircle className="h-4 w-4 flex-shrink-0 text-rose-600" />
                    <span>{editError}</span>
                  </div>
                )}

                {/* Field A: Full Name */}
                <div>
                  <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                    {t('profile.form.fullName')} <span className="text-rose-500">*</span>
                  </label>
                  <div className="relative">
                    <UserIcon className="absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
                    <input
                      type="text"
                      disabled={editLoading}
                      value={editForm.name}
                      onChange={(e) => {
                        setEditForm({ ...editForm, name: e.target.value });
                        if (validationErrors.name) setValidationErrors({ ...validationErrors, name: '' });
                      }}
                      placeholder={t('admin.users.fullNamePlaceholder')}
                      className={`w-full rounded-xl border py-2.5 pl-10 pr-3 text-sm text-slate-800 transition-colors focus:outline-none focus:ring-2 ${
                        validationErrors.name
                          ? 'border-rose-300 focus:border-rose-500 focus:ring-rose-500/20'
                          : 'border-slate-300 focus:border-emerald-500 focus:ring-emerald-500/20'
                      }`}
                    />
                  </div>
                  {validationErrors.name && (
                    <p className="mt-1 text-xs text-rose-600 font-medium">{validationErrors.name}</p>
                  )}
                </div>

                {/* Field B: Email Address */}
                <div>
                  <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                    {t('profile.form.emailAddress')} <span className="text-rose-500">*</span>
                  </label>
                  <div className="relative">
                    <Mail className="absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
                    <input
                      type="email"
                      disabled={editLoading}
                      value={editForm.email}
                      onChange={(e) => {
                        setEditForm({ ...editForm, email: e.target.value });
                        if (validationErrors.email) setValidationErrors({ ...validationErrors, email: '' });
                      }}
                      placeholder={t('admin.users.emailPlaceholder')}
                      className={`w-full rounded-xl border py-2.5 pl-10 pr-3 text-sm text-slate-800 transition-colors focus:outline-none focus:ring-2 ${
                        validationErrors.email
                          ? 'border-rose-300 focus:border-rose-500 focus:ring-rose-500/20'
                          : 'border-slate-300 focus:border-emerald-500 focus:ring-emerald-500/20'
                      }`}
                    />
                  </div>
                  {validationErrors.email && (
                    <p className="mt-1 text-xs text-rose-600 font-medium">{validationErrors.email}</p>
                  )}
                </div>

                {/* Field C: Password (Optional) */}
                <div>
                  <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                    {t('admin.users.newPassword')}{' '}
                    <span className="text-slate-400 font-normal lowercase">({t('common.optional')})</span>
                  </label>
                  <div className="relative">
                    <Lock className="absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
                    <input
                      type={showPassword ? 'text' : 'password'}
                      disabled={editLoading}
                      value={editForm.password}
                      onChange={(e) => {
                        setEditForm({ ...editForm, password: e.target.value });
                        if (validationErrors.password) setValidationErrors({ ...validationErrors, password: '' });
                      }}
                      placeholder={t('admin.users.passwordPlaceholder')}
                      className={`w-full rounded-xl border py-2.5 pl-10 pr-10 text-sm text-slate-800 transition-colors focus:outline-none focus:ring-2 ${
                        validationErrors.password
                          ? 'border-rose-300 focus:border-rose-500 focus:ring-rose-500/20'
                          : 'border-slate-300 focus:border-emerald-500 focus:ring-emerald-500/20'
                      }`}
                    />
                    <button
                      type="button"
                      onClick={() => setShowPassword(!showPassword)}
                      className="absolute right-3 top-1/2 -translate-y-1/2 rounded-md p-1 text-slate-400 hover:text-slate-600"
                      aria-label={showPassword ? t('admin.users.hidePassword') : t('admin.users.showPassword')}
                    >
                      {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                    </button>
                  </div>
                  {validationErrors.password ? (
                    <p className="mt-1 text-xs text-rose-600 font-medium">{validationErrors.password}</p>
                  ) : (
                    <p className="mt-1 text-[11px] text-slate-400">
                      {t('admin.users.passwordHint')}
                    </p>
                  )}
                </div>
              </div>

              {/* Modal Footer */}
              <div className="flex items-center justify-end gap-3 border-t border-slate-100 bg-slate-50/50 px-6 py-4">
                <Button
                  type="button"
                  variant="outline"
                  disabled={editLoading}
                  onClick={() => setEditingUser(null)}
                >
                  {t('common.cancel')}
                </Button>
                <Button
                  type="submit"
                  icon={Save}
                  disabled={editLoading}
                  className="shadow-sm"
                >
                  {editLoading ? t('admin.users.savingChanges') : t('admin.profile.actions.saveChanges')}
                </Button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};

export default AdminUsersPage;
