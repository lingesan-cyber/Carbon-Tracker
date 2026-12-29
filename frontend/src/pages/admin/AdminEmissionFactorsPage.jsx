import React, { useEffect, useState, useMemo, useCallback } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Scale,
  Plus,
  Search,
  Pencil,
  X,
  RefreshCw,
  AlertCircle,
  Save,
  Layers,
  Car,
  Zap,
  Utensils,
  Trash2,
  ShoppingBag,
  Sparkles,
  ToggleLeft,
  ToggleRight,
} from 'lucide-react';
import Card from '../../components/common/Card';
import StatCard from '../../components/common/StatCard';
import Button from '../../components/common/Button';
import Modal from '../../components/common/Modal';
import ConfirmModal from '../../components/common/ConfirmModal';
import { adminService } from '../../services/adminService';
import { useNotification } from '../../context/NotificationContext';
import { CATEGORIES } from '../../utils/constants';
import { translateCategory, translateActivityType, translateUnit } from '../../utils/dynamicTranslation';

const categoryIconMap = {
  TRANSPORTATION: Car,
  ENERGY: Zap,
  FOOD: Utensils,
  WASTE: Trash2,
  SHOPPING: ShoppingBag,
};

const defaultFactorForm = {
  category: 'TRANSPORTATION',
  activityType: '',
  unit: '',
  kgCo2ePerUnit: '',
  isActive: true,
};

const AdminEmissionFactorsPage = () => {
  const { t } = useTranslation();
  const { showNotification } = useNotification();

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

  const getActivityName = useCallback(
    (activityType) => {
      if (!activityType) return t('admin.userActivity.unspecifiedActivity');
      return translateActivityType(activityType);
    },
    [t]
  );

  // Data & Loading States
  const [factors, setFactors] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // Filters & Search
  const [searchQuery, setSearchQuery] = useState('');
  const [selectedCategory, setSelectedCategory] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [sortBy, setSortBy] = useState('category_asc');

  // Modal States
  const [isAddModalOpen, setIsAddModalOpen] = useState(false);
  const [editingFactor, setEditingFactor] = useState(null);
  const [formData, setFormData] = useState(defaultFactorForm);
  const [initialFormData, setInitialFormData] = useState(defaultFactorForm);
  const [showDiscardConfirm, setShowDiscardConfirm] = useState(false);
  const [formErrors, setFormErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState('');

  const isModalOpen = isAddModalOpen || Boolean(editingFactor);

  const isFormDirty = useMemo(() => {
    if (!isModalOpen) return false;
    return (
      formData.category !== initialFormData.category ||
      formData.activityType !== initialFormData.activityType ||
      formData.unit !== initialFormData.unit ||
      String(formData.kgCo2ePerUnit ?? '') !== String(initialFormData.kgCo2ePerUnit ?? '') ||
      Boolean(formData.isActive) !== Boolean(initialFormData.isActive)
    );
  }, [isModalOpen, formData, initialFormData]);

  // Fetch Emission Factors from Database
  const loadFactors = useCallback(async () => {
    try {
      setLoading(true);
      setError('');
      const data = await adminService.getEmissionFactors({ includeInactive: true });
      setFactors(Array.isArray(data) ? data : []);
    } catch (err) {
      setError(
        err.response?.status === 403
          ? t('admin.factors.errors.forbidden')
          : err.response?.data?.message || t('admin.factors.errors.loadFailed')
      );
    } finally {
      setLoading(false);
    }
  }, [t]);

  useEffect(() => {
    loadFactors();
  }, [loadFactors]);

  // Overview Metrics
  const metrics = useMemo(() => {
    const total = factors.length;
    const active = factors.filter((f) => f.isActive).length;
    const inactive = total - active;
    const categoriesCount = new Set(factors.map((f) => f.category)).size;
    const avgFactor =
      active > 0
        ? factors
            .filter((f) => f.isActive)
            .reduce((sum, f) => sum + Number(f.kgCo2ePerUnit || 0), 0) / active
        : 0;

    return { total, active, inactive, categoriesCount, avgFactor };
  }, [factors]);

  // Filtered and Sorted Factors
  const filteredFactors = useMemo(() => {
    let result = [...factors];

    // Search query filter
    if (searchQuery.trim()) {
      const q = searchQuery.trim().toLowerCase();
      result = result.filter((item) => {
        const rawType = (item.activityType || '').toLowerCase();
        const friendlyName = getActivityName(item.activityType).toLowerCase();
        const cat = (item.category || '').toLowerCase();
        const unit = (item.unit || '').toLowerCase();
        return (
          rawType.includes(q) ||
          friendlyName.includes(q) ||
          cat.includes(q) ||
          unit.includes(q)
        );
      });
    }

    // Category filter
    if (selectedCategory !== 'ALL') {
      result = result.filter(
        (item) => (item.category || '').toUpperCase() === selectedCategory
      );
    }

    // Status filter
    if (statusFilter === 'ACTIVE') {
      result = result.filter((item) => item.isActive);
    } else if (statusFilter === 'INACTIVE') {
      result = result.filter((item) => !item.isActive);
    }

    // Sorting
    result.sort((a, b) => {
      switch (sortBy) {
        case 'category_asc':
          return (a.category || '').localeCompare(b.category || '') ||
            (a.activityType || '').localeCompare(b.activityType || '');
        case 'factor_desc':
          return Number(b.kgCo2ePerUnit || 0) - Number(a.kgCo2ePerUnit || 0);
        case 'factor_asc':
          return Number(a.kgCo2ePerUnit || 0) - Number(b.kgCo2ePerUnit || 0);
        case 'name_asc':
          return getActivityName(a.activityType).localeCompare(
            getActivityName(b.activityType)
          );
        case 'id_asc':
          return a.id - b.id;
        default:
          return (a.category || '').localeCompare(b.category || '');
      }
    });

    return result;
  }, [factors, searchQuery, selectedCategory, statusFilter, sortBy, getActivityName]);

  // Open Add Modal
  const openAddModal = () => {
    const initial = { ...defaultFactorForm };
    setEditingFactor(null);
    setFormData(initial);
    setInitialFormData(initial);
    setShowDiscardConfirm(false);
    setFormErrors({});
    setSubmitError('');
    setIsAddModalOpen(true);
  };

  // Open Edit Modal
  const openEditModal = (factor) => {
    const initial = {
      category: factor.category || 'TRANSPORTATION',
      activityType: factor.activityType || '',
      unit: factor.unit || '',
      kgCo2ePerUnit: factor.kgCo2ePerUnit != null ? String(factor.kgCo2ePerUnit) : '',
      isActive: factor.isActive !== false,
    };
    setEditingFactor(factor);
    setFormData(initial);
    setInitialFormData(initial);
    setShowDiscardConfirm(false);
    setFormErrors({});
    setSubmitError('');
    setIsAddModalOpen(false);
  };

  // Force close modal and clear transient form state
  const forceCloseModals = useCallback(() => {
    setIsAddModalOpen(false);
    setEditingFactor(null);
    setShowDiscardConfirm(false);
    setSubmitError('');
    setFormErrors({});
    setFormData(defaultFactorForm);
    setInitialFormData(defaultFactorForm);
  }, []);

  // Request modal close — confirm before discarding unsaved changes
  const requestCloseModal = useCallback(() => {
    if (submitting || showDiscardConfirm) return;
    if (isFormDirty) {
      setShowDiscardConfirm(true);
      return;
    }
    forceCloseModals();
  }, [submitting, showDiscardConfirm, isFormDirty, forceCloseModals]);

  // Form Validation
  const validateForm = () => {
    const errors = {};
    if (!formData.category.trim()) {
      errors.category = t('admin.factors.validation.categoryRequired');
    }

    if (!formData.activityType.trim()) {
      errors.activityType = t('admin.factors.validation.activityTypeRequired');
    } else if (!/^[a-zA-Z0-9_-]+$/.test(formData.activityType.trim())) {
      errors.activityType = t('admin.factors.validation.activityTypeFormat');
    }

    if (!formData.unit.trim()) {
      errors.unit = t('admin.factors.validation.unitRequired');
    }

    if (
      formData.kgCo2ePerUnit === '' ||
      formData.kgCo2ePerUnit == null ||
      isNaN(Number(formData.kgCo2ePerUnit))
    ) {
      errors.kgCo2ePerUnit = t('admin.factors.validation.valueInvalid');
    } else if (Number(formData.kgCo2ePerUnit) < 0) {
      errors.kgCo2ePerUnit = t('admin.factors.validation.valueNegative');
    }

    setFormErrors(errors);
    return Object.keys(errors).length === 0;
  };

  // Submit Handler: Add or Update
  const handleSubmit = async (e) => {
    e.preventDefault();
    if (submitting) return;
    if (!validateForm()) return;

    try {
      setSubmitting(true);
      setSubmitError('');

      const payload = {
        category: formData.category.trim().toUpperCase(),
        activityType: formData.activityType.trim().toLowerCase(),
        unit: formData.unit.trim(),
        kgCo2ePerUnit: Number(formData.kgCo2ePerUnit),
        isActive: Boolean(formData.isActive),
      };

      if (editingFactor) {
        // UPDATE existing record in DB
        await adminService.updateEmissionFactor(editingFactor.id, payload);
        showNotification(
          t('admin.factors.messages.updated', { activityType: payload.activityType }),
          'success'
        );
      } else {
        // CREATE new record in DB
        await adminService.createEmissionFactor(payload);
        showNotification(
          t('admin.factors.messages.created', { activityType: payload.activityType }),
          'success'
        );
      }

      forceCloseModals();
      await loadFactors();
    } catch (err) {
      const msg =
        err.response?.status === 409
          ? err.response?.data?.message || t('admin.factors.errors.duplicate')
          : err.response?.data?.message || t('admin.factors.errors.saveFailed');
      setSubmitError(msg);
    } finally {
      setSubmitting(false);
    }
  };

  // Quick Toggle Active/Inactive Status
  const toggleFactorStatus = async (factor) => {
    try {
      const updatedStatus = !factor.isActive;
      await adminService.updateEmissionFactor(factor.id, {
        category: factor.category,
        activityType: factor.activityType,
        unit: factor.unit,
        kgCo2ePerUnit: factor.kgCo2ePerUnit,
        isActive: updatedStatus,
      });
      showNotification(
        t('admin.factors.messages.toggled', {
          activityType: factor.activityType,
          status: updatedStatus ? t('common.active') : t('common.inactive'),
        }),
        'success'
      );
      await loadFactors();
    } catch (err) {
      showNotification(
        err.response?.data?.message || t('admin.factors.errors.toggleFailed'),
        'error'
      );
    }
  };

  const clearFilters = () => {
    setSearchQuery('');
    setSelectedCategory('ALL');
    setStatusFilter('ALL');
    setSortBy('category_asc');
  };

  return (
    <div className="space-y-6 animate-fade-in pb-12">
      {/* Page Header */}
      <div className="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <p className="text-xs font-bold uppercase tracking-wider text-emerald-700">
            {t('nav.administration')}
          </p>
          <h1 className="mt-1 text-2xl font-extrabold tracking-tight text-slate-900 sm:text-3xl">
            {t('admin.emissionFactors')}
          </h1>
          <p className="mt-1.5 text-sm text-slate-500 max-w-2xl">
            {t('admin.factors.subtitle')}
          </p>
        </div>

        <div className="flex items-center gap-3">
          <Button
            variant="outline"
            icon={RefreshCw}
            onClick={loadFactors}
            disabled={loading}
            className="text-xs font-semibold"
          >
            {t('common.refresh')}
          </Button>

          <Button
            icon={Plus}
            onClick={openAddModal}
            className="text-xs font-bold shadow-md bg-emerald-600 hover:bg-emerald-700"
          >
            {t('admin.addEmissionFactor')}
          </Button>
        </div>
      </div>

      {/* Error Alert */}
      {error && (
        <div className="flex items-center gap-3 rounded-2xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800">
          <AlertCircle className="h-5 w-5 flex-shrink-0 text-rose-600" />
          <div className="flex-1">
            <p className="font-semibold">{t('admin.factors.errors.fetchTitle')}</p>
            <p className="text-xs text-rose-700 mt-0.5">{error}</p>
          </div>
          <Button size="sm" variant="outline" onClick={loadFactors}>
            {t('common.retry')}
          </Button>
        </div>
      )}

      {/* Top 4 Overview Stat Cards */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard
          title={t('admin.stats.totalEmissionFactors')}
          value={metrics.total}
          unit={t('admin.factors.units.inDb')}
          icon={Scale}
          iconColor="emerald"
        />
        <StatCard
          title={t('admin.stats.activeFactors')}
          value={metrics.active}
          unit={t('admin.factors.units.liveCalc')}
          icon={Zap}
          iconColor="sky"
        />
        <StatCard
          title={t('admin.stats.categoriesDefined')}
          value={metrics.categoriesCount}
          unit={t('admin.factors.units.domains')}
          icon={Layers}
          iconColor="amber"
        />
        <StatCard
          title={t('admin.stats.meanFactor')}
          value={metrics.avgFactor.toFixed(3)}
          unit={t('common.kgCO2e')}
          icon={Scale}
          iconColor="emerald"
          highlight={true}
        />
      </div>

      {/* Filter and Search Controls Card */}
      <Card>
        <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
          {/* Search bar */}
          <div className="relative flex-1">
            <Search className="absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder={t('admin.searchFactorsPlaceholder')}
              className="w-full rounded-xl border border-slate-300 py-2.5 pl-10 pr-9 text-sm text-slate-800 placeholder-slate-400 transition-colors focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-500/20"
            />
            {searchQuery && (
              <button
                onClick={() => setSearchQuery('')}
                className="absolute right-3 top-1/2 -translate-y-1/2 rounded-full p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
                aria-label={t('admin.clearSearch')}
              >
                <X className="h-3.5 w-3.5" />
              </button>
            )}
          </div>

          {/* Filters & Sort Controls */}
          <div className="flex flex-wrap items-center gap-3">
            {/* Category Filter */}
            <div className="flex items-center gap-2">
              <span className="text-xs font-semibold uppercase tracking-wider text-slate-400">
                {t('common.category')}:
              </span>
              <select
                value={selectedCategory}
                onChange={(e) => setSelectedCategory(e.target.value)}
                className="rounded-xl border border-slate-300 bg-white py-2.5 pl-3 pr-8 text-xs font-semibold text-slate-700 transition-colors focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-500/20"
              >
                <option value="ALL">{t('admin.allCategories')}</option>
                {Object.entries(CATEGORIES).map(([catKey, cat]) => (
                  <option key={catKey} value={catKey}>
                    {t(`categories.${catKey}`, cat.label)}
                  </option>
                ))}
              </select>
            </div>

            {/* Status Filter */}
            <div className="flex items-center gap-2">
              <span className="text-xs font-semibold uppercase tracking-wider text-slate-400">
                {t('common.status')}:
              </span>
              <select
                value={statusFilter}
                onChange={(e) => setStatusFilter(e.target.value)}
                className="rounded-xl border border-slate-300 bg-white py-2.5 pl-3 pr-8 text-xs font-semibold text-slate-700 transition-colors focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-500/20"
              >
                <option value="ALL">{t('admin.allStatuses')}</option>
                <option value="ACTIVE">{t('admin.activeOnly')}</option>
                <option value="INACTIVE">{t('admin.inactiveOnly')}</option>
              </select>
            </div>

            {/* Sort Dropdown */}
            <div className="flex items-center gap-2">
              <span className="text-xs font-semibold uppercase tracking-wider text-slate-400">
                {t('common.filter')}:
              </span>
              <select
                value={sortBy}
                onChange={(e) => setSortBy(e.target.value)}
                className="rounded-xl border border-slate-300 bg-white py-2.5 pl-3 pr-8 text-xs font-semibold text-slate-700 transition-colors focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-500/20"
              >
                <option value="category_asc">{t('admin.sort.categoryAZ')}</option>
                <option value="factor_desc">{t('admin.sort.factorHighLow')}</option>
                <option value="factor_asc">{t('admin.sort.factorLowHigh')}</option>
                <option value="name_asc">{t('admin.sort.activityNameAZ')}</option>
              </select>
            </div>

            {/* Reset Filters */}
            {(searchQuery ||
              selectedCategory !== 'ALL' ||
              statusFilter !== 'ALL' ||
              sortBy !== 'category_asc') && (
              <button
                onClick={clearFilters}
                className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs font-semibold text-slate-600 transition-colors hover:bg-slate-100 hover:text-slate-900"
              >
                {t('admin.factors.reset')}
              </button>
            )}
          </div>
        </div>

        {/* Results Banner */}
        <div className="mt-4 flex items-center justify-between border-t border-slate-100 pt-3 text-xs text-slate-500">
          <span>
            {t('admin.factors.showingCount', {
              shown: filteredFactors.length,
              total: factors.length,
            })}
          </span>
          {selectedCategory !== 'ALL' && (
            <span className="inline-flex items-center gap-1 rounded-md bg-emerald-50 px-2 py-0.5 text-xs font-medium text-emerald-800">
              {t('admin.factors.domainLabel', {
                category: getCategoryConfig(selectedCategory).label,
              })}
            </span>
          )}
        </div>
      </Card>

      {/* Main Table Card */}
      <Card>
        {loading ? (
          <div className="py-20 text-center">
            <RefreshCw className="mx-auto h-8 w-8 animate-spin text-emerald-600 mb-3" />
            <h3 className="text-base font-bold text-slate-800">{t('admin.factors.loadingTitle')}</h3>
            <p className="text-xs text-slate-500 mt-1">
              {t('admin.factors.loadingDesc')}
            </p>
          </div>
        ) : filteredFactors.length === 0 ? (
          <div className="py-16 text-center">
            <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-slate-100 text-slate-400 mb-3">
              <Scale className="h-6 w-6" />
            </div>
            <h3 className="text-base font-bold text-slate-800">
              {factors.length === 0 ? t('admin.factors.emptyTitle') : t('admin.factors.emptyFilteredTitle')}
            </h3>
            <p className="mt-1 text-xs text-slate-500 max-w-md mx-auto">
              {factors.length === 0
                ? t('admin.factors.emptyDesc')
                : t('admin.factors.emptyFilteredDesc')}
            </p>
            {factors.length > 0 ? (
              <Button size="sm" variant="outline" onClick={clearFilters} className="mt-4">
                {t('admin.factors.clearFilters')}
              </Button>
            ) : (
              <Button
                icon={Plus}
                size="sm"
                onClick={openAddModal}
                className="mt-4 bg-emerald-600"
              >
                {t('admin.addEmissionFactor')}
              </Button>
            )}
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[850px] text-left text-sm">
              <thead className="border-b border-slate-100 text-xs uppercase tracking-wider text-slate-500 bg-slate-50/70">
                <tr>
                  <th className="py-3 px-4">{t('admin.factors.table.id')}</th>
                  <th className="py-3 px-4">{t('admin.factors.table.activityNameKey')}</th>
                  <th className="py-3 px-4">{t('common.category')}</th>
                  <th className="py-3 px-4">{t('admin.factors.table.unit')}</th>
                  <th className="py-3 px-4 text-right">{t('admin.factors.table.factor')}</th>
                  <th className="py-3 px-4 text-center">{t('common.status')}</th>
                  <th className="py-3 px-4 text-right">{t('common.actions')}</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 font-medium">
                {filteredFactors.map((factor) => {
                  const catConfig = getCategoryConfig(factor.category);
                  const CatIcon = categoryIconMap[factor.category] || Sparkles;
                  const factorNum = Number(factor.kgCo2ePerUnit || 0);

                  return (
                    <tr
                      key={factor.id}
                      className="hover:bg-slate-50/80 transition-colors group"
                    >
                      {/* ID */}
                      <td className="py-3.5 px-4 text-xs font-mono text-slate-400">
                        #{factor.id}
                      </td>

                      {/* Activity Name & Identifier */}
                      <td className="py-3.5 px-4">
                        <div>
                          <p className="font-semibold text-slate-900">
                            {getActivityName(factor.activityType)}
                          </p>
                          <p className="text-[11px] font-mono text-slate-400">
                            {factor.activityType}
                          </p>
                        </div>
                      </td>

                      {/* Category Badge */}
                      <td className="py-3.5 px-4">
                        <span
                          className={`inline-flex items-center gap-1.5 rounded-lg border px-2.5 py-1 text-xs font-semibold ${catConfig.bgColor}`}
                        >
                          <CatIcon className="h-3.5 w-3.5" />
                          {catConfig.label}
                        </span>
                      </td>

                      {/* Measurement Unit */}
                      <td className="py-3.5 px-4">
                        <span className="inline-flex items-center rounded-md bg-slate-100 px-2.5 py-1 text-xs font-bold text-slate-700 font-mono">
                          {translateUnit(factor.unit)}
                        </span>
                      </td>

                      {/* Factor */}
                      <td className="py-3.5 px-4 text-right">
                        <span className="font-mono font-bold text-emerald-700 text-sm">
                          {factorNum.toFixed(6)}
                        </span>
                        <span className="ml-1 text-[11px] text-slate-400 font-sans">
                          {t('common.kgCO2e')} / {translateUnit(factor.unit)}
                        </span>
                      </td>

                      {/* Status */}
                      <td className="py-3.5 px-4 text-center">
                        <button
                          type="button"
                          onClick={() => toggleFactorStatus(factor)}
                          title={factor.isActive ? t('admin.factors.clickToDeactivate') : t('admin.factors.clickToActivate')}
                          className={`inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-xs font-bold transition-all ${
                            factor.isActive
                              ? 'bg-emerald-50 text-emerald-700 border border-emerald-200 hover:bg-emerald-100'
                              : 'bg-slate-100 text-slate-500 border border-slate-200 hover:bg-slate-200'
                          }`}
                        >
                          {factor.isActive ? (
                            <>
                              <span className="h-1.5 w-1.5 rounded-full bg-emerald-500" />
                              {t('common.active')}
                            </>
                          ) : (
                            <>
                              <span className="h-1.5 w-1.5 rounded-full bg-slate-400" />
                              {t('common.inactive')}
                            </>
                          )}
                        </button>
                      </td>

                      {/* Actions */}
                      <td className="py-3.5 px-4 text-right">
                        <div className="flex items-center justify-end gap-1.5">
                          <button
                            title={t('admin.factors.editTooltip')}
                            onClick={() => openEditModal(factor)}
                            className="rounded-lg p-2 text-slate-500 hover:bg-emerald-50 hover:text-emerald-700 transition-colors"
                            aria-label={t('admin.factors.editAria', { activityType: factor.activityType })}
                          >
                            <Pencil className="h-4 w-4" />
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </Card>

      {/* ADD / EDIT EMISSION FACTOR MODAL */}
      <Modal
        isOpen={isModalOpen}
        onClose={requestCloseModal}
        centered
        disableClose={submitting}
        maxWidth="max-w-[560px]"
        icon={editingFactor ? Pencil : Plus}
        iconClassName="bg-emerald-50 border-emerald-200/80 text-emerald-800"
        title={editingFactor ? t('admin.factors.modal.editTitle') : t('admin.factors.modal.addTitle')}
        subtitle={
          editingFactor
            ? t('admin.factors.modal.editSubtitle', {
                name: getActivityName(editingFactor.activityType),
                id: editingFactor.id,
              })
            : t('admin.factors.modal.addSubtitle')
        }
        footer={
          <>
            <Button
              type="button"
              variant="outline"
              disabled={submitting}
              onClick={requestCloseModal}
              className="w-full sm:w-auto"
            >
              {t('common.cancel')}
            </Button>
            <Button
              type="submit"
              form="emission-factor-form"
              variant="secondary"
              icon={Save}
              isLoading={submitting}
              disabled={submitting}
              className="w-full sm:w-auto"
            >
              {submitting
                ? editingFactor
                  ? t('admin.factors.modal.savingChanges')
                  : t('admin.factors.modal.savingFactor')
                : editingFactor
                ? t('admin.factors.modal.saveChanges')
                : t('admin.factors.modal.saveFactor')}
            </Button>
          </>
        }
      >
        <form id="emission-factor-form" onSubmit={handleSubmit} className="space-y-5">
          {/* Submit Error Banner */}
          {submitError && (
            <div
              role="alert"
              className="flex items-start gap-2.5 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-3 text-xs font-medium text-rose-700 leading-relaxed"
            >
              <AlertCircle className="h-4 w-4 mt-0.5 flex-shrink-0 text-rose-600" />
              <span>{submitError}</span>
            </div>
          )}

          {/* Field 1: Category */}
          <div>
            <label
              htmlFor="ef-category"
              className="block text-xs font-semibold text-slate-700 mb-1.5"
            >
              {t('admin.factors.modal.categoryLabel')} <span className="text-rose-600">*</span>
            </label>
            <select
              id="ef-category"
              disabled={submitting}
              value={formData.category}
              onChange={(e) => {
                setFormData({ ...formData, category: e.target.value });
                if (formErrors.category) setFormErrors({ ...formErrors, category: '' });
              }}
              className={`h-11 w-full rounded-xl border bg-white px-3.5 text-sm text-slate-900 transition-colors focus:outline-none focus:ring-2 disabled:bg-slate-50 disabled:text-slate-500 ${
                formErrors.category
                  ? 'border-rose-300 focus:border-rose-500 focus:ring-rose-500/20'
                  : 'border-slate-300 focus:border-emerald-700 focus:ring-emerald-700/15'
              }`}
            >
              {Object.entries(CATEGORIES).map(([catKey, cat]) => (
                <option key={catKey} value={catKey}>
                  {t(`categories.${catKey}`, { defaultValue: cat.label })} ({catKey})
                </option>
              ))}
            </select>
            {formErrors.category && (
              <p className="mt-1.5 text-xs text-rose-600 font-medium">{formErrors.category}</p>
            )}
          </div>

          {/* Field 2: Activity Type Code Key */}
          <div>
            <label
              htmlFor="ef-activity-type"
              className="block text-xs font-semibold text-slate-700 mb-1.5"
            >
              {t('admin.factors.modal.activityTypeLabel')} <span className="text-rose-600">*</span>
            </label>
            <input
              id="ef-activity-type"
              type="text"
              disabled={submitting}
              value={formData.activityType}
              onChange={(e) => {
                setFormData({ ...formData, activityType: e.target.value });
                if (formErrors.activityType)
                  setFormErrors({ ...formErrors, activityType: '' });
              }}
              placeholder={t('admin.factors.modal.activityTypePlaceholder')}
              className={`h-11 w-full rounded-xl border bg-white px-3.5 text-sm text-slate-900 font-mono transition-colors placeholder:font-sans placeholder:text-slate-400 focus:outline-none focus:ring-2 disabled:bg-slate-50 disabled:text-slate-500 ${
                formErrors.activityType
                  ? 'border-rose-300 focus:border-rose-500 focus:ring-rose-500/20'
                  : 'border-slate-300 focus:border-emerald-700 focus:ring-emerald-700/15'
              }`}
            />
            {formErrors.activityType ? (
              <p className="mt-1.5 text-xs text-rose-600 font-medium">
                {formErrors.activityType}
              </p>
            ) : (
              <p className="mt-1.5 text-xs text-slate-500">
                {t('admin.factors.modal.activityTypeHintPrefix')}{' '}
                <code className="rounded bg-slate-100 px-1.5 py-0.5 text-[11px] font-semibold text-slate-700">
                  petrol_car
                </code>
                {t('admin.factors.modal.activityTypeHintSuffix')}
              </p>
            )}
          </div>

          {/* Fields 3 & 4: Unit and Emission Factor */}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label
                htmlFor="ef-unit"
                className="block text-xs font-semibold text-slate-700 mb-1.5"
              >
                {t('admin.factors.modal.unitLabel')} <span className="text-rose-600">*</span>
              </label>
              <input
                id="ef-unit"
                type="text"
                disabled={submitting}
                value={formData.unit}
                onChange={(e) => {
                  setFormData({ ...formData, unit: e.target.value });
                  if (formErrors.unit) setFormErrors({ ...formErrors, unit: '' });
                }}
                placeholder={t('admin.factors.modal.unitPlaceholder')}
                className={`h-11 w-full rounded-xl border bg-white px-3.5 text-sm text-slate-900 transition-colors placeholder:text-slate-400 focus:outline-none focus:ring-2 disabled:bg-slate-50 disabled:text-slate-500 ${
                  formErrors.unit
                    ? 'border-rose-300 focus:border-rose-500 focus:ring-rose-500/20'
                    : 'border-slate-300 focus:border-emerald-700 focus:ring-emerald-700/15'
                }`}
              />
              {formErrors.unit && (
                <p className="mt-1.5 text-xs text-rose-600 font-medium">{formErrors.unit}</p>
              )}
            </div>

            <div>
              <label
                htmlFor="ef-value"
                className="block text-xs font-semibold text-slate-700 mb-1.5"
              >
                {t('admin.factors.modal.valueLabel')} <span className="text-rose-600">*</span>
              </label>
              <div className="relative">
                <input
                  id="ef-value"
                  type="number"
                  step="0.000001"
                  min="0"
                  disabled={submitting}
                  value={formData.kgCo2ePerUnit}
                  onChange={(e) => {
                    setFormData({ ...formData, kgCo2ePerUnit: e.target.value });
                    if (formErrors.kgCo2ePerUnit)
                      setFormErrors({ ...formErrors, kgCo2ePerUnit: '' });
                  }}
                  placeholder="0.192000"
                  className={`h-11 w-full rounded-xl border bg-white pl-3.5 pr-16 text-sm text-slate-900 font-mono font-semibold transition-colors placeholder:font-sans placeholder:font-normal placeholder:text-slate-400 focus:outline-none focus:ring-2 disabled:bg-slate-50 disabled:text-slate-500 ${
                    formErrors.kgCo2ePerUnit
                      ? 'border-rose-300 focus:border-rose-500 focus:ring-rose-500/20'
                      : 'border-slate-300 focus:border-emerald-700 focus:ring-emerald-700/15'
                  }`}
                />
                <span className="pointer-events-none absolute right-3 top-1/2 -translate-y-1/2 text-[11px] font-medium text-slate-400">
                  {t('admin.factors.modal.perUnit')}
                </span>
              </div>
              {formErrors.kgCo2ePerUnit && (
                <p className="mt-1.5 text-xs text-rose-600 font-medium">
                  {formErrors.kgCo2ePerUnit}
                </p>
              )}
            </div>
          </div>

          {/* Field 5: Active Status Toggle */}
          <div className="flex items-center justify-between gap-4 rounded-xl border border-slate-200 bg-slate-50/80 px-4 py-3.5">
            <div className="min-w-0">
              <p className="text-sm font-semibold text-slate-800">{t('admin.factors.modal.statusTitle')}</p>
              <p className="text-xs text-slate-500 mt-0.5">
                {t('admin.factors.modal.statusDesc')}
              </p>
            </div>
            <button
              type="button"
              role="switch"
              aria-checked={formData.isActive}
              disabled={submitting}
              onClick={() => setFormData({ ...formData, isActive: !formData.isActive })}
              className={`flex flex-shrink-0 items-center gap-1.5 rounded-full px-3.5 py-1.5 text-xs font-semibold transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-emerald-700/30 disabled:opacity-50 ${
                formData.isActive
                  ? 'bg-emerald-800 text-white hover:bg-emerald-900'
                  : 'bg-slate-200 text-slate-700 hover:bg-slate-300'
              }`}
            >
              {formData.isActive ? (
                <>
                  <ToggleRight className="h-4 w-4" />
                  {t('common.active')}
                </>
              ) : (
                <>
                  <ToggleLeft className="h-4 w-4" />
                  {t('common.inactive')}
                </>
              )}
            </button>
          </div>
        </form>
      </Modal>

      {/* UNSAVED CHANGES CONFIRMATION */}
      <ConfirmModal
        isOpen={showDiscardConfirm}
        onClose={() => setShowDiscardConfirm(false)}
        onConfirm={forceCloseModals}
        variant="warning"
        title={t('admin.factors.discard.title')}
        description={t('admin.factors.discard.description')}
        itemName={
          editingFactor
            ? getActivityName(editingFactor.activityType)
            : formData.activityType.trim() || t('admin.factors.discard.newItem')
        }
        itemMeta={`${getCategoryConfig(formData.category).label}${
          formData.unit.trim() ? ` · ${translateUnit(formData.unit.trim())}` : ''
        }`}
        confirmText={t('admin.factors.discard.confirm')}
        cancelText={t('admin.factors.discard.cancel')}
      />
    </div>
  );
};

export default AdminEmissionFactorsPage;
