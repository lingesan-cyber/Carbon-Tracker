import React, { useState, useEffect, useCallback } from 'react';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  Bell,
  Award,
  Footprints,
  Target,
  Megaphone,
  LifeBuoy,
  Users,
  Building2,
  ShieldAlert,
  BarChart3,
  CheckCheck,
  ChevronLeft,
  ChevronRight,
  Clock,
  Inbox,
} from 'lucide-react';
import Button from '../components/common/Button';
import notificationService from '../services/notificationService';
import { useNotification } from '../context/NotificationContext';
import { translateDynamicMessage } from '../utils/dynamicTranslation';

const ALLOWED_ROUTE_PREFIXES = {
  USER: ['/dashboard', '/activities', '/log-activity', '/goals', '/badges', '/recommendations', '/leaderboard', '/support', '/profile', '/notifications'],
  ADMIN: ['/admin/'],
  ORGANIZATION: ['/org/'],
};

const getAllowedActionPath = (roleScope, actionUrl) => {
  if (!actionUrl || typeof actionUrl !== 'string') return null;
  const trimmed = actionUrl.trim();
  if (!trimmed.startsWith('/') || trimmed.startsWith('//')) return null;
  const prefixes = ALLOWED_ROUTE_PREFIXES[roleScope] || ALLOWED_ROUTE_PREFIXES.USER;
  return prefixes.some((prefix) => trimmed.startsWith(prefix)) ? trimmed : null;
};

const getCategoryMeta = (category) => {
  switch ((category || 'GENERAL').toUpperCase()) {
    case 'ACHIEVEMENTS':
      return { icon: Award, pill: 'bg-emerald-100 text-emerald-800 border-emerald-200', iconBg: 'bg-emerald-100 text-emerald-700' };
    case 'ACTIVITY':
      return { icon: Footprints, pill: 'bg-teal-50 text-teal-800 border-teal-200', iconBg: 'bg-teal-100 text-teal-700' };
    case 'GOALS':
      return { icon: Target, pill: 'bg-emerald-50 text-emerald-700 border-emerald-200', iconBg: 'bg-emerald-100 text-emerald-700' };
    case 'ANNOUNCEMENTS':
      return { icon: Megaphone, pill: 'bg-sky-50 text-sky-800 border-sky-200', iconBg: 'bg-sky-100 text-sky-700' };
    case 'SUPPORT':
      return { icon: LifeBuoy, pill: 'bg-amber-50 text-amber-800 border-amber-200', iconBg: 'bg-amber-100 text-amber-700' };
    case 'USERS':
      return { icon: Users, pill: 'bg-emerald-50 text-emerald-800 border-emerald-200', iconBg: 'bg-emerald-100 text-emerald-700' };
    case 'ORGANIZATIONS':
    case 'ORGANIZATION':
      return { icon: Building2, pill: 'bg-emerald-50 text-emerald-800 border-emerald-200', iconBg: 'bg-emerald-100 text-emerald-700' };
    case 'EMPLOYEE_MANAGEMENT':
      return { icon: Users, pill: 'bg-teal-50 text-teal-800 border-teal-200', iconBg: 'bg-teal-100 text-teal-700' };
    case 'EMPLOYEE_PERFORMANCE':
      return { icon: BarChart3, pill: 'bg-emerald-100 text-emerald-800 border-emerald-200', iconBg: 'bg-emerald-100 text-emerald-700' };
    case 'SYSTEM':
      return { icon: ShieldAlert, pill: 'bg-slate-100 text-slate-700 border-slate-200', iconBg: 'bg-slate-100 text-slate-700' };
    default:
      return { icon: Bell, pill: 'bg-slate-100 text-slate-700 border-slate-200', iconBg: 'bg-slate-100 text-slate-700' };
  }
};

const formatDateTime = (isoString, locale) => {
  if (!isoString) return '';
  try {
    return new Intl.DateTimeFormat(locale || 'en', {
      year: 'numeric',
      month: 'short',
      day: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
    }).format(new Date(isoString));
  } catch {
    return String(isoString);
  }
};

export const NotificationsPage = ({ roleScope = 'USER' }) => {
  const { t, i18n } = useTranslation();
  const navigate = useNavigate();
  const { showNotification } = useNotification();

  const [activeTab, setActiveTab] = useState('ALL'); // 'ALL' | 'UNREAD'
  const [page, setPage] = useState(0);
  const [items, setItems] = useState([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(true);
  const [markingAll, setMarkingAll] = useState(false);

  const loadNotifications = useCallback(async () => {
    try {
      setLoading(true);
      const data = await notificationService.getNotifications({
        roleScope,
        unreadOnly: activeTab === 'UNREAD',
        page,
        size: 15,
      });
      setItems(Array.isArray(data.items) ? data.items : []);
      setUnreadCount(Number(data.unreadCount ?? 0));
      setTotalPages(Number(data.totalPages ?? 0));
      setTotalElements(Number(data.totalElements ?? 0));
    } catch (err) {
      showNotification(
        err.response?.data?.message || t('notificationsModule.loadError'),
        'error'
      );
    } finally {
      setLoading(false);
    }
  }, [roleScope, activeTab, page, showNotification, t]);

  useEffect(() => {
    loadNotifications();
  }, [loadNotifications]);

  const handleTabChange = (tab) => {
    if (tab === activeTab) return;
    setActiveTab(tab);
    setPage(0);
  };

  const handleMarkAllRead = async () => {
    if (unreadCount === 0 || markingAll) return;
    try {
      setMarkingAll(true);
      await notificationService.markAllAsRead(roleScope);
      setUnreadCount(0);
      if (activeTab === 'UNREAD') {
        setItems([]);
        setTotalElements(0);
        setTotalPages(0);
      } else {
        setItems((prev) => prev.map((n) => ({ ...n, isRead: true })));
      }
      showNotification(t('notificationsModule.markAllSuccess'), 'success');
    } catch (err) {
      showNotification(
        err.response?.data?.message || t('notificationsModule.markReadError'),
        'error'
      );
    } finally {
      setMarkingAll(false);
    }
  };

  const handleCardClick = async (notif) => {
    if (!notif.isRead) {
      try {
        await notificationService.markAsRead(roleScope, notif.id);
        setUnreadCount((prev) => Math.max(0, prev - 1));
        if (activeTab === 'UNREAD') {
          setItems((prev) => prev.filter((item) => item.id !== notif.id));
        } else {
          setItems((prev) =>
            prev.map((item) => (item.id === notif.id ? { ...item, isRead: true } : item))
          );
        }
      } catch (err) {
        console.error('Failed to mark notification read:', err);
      }
    }

    const safeTarget = getAllowedActionPath(roleScope, notif.actionUrl);
    if (safeTarget) {
      navigate(safeTarget);
    }
  };

  const resolveTitle = (notif) => {
    if (notif.translationKey) {
      const translated = t(`${notif.translationKey}.title`, {
        ...(notif.translationParams || {}),
        defaultValue: '',
      });
      if (translated) return translated;
    }
    return notif.title || t(`notificationsModule.categories.${notif.category || 'GENERAL'}`);
  };

  const resolveMessage = (notif) => {
    if (notif.translationKey) {
      const translated = t(`${notif.translationKey}.message`, {
        ...(notif.translationParams || {}),
        defaultValue: '',
      });
      if (translated) return translated;
    }
    return notif.category === 'GOALS'
      ? translateDynamicMessage(notif.message)
      : notif.message;
  };

  return (
    <div className="w-full max-w-none space-y-6 animate-fade-in pb-12">
      {/* Header Card */}
      <div className="bg-white rounded-2xl border border-slate-200/80 p-6 shadow-sm">
        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
          <div className="flex items-start gap-3.5">
            <div className="w-11 h-11 rounded-2xl bg-gradient-to-tr from-emerald-600 to-teal-500 text-white flex items-center justify-center shadow-sm flex-shrink-0">
              <Bell className="w-5 h-5" />
            </div>
            <div>
              <div className="flex items-center gap-2.5 flex-wrap">
                <h1 className="text-xl sm:text-2xl font-bold text-slate-900 tracking-tight">
                  {t('notificationsModule.title')}
                </h1>
                <span
                  data-testid="unread-count-badge"
                  className={`inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-bold border ${
                    unreadCount > 0
                      ? 'bg-emerald-50 text-emerald-700 border-emerald-200'
                      : 'bg-slate-100 text-slate-600 border-slate-200'
                  }`}
                >
                  {t('notificationsModule.unreadSummary', { count: unreadCount })}
                </span>
              </div>
              <p className="text-sm text-slate-500 mt-1">
                {t('notificationsModule.subtitle')}
              </p>
            </div>
          </div>

          <Button
            variant="outline"
            size="sm"
            icon={CheckCheck}
            disabled={unreadCount === 0 || markingAll}
            onClick={handleMarkAllRead}
            className="self-start sm:self-center border-emerald-200 text-emerald-700 hover:bg-emerald-50 disabled:opacity-50"
          >
            {t('notificationsModule.markAllAsRead')}
          </Button>
        </div>

        {/* Filter Tabs */}
        <div className="mt-5 pt-4 border-t border-slate-100 flex items-center justify-between gap-3 flex-wrap">
          <div className="inline-flex p-1 rounded-xl bg-slate-100 border border-slate-200/70">
            <button
              type="button"
              onClick={() => handleTabChange('ALL')}
              className={`px-4 py-1.5 rounded-lg text-xs sm:text-sm font-semibold transition-all ${
                activeTab === 'ALL'
                  ? 'bg-emerald-600 text-white shadow-sm'
                  : 'text-slate-600 hover:text-slate-900'
              }`}
            >
              {t('notificationsModule.tabs.all')}
            </button>
            <button
              type="button"
              onClick={() => handleTabChange('UNREAD')}
              className={`inline-flex items-center gap-1.5 px-4 py-1.5 rounded-lg text-xs sm:text-sm font-semibold transition-all ${
                activeTab === 'UNREAD'
                  ? 'bg-emerald-600 text-white shadow-sm'
                  : 'text-slate-600 hover:text-slate-900'
              }`}
            >
              <span>{t('notificationsModule.tabs.unread')}</span>
              <span
                className={`px-1.5 py-0.5 rounded-full text-[11px] font-bold ${
                  activeTab === 'UNREAD'
                    ? 'bg-white/20 text-white'
                    : 'bg-emerald-100 text-emerald-800'
                }`}
              >
                {unreadCount}
              </span>
            </button>
          </div>

          <span className="text-xs text-slate-400 font-medium">
            {t('notificationsModule.totalItems', { count: totalElements })}
          </span>
        </div>
      </div>

      {/* Notification Cards List */}
      {loading ? (
        <div className="space-y-3">
          {[1, 2, 3].map((idx) => (
            <div
              key={idx}
              className="bg-white rounded-2xl border border-slate-200/80 p-5 animate-pulse flex items-start gap-4"
            >
              <div className="w-10 h-10 rounded-xl bg-slate-100 flex-shrink-0" />
              <div className="flex-1 space-y-2">
                <div className="h-4 bg-slate-100 rounded w-1/3" />
                <div className="h-3 bg-slate-100 rounded w-3/4" />
              </div>
            </div>
          ))}
        </div>
      ) : items.length === 0 ? (
        <div className="bg-white rounded-2xl border border-slate-200/80 p-12 text-center shadow-sm">
          <div className="w-14 h-14 mx-auto rounded-2xl bg-emerald-50 text-emerald-600 border border-emerald-100 flex items-center justify-center mb-4">
            <Inbox className="w-7 h-7" />
          </div>
          <h2 className="text-base font-bold text-slate-900">
            {activeTab === 'UNREAD'
              ? t('notificationsModule.emptyUnreadTitle')
              : t('notificationsModule.emptyTitle')}
          </h2>
          <p className="text-sm text-slate-500 mt-1 max-w-md mx-auto">
            {activeTab === 'UNREAD'
              ? t('notificationsModule.emptyUnreadDesc')
              : t('notificationsModule.emptyDesc')}
          </p>
        </div>
      ) : (
        <div className="space-y-3">
          {items.map((notif) => {
            const meta = getCategoryMeta(notif.category);
            const CategoryIcon = meta.icon;
            const categoryLabel = t(
              `notificationsModule.categories.${notif.category || 'GENERAL'}`,
              { defaultValue: notif.category || 'General' }
            );
            const hasDestination = Boolean(getAllowedActionPath(roleScope, notif.actionUrl));

            return (
              <button
                key={notif.id}
                type="button"
                onClick={() => handleCardClick(notif)}
                className={`w-full text-left rounded-2xl border p-4 sm:p-5 transition-all duration-200 flex items-start gap-3.5 sm:gap-4 group ${
                  !notif.isRead
                    ? 'bg-emerald-50/55 border-emerald-200 shadow-sm hover:border-emerald-300 hover:bg-emerald-50/80'
                    : 'bg-white border-slate-200/80 hover:border-slate-300 hover:shadow-sm'
                }`}
              >
                <div
                  className={`w-10 h-10 rounded-xl flex items-center justify-center flex-shrink-0 mt-0.5 ${meta.iconBg}`}
                >
                  <CategoryIcon className="w-5 h-5" />
                </div>

                <div className="flex-1 min-w-0">
                  <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-1 sm:gap-4">
                    <div className="flex items-center gap-2 min-w-0 flex-wrap">
                      {!notif.isRead && (
                        <span
                          className="w-2.5 h-2.5 rounded-full bg-emerald-600 flex-shrink-0 ring-4 ring-emerald-100"
                          aria-label={t('notificationsModule.unreadLabel')}
                        />
                      )}
                      <h3
                        className={`text-sm sm:text-base truncate ${
                          !notif.isRead ? 'font-bold text-slate-900' : 'font-semibold text-slate-800'
                        }`}
                      >
                        {resolveTitle(notif)}
                      </h3>
                      <span
                        className={`inline-flex items-center px-2 py-0.5 rounded-full text-[11px] font-semibold border ${meta.pill}`}
                      >
                        {categoryLabel}
                      </span>
                    </div>

                    <div className="flex items-center gap-1.5 text-xs text-slate-400 font-medium whitespace-nowrap flex-shrink-0 sm:text-right">
                      <Clock className="w-3.5 h-3.5" />
                      <span>{formatDateTime(notif.createdAt, i18n.language)}</span>
                    </div>
                  </div>

                  <p className="mt-1.5 text-xs sm:text-sm text-slate-600 leading-relaxed">
                    {resolveMessage(notif)}
                  </p>

                  {hasDestination && (
                    <span className="mt-2.5 inline-flex items-center gap-1 text-xs font-semibold text-emerald-700 group-hover:text-emerald-800">
                      <span>{t('notificationsModule.viewDetails')}</span>
                      <ChevronRight className="w-3.5 h-3.5 transition-transform group-hover:translate-x-0.5" />
                    </span>
                  )}
                </div>
              </button>
            );
          })}
        </div>
      )}

      {/* Pagination Controls */}
      {totalPages > 1 && (
        <div className="flex items-center justify-between bg-white rounded-2xl border border-slate-200/80 px-4 py-3 shadow-sm">
          <button
            type="button"
            disabled={page <= 0}
            onClick={() => setPage((p) => Math.max(0, p - 1))}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl border border-slate-200 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-40 disabled:cursor-not-allowed"
          >
            <ChevronLeft className="w-4 h-4" />
            <span>{t('notificationsModule.previous')}</span>
          </button>

          <span className="text-xs font-semibold text-slate-600">
            {t('notificationsModule.pageOf', { current: page + 1, total: totalPages })}
          </span>

          <button
            type="button"
            disabled={page + 1 >= totalPages}
            onClick={() => setPage((p) => p + 1)}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl border border-slate-200 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-40 disabled:cursor-not-allowed"
          >
            <span>{t('notificationsModule.next')}</span>
            <ChevronRight className="w-4 h-4" />
          </button>
        </div>
      )}
    </div>
  );
};

export default NotificationsPage;
