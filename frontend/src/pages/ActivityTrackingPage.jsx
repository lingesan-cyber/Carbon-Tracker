import React, { useState, useEffect, useMemo } from 'react';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router-dom';
import {
  Footprints,
  Calculator,
  RefreshCw,
  TrendingDown,
  Calendar,
  FileSpreadsheet,
} from 'lucide-react';
import Button from '../components/common/Button';
import ConfirmModal from '../components/common/ConfirmModal';
import ActivityTable from '../components/activities/ActivityTable';
import ActivityAnalyticsChart from '../components/activities/ActivityAnalyticsChart';
import ActivityFilters from '../components/activities/ActivityFilters';
import ActivityFormModal from '../components/activities/ActivityFormModal';
import { activityService } from '../services/activityService';
import reportExportService from '../services/reportExportService';
import { useNotification } from '../context/NotificationContext';
import {
  formatEmission,
  formatDate,
  getDatePresetBounds,
  normalizeDateString,
} from '../utils/emissionCalculator';

const ActivityTrackingPage = () => {
  const { t } = useTranslation();
  const [activities, setActivities] = useState([]);
  const [isLoading, setIsLoading] = useState(true);
  const [isExporting, setIsExporting] = useState(false);
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [editingActivity, setEditingActivity] = useState(null);
  const [activityToDelete, setActivityToDelete] = useState(null);
  const [isDeletingActivity, setIsDeletingActivity] = useState(false);
  const [deleteActivityError, setDeleteActivityError] = useState('');

  // Filters state
  const [searchQuery, setSearchQuery] = useState('');
  const [selectedCategory, setSelectedCategory] = useState('ALL');
  const [sortBy, setSortBy] = useState('date_desc');
  const [dateFilter, setDateFilter] = useState('ALL');
  const [customRange, setCustomRange] = useState({ startDate: '', endDate: '' });

  const [searchParams, setSearchParams] = useSearchParams();
  const { showNotification } = useNotification();

  // Check if URL has ?add=true
  useEffect(() => {
    if (searchParams.get('add') === 'true') {
      setIsModalOpen(true);
      // Clean query parameter
      searchParams.delete('add');
      setSearchParams(searchParams);
    }
  }, [searchParams, setSearchParams]);

  const loadActivities = async () => {
    try {
      setIsLoading(true);
      const data = await activityService.getActivities();
      setActivities(data);
    } catch (err) {
      console.error(err);
      showNotification(t('common.error'), 'error');
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    loadActivities();

    const handleUpdate = () => {
      loadActivities();
    };

    window.addEventListener('carbon:activity-updated', handleUpdate);
    return () => {
      window.removeEventListener('carbon:activity-updated', handleUpdate);
    };
  }, []);

  const handleOpenEdit = (activity) => {
    setEditingActivity(activity);
    setIsModalOpen(true);
  };

  const handleRequestDelete = (id) => {
    const target = activities.find((a) => a.id === id) || { id };
    setDeleteActivityError('');
    setActivityToDelete(target);
  };

  const handleCancelDelete = () => {
    if (isDeletingActivity) return;
    setActivityToDelete(null);
    setDeleteActivityError('');
  };

  const handleConfirmDelete = async () => {
    if (!activityToDelete || isDeletingActivity) return;
    try {
      setIsDeletingActivity(true);
      setDeleteActivityError('');
      await activityService.deleteActivity(activityToDelete.id);
      setActivities((prev) => prev.filter((a) => a.id !== activityToDelete.id));
      setActivityToDelete(null);
      showNotification(t('notifications.activityDeleted'), 'success');
      window.dispatchEvent(new CustomEvent('carbon:activity-updated'));
    } catch (err) {
      const msg = err.response?.data?.message || t('activityTracking.deleteFailed', { defaultValue: 'Failed to delete activity. Please try again.' });
      setDeleteActivityError(msg);
      showNotification(msg, 'error');
    } finally {
      setIsDeletingActivity(false);
    }
  };

  const handleModalSuccess = () => {
    setIsModalOpen(false);
    setEditingActivity(null);
    loadActivities();
    showNotification(
      editingActivity ? t('notifications.activityUpdated') : t('notifications.activityLogged'),
      'success'
    );
    window.dispatchEvent(new CustomEvent('carbon:activity-updated'));
  };

  const handleDateFilterChange = (presetId) => {
    setDateFilter(presetId);
    if (presetId !== 'CUSTOM') {
      setCustomRange({ startDate: '', endDate: '' });
    }
  };

  const handleApplyCustomRange = (range) => {
    setDateFilter('CUSTOM');
    setCustomRange(range);
  };

  const handleClearDateFilter = () => {
    setDateFilter('ALL');
    setCustomRange({ startDate: '', endDate: '' });
  };

  const handleDownloadReport = async () => {
    if (isExporting) return;
    try {
      setIsExporting(true);
      let from;
      let to;
      if (dateFilter === 'CUSTOM') {
        const { startDate, endDate } = customRange;
        if (startDate && endDate) {
          from = startDate <= endDate ? startDate : endDate;
          to = startDate <= endDate ? endDate : startDate;
        } else {
          from = startDate || undefined;
          to = endDate || undefined;
        }
      } else if (dateFilter !== 'ALL') {
        const bounds = getDatePresetBounds(dateFilter);
        from = bounds.startDate || undefined;
        to = bounds.endDate || undefined;
      }
      await reportExportService.downloadPersonalReport({
        from,
        to,
        category: selectedCategory !== 'ALL' ? selectedCategory : undefined,
      });
      showNotification(t('activityTracking.exportSuccess', { defaultValue: 'Personal emission report downloaded successfully.' }), 'success');
    } catch (err) {
      showNotification(err.message || t('activityTracking.exportFailed', { defaultValue: 'Failed to download emission report.' }), 'error');
    } finally {
      setIsExporting(false);
    }
  };

  const activeDateLabel = useMemo(() => {
    if (dateFilter === 'ALL') return t('activityTracking.allDates');
    if (dateFilter === 'CUSTOM') {
      const { startDate, endDate } = customRange;
      if (startDate && endDate) {
        if (startDate === endDate) return formatDate(startDate);
        const min = startDate <= endDate ? startDate : endDate;
        const max = startDate <= endDate ? endDate : startDate;
        return `${formatDate(min)} – ${formatDate(max)}`;
      }
      if (startDate) return t('activityTracking.fromDate', { date: formatDate(startDate), defaultValue: `From ${formatDate(startDate)}` });
      if (endDate) return t('activityTracking.upToDate', { date: formatDate(endDate), defaultValue: `Up to ${formatDate(endDate)}` });
      return t('activityTracking.customRange');
    }
    const presetLabels = {
      TODAY: t('activityTracking.today'),
      YESTERDAY: t('activityTracking.yesterday'),
      THIS_WEEK: t('activityTracking.thisWeek'),
      THIS_MONTH: t('activityTracking.thisMonth'),
    };
    return presetLabels[dateFilter] || getDatePresetBounds(dateFilter).label;
  }, [dateFilter, customRange, t]);

  // Filter and Sort activities
  const filteredActivities = useMemo(() => {
    let effectiveStartDate = '';
    let effectiveEndDate = '';

    if (dateFilter !== 'ALL') {
      if (dateFilter === 'CUSTOM') {
        const { startDate, endDate } = customRange;
        if (startDate && endDate) {
          effectiveStartDate = startDate <= endDate ? startDate : endDate;
          effectiveEndDate = startDate <= endDate ? endDate : startDate;
        } else if (startDate) {
          effectiveStartDate = startDate;
        } else if (endDate) {
          effectiveEndDate = endDate;
        }
      } else {
        const bounds = getDatePresetBounds(dateFilter);
        effectiveStartDate = bounds.startDate;
        effectiveEndDate = bounds.endDate;
      }
    }

    return activities
      .filter((activity) => {
        // Category filter
        const matchesCategory =
          selectedCategory === 'ALL' || activity.category === selectedCategory;

        // Query filter
        const query = searchQuery.toLowerCase().trim();
        const matchesQuery =
          !query ||
          activity.name.toLowerCase().includes(query) ||
          (activity.notes && activity.notes.toLowerCase().includes(query)) ||
          activity.unit.toLowerCase().includes(query);

        // Date filter
        let matchesDate = true;
        if (effectiveStartDate || effectiveEndDate) {
          const actDateStr = normalizeDateString(activity.date);
          if (effectiveStartDate && effectiveEndDate) {
            matchesDate = actDateStr >= effectiveStartDate && actDateStr <= effectiveEndDate;
          } else if (effectiveStartDate) {
            matchesDate = actDateStr >= effectiveStartDate;
          } else if (effectiveEndDate) {
            matchesDate = actDateStr <= effectiveEndDate;
          }
        }

        return matchesCategory && matchesQuery && matchesDate;
      })
      .sort((a, b) => {
        if (sortBy === 'date_desc') {
          const da = normalizeDateString(a.date);
          const db = normalizeDateString(b.date);
          return db.localeCompare(da);
        }
        if (sortBy === 'date_asc') {
          const da = normalizeDateString(a.date);
          const db = normalizeDateString(b.date);
          return da.localeCompare(db);
        }
        if (sortBy === 'emission_desc') return (Number(b.emission) || 0) - (Number(a.emission) || 0);
        if (sortBy === 'emission_asc') return (Number(a.emission) || 0) - (Number(b.emission) || 0);
        return 0;
      });
  }, [activities, selectedCategory, searchQuery, sortBy, dateFilter, customRange]);

  // Total summary of current filtered set
  const totalEmissionSum = filteredActivities.reduce(
    (sum, a) => sum + (Number(a.emission) || 0),
    0
  );

  return (
    <div className="space-y-6 animate-fade-in pb-12">
      {/* Top Banner */}
      <div className="bg-gradient-to-r from-emerald-950 via-emerald-900 to-forest-900 text-white p-6 sm:p-7 rounded-2xl border border-emerald-800 shadow-card flex flex-col md:flex-row items-start md:items-center justify-between gap-6 relative overflow-hidden">
        <div className="space-y-1.5 max-w-xl z-10">
          <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-emerald-800/80 border border-emerald-700/60 text-emerald-300 text-xs font-semibold">
            <Calculator className="w-3.5 h-3.5" />
            <span>{t('activityTracking.title')}</span>
          </div>
          <h2 className="text-2xl font-bold tracking-tight text-white">
            {t('activityTracking.title')}
          </h2>
          <p className="text-xs text-emerald-200/80 leading-relaxed">
            {t('activityTracking.subtitle')}
          </p>
        </div>

        <div className="flex items-center gap-3 z-10 flex-wrap">
          <Button
            variant="primary"
            size="md"
            className="bg-emerald-500 hover:bg-emerald-400 text-emerald-950 font-semibold shadow-sm"
            onClick={handleDownloadReport}
            icon={FileSpreadsheet}
            isLoading={isExporting}
            disabled={isExporting}
          >
            {isExporting ? t('activityTracking.generatingExport', { defaultValue: 'Generating...' }) : t('activityTracking.downloadExcel', { defaultValue: 'Download Excel' })}
          </Button>
          <Button
            variant="outline"
            size="md"
            className="border-emerald-700/80 text-emerald-100 bg-emerald-900/60 hover:bg-emerald-800/80 hover:text-white"
            onClick={loadActivities}
            icon={RefreshCw}
          >
            {t('common.refresh')}
          </Button>
        </div>

        {/* Decorative corner glow */}
        <div className="absolute -right-8 -bottom-8 w-40 h-40 bg-emerald-500/10 rounded-full blur-2xl pointer-events-none" />
      </div>

      {/* Summary Stats Row */}
      <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
        <div className="bg-white p-4 rounded-2xl border border-slate-200/80 shadow-sm flex items-center justify-between">
          <div>
            <p className="text-xs font-semibold text-slate-500 uppercase tracking-wider">
              {t('activityTracking.totalLogged')}
            </p>
            <p className="text-2xl font-bold text-slate-900 mt-1">
              {filteredActivities.length}
            </p>
            <p className="text-[11px] text-slate-400 mt-0.5 truncate">
              {dateFilter !== 'ALL' ? activeDateLabel : t('activityTracking.allDates')}
            </p>
          </div>
          <div className="p-3 rounded-xl bg-emerald-50 text-emerald-700">
            <Footprints className="w-5 h-5" />
          </div>
        </div>

        <div className="bg-white p-4 rounded-2xl border border-slate-200/80 shadow-sm flex items-center justify-between">
          <div>
            <p className="text-xs font-semibold text-slate-500 uppercase tracking-wider">
              {t('activityTracking.totalEmissionsFiltered')}
            </p>
            <p className="text-2xl font-bold text-slate-900 mt-1">
              {formatEmission(totalEmissionSum)}
            </p>
            <p className="text-[11px] text-slate-400 mt-0.5 truncate">
              {dateFilter !== 'ALL' ? t('activityTracking.emissionsForDate', { label: activeDateLabel, defaultValue: `Emissions for ${activeDateLabel}` }) : t('common.totalEmissions')}
            </p>
          </div>
          <div className="p-3 rounded-xl bg-sky-50 text-sky-700">
            <TrendingDown className="w-5 h-5" />
          </div>
        </div>

        <div className="bg-white p-4 rounded-2xl border border-slate-200/80 shadow-sm flex items-center justify-between">
          <div>
            <p className="text-xs font-semibold text-slate-500 uppercase tracking-wider">
              {t('activityTracking.dateFilter')}
            </p>
            <p className="text-xs font-bold text-emerald-700 mt-1 truncate">
              {activeDateLabel}
            </p>
            <p className="text-[11px] text-slate-400 mt-0.5">
              {dateFilter === 'ALL' ? t('activityTracking.allDates') : t('activityTracking.scopedByDates', { defaultValue: 'Scoped by calendar dates' })}
            </p>
          </div>
          <div className="p-3 rounded-xl bg-amber-50 text-amber-700">
            <Calendar className="w-5 h-5" />
          </div>
        </div>
      </div>

      {/* Search and Filters */}
      <ActivityFilters
        searchQuery={searchQuery}
        onSearchChange={setSearchQuery}
        selectedCategory={selectedCategory}
        onCategoryChange={setSelectedCategory}
        sortBy={sortBy}
        onSortChange={setSortBy}
        dateFilter={dateFilter}
        onDateFilterChange={handleDateFilterChange}
        customRange={customRange}
        onApplyCustomRange={handleApplyCustomRange}
        onClearDateFilter={handleClearDateFilter}
        activeDateLabel={activeDateLabel}
      />

      {/* Activities Table Component */}
      {isLoading ? (
        <div className="flex items-center justify-center py-16 bg-white rounded-2xl border border-slate-200">
          <div className="flex flex-col items-center gap-2">
            <RefreshCw className="w-6 h-6 text-emerald-600 animate-spin" />
            <p className="text-xs font-semibold text-slate-500">{t('common.loading')}</p>
          </div>
        </div>
      ) : (
        <>
          <ActivityTable
            activities={filteredActivities}
            onEdit={handleOpenEdit}
            onDelete={handleRequestDelete}
            activeDateLabel={activeDateLabel}
            isDateFiltered={dateFilter !== 'ALL'}
          />

          {/* Analytics Graph Immediately Below Table */}
          <ActivityAnalyticsChart
            activities={filteredActivities}
            activeDateLabel={activeDateLabel}
            selectedCategory={selectedCategory}
          />
        </>
      )}

      {/* Modal for Add / Edit */}
      {isModalOpen && (
        <ActivityFormModal
          isOpen={isModalOpen}
          onClose={() => {
            setIsModalOpen(false);
            setEditingActivity(null);
          }}
          onSuccess={handleModalSuccess}
          initialData={editingActivity}
        />
      )}

      {/* Custom Delete Activity Confirmation Modal */}
      <ConfirmModal
        isOpen={Boolean(activityToDelete)}
        onClose={handleCancelDelete}
        onConfirm={handleConfirmDelete}
        title={t('activityTracking.deleteModalTitle', { defaultValue: 'Delete Activity?' })}
        description={t('activityTracking.confirmDelete', {
          defaultValue: 'Are you sure you want to delete this activity? Your emission totals and analytics will be updated.',
        })}
        itemName={activityToDelete?.name || activityToDelete?.activityType || ''}
        itemMeta={
          activityToDelete?.emission != null
            ? `${Number(activityToDelete.emission).toFixed(2)} ${t('common.kgCO2e')}`
            : ''
        }
        confirmText={t('activityTracking.deleteActivityBtn', { defaultValue: 'Delete Activity' })}
        loadingText={t('common.deleting', { defaultValue: 'Deleting...' })}
        cancelText={t('common.cancel', { defaultValue: 'Cancel' })}
        variant="danger"
        isLoading={isDeletingActivity}
        error={deleteActivityError}
      />
    </div>
  );
};

export default ActivityTrackingPage;
