import React, { useState, useEffect, useCallback } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Repeat,
  PlusCircle,
  CalendarClock,
  CheckCircle2,
  RefreshCw,
  Calendar,
  SkipForward,
} from 'lucide-react';
import Button from '../components/common/Button';
import ConfirmModal from '../components/common/ConfirmModal';
import RoutineCard from '../components/routines/RoutineCard';
import RoutineFormModal from '../components/routines/RoutineFormModal';
import RoutineHistoryTable from '../components/routines/RoutineHistoryTable';
import routineService from '../services/routineService';
import { useNotification } from '../context/NotificationContext';
import { translateUnit } from '../utils/dynamicTranslation';

const DailyRoutinePage = () => {
  const { t } = useTranslation();
  const { showNotification } = useNotification();

  const [overview, setOverview] = useState({ routines: [], stats: null, upcoming: [] });
  const [emissionFactors, setEmissionFactors] = useState([]);
  const [history, setHistory] = useState({ items: [], totalElements: 0, totalPages: 0, page: 0, size: 10 });
  const [historyStatus, setHistoryStatus] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState('ALL');

  const [loading, setLoading] = useState(true);
  const [loadingHistory, setLoadingHistory] = useState(false);
  const [busyRoutineId, setBusyRoutineId] = useState(null);

  const [isFormOpen, setIsFormOpen] = useState(false);
  const [editingRoutine, setEditingRoutine] = useState(null);
  const [routineToDelete, setRoutineToDelete] = useState(null);
  const [isDeleting, setIsDeleting] = useState(false);
  const [deleteError, setDeleteError] = useState('');

  const loadOverview = useCallback(async () => {
    try {
      const data = await routineService.getOverview();
      setOverview(data || { routines: [], stats: null, upcoming: [] });
    } catch (err) {
      showNotification(err.response?.data?.message || t('routines.errors.loadFailed', { defaultValue: 'Failed to load daily routines.' }), 'error');
    } finally {
      setLoading(false);
    }
  }, [showNotification, t]);

  const loadHistory = useCallback(async (status = historyStatus, page = 0) => {
    try {
      setLoadingHistory(true);
      const data = await routineService.getHistory({ status, page, size: 10 });
      setHistory(data || { items: [], totalElements: 0, totalPages: 0, page: 0, size: 10 });
    } catch {
      // Non-blocking history fetch
    } finally {
      setLoadingHistory(false);
    }
  }, [historyStatus]);

  useEffect(() => {
    loadOverview();
    loadHistory('ALL', 0);
    routineService.getActiveEmissionFactors()
      .then((factors) => setEmissionFactors(factors))
      .catch(() => setEmissionFactors([]));
  }, []);

  const refreshAll = async () => {
    await Promise.all([loadOverview(), loadHistory(historyStatus, history.page)]);
  };

  const handleOpenCreate = () => {
    setEditingRoutine(null);
    setIsFormOpen(true);
  };

  const handleEdit = (routine) => {
    setEditingRoutine(routine);
    setIsFormOpen(true);
  };

  const handleSaved = async (_saved, wasEditing) => {
    setIsFormOpen(false);
    setEditingRoutine(null);
    showNotification(
      wasEditing
        ? t('routines.updatedSuccess', { defaultValue: 'Routine updated successfully.' })
        : t('routines.createdSuccess', { defaultValue: 'Daily routine created successfully.' }),
      'success'
    );
    await refreshAll();
  };

  const handleTogglePause = async (routine) => {
    if (busyRoutineId) return;
    try {
      setBusyRoutineId(routine.id);
      if (routine.status === 'PAUSED') {
        await routineService.resumeRoutine(routine.id);
        showNotification(t('routines.resumedSuccess', { defaultValue: 'Routine resumed.' }), 'success');
      } else {
        await routineService.pauseRoutine(routine.id);
        showNotification(t('routines.pausedSuccess', { defaultValue: 'Routine paused.' }), 'info');
      }
      await refreshAll();
    } catch (err) {
      showNotification(err.response?.data?.message || t('common.error'), 'error');
    } finally {
      setBusyRoutineId(null);
    }
  };

  const handleSkipToday = async (routineOrId) => {
    const id = typeof routineOrId === 'object' ? routineOrId.id || routineOrId.routineId : routineOrId;
    if (!id || busyRoutineId) return;
    try {
      setBusyRoutineId(id);
      await routineService.skipToday(id);
      showNotification(t('routines.skippedSuccess', { defaultValue: "Today's scheduled activity has been skipped." }), 'info');
      await refreshAll();
    } catch (err) {
      showNotification(err.response?.data?.message || t('common.error'), 'error');
    } finally {
      setBusyRoutineId(null);
    }
  };

  const handleConfirmDelete = async () => {
    if (!routineToDelete || isDeleting) return;
    try {
      setIsDeleting(true);
      setDeleteError('');
      await routineService.deleteRoutine(routineToDelete.id);
      setRoutineToDelete(null);
      showNotification(
        t('routines.deletedSuccess', { defaultValue: 'Routine deleted. Previously logged activities were preserved.' }),
        'success'
      );
      await refreshAll();
    } catch (err) {
      const msg = err.response?.data?.message || t('routines.errors.deleteFailed', { defaultValue: 'Failed to delete routine.' });
      setDeleteError(msg);
      showNotification(msg, 'error');
    } finally {
      setIsDeleting(false);
    }
  };

  const handleHistoryStatusChange = (status) => {
    setHistoryStatus(status);
    loadHistory(status, 0);
  };

  const handleHistoryPageChange = (nextPage) => {
    loadHistory(historyStatus, nextPage);
  };

  const stats = overview?.stats || {
    activeCount: 0,
    pausedCount: 0,
    completedCount: 0,
    autoLoggedThisMonth: 0,
    upcomingCount: 0,
  };
  const allRoutines = overview?.routines || [];
  const filteredRoutines = allRoutines.filter((r) => statusFilter === 'ALL' || r.status === statusFilter);
  const upcomingItems = overview?.upcoming || [];

  return (
    <div className="w-full space-y-6 animate-fade-in pb-12 min-w-0">
      {/* Header Banner */}
      <div className="bg-gradient-to-r from-emerald-950 via-emerald-900 to-forest-900 text-white p-6 sm:p-7 rounded-2xl border border-emerald-800 shadow-card flex flex-col md:flex-row items-start md:items-center justify-between gap-5 relative overflow-hidden">
        <div className="space-y-1.5 max-w-2xl z-10">
          <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-emerald-800/80 border border-emerald-700/60 text-emerald-300 text-xs font-semibold">
            <Repeat className="w-3.5 h-3.5" />
            <span>{t('routines.badge', { defaultValue: 'Automated Activity Logging' })}</span>
          </div>
          <h1 className="text-2xl sm:text-3xl font-bold tracking-tight text-white">
            {t('routines.title', { defaultValue: 'Daily Routine' })}
          </h1>
          <p className="text-xs sm:text-sm text-emerald-100/80 leading-relaxed">
            {t('routines.subtitle', {
              defaultValue: 'Configure recurring carbon activities once and let Carbon Tracker automatically log them on your chosen days.',
            })}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-3 z-10">
          <Button
            variant="outline"
            size="md"
            onClick={refreshAll}
            icon={RefreshCw}
            className="border-emerald-700/80 text-emerald-100 bg-emerald-900/60 hover:bg-emerald-800/80 hover:text-white"
          >
            {t('common.refresh', { defaultValue: 'Refresh' })}
          </Button>
          <Button
            variant="primary"
            size="md"
            onClick={handleOpenCreate}
            icon={PlusCircle}
            className="shadow-glow"
          >
            {t('routines.createRoutine', { defaultValue: 'Create New Routine' })}
          </Button>
        </div>
        <div className="absolute -right-8 -bottom-8 w-44 h-44 bg-emerald-500/10 rounded-full blur-2xl pointer-events-none" />
      </div>

      {/* 3 KPI Summary Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 xl:gap-5">
        <div className="bg-white rounded-2xl border border-slate-200/90 p-5 shadow-sm flex items-center justify-between">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
              {t('routines.stats.activeRoutines', { defaultValue: 'Total Active Routines' })}
            </p>
            <p className="text-3xl font-bold text-slate-900 mt-1">{stats.activeCount}</p>
            <p className="text-[11px] text-slate-500 mt-1">
              {stats.pausedCount} {t('routines.status.paused', { defaultValue: 'Paused' })} · {stats.completedCount} {t('routines.status.completed', { defaultValue: 'Completed' })}
            </p>
          </div>
          <div className="p-3 rounded-xl bg-emerald-50 text-emerald-700 border border-emerald-100">
            <Repeat className="w-5 h-5" />
          </div>
        </div>

        <div className="bg-white rounded-2xl border border-slate-200/90 p-5 shadow-sm flex items-center justify-between">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
              {t('routines.stats.autoLoggedMonth', { defaultValue: 'Auto-Logged This Month' })}
            </p>
            <p className="text-3xl font-bold text-emerald-700 mt-1">{stats.autoLoggedThisMonth}</p>
            <p className="text-[11px] text-slate-500 mt-1">
              {t('routines.stats.autoLoggedDesc', { defaultValue: 'Verified scheduled activities' })}
            </p>
          </div>
          <div className="p-3 rounded-xl bg-emerald-50 text-emerald-700 border border-emerald-100">
            <CheckCircle2 className="w-5 h-5" />
          </div>
        </div>

        <div className="bg-white rounded-2xl border border-slate-200/90 p-5 shadow-sm flex items-center justify-between">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
              {t('routines.stats.upcoming', { defaultValue: 'Upcoming Scheduled' })}
            </p>
            <p className="text-3xl font-bold text-slate-900 mt-1">{stats.upcomingCount}</p>
            <p className="text-[11px] text-slate-500 mt-1">
              {t('routines.stats.upcomingDesc', { defaultValue: 'Within the next 7 days' })}
            </p>
          </div>
          <div className="p-3 rounded-xl bg-sky-50 text-sky-700 border border-sky-100">
            <CalendarClock className="w-5 h-5" />
          </div>
        </div>
      </div>

      {/* Upcoming Scheduled Activities Strip */}
      {upcomingItems.length > 0 && (
        <div className="bg-white rounded-2xl border border-slate-200/90 p-5 shadow-sm space-y-3">
          <div className="flex items-center justify-between gap-2">
            <h2 className="text-sm font-bold text-slate-900 uppercase tracking-wider flex items-center gap-2">
              <Calendar className="w-4 h-4 text-emerald-600" />
              {t('routines.upcomingTitle', { defaultValue: 'Upcoming Scheduled Activities' })}
            </h2>
            <span className="text-xs text-slate-500">
              {t('routines.scheduledCount', { count: upcomingItems.length, defaultValue: `${upcomingItems.length} scheduled` })}
            </span>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-3">
            {upcomingItems.slice(0, 6).map((item) => (
              <div
                key={`${item.routineId}-${item.scheduledDate}`}
                className="p-3 rounded-xl bg-slate-50/80 border border-slate-200/70 flex items-center justify-between gap-3"
              >
                <div className="min-w-0">
                  <p className="text-xs font-bold text-slate-900 truncate">{item.routineName}</p>
                  <p className="text-[11px] text-slate-500 mt-0.5 truncate">
                    {item.isToday ? t('common.today', { defaultValue: 'Today' }) : item.scheduledDate}
                    {item.loggingTime ? ` · ${String(item.loggingTime).slice(0, 5)}` : ''} · {Number(item.quantity).toString()} {translateUnit(item.unit)}
                  </p>
                </div>

                {item.isToday && item.todayStatus !== 'SKIPPED' && item.todayStatus !== 'LOGGED' && (
                  <button
                    type="button"
                    disabled={busyRoutineId === item.routineId}
                    onClick={() => handleSkipToday(item)}
                    className="inline-flex items-center gap-1 px-2 py-1 rounded-lg bg-amber-50 hover:bg-amber-100 text-amber-800 border border-amber-200 text-[11px] font-semibold flex-shrink-0"
                  >
                    <SkipForward className="w-3 h-3" />
                    <span>{t('routines.skipToday', { defaultValue: 'Skip' })}</span>
                  </button>
                )}
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Routine Management Section */}
      <div className="space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <h2 className="text-lg font-bold text-slate-900">
              {t('routines.manageTitle', { defaultValue: 'Your Routines' })}
            </h2>
            <p className="text-xs text-slate-500">
              {t('routines.manageSubtitle', { defaultValue: 'Manage schedules, pause/resume automation, or skip today.' })}
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-1.5">
            {['ALL', 'ACTIVE', 'PAUSED', 'COMPLETED'].map((st) => (
              <button
                key={st}
                type="button"
                onClick={() => setStatusFilter(st)}
                className={`px-3 py-1.5 rounded-xl text-xs font-semibold transition-all border ${
                  statusFilter === st
                    ? 'bg-emerald-700 text-white border-emerald-700 shadow-sm'
                    : 'bg-white text-slate-600 border-slate-200 hover:bg-slate-50'
                }`}
              >
                {st === 'ALL'
                  ? `${t('common.all', { defaultValue: 'All' })} (${allRoutines.length})`
                  : t(`routines.status.${st.toLowerCase()}`, { defaultValue: st })}
              </button>
            ))}
          </div>
        </div>

        {loading ? (
          <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-5">
            {[1, 2, 3].map((i) => (
              <div key={i} className="h-56 bg-white rounded-2xl border border-slate-200/80 animate-pulse shadow-sm" />
            ))}
          </div>
        ) : filteredRoutines.length === 0 ? (
          <div className="bg-white rounded-2xl border border-dashed border-slate-200 p-10 text-center space-y-3">
            <div className="w-14 h-14 rounded-2xl bg-emerald-50 text-emerald-600 border border-emerald-100 mx-auto flex items-center justify-center">
              <Repeat className="w-7 h-7" />
            </div>
            <h3 className="text-base font-bold text-slate-900">
              {t('routines.emptyTitle', { defaultValue: 'No routines configured yet' })}
            </h3>
            <p className="text-xs text-slate-500 max-w-md mx-auto leading-relaxed">
              {t('routines.emptyDesc', {
                defaultValue: 'Create a routine for recurring commutes, energy use, or meals so Carbon Tracker records them automatically.',
              })}
            </p>
            <Button variant="primary" size="md" icon={PlusCircle} onClick={handleOpenCreate}>
              {t('routines.createRoutine', { defaultValue: 'Create New Routine' })}
            </Button>
          </div>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-5 items-stretch">
            {filteredRoutines.map((routine) => (
              <RoutineCard
                key={routine.id}
                routine={routine}
                onEdit={handleEdit}
                onTogglePause={handleTogglePause}
                onDelete={(r) => {
                  setDeleteError('');
                  setRoutineToDelete(r);
                }}
                onSkipToday={handleSkipToday}
                busyId={busyRoutineId}
              />
            ))}
          </div>
        )}
      </div>

      {/* Routine History Section */}
      <RoutineHistoryTable
        history={history}
        loading={loadingHistory}
        statusFilter={historyStatus}
        onStatusFilterChange={handleHistoryStatusChange}
        onPageChange={handleHistoryPageChange}
      />

      {/* Create / Edit Routine Modal */}
      {isFormOpen && (
        <RoutineFormModal
          isOpen={isFormOpen}
          onClose={() => {
            setIsFormOpen(false);
            setEditingRoutine(null);
          }}
          onSaved={handleSaved}
          initialRoutine={editingRoutine}
          emissionFactors={emissionFactors}
        />
      )}

      {/* Custom Delete Confirmation Modal */}
      <ConfirmModal
        isOpen={Boolean(routineToDelete)}
        onClose={() => {
          if (!isDeleting) {
            setRoutineToDelete(null);
            setDeleteError('');
          }
        }}
        onConfirm={handleConfirmDelete}
        title={t('routines.deleteTitle', { defaultValue: 'Delete Daily Routine?' })}
        description={t('routines.deleteDesc', {
          defaultValue: 'Are you sure you want to delete this routine? Future scheduled logs will stop, while previously logged activities remain preserved.',
        })}
        itemName={routineToDelete?.routineName || ''}
        itemMeta={
          routineToDelete
            ? `${Number(routineToDelete.quantity).toString()} ${translateUnit(routineToDelete.unit)}`
            : ''
        }
        confirmText={t('routines.deleteConfirm', { defaultValue: 'Delete Routine' })}
        loadingText={t('common.deleting', { defaultValue: 'Deleting...' })}
        cancelText={t('common.cancel', { defaultValue: 'Cancel' })}
        variant="danger"
        isLoading={isDeleting}
        error={deleteError}
      />
    </div>
  );
};

export default DailyRoutinePage;
