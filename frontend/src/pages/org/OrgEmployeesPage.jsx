import React, { useCallback, useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  AlertTriangle,
  Building2,
  CheckCircle2,
  Eye,
  EyeOff,
  KeyRound,
  Mail,
  MapPin,
  Pencil,
  Plus,
  RefreshCw,
  Search,
  Trash2,
  UserCheck,
  UserPlus,
  UserX,
  Users,
} from 'lucide-react';
import Modal from '../../components/common/Modal';
import Button from '../../components/common/Button';
import { useNotification } from '../../context/NotificationContext';
import organizationService from '../../services/organizationService';
import { translateUnit } from '../../utils/dynamicTranslation';

const initialForm = {
  name: '',
  email: '',
  password: '',
  department: '',
  jobTitle: '',
  employeeCode: '',
  city: '',
  country: '',
};

const OrgEmployeesPage = () => {
  const { t, i18n } = useTranslation();
  const { showNotification } = useNotification();

  const [employees, setEmployees] = useState([]);
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL'); // 'ALL' | 'ACTIVE' | 'INACTIVE'
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // Create / Edit Modal
  const [formOpen, setFormOpen] = useState(false);
  const [editingEmployee, setEditingEmployee] = useState(null);
  const [form, setForm] = useState(initialForm);
  const [showPassword, setShowPassword] = useState(false);
  const [formErrors, setFormErrors] = useState({});
  const [saving, setSaving] = useState(false);

  // View Details Modal
  const [selectedEmployee, setSelectedEmployee] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);

  // Confirmations
  const [confirmToggleTarget, setConfirmToggleTarget] = useState(null);
  const [confirmRemoveTarget, setConfirmRemoveTarget] = useState(null);
  const [confirmResendTarget, setConfirmResendTarget] = useState(null);
  const [actionLoading, setActionLoading] = useState(false);

  const loadEmployees = useCallback(async () => {
    try {
      setLoading(true);
      setError('');
      const activeParam =
        statusFilter === 'ACTIVE' ? true : statusFilter === 'INACTIVE' ? false : undefined;
      const list = await organizationService.getEmployees({ search, active: activeParam });
      setEmployees(list);
    } catch (err) {
      setError(err.response?.data?.message || t('org.employees.loadError', { defaultValue: 'Unable to load organization employees.' }));
    } finally {
      setLoading(false);
    }
  }, [search, statusFilter, t]);

  useEffect(() => {
    loadEmployees();
  }, [loadEmployees]);

  const openCreateModal = () => {
    setEditingEmployee(null);
    setForm(initialForm);
    setFormErrors({});
    setShowPassword(false);
    setFormOpen(true);
  };

  const openEditModal = (emp) => {
    setEditingEmployee(emp);
    setForm({
      name: emp.name || '',
      email: emp.email || '',
      password: '',
      department: emp.department || '',
      jobTitle: emp.jobTitle || '',
      employeeCode: emp.employeeCode || '',
      city: emp.city || '',
      country: emp.country || '',
    });
    setFormErrors({});
    setShowPassword(false);
    setFormOpen(true);
  };

  const openDetailModal = async (emp) => {
    try {
      setDetailLoading(true);
      setSelectedEmployee(emp);
      const latest = await organizationService.getEmployee(emp.id);
      setSelectedEmployee(latest);
    } catch (err) {
      showNotification(
        err.response?.data?.message || t('org.employees.detailLoadError', { defaultValue: 'Unable to load employee details.' }),
        'error'
      );
    } finally {
      setDetailLoading(false);
    }
  };

  const generatePassword = () => {
    const chars = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789!@#';
    let pwd = '';
    for (let i = 0; i < 12; i++) {
      pwd += chars.charAt(Math.floor(Math.random() * chars.length));
    }
    setForm((prev) => ({ ...prev, password: pwd }));
    setShowPassword(true);
    setFormErrors((prev) => ({ ...prev, password: undefined }));
  };

  const validateForm = () => {
    const errs = {};
    if (!form.name.trim()) {
      errs.name = t('org.employees.valName', { defaultValue: 'Employee name is required' });
    }
    const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
    if (!form.email.trim() || !emailRegex.test(form.email.trim())) {
      errs.email = t('org.employees.valEmail', { defaultValue: 'Valid employee email is required' });
    }
    if (editingEmployee && form.password && form.password.length < 8) {
      errs.password = t('org.employees.valPassword', { defaultValue: 'New password must be at least 8 characters' });
    }
    setFormErrors(errs);
    return Object.keys(errs).length === 0;
  };

  const handleSaveEmployee = async (e) => {
    e.preventDefault();
    if (saving || !validateForm()) return;

    try {
      setSaving(true);
      if (editingEmployee) {
        await organizationService.updateEmployee(editingEmployee.id, form);
        showNotification(
          t('org.employees.updatedSuccess', { defaultValue: 'Employee details updated successfully.' }),
          'success'
        );
      } else {
        await organizationService.createEmployee({
          name: form.name,
          email: form.email,
          department: form.department,
          jobTitle: form.jobTitle,
          employeeCode: form.employeeCode,
          city: form.city,
          country: form.country,
          preferredLanguage: i18n.language || 'en',
        });
        showNotification(
          t('org.employees.createdWithEmailSuccess', {
            defaultValue: 'Employee created! Temporary login credentials have been emailed to the employee.',
          }),
          'success'
        );
      }
      setFormOpen(false);
      await loadEmployees();
    } catch (err) {
      showNotification(
        err.response?.data?.message || t('org.employees.saveError', { defaultValue: 'Unable to save employee.' }),
        'error'
      );
    } finally {
      setSaving(false);
    }
  };

  const handleConfirmToggleStatus = async () => {
    if (!confirmToggleTarget || actionLoading) return;
    try {
      setActionLoading(true);
      const nextActive = !confirmToggleTarget.active;
      await organizationService.setEmployeeStatus(confirmToggleTarget.id, nextActive);
      showNotification(
        nextActive
          ? t('org.employees.activatedSuccess', { defaultValue: 'Employee account activated.' })
          : t('org.employees.deactivatedSuccess', { defaultValue: 'Employee account deactivated.' }),
        'success'
      );
      setConfirmToggleTarget(null);
      await loadEmployees();
    } catch (err) {
      showNotification(
        err.response?.data?.message || t('org.employees.statusUpdateError', { defaultValue: 'Failed to update employee status.' }),
        'error'
      );
    } finally {
      setActionLoading(false);
    }
  };

  const handleConfirmResendCredentials = async () => {
    if (!confirmResendTarget || actionLoading) return;
    try {
      setActionLoading(true);
      await organizationService.resendEmployeeCredentials(confirmResendTarget.id);
      showNotification(
        t('org.employees.resendSuccess', {
          email: confirmResendTarget.email,
          defaultValue: `New temporary credentials generated and emailed to ${confirmResendTarget.email}.`,
        }),
        'success'
      );
      setConfirmResendTarget(null);
    } catch (err) {
      showNotification(
        err.response?.data?.message || t('org.employees.resendError', { defaultValue: 'Failed to resend employee credentials.' }),
        'error'
      );
    } finally {
      setActionLoading(false);
    }
  };

  const handleConfirmRemove = async () => {
    if (!confirmRemoveTarget || actionLoading) return;
    try {
      setActionLoading(true);
      await organizationService.removeEmployee(confirmRemoveTarget.id);
      showNotification(
        t('org.employees.removedSuccess', { defaultValue: 'Employee removed from organization. Historical activity records were preserved.' }),
        'success'
      );
      setConfirmRemoveTarget(null);
      await loadEmployees();
    } catch (err) {
      showNotification(
        err.response?.data?.message || t('org.employees.removeError', { defaultValue: 'Failed to remove employee.' }),
        'error'
      );
    } finally {
      setActionLoading(false);
    }
  };

  const formatDate = (iso) => {
    if (!iso) return '-';
    try {
      return new Intl.DateTimeFormat(i18n.language || 'en', {
        year: 'numeric',
        month: 'short',
        day: 'numeric',
      }).format(new Date(iso));
    } catch {
      return iso;
    }
  };

  return (
    <div className="space-y-6 pb-10 animate-fade-in">
      {/* Header */}
      <div className="bg-white rounded-2xl border border-slate-200/90 p-5 sm:p-6 shadow-sm flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <p className="text-xs font-bold uppercase tracking-wider text-emerald-700 flex items-center gap-1.5">
            <Building2 className="w-3.5 h-3.5" />
            {t('org.portalBadge', { defaultValue: 'Organization Portal' })}
          </p>
          <h1 className="mt-1 text-xl sm:text-2xl font-extrabold tracking-tight text-slate-900">
            {t('org.nav.employees', { defaultValue: 'Employee Management' })}
          </h1>
          <p className="mt-0.5 text-xs sm:text-sm text-slate-500">
            {t('org.employees.subtitle', {
              defaultValue: 'Add and manage employees associated with your organization. Employees track personal carbon activities on their dashboard.',
            })}
          </p>
        </div>

        <Button onClick={openCreateModal} icon={UserPlus}>
          {t('org.employees.addEmployee', { defaultValue: 'Add Employee' })}
        </Button>
      </div>

      {/* Filters & Table Card */}
      <div className="bg-white rounded-2xl border border-slate-200/90 p-5 sm:p-6 shadow-sm space-y-5">
        <div className="flex flex-col md:flex-row md:items-center justify-between gap-4">
          <div className="relative w-full md:w-80">
            <Search className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-slate-400" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder={t('org.employees.searchPlaceholder', {
                defaultValue: 'Search name, email, department, or code...',
              })}
              className="w-full rounded-xl border border-slate-200 bg-slate-50 pl-9 pr-4 py-2 text-xs sm:text-sm text-slate-900 focus:border-emerald-500 focus:bg-white focus:outline-none focus:ring-2 focus:ring-emerald-500/20"
            />
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <div className="inline-flex p-1 rounded-xl bg-slate-100 border border-slate-200/80">
              {['ALL', 'ACTIVE', 'INACTIVE'].map((st) => (
                <button
                  key={st}
                  type="button"
                  onClick={() => setStatusFilter(st)}
                  className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition-all ${
                    statusFilter === st
                      ? 'bg-emerald-600 text-white shadow-sm'
                      : 'text-slate-600 hover:text-emerald-800'
                  }`}
                >
                  {st === 'ALL'
                    ? t('common.all')
                    : st === 'ACTIVE'
                    ? t('common.active')
                    : t('common.inactive')}
                </button>
              ))}
            </div>

            <button
              type="button"
              onClick={loadEmployees}
              disabled={loading}
              className="p-2 rounded-xl border border-slate-200 bg-white text-emerald-700 hover:bg-emerald-50 transition-colors"
              title={t('common.refresh')}
            >
              <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
            </button>
          </div>
        </div>

        {error && (
          <div className="rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800">
            {error}
          </div>
        )}

        <div className="overflow-x-auto rounded-xl border border-slate-200/80">
          <table className="min-w-full divide-y divide-slate-200 text-left text-xs sm:text-sm">
            <thead className="bg-slate-50 text-[11px] font-bold uppercase tracking-wider text-slate-500">
              <tr>
                <th className="px-4 py-3.5">{t('org.employees.table.employee', { defaultValue: 'Employee' })}</th>
                <th className="px-4 py-3.5">{t('org.employees.table.department', { defaultValue: 'Department & Role' })}</th>
                <th className="px-4 py-3.5">{t('org.employees.table.activities', { defaultValue: 'Activities' })}</th>
                <th className="px-4 py-3.5">{t('org.employees.table.emissions', { defaultValue: 'Total CO₂e' })}</th>
                <th className="px-4 py-3.5">{t('common.status')}</th>
                <th className="px-4 py-3.5 text-right">{t('common.actions')}</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 bg-white">
              {loading ? (
                [...Array(4)].map((_, i) => (
                  <tr key={i}>
                    <td colSpan={6} className="px-4 py-4">
                      <div className="h-6 rounded bg-slate-100 animate-pulse" />
                    </td>
                  </tr>
                ))
              ) : employees.length === 0 ? (
                <tr>
                  <td colSpan={6} className="px-4 py-12 text-center text-slate-500">
                    <Users className="w-8 h-8 text-emerald-500/50 mx-auto mb-2" />
                    <p className="font-semibold text-slate-700">
                      {t('org.employees.emptyTitle', { defaultValue: 'No employees found' })}
                    </p>
                    <p className="text-xs text-slate-400 mt-1">
                      {t('org.employees.emptyHint')}
                    </p>
                  </td>
                </tr>
              ) : (
                employees.map((emp) => (
                  <tr key={emp.id} className="hover:bg-emerald-50/30 transition-colors">
                    <td className="px-4 py-3.5">
                      <div className="flex items-center gap-3">
                        <div className="w-9 h-9 rounded-xl bg-emerald-100 text-emerald-800 font-bold text-xs flex items-center justify-center flex-shrink-0">
                          {emp.name ? emp.name.charAt(0).toUpperCase() : 'E'}
                        </div>
                        <div className="min-w-0">
                          <div className="font-bold text-slate-900 flex items-center gap-2">
                            <span className="truncate">{emp.name}</span>
                            {emp.employeeCode && (
                              <span className="font-mono text-[10px] px-1.5 py-0.5 rounded bg-slate-100 text-slate-600 border border-slate-200">
                                {emp.employeeCode}
                              </span>
                            )}
                          </div>
                          <div className="text-[11px] text-slate-500 truncate">{emp.email}</div>
                        </div>
                      </div>
                    </td>
                    <td className="px-4 py-3.5 text-xs">
                      <div className="font-semibold text-slate-800">{emp.department || '-'}</div>
                      <div className="text-slate-500">{emp.jobTitle || '-'}</div>
                    </td>
                    <td className="px-4 py-3.5 font-semibold text-slate-700">
                      {emp.totalActivities ?? 0}
                    </td>
                    <td className="px-4 py-3.5 font-bold text-emerald-700 whitespace-nowrap">
                      {Number(emp.totalEmissionsKg || 0).toFixed(2)} {translateUnit('kg')}
                    </td>
                    <td className="px-4 py-3.5 whitespace-nowrap">
                      <span
                        className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-0.5 text-[10px] font-bold uppercase tracking-wider ${
                          emp.active
                            ? 'bg-emerald-50 text-emerald-700 border-emerald-200'
                            : 'bg-slate-100 text-slate-600 border-slate-200'
                        }`}
                      >
                        {emp.active ? t('common.active') : t('common.inactive')}
                      </span>
                    </td>
                    <td className="px-4 py-3.5 whitespace-nowrap text-right">
                      <div className="inline-flex items-center gap-1.5">
                        <button
                          type="button"
                          onClick={() => openDetailModal(emp)}
                          title={t('admin.viewDetails')}
                          className="p-1.5 rounded-lg border border-slate-200 text-slate-600 hover:bg-emerald-50 hover:text-emerald-700 transition-colors"
                        >
                          <Eye className="h-4 w-4" />
                        </button>
                        <button
                          type="button"
                          onClick={() => openEditModal(emp)}
                          title={t('common.edit')}
                          className="p-1.5 rounded-lg border border-slate-200 text-slate-600 hover:bg-emerald-50 hover:text-emerald-700 transition-colors"
                        >
                          <Pencil className="h-4 w-4" />
                        </button>
                        <button
                          type="button"
                          onClick={() => setConfirmResendTarget(emp)}
                          title={t('org.employees.resendCredentials', { defaultValue: 'Resend Credentials' })}
                          className="p-1.5 rounded-lg border border-slate-200 text-slate-600 hover:bg-emerald-50 hover:text-emerald-700 transition-colors"
                        >
                          <Mail className="h-4 w-4" />
                        </button>
                        <button
                          type="button"
                          onClick={() => setConfirmToggleTarget(emp)}
                          title={emp.active ? t('org.employees.deactivate', { defaultValue: 'Deactivate' }) : t('org.employees.activate', { defaultValue: 'Activate' })}
                          className="p-1.5 rounded-lg border border-slate-200 text-slate-600 hover:bg-amber-50 hover:text-amber-700 transition-colors"
                        >
                          {emp.active ? <UserX className="h-4 w-4" /> : <UserCheck className="h-4 w-4" />}
                        </button>
                        <button
                          type="button"
                          onClick={() => setConfirmRemoveTarget(emp)}
                          title={t('org.employees.remove', { defaultValue: 'Remove from Organization' })}
                          className="p-1.5 rounded-lg border border-slate-200 text-slate-600 hover:bg-rose-50 hover:text-rose-700 transition-colors"
                        >
                          <Trash2 className="h-4 w-4" />
                        </button>
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Add / Edit Employee Modal */}
      <Modal
        isOpen={formOpen}
        onClose={() => setFormOpen(false)}
        title={
          editingEmployee
            ? t('org.employees.editTitle', { defaultValue: 'Edit Employee Details' })
            : t('org.employees.addTitle', { defaultValue: 'Add Organization Employee' })
        }
        subtitle={
          editingEmployee
            ? editingEmployee.email
            : t('org.employees.addSubtitle', {
                defaultValue: 'Employee will sign in through the Individual Sign In page using these credentials.',
              })
        }
        maxWidth="max-w-xl"
      >
        <form onSubmit={handleSaveEmployee} className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-xs font-bold uppercase tracking-wider text-slate-600 mb-1">
                {t('org.employees.fields.name', { defaultValue: 'Employee Name' })} *
              </label>
              <input
                type="text"
                value={form.name}
                onChange={(e) => setForm((p) => ({ ...p, name: e.target.value }))}
                placeholder={t('org.employees.placeholders.name', { defaultValue: 'Jordan Lee' })}
                className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-500/20"
              />
              {formErrors.name && <p className="mt-1 text-xs text-rose-600">{formErrors.name}</p>}
            </div>

            <div>
              <label className="block text-xs font-bold uppercase tracking-wider text-slate-600 mb-1">
                {t('org.employees.fields.email', { defaultValue: 'Employee Email' })} *
              </label>
              <input
                type="email"
                value={form.email}
                onChange={(e) => setForm((p) => ({ ...p, email: e.target.value }))}
                placeholder={t('org.employees.placeholders.email', { defaultValue: 'name@company.com' })}
                className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-500/20"
              />
              {formErrors.email && <p className="mt-1 text-xs text-rose-600">{formErrors.email}</p>}
            </div>
          </div>

          {editingEmployee ? (
            <div>
              <div className="flex items-center justify-between mb-1">
                <label className="block text-xs font-bold uppercase tracking-wider text-slate-600">
                  {t('org.employees.fields.newPassword', { defaultValue: 'Reset Password (optional)' })}
                </label>
                <button
                  type="button"
                  onClick={generatePassword}
                  className="inline-flex items-center gap-1 text-[11px] font-bold text-emerald-700 hover:text-emerald-900"
                >
                  <KeyRound className="h-3 w-3" />
                  {t('org.employees.generatePassword', { defaultValue: 'Generate secure password' })}
                </button>
              </div>
              <div className="relative">
                <input
                  type={showPassword ? 'text' : 'password'}
                  value={form.password}
                  onChange={(e) => setForm((p) => ({ ...p, password: e.target.value }))}
                  placeholder={t('org.employees.placeholders.passwordKeep', {
                    defaultValue: 'Leave blank to keep existing password',
                  })}
                  className="w-full rounded-xl border border-slate-200 pl-3 pr-10 py-2 text-sm focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-500/20"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((v) => !v)}
                  className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
                >
                  {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>
              {formErrors.password && <p className="mt-1 text-xs text-rose-600">{formErrors.password}</p>}
            </div>
          ) : (
            <div className="flex items-start gap-3 rounded-xl border border-emerald-200 bg-emerald-50/70 p-3.5 text-xs text-emerald-900">
              <Mail className="h-4 w-4 text-emerald-600 flex-shrink-0 mt-0.5" />
              <p>
                {t('org.employees.autoPasswordHint', {
                  defaultValue:
                    'A cryptographically secure temporary password will be automatically generated and emailed to the employee. They will be required to change it on first login.',
                })}
              </p>
            </div>
          )}

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <div>
              <label className="block text-xs font-bold uppercase tracking-wider text-slate-600 mb-1">
                {t('org.employees.fields.employeeCode', { defaultValue: 'Employee ID' })}
              </label>
              <input
                type="text"
                value={form.employeeCode}
                onChange={(e) => setForm((p) => ({ ...p, employeeCode: e.target.value }))}
                placeholder={t('org.employees.placeholders.employeeCode', { defaultValue: 'EMP-101' })}
                className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm focus:border-emerald-500 focus:outline-none"
              />
            </div>

            <div>
              <label className="block text-xs font-bold uppercase tracking-wider text-slate-600 mb-1">
                {t('org.employees.fields.department', { defaultValue: 'Department' })}
              </label>
              <input
                type="text"
                value={form.department}
                onChange={(e) => setForm((p) => ({ ...p, department: e.target.value }))}
                placeholder={t('org.employees.placeholders.department', { defaultValue: 'Engineering' })}
                className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm focus:border-emerald-500 focus:outline-none"
              />
            </div>

            <div>
              <label className="block text-xs font-bold uppercase tracking-wider text-slate-600 mb-1">
                {t('org.employees.fields.jobTitle', { defaultValue: 'Job Title' })}
              </label>
              <input
                type="text"
                value={form.jobTitle}
                onChange={(e) => setForm((p) => ({ ...p, jobTitle: e.target.value }))}
                placeholder={t('org.employees.placeholders.jobTitle', { defaultValue: 'Sustainability Lead' })}
                className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm focus:border-emerald-500 focus:outline-none"
              />
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-bold uppercase tracking-wider text-slate-600 mb-1">
                {t('org.employees.fields.city', { defaultValue: 'City' })}
              </label>
              <input
                type="text"
                value={form.city}
                onChange={(e) => setForm((p) => ({ ...p, city: e.target.value }))}
                className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm focus:border-emerald-500 focus:outline-none"
              />
            </div>

            <div>
              <label className="block text-xs font-bold uppercase tracking-wider text-slate-600 mb-1">
                {t('org.employees.fields.country', { defaultValue: 'Country' })}
              </label>
              <input
                type="text"
                value={form.country}
                onChange={(e) => setForm((p) => ({ ...p, country: e.target.value }))}
                className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm focus:border-emerald-500 focus:outline-none"
              />
            </div>
          </div>

          <div className="flex justify-end gap-2.5 pt-2">
            <Button type="button" variant="outline" onClick={() => setFormOpen(false)}>
              {t('common.cancel')}
            </Button>
            <Button type="submit" loading={saving} disabled={saving} icon={editingEmployee ? CheckCircle2 : Plus}>
              {editingEmployee ? t('common.save') : t('org.employees.addEmployee', { defaultValue: 'Add Employee' })}
            </Button>
          </div>
        </form>
      </Modal>

      {/* View Employee Details Modal */}
      <Modal
        isOpen={Boolean(selectedEmployee)}
        onClose={() => setSelectedEmployee(null)}
        title={selectedEmployee?.name || t('org.employees.detailsTitle', { defaultValue: 'Employee Details' })}
        subtitle={selectedEmployee?.organizationName || ''}
        maxWidth="max-w-lg"
      >
        {detailLoading && !selectedEmployee?.email ? (
          <div className="py-10 text-center text-sm text-slate-500">{t('common.loading')}</div>
        ) : (
          selectedEmployee && (
            <div className="space-y-4 text-xs sm:text-sm">
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 rounded-xl border border-slate-200 bg-slate-50 p-4">
                <div className="flex items-center gap-2 text-slate-700">
                  <Mail className="h-4 w-4 text-emerald-600" />
                  <span className="truncate">{selectedEmployee.email}</span>
                </div>
                <div className="flex items-center gap-2 text-slate-700">
                  <MapPin className="h-4 w-4 text-emerald-600" />
                  <span>
                    {selectedEmployee.city || selectedEmployee.country
                      ? `${selectedEmployee.city || ''}${selectedEmployee.city && selectedEmployee.country ? ', ' : ''}${selectedEmployee.country || ''}`
                      : '-'}
                  </span>
                </div>
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div className="rounded-xl border border-emerald-200 bg-emerald-50/70 p-4 text-center">
                  <p className="text-2xl font-extrabold text-emerald-800">
                    {selectedEmployee.totalActivities ?? 0}
                  </p>
                  <p className="text-[11px] font-semibold uppercase tracking-wider text-emerald-700 mt-0.5">
                    {t('org.employees.table.activities')}
                  </p>
                </div>
                <div className="rounded-xl border border-emerald-200 bg-emerald-50/70 p-4 text-center">
                  <p className="text-2xl font-extrabold text-emerald-800">
                    {Number(selectedEmployee.totalEmissionsKg || 0).toFixed(2)} {translateUnit('kg')}
                  </p>
                  <p className="text-[11px] font-semibold uppercase tracking-wider text-emerald-700 mt-0.5">
                    {t('org.employees.table.emissions', { defaultValue: 'Total CO₂e' })}
                  </p>
                </div>
              </div>

              <div className="space-y-2 rounded-xl border border-slate-200 p-4 text-xs">
                <div className="flex justify-between">
                  <span className="text-slate-500">{t('org.employees.fields.employeeCode', { defaultValue: 'Employee ID' })}:</span>
                  <span className="font-semibold text-slate-800">{selectedEmployee.employeeCode || '-'}</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-slate-500">{t('org.employees.fields.department', { defaultValue: 'Department' })}:</span>
                  <span className="font-semibold text-slate-800">{selectedEmployee.department || '-'}</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-slate-500">{t('org.employees.fields.jobTitle', { defaultValue: 'Job Title' })}:</span>
                  <span className="font-semibold text-slate-800">{selectedEmployee.jobTitle || '-'}</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-slate-500">{t('org.employees.joinedOn', { defaultValue: 'Added on' })}:</span>
                  <span className="font-semibold text-slate-800">{formatDate(selectedEmployee.createdAt)}</span>
                </div>
              </div>
            </div>
          )
        )}
      </Modal>

      {/* Confirm Status Toggle Modal */}
      <Modal
        isOpen={Boolean(confirmToggleTarget)}
        onClose={() => setConfirmToggleTarget(null)}
        title={
          confirmToggleTarget?.active
            ? t('org.employees.confirmDeactivateTitle', { defaultValue: 'Deactivate Employee Account?' })
            : t('org.employees.confirmActivateTitle', { defaultValue: 'Activate Employee Account?' })
        }
        maxWidth="max-w-md"
      >
        <div className="space-y-4">
          <div className="flex items-start gap-3 rounded-xl bg-amber-50 border border-amber-200 p-4 text-xs sm:text-sm text-amber-900">
            <AlertTriangle className="h-5 w-5 text-amber-600 flex-shrink-0 mt-0.5" />
            <p>
              {confirmToggleTarget?.active
                ? t('org.employees.confirmDeactivateDesc', {
                    name: confirmToggleTarget?.name,
                    defaultValue: `Deactivating ${confirmToggleTarget?.name} will temporarily block them from signing in while preserving all historical data.`,
                  })
                : t('org.employees.confirmActivateDesc', {
                    name: confirmToggleTarget?.name,
                    defaultValue: `Activating ${confirmToggleTarget?.name} will restore their sign-in access to Carbon Tracker.`,
                  })}
            </p>
          </div>
          <div className="flex justify-end gap-2.5">
            <Button variant="outline" onClick={() => setConfirmToggleTarget(null)}>
              {t('common.cancel')}
            </Button>
            <Button
              variant={confirmToggleTarget?.active ? 'danger' : 'primary'}
              loading={actionLoading}
              onClick={handleConfirmToggleStatus}
            >
              {confirmToggleTarget?.active
                ? t('org.employees.deactivate', { defaultValue: 'Deactivate' })
                : t('org.employees.activate', { defaultValue: 'Activate' })}
            </Button>
          </div>
        </div>
      </Modal>

      {/* Confirm Remove from Organization Modal */}
      <Modal
        isOpen={Boolean(confirmRemoveTarget)}
        onClose={() => setConfirmRemoveTarget(null)}
        title={t('org.employees.confirmRemoveTitle', { defaultValue: 'Remove Employee from Organization?' })}
        maxWidth="max-w-md"
      >
        <div className="space-y-4">
          <div className="flex items-start gap-3 rounded-xl bg-rose-50 border border-rose-200 p-4 text-xs sm:text-sm text-rose-900">
            <AlertTriangle className="h-5 w-5 text-rose-600 flex-shrink-0 mt-0.5" />
            <p>
              {t('org.employees.confirmRemoveDesc', {
                name: confirmRemoveTarget?.name,
                defaultValue: `Removing ${confirmRemoveTarget?.name} detaches them from your organization and excludes them from future organization analytics. Their personal carbon activity history will NOT be deleted.`,
              })}
            </p>
          </div>
          <div className="flex justify-end gap-2.5">
            <Button variant="outline" onClick={() => setConfirmRemoveTarget(null)}>
              {t('common.cancel')}
            </Button>
            <Button variant="danger" loading={actionLoading} onClick={handleConfirmRemove}>
              {t('org.employees.remove', { defaultValue: 'Remove from Organization' })}
            </Button>
          </div>
        </div>
      </Modal>

      {/* Confirm Resend Credentials Modal */}
      <Modal
        isOpen={Boolean(confirmResendTarget)}
        onClose={() => setConfirmResendTarget(null)}
        title={t('org.employees.confirmResendTitle', { defaultValue: 'Resend Employee Credentials?' })}
        maxWidth="max-w-md"
      >
        <div className="space-y-4">
          <div className="flex items-start gap-3 rounded-xl bg-emerald-50 border border-emerald-200 p-4 text-xs sm:text-sm text-emerald-900">
            <KeyRound className="h-5 w-5 text-emerald-600 flex-shrink-0 mt-0.5" />
            <p>
              {t('org.employees.confirmResendDesc', {
                name: confirmResendTarget?.name,
                email: confirmResendTarget?.email,
                defaultValue: `A new temporary password will be generated and emailed to ${confirmResendTarget?.email}. Any previous temporary password will immediately stop working, and ${confirmResendTarget?.name} will be required to change it on next login.`,
              })}
            </p>
          </div>
          <div className="flex justify-end gap-2.5">
            <Button variant="outline" onClick={() => setConfirmResendTarget(null)}>
              {t('common.cancel')}
            </Button>
            <Button
              variant="primary"
              loading={actionLoading}
              icon={Mail}
              onClick={handleConfirmResendCredentials}
            >
              {t('org.employees.resendCredentials', { defaultValue: 'Resend Credentials' })}
            </Button>
          </div>
        </div>
      </Modal>
    </div>
  );
};

export default OrgEmployeesPage;
