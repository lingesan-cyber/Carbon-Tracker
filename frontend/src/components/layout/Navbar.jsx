import React, { useState, useEffect } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  Menu,
  Bell,
  Calendar,
  User as UserIcon,
  LogOut,
  CheckCircle2,
  AlertCircle,
  LifeBuoy,
} from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import { useNotification } from '../../context/NotificationContext';
import { goalService } from '../../services/goalService';
import notificationService from '../../services/notificationService';
import LanguageSelector from '../common/LanguageSelector';
import { translateDynamicMessage } from '../../utils/dynamicTranslation';

const Navbar = ({ onOpenSidebar }) => {
  const { t, i18n } = useTranslation();
  const location = useLocation();
  const navigate = useNavigate();
  const { user, logout } = useAuth();
  const { showNotification } = useNotification();
  const [showNotificationsMenu, setShowNotificationsMenu] = useState(false);
  const [showUserMenu, setShowUserMenu] = useState(false);
  const [goalNotifications, setGoalNotifications] = useState([]);

  const getPageInfo = () => {
    switch (location.pathname) {
      case '/dashboard':
        return { title: t('nav.dashboard'), subtitle: t('dashboard.subtitle') };
      case '/log-activity':
        return { title: t('nav.logActivity'), subtitle: t('logActivity.subtitle') };
      case '/routines':
        return { title: t('nav.dailyRoutine', { defaultValue: 'Daily Routine' }), subtitle: t('routines.subtitle', { defaultValue: 'Automate recurring carbon activities on your chosen days' }) };
      case '/activities':
        return { title: t('nav.activityTracking'), subtitle: t('activityTracking.subtitle') };
      case '/recommendations':
        return { title: t('nav.recommendations'), subtitle: t('aiRecommendations.subtitle') };
      case '/goals':
        return { title: t('nav.goals'), subtitle: t('goals.subtitle') };
      case '/badges':
        return { title: t('nav.badges'), subtitle: t('badges.subtitle') };
      case '/support':
        return { title: t('nav.support'), subtitle: t('support.headerSubtitle') };
      case '/notifications':
        return { title: t('notificationsModule.title'), subtitle: t('notificationsModule.subtitle') };
      case '/profile':
        return { title: t('nav.profile'), subtitle: t('profile.subtitle') };
      default:
        return { title: t('app.name'), subtitle: t('app.subtitle') };
    }
  };

  const currentInfo = getPageInfo();

  useEffect(() => {
    let isMounted = true;
    const fetchNotifs = async () => {
      try {
        const notifs = await goalService.getNotifications();
        if (isMounted) setGoalNotifications(notifs || []);
      } catch (err) {
        // Silently catch in navbar
      }
    };
    fetchNotifs();
    const interval = setInterval(fetchNotifs, 45000); // refresh every 45s
    return () => {
      isMounted = false;
      clearInterval(interval);
    };
  }, [location.pathname]);

  const unreadNotifs = goalNotifications.filter((n) => !n.isRead);

  const handleMarkAllRead = async () => {
    try {
      await goalService.markAllNotificationsRead();
      setGoalNotifications((prev) => prev.map((n) => ({ ...n, isRead: true })));
    } catch (err) {
      console.error(err);
    }
  };

  const handleNotificationClick = async (notif) => {
    if (!notif.isRead) {
      try {
        await goalService.markNotificationRead(notif.id);
        setGoalNotifications((prev) =>
          prev.map((n) => (n.id === notif.id ? { ...n, isRead: true } : n))
        );
      } catch (err) {
        console.error(err);
      }
    }
    const isSupportNotif = notif.notificationType?.startsWith('SUPPORT_');
    navigate(isSupportNotif ? '/support' : '/goals');
    setShowNotificationsMenu(false);
  };

  const handleLogout = () => {
    logout();
    showNotification(t('notifications.loggedOut'), 'info');
    navigate('/login');
  };

  const todayFormatted = new Intl.DateTimeFormat(i18n.language || 'en', {
    weekday: 'short',
    month: 'short',
    day: 'numeric',
  }).format(new Date());

  return (
    <header className="sticky top-0 z-30 bg-white/90 backdrop-blur-md border-b border-slate-200/80 px-4 sm:px-6 lg:px-8 py-3.5">
      <div className="flex items-center justify-between gap-4">
        {/* Left: Mobile hamburger & Page Header */}
        <div className="flex items-center gap-3">
          <button
            onClick={onOpenSidebar}
            className="lg:hidden p-2 rounded-xl text-slate-600 hover:text-emerald-700 hover:bg-emerald-50 transition-colors"
            aria-label={t('nav.openSidebar')}
          >
            <Menu className="w-5 h-5" />
          </button>

          <div>
            <h1 className="text-xl sm:text-2xl font-bold tracking-tight text-slate-900">
              {currentInfo.title}
            </h1>
            <p className="hidden md:block text-xs text-slate-500 font-normal">
              {currentInfo.subtitle}
            </p>
          </div>
        </div>

        {/* Right: Actions, Status & Profile */}
        <div className="flex items-center gap-2 sm:gap-3">
          {/* Language Selector in top right */}
          <LanguageSelector />

          {/* Date pill */}
          <div className="hidden xl:flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-slate-100 text-slate-600 text-xs font-medium">
            <Calendar className="w-3.5 h-3.5 text-slate-400" />
            <span>{todayFormatted}</span>
          </div>

          {/* Notification Bell Dropdown */}
          <div className="relative">
            <button
              onClick={() => {
                setShowNotificationsMenu(!showNotificationsMenu);
                setShowUserMenu(false);
              }}
              className="p-2 rounded-xl text-slate-500 hover:text-emerald-700 hover:bg-emerald-50 transition-colors relative"
              aria-label={t('header.notifications')}
            >
              <Bell className="w-5 h-5" />
              {unreadNotifs.length > 0 && (
                <span className="absolute top-1 right-1 px-1.5 py-0.2 min-w-[18px] text-[10px] font-bold text-white bg-emerald-600 rounded-full ring-2 ring-white flex items-center justify-center">
                  {unreadNotifs.length}
                </span>
              )}
            </button>

            {showNotificationsMenu && (
              <div className="absolute right-0 mt-2 w-80 bg-white rounded-2xl shadow-xl border border-slate-200 py-3 z-50 animate-fade-in">
                <div className="px-4 pb-2 border-b border-slate-100 flex items-center justify-between">
                  <span className="text-xs font-bold text-slate-900 uppercase tracking-wider">
                    {t('header.notifications')}
                  </span>
                  {unreadNotifs.length > 0 ? (
                    <button
                      onClick={handleMarkAllRead}
                      className="text-[11px] text-emerald-700 hover:text-emerald-900 font-semibold"
                    >
                      {t('header.markAllRead')}
                    </button>
                  ) : null}
                </div>

                <div className="max-h-72 overflow-y-auto divide-y divide-slate-100">
                  {goalNotifications.length === 0 ? (
                    <div className="py-6 text-center text-xs text-slate-400">
                      {t('header.noNotifications')}
                    </div>
                  ) : (
                    goalNotifications.slice(0, 6).map((n) => (
                      <div
                        key={n.id}
                        onClick={() => handleNotificationClick(n)}
                        className={`p-3 text-xs hover:bg-slate-50 cursor-pointer transition-colors flex items-start gap-2.5 ${!n.isRead ? 'bg-emerald-50/50' : ''
                          }`}
                      >
                        {n.notificationType?.startsWith('SUPPORT_') ? (
                          <LifeBuoy className="w-4 h-4 text-emerald-600 flex-shrink-0 mt-0.5" />
                        ) : n.notificationType === 'ENCOURAGEMENT' ? (
                          <CheckCircle2 className="w-4 h-4 text-emerald-600 flex-shrink-0 mt-0.5" />
                        ) : (
                          <AlertCircle className="w-4 h-4 text-amber-600 flex-shrink-0 mt-0.5" />
                        )}
                        <div className="flex-1 min-w-0">
                          <p className="font-semibold text-slate-900 truncate">
                            {n.notificationType?.startsWith('SUPPORT_')
                              ? t('support.notificationTitle')
                              : (n.goalTitle || t('goals.milestoneTracker'))}
                          </p>
                          <p className="text-slate-600 text-[11px] mt-0.5 leading-relaxed line-clamp-2">
                            {n.notificationType?.startsWith('SUPPORT_')
                              ? n.message
                              : translateDynamicMessage(n.message)}
                          </p>
                        </div>
                      </div>
                    ))
                  )}
                </div>
                <div className="border-t border-slate-100 px-4 pt-2 text-center">
                  <button
                    type="button"
                    onClick={() => {
                      setShowNotificationsMenu(false);
                      navigate('/notifications');
                    }}
                    className="text-xs font-semibold text-emerald-700 hover:text-emerald-900"
                  >
                    {t('notificationsModule.viewAll')}
                  </button>
                </div>
              </div>
            )}
          </div>

          {/* User Profile Avatar & Dropdown */}
          <div className="relative">
            <button
              onClick={() => {
                setShowUserMenu(!showUserMenu);
                setShowNotificationsMenu(false);
              }}
              className="flex items-center gap-2 p-1 pl-1.5 rounded-full hover:bg-slate-100 transition-colors"
            >
              <div className="w-8 h-8 rounded-full bg-emerald-800 text-white font-bold text-xs flex items-center justify-center ring-2 ring-emerald-500/40">
                {user?.name ? user.name.charAt(0).toUpperCase() : 'U'}
              </div>
            </button>

            {showUserMenu && (
              <div className="absolute right-0 mt-2 w-52 bg-white rounded-2xl shadow-xl border border-slate-200 py-2 z-50 animate-fade-in">
                <div className="px-4 py-2 border-b border-slate-100">
                  <p className="text-xs font-bold text-slate-900 truncate">{user?.name || t('common.user')}</p>
                  <p className="text-[11px] text-slate-500 truncate">{user?.email || 'user@ecotrack.org'}</p>
                </div>
                <div className="py-1 text-xs">
                  <button
                    onClick={() => {
                      navigate('/profile');
                      setShowUserMenu(false);
                    }}
                    className="w-full flex items-center gap-2 px-4 py-2 text-slate-700 hover:bg-emerald-50 hover:text-emerald-700 transition-colors text-left"
                  >
                    <UserIcon className="w-4 h-4" />
                    <span>{t('header.viewProfile')}</span>
                  </button>
                  <button
                    onClick={handleLogout}
                    className="w-full flex items-center gap-2 px-4 py-2 text-rose-600 hover:bg-rose-50 transition-colors text-left"
                  >
                    <LogOut className="w-4 h-4" />
                    <span>{t('nav.signOut')}</span>
                  </button>
                </div>
              </div>
            )}
          </div>
        </div>
      </div>
    </header>
  );
};

export default Navbar;
