import React, { useState, useEffect, useCallback } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Target,
  PlusCircle,
  CheckCircle2,
  Clock,
  Sparkles,
  TrendingDown,
  TrendingUp,
  RefreshCw,
  AlertTriangle,
  AlertCircle,
  Pause,
  Award,
  Bell,
  Check,
  X,
  Layers,
  Car,
  Zap,
  Utensils,
  Trash,
  ShoppingBag,
} from 'lucide-react';
import Button from '../components/common/Button';
import ConfirmModal from '../components/common/ConfirmModal';
import {
  GoalOverviewCards,
  GoalCard,
  CreateGoalModal,
  GoalAnalyticsModal,
  GoalCelebrationModal,
} from '../components/goals';
import { goalService } from '../services/goalService';
import { useNotification } from '../context/NotificationContext';

const CATEGORY_FILTERS = [
  { id: 'ALL', labelKey: 'goals.categoryAll', defaultLabel: 'All Categories', icon: Layers },
  { id: 'TRANSPORTATION', labelKey: 'categories.TRANSPORTATION', defaultLabel: 'Transportation', icon: Car },
  { id: 'ENERGY', labelKey: 'categories.ENERGY', defaultLabel: 'Home Energy', icon: Zap },
  { id: 'FOOD', labelKey: 'categories.FOOD', defaultLabel: 'Food & Diet', icon: Utensils },
  { id: 'WASTE', labelKey: 'categories.WASTE', defaultLabel: 'Waste & Recycling', icon: Trash },
  { id: 'SHOPPING', labelKey: 'categories.SHOPPING', defaultLabel: 'Goods & Services', icon: ShoppingBag },
];

export const GoalsPage = () => {
  const { t, i18n } = useTranslation();
  const currentLang = i18n.language || 'en';
  const { showNotification } = useNotification();

  const [goals, setGoals] = useState([]);
  const [summaryStats, setSummaryStats] = useState(null);
  const [notifications, setNotifications] = useState([]);
  const [isLoading, setIsLoading] = useState(true);
  const [isRefreshing, setIsRefreshing] = useState(false);

  // Filters
  const [statusFilter, setStatusFilter] = useState('ALL'); // 'ALL' | 'IN_PROGRESS' | 'ACHIEVED' | 'PAUSED'
  const [categoryFilter, setCategoryFilter] = useState('ALL'); // 'ALL' | 'TRANSPORTATION' | ...

  // Modals state
  const [isCreateModalOpen, setIsCreateModalOpen] = useState(false);
  const [editingGoal, setEditingGoal] = useState(null);
  const [analyticsGoal, setAnalyticsGoal] = useState(null);
  const [celebrationGoal, setCelebrationGoal] = useState(null);
  const [goalToDelete, setGoalToDelete] = useState(null);
  const [isDeletingGoal, setIsDeletingGoal] = useState(false);
  const [deleteGoalError, setDeleteGoalError] = useState('');

  const loadData = useCallback(async (isManualRefresh = false) => {
    try {
      if (isManualRefresh) {
        setIsRefreshing(true);
      } else {
        setIsLoading(true);
      }

      const results = await Promise.allSettled([
        isManualRefresh ? goalService.recalculateGoals() : goalService.getGoals(),
        goalService.getSummary(),
        goalService.getNotifications(),
      ]);

      const [goalsRes, statsRes, notifsRes] = results;

      if (goalsRes.status === 'fulfilled' && Array.isArray(goalsRes.value)) {
        const fetchedGoals = goalsRes.value;
        setGoals(fetchedGoals);

        // Check if there is an achieved goal where celebration hasn't been shown yet
        const uncelebrated = fetchedGoals.find(
          (g) => (g.status === 'ACHIEVED' || g.rawStatus === 'COMPLETED') && !g.celebrationShown
        );
        if (uncelebrated && !celebrationGoal) {
          setCelebrationGoal(uncelebrated);
        }
      } else if (goalsRes.status === 'rejected') {
        console.error('Failed to load goals:', goalsRes.reason);
      }

      if (statsRes.status === 'fulfilled' && statsRes.value) {
        setSummaryStats(statsRes.value);
      }

      if (notifsRes.status === 'fulfilled' && Array.isArray(notifsRes.value)) {
        setNotifications(notifsRes.value);
      }

      if (isManualRefresh) {
        showNotification(
          t('goals.refreshSuccess', { defaultValue: 'Goals and weekly progress refreshed from database activity logs.' }),
          'success'
        );
      }
    } catch (err) {
      console.error('Error in loadData:', err);
      showNotification(t('goals.loadError', { defaultValue: 'Failed to load goals data.' }), 'error');
    } finally {
      setIsLoading(false);
      setIsRefreshing(false);
    }
  }, [t, showNotification]);

  useEffect(() => {
    loadData(false);

    const handleActivityOrGoalUpdate = () => {
      loadData(false);
    };

    window.addEventListener('carbon:activity-updated', handleActivityOrGoalUpdate);
    window.addEventListener('carbon:goal-updated', handleActivityOrGoalUpdate);

    return () => {
      window.removeEventListener('carbon:activity-updated', handleActivityOrGoalUpdate);
      window.removeEventListener('carbon:goal-updated', handleActivityOrGoalUpdate);
    };
  }, [loadData]);

  const handleTogglePause = async (goal) => {
    try {
      const isCurrentlyPaused = goal.status === 'PAUSED' || goal.rawStatus === 'PAUSED';
      const updated = isCurrentlyPaused
        ? await goalService.resumeGoal(goal.id)
        : await goalService.pauseGoal(goal.id);

      setGoals((prev) => prev.map((g) => (g.id === goal.id ? updated : g)));
      showNotification(
        isCurrentlyPaused
          ? t('notifications.goalResumed', { defaultValue: 'Goal resumed.' })
          : t('notifications.goalPaused', { defaultValue: 'Goal paused.' }),
        'info'
      );
      const stats = await goalService.getSummary();
      setSummaryStats(stats);
    } catch (err) {
      console.error('Failed to toggle pause:', err);
      showNotification(t('goals.statusUpdateError', { defaultValue: 'Failed to update goal status.' }), 'error');
    }
  };

  const handleRequestDelete = (goalOrId) => {
    const target =
      typeof goalOrId === 'object' && goalOrId !== null
        ? goalOrId
        : safeGoals.find((g) => g && g.id === goalOrId) || null;
    if (!target) return;
    setDeleteGoalError('');
    setGoalToDelete(target);
  };

  const handleCancelDelete = () => {
    if (isDeletingGoal) return;
    setGoalToDelete(null);
    setDeleteGoalError('');
  };

  const handleConfirmDelete = async () => {
    if (!goalToDelete || isDeletingGoal) return;
    try {
      setIsDeletingGoal(true);
      setDeleteGoalError('');
      await goalService.deleteGoal(goalToDelete.id);
      setGoals((prev) => prev.filter((g) => g.id !== goalToDelete.id));
      setGoalToDelete(null);
      showNotification(
        t('notifications.goalDeleted', { defaultValue: 'Reduction goal deleted successfully.' }),
        'success'
      );
      const stats = await goalService.getSummary();
      setSummaryStats(stats);
    } catch (err) {
      console.error('Failed to delete goal:', err);
      const msg =
        err.response?.data?.message ||
        t('goals.deleteError', { defaultValue: 'Failed to delete goal. Please try again.' });
      setDeleteGoalError(msg);
      showNotification(msg, 'error');
    } finally {
      setIsDeletingGoal(false);
    }
  };

  const handleOpenCreateModal = () => {
    setEditingGoal(null);
    setIsCreateModalOpen(true);
  };

  const handleEdit = (goal) => {
    setEditingGoal(goal);
    setIsCreateModalOpen(true);
  };

  const handleGoalSaved = () => {
    setIsCreateModalOpen(false);
    setEditingGoal(null);
    loadData(false);
    showNotification(t('notifications.goalSaved', { defaultValue: 'Goal successfully saved!' }), 'success');
  };

  const handleCloseCelebration = async () => {
    if (celebrationGoal) {
      const goalId = celebrationGoal.id;
      setCelebrationGoal(null);
      await goalService.markCelebrationSeen(goalId);
      setGoals((prev) =>
        prev.map((g) => (g.id === goalId ? { ...g, celebrationShown: true } : g))
      );
    }
  };

  const handleDismissNotification = async (notifId) => {
    try {
      await goalService.markNotificationRead(notifId);
      setNotifications((prev) => prev.filter((n) => n.id !== notifId));
    } catch (err) {
      console.error('Failed to mark notification read:', err);
    }
  };

  const handleDismissAllNotifications = async () => {
    try {
      await goalService.markAllNotificationsRead();
      setNotifications([]);
    } catch (err) {
      console.error('Failed to clear notifications:', err);
    }
  };

  const safeGoals = Array.isArray(goals) ? goals : [];
  const safeNotifs = Array.isArray(notifications) ? notifications : [];

  const filteredGoals = safeGoals.filter((g) => {
    if (!g) return false;
    // Status filter
    if (statusFilter === 'IN_PROGRESS' && g.status !== 'IN_PROGRESS') return false;
    if (statusFilter === 'ACHIEVED' && g.status !== 'ACHIEVED') return false;
    if (statusFilter === 'PAUSED' && g.status !== 'PAUSED') return false;

    // Category filter
    if (categoryFilter !== 'ALL') {
      if (g.category !== categoryFilter) return false;
    }

    return true;
  });

  const activeCount = safeGoals.filter((g) => g && g.status === 'IN_PROGRESS').length;
  const achievedCount = safeGoals.filter((g) => g && g.status === 'ACHIEVED').length;
  const pausedCount = safeGoals.filter((g) => g && g.status === 'PAUSED').length;

  const unreadNotifs = safeNotifs.filter((n) => n && !n.isRead);

  return (
    <div className="max-w-7xl mx-auto space-y-6 sm:space-y-8 animate-fade-in pb-16">
      {/* Top Banner */}
      <div className="bg-gradient-to-r from-emerald-950 via-emerald-900 to-forest-900 text-white p-6 sm:p-7 rounded-2xl border border-emerald-800 shadow-card flex flex-col md:flex-row items-start md:items-center justify-between gap-6 relative overflow-hidden">
        <div className="space-y-1.5 max-w-xl z-10">
          <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-emerald-800/80 border border-emerald-700/60 text-emerald-300 text-xs font-semibold">
            <Target className="w-3.5 h-3.5" />
            <span>{t('goals.milestoneTracker', { defaultValue: 'Smart Reduction Management' })}</span>
          </div>
          <h1 className="text-2xl sm:text-3xl font-bold tracking-tight text-white">
            {t('goals.title', { defaultValue: 'Carbon Reduction Goals' })}
          </h1>
          <p className="text-xs sm:text-sm text-emerald-200/80 leading-relaxed">
            {t('goals.bannerDesc', {
              defaultValue:
                'Set custom reduction targets, track verified weekly performance against baseline footprint, and achieve actionable milestones.',
            })}
          </p>
        </div>

        <div className="flex items-center gap-3 z-10 flex-wrap">
          <Button
            variant="outline"
            size="md"
            className="border-emerald-700/80 text-emerald-100 bg-emerald-900/60 hover:bg-emerald-800/80 hover:text-white text-xs sm:text-sm"
            onClick={() => loadData(true)}
            isLoading={isRefreshing}
            icon={RefreshCw}
          >
            {isRefreshing
              ? t('common.loading', { defaultValue: 'Recalculating...' })
              : t('goals.refresh', { defaultValue: 'Recalculate Progress' })}
          </Button>
          <Button
            variant="primary"
            size="md"
            onClick={handleOpenCreateModal}
            icon={PlusCircle}
            className="shadow-glow text-xs sm:text-sm"
          >
            {t('goals.createGoal', { defaultValue: 'Create New Goal' })}
          </Button>
        </div>

        <div className="absolute -right-8 -bottom-8 w-44 h-44 bg-emerald-500/10 rounded-full blur-2xl pointer-events-none" />
      </div>

      {/* SECTION A: Goal Overview Cards */}
      <GoalOverviewCards stats={summaryStats} loading={isLoading} />

      {/* SECTION: In-App Smart Goal Alerts Banner */}
      {unreadNotifs.length > 0 && (
        <div className="p-4 rounded-2xl bg-gradient-to-r from-emerald-50 via-white to-amber-50/50 border border-emerald-200/80 shadow-sm space-y-2.5 animate-fade-in">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <Bell className="w-4 h-4 text-emerald-700" />
              <span className="text-xs font-bold uppercase tracking-wider text-slate-800">
                {t('goals.goalAlertsTitle', { defaultValue: 'Goal Alerts & Progress Notices' })} ({unreadNotifs.length})
              </span>
            </div>
            <button
              onClick={handleDismissAllNotifications}
              className="text-xs text-slate-500 hover:text-slate-800 font-medium transition-colors"
            >
              {t('goals.dismissAll', { defaultValue: 'Dismiss all' })}
            </button>
          </div>

          <div className="space-y-2">
            {unreadNotifs.slice(0, 3).map((n) => {
              const isEncouragement = n.notificationType === 'ENCOURAGEMENT';
              return (
                <div
                  key={n.id}
                  className={`flex items-start justify-between gap-3 p-3 rounded-xl border text-xs ${
                    isEncouragement
                      ? 'bg-emerald-100/70 border-emerald-200 text-emerald-950'
                      : 'bg-amber-100/70 border-amber-200 text-amber-950'
                  }`}
                >
                  <div className="flex items-start gap-2.5">
                    {isEncouragement ? (
                      <CheckCircle2 className="w-4 h-4 text-emerald-700 flex-shrink-0 mt-0.5" />
                    ) : (
                      <AlertCircle className="w-4 h-4 text-amber-700 flex-shrink-0 mt-0.5" />
                    )}
                    <div>
                      <span className="font-bold text-[11px] uppercase tracking-wider block opacity-75">
                        {n.goalTitle || t('goals.defaultGoalTitle', { defaultValue: 'Carbon Goal' })}
                      </span>
                      <p className="font-medium mt-0.5 leading-relaxed">{n.message}</p>
                    </div>
                  </div>
                  <button
                    onClick={() => handleDismissNotification(n.id)}
                    className="p-1 text-slate-400 hover:text-slate-700 rounded transition-colors"
                    title={t('goals.dismiss', { defaultValue: 'Dismiss' })}
                  >
                    <X className="w-3.5 h-3.5" />
                  </button>
                </div>
              );
            })}
          </div>
        </div>
      )}

      {/* SECTION: Filter Bar (Status Tabs & Category Pills) */}
      <div className="bg-white p-4 sm:p-5 rounded-2xl border border-slate-200/80 shadow-sm space-y-4">
        {/* Status Filter Tabs */}
        <div className="flex flex-col sm:flex-row items-start sm:items-center justify-between gap-3">
          <div className="flex items-center gap-2 flex-wrap">
            <button
              onClick={() => setStatusFilter('ALL')}
              className={`px-3 py-1.5 rounded-xl text-xs font-semibold transition-all ${
                statusFilter === 'ALL'
                  ? 'bg-emerald-800 text-white shadow-sm'
                  : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
              }`}
            >
              {t('goals.allGoals', { defaultValue: 'All Goals' })} ({safeGoals.length})
            </button>
            <button
              onClick={() => setStatusFilter('IN_PROGRESS')}
              className={`px-3 py-1.5 rounded-xl text-xs font-semibold transition-all flex items-center gap-1.5 ${
                statusFilter === 'IN_PROGRESS'
                  ? 'bg-amber-600 text-white shadow-sm'
                  : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
              }`}
            >
              <Clock className="w-3.5 h-3.5" />
              <span>{t('goals.inProgress', { defaultValue: 'In Progress' })} ({activeCount})</span>
            </button>
            <button
              onClick={() => setStatusFilter('ACHIEVED')}
              className={`px-3 py-1.5 rounded-xl text-xs font-semibold transition-all flex items-center gap-1.5 ${
                statusFilter === 'ACHIEVED'
                  ? 'bg-emerald-600 text-white shadow-sm'
                  : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
              }`}
            >
              <CheckCircle2 className="w-3.5 h-3.5" />
              <span>{t('goals.achieved', { defaultValue: 'Achieved' })} ({achievedCount})</span>
            </button>
            {pausedCount > 0 && (
              <button
                onClick={() => setStatusFilter('PAUSED')}
                className={`px-3 py-1.5 rounded-xl text-xs font-semibold transition-all flex items-center gap-1.5 ${
                  statusFilter === 'PAUSED'
                    ? 'bg-slate-700 text-white shadow-sm'
                    : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                }`}
              >
                <Pause className="w-3.5 h-3.5" />
                <span>{t('goals.paused', { defaultValue: 'Paused' })} ({pausedCount})</span>
              </button>
            )}
          </div>

          <div className="text-xs text-slate-500 font-medium self-end sm:self-center">
            {t('goals.completionRate', { defaultValue: 'Achievement Rate' })}:{' '}
            <strong className="text-emerald-700 font-bold">
              {safeGoals.length > 0 ? Math.round((achievedCount / safeGoals.length) * 100) : 0}%
            </strong>
          </div>
        </div>

        {/* Category Pills */}
        <div className="flex items-center gap-1.5 overflow-x-auto pb-1 pt-1 border-t border-slate-100">
          <span className="text-xs font-bold text-slate-400 uppercase tracking-wider mr-1 whitespace-nowrap">
            {t('goals.category', { defaultValue: 'Category' })}:
          </span>
          {CATEGORY_FILTERS.map((cat) => {
            const Icon = cat.icon;
            const isSelected = categoryFilter === cat.id;
            return (
              <button
                key={cat.id}
                type="button"
                onClick={() => setCategoryFilter(cat.id)}
                className={`px-2.5 py-1 rounded-lg text-xs font-semibold transition-all flex items-center gap-1.5 whitespace-nowrap border ${
                  isSelected
                    ? 'bg-emerald-50 text-emerald-800 border-emerald-300 shadow-sm'
                    : 'bg-slate-50 text-slate-600 border-slate-200 hover:bg-slate-100'
                }`}
              >
                <Icon className="w-3.5 h-3.5" />
                <span>{t(cat.labelKey, { defaultValue: cat.defaultLabel })}</span>
              </button>
            );
          })}
        </div>
      </div>

      {/* SECTION B: Goals Cards Grid */}
      {isLoading ? (
        <div className="flex flex-col items-center justify-center py-24 bg-white rounded-2xl border border-slate-200 gap-3 shadow-sm">
          <RefreshCw className="w-7 h-7 text-emerald-600 animate-spin" />
          <span className="text-xs text-slate-500 font-medium">
            {t('common.loading', { defaultValue: 'Loading your reduction goals...' })}
          </span>
        </div>
      ) : filteredGoals.length === 0 ? (
        <div className="text-center py-16 bg-white rounded-3xl border border-slate-200/80 p-8 shadow-sm max-w-xl mx-auto">
          <div className="w-16 h-16 rounded-2xl bg-emerald-50 text-emerald-600 mx-auto flex items-center justify-center mb-4 border border-emerald-100">
            <Target className="w-8 h-8" />
          </div>
          <h3 className="text-base font-bold text-slate-900">
            {t('goals.noGoalsFound', { defaultValue: 'No Carbon Goals Found' })}
          </h3>
          <p className="text-xs text-slate-500 max-w-sm mx-auto mt-1.5 mb-5 leading-relaxed">
            {categoryFilter !== 'ALL' || statusFilter !== 'ALL'
              ? t('goals.noGoalsFilterDesc', { defaultValue: 'No goals match your current filter settings. Try resetting the category or status filter.' })
              : t('goals.noGoalsDesc', { defaultValue: 'Set your first measurable carbon reduction goal and track weekly progress toward your sustainability milestones.' })}
          </p>
          <Button variant="primary" size="md" onClick={handleOpenCreateModal} icon={PlusCircle}>
            {t('goals.createFirstGoal', { defaultValue: 'Create My First Goal' })}
          </Button>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
          {filteredGoals.map((goal) => (
            <GoalCard
              key={goal.id}
              goal={goal}
              onViewAnalytics={(g) => setAnalyticsGoal(g)}
              onEdit={handleEdit}
              onDelete={handleRequestDelete}
              onTogglePause={handleTogglePause}
            />
          ))}
        </div>
      )}

      {/* Create / Edit Goal Modal */}
      {isCreateModalOpen && (
        <CreateGoalModal
          isOpen={isCreateModalOpen}
          onClose={() => {
            setIsCreateModalOpen(false);
            setEditingGoal(null);
          }}
          onSuccess={handleGoalSaved}
          initialGoal={editingGoal}
        />
      )}

      {/* Detailed Weekly Progress Analytics Modal */}
      {analyticsGoal && (
        <GoalAnalyticsModal
          goal={analyticsGoal}
          onClose={() => setAnalyticsGoal(null)}
          currentLang={currentLang}
        />
      )}

      {/* Goal Celebration Modal */}
      {celebrationGoal && (
        <GoalCelebrationModal
          goal={celebrationGoal}
          onClose={handleCloseCelebration}
        />
      )}

      {/* Custom Delete Goal Confirmation Modal */}
      <ConfirmModal
        isOpen={Boolean(goalToDelete)}
        onClose={handleCancelDelete}
        onConfirm={handleConfirmDelete}
        title={t('goals.deleteModalTitle', { defaultValue: 'Delete Reduction Goal?' })}
        description={t('goals.confirmDelete', {
          defaultValue: 'Are you sure you want to delete this goal? All associated weekly progress records will also be permanently removed.',
        })}
        itemName={goalToDelete?.title || ''}
        itemMeta={
          goalToDelete?.category
            ? t(`categories.${goalToDelete.category}`, { defaultValue: goalToDelete.category })
            : ''
        }
        confirmText={t('goals.deleteGoal', { defaultValue: 'Delete Goal' })}
        loadingText={t('common.deleting', { defaultValue: 'Deleting...' })}
        cancelText={t('common.cancel', { defaultValue: 'Cancel' })}
        variant="danger"
        isLoading={isDeletingGoal}
        error={deleteGoalError}
      />
    </div>
  );
};

export default GoalsPage;
