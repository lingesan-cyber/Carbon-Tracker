import React, { useState, useEffect } from 'react';
import { NavLink, useNavigate, useLocation } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  LayoutDashboard,
  PlusCircle,
  Footprints,
  Target,
  Award,
  Bell,
  User,
  LogOut,
  Leaf,
  Sparkles,
  ChevronRight,
  X,
  Trophy,
  LifeBuoy,
  Repeat,
} from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import { useNotification } from '../../context/NotificationContext';
import notificationService from '../../services/notificationService';

const navigationItems = [
  { key: 'dashboard', path: '/dashboard', icon: LayoutDashboard },
  { key: 'leaderboard', path: '/leaderboard', icon: Trophy, badgeKey: 'rank' },
  { key: 'logActivity', path: '/log-activity', icon: PlusCircle },
  { key: 'dailyRoutine', path: '/routines', icon: Repeat },
  { key: 'activityTracking', path: '/activities', icon: Footprints, badgeKey: 'live' },
  { key: 'recommendations', path: '/recommendations', icon: Sparkles, badgeKey: 'ai' },
  { key: 'goals', path: '/goals', icon: Target },
  { key: 'badges', path: '/badges', icon: Award },
  { key: 'notifications', path: '/notifications', icon: Bell },
  { key: 'support', path: '/support', icon: LifeBuoy },
  { key: 'profile', path: '/profile', icon: User },
];

const Sidebar = ({ isMobileOpen, setIsMobileOpen }) => {
  const { t } = useTranslation();
  const { user, logout } = useAuth();
  const { showNotification } = useNotification();
  const navigate = useNavigate();
  const location = useLocation();
  const [unreadNotifications, setUnreadNotifications] = useState(0);

  useEffect(() => {
    let mounted = true;
    const loadUnread = async () => {
      try {
        const count = await notificationService.getUnreadCount('USER');
        if (mounted) setUnreadNotifications(count);
      } catch {
        // Non-blocking badge count fetch
      }
    };
    loadUnread();
    const timer = setInterval(loadUnread, 45000);
    window.addEventListener('carbon:notifications-updated', loadUnread);
    window.addEventListener('carbon:activity-updated', loadUnread);
    window.addEventListener('carbon:goal-updated', loadUnread);
    return () => {
      mounted = false;
      clearInterval(timer);
      window.removeEventListener('carbon:notifications-updated', loadUnread);
      window.removeEventListener('carbon:activity-updated', loadUnread);
      window.removeEventListener('carbon:goal-updated', loadUnread);
    };
  }, [location.pathname]);

  const handleLogout = () => {
    logout();
    showNotification(t('notifications.loggedOut'), 'info');
    navigate('/login');
  };

  return (
    <>
      {/* Mobile Backdrop */}
      {isMobileOpen && (
        <div
          className="fixed inset-0 bg-slate-900/60 backdrop-blur-sm z-40 lg:hidden animate-fade-in"
          onClick={() => setIsMobileOpen(false)}
        />
      )}

      {/* Sidebar Container */}
      <aside
        className={`fixed top-0 bottom-0 left-0 z-50 w-72 bg-gradient-to-b from-forest-950 via-emerald-950 to-forest-900 text-slate-100 flex flex-col border-r border-emerald-900/60 shadow-xl transition-transform duration-300 ease-in-out lg:translate-x-0 ${
          isMobileOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        {/* Brand Header */}
        <div className="flex items-center justify-between px-6 py-5 border-b border-emerald-800/40">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-gradient-to-tr from-emerald-500 to-teal-400 flex items-center justify-center shadow-glow text-white">
              <Leaf className="w-6 h-6 transform -rotate-12" />
            </div>
            <div>
              <span className="font-bold text-lg tracking-tight text-white flex items-center gap-1.5">
                {t('app.name')}
              </span>
              <span className="block text-[10px] font-medium tracking-wider uppercase text-emerald-400">
                {t('app.tagline')}
              </span>
            </div>
          </div>

          {/* Close button on mobile */}
          <button
            onClick={() => setIsMobileOpen(false)}
            aria-label={t('nav.closeSidebar')}
            className="lg:hidden p-1.5 rounded-lg text-emerald-300 hover:text-white hover:bg-emerald-800/40 transition-colors"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Navigation Links */}
        <div className="flex-1 px-4 py-6 overflow-y-auto space-y-1.5">
          <div className="px-3 pb-2 text-[11px] font-semibold tracking-wider uppercase text-emerald-400/80">
            {t('nav.administration')}
          </div>

          {navigationItems.map((item) => {
            const Icon = item.icon;
            const itemName = t(`nav.${item.key}`);
            const badgeLabel = item.badgeKey ? t(`nav.${item.badgeKey}`) : null;
            return (
              <NavLink
                key={item.path}
                to={item.path}
                onClick={() => setIsMobileOpen(false)}
                className={({ isActive }) =>
                  `flex items-center justify-between px-3.5 py-3 rounded-xl text-sm font-medium transition-all duration-200 group ${
                    isActive
                      ? 'bg-emerald-600 text-white shadow-md shadow-emerald-900/50'
                      : 'text-slate-300 hover:text-white hover:bg-emerald-800/40'
                  }`
                }
              >
                {({ isActive }) => (
                  <>
                    <div className="flex items-center gap-3">
                      <Icon
                        className={`w-5 h-5 transition-transform duration-200 group-hover:scale-110 ${
                          isActive ? 'text-white' : 'text-emerald-400'
                        }`}
                      />
                      <span>{itemName}</span>
                    </div>

                    <div className="flex items-center gap-1.5">
                      {item.key === 'notifications' && unreadNotifications > 0 && (
                        <span className="text-[10px] font-bold px-2 py-0.5 rounded-full bg-emerald-500 text-white shadow-sm">
                          {unreadNotifications > 99 ? '99+' : unreadNotifications}
                        </span>
                      )}
                      {badgeLabel && (
                        <span className="text-[10px] uppercase font-bold tracking-wider px-2 py-0.5 rounded-full bg-emerald-500/20 text-emerald-300 border border-emerald-500/30">
                          {badgeLabel}
                        </span>
                      )}
                      {isActive && <ChevronRight className="w-4 h-4 text-emerald-200" />}
                    </div>
                  </>
                )}
              </NavLink>
            );
          })}
        </div>

        {/* User Profile Snippet & Logout */}
        <div className="p-4 border-t border-emerald-800/40 bg-forest-950/80">
          <div className="flex items-center justify-between p-2 rounded-xl bg-emerald-900/30 border border-emerald-800/40">
            <div
              onClick={() => {
                navigate('/profile');
                setIsMobileOpen(false);
              }}
              className="flex items-center gap-3 cursor-pointer overflow-hidden flex-1 group"
            >
              <div className="w-9 h-9 rounded-full ring-2 ring-emerald-500/50 bg-emerald-700 flex items-center justify-center font-bold text-white text-sm flex-shrink-0">
                {user?.name ? user.name.charAt(0).toUpperCase() : 'U'}
              </div>
              <div className="truncate">
                <p className="text-xs font-semibold text-white truncate group-hover:text-emerald-300 transition-colors">
                  {user?.name || t('common.ecoUser')}
                </p>
                <p className="text-[11px] text-emerald-300/70 truncate">
                  {user?.email || 'user@ecotrack.org'}
                </p>
              </div>
            </div>

            <button
              onClick={handleLogout}
              title={t('nav.signOut')}
              className="p-2 text-emerald-300 hover:text-rose-400 hover:bg-emerald-800/50 rounded-lg transition-colors ml-2"
            >
              <LogOut className="w-4 h-4" />
            </button>
          </div>
        </div>
      </aside>
    </>
  );
};

export default Sidebar;
