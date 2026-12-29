import React, { useState, useEffect } from 'react';
import { NavLink, Outlet, useNavigate, useLocation } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  BarChart3,
  Bell,
  Building2,
  ChevronRight,
  ChevronUp,
  LayoutDashboard,
  Leaf,
  LogOut,
  Menu,
  Settings,
  Users,
  X,
} from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import notificationService from '../../services/notificationService';
import LanguageSelector from '../common/LanguageSelector';
import OrganizationLogo from '../org/OrganizationLogo';
import OrganizationChatbotWidget from '../chatbot/OrganizationChatbotWidget';
import ErrorBoundary from '../common/ErrorBoundary';

const orgNavItems = [
  { key: 'dashboard', path: '/org/dashboard', icon: LayoutDashboard, labelKey: 'org.nav.dashboard', fallback: 'Organization Dashboard' },
  { key: 'employees', path: '/org/employees', icon: Users, labelKey: 'org.nav.employees', fallback: 'Employee Management' },
  { key: 'analytics', path: '/org/analytics', icon: BarChart3, labelKey: 'org.nav.analytics', fallback: 'Organization Analytics' },
  { key: 'notifications', path: '/org/notifications', icon: Bell, labelKey: 'nav.notifications', fallback: 'Notifications' },
  { key: 'profile', path: '/org/profile', icon: Building2, labelKey: 'org.nav.profile', fallback: 'Organization Profile' },
  { key: 'settings', path: '/org/settings', icon: Settings, labelKey: 'org.nav.settings', fallback: 'Settings' },
];

const OrganizationLayout = () => {
  const { t } = useTranslation();
  const [mobileOpen, setMobileOpen] = useState(false);
  const [accountMenuOpen, setAccountMenuOpen] = useState(false);
  const [unreadCount, setUnreadCount] = useState(0);
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  useEffect(() => {
    let mounted = true;
    const loadUnread = async () => {
      try {
        const count = await notificationService.getUnreadCount('ORGANIZATION');
        if (mounted) setUnreadCount(count);
      } catch {
        // ignore polling error
      }
    };
    loadUnread();
    const timer = setInterval(loadUnread, 45000);
    window.addEventListener('carbon:notifications-updated', loadUnread);
    return () => {
      mounted = false;
      clearInterval(timer);
      window.removeEventListener('carbon:notifications-updated', loadUnread);
    };
  }, [location.pathname]);

  const handleNavigate = (path) => {
    setAccountMenuOpen(false);
    setMobileOpen(false);
    navigate(path);
  };

  const handleSignOut = () => {
    logout();
    navigate('/login?mode=organization');
  };

  return (
    <div className="min-h-screen bg-slate-50">
      {mobileOpen && (
        <div
          className="fixed inset-0 z-40 bg-slate-950/50 backdrop-blur-sm lg:hidden"
          onClick={() => setMobileOpen(false)}
        />
      )}

      {/* Organization Sidebar */}
      <aside
        className={`fixed inset-y-0 left-0 z-50 flex w-72 flex-col bg-gradient-to-b from-forest-950 via-emerald-950 to-forest-900 text-white shadow-xl border-r border-emerald-900/60 transition-transform duration-300 lg:translate-x-0 ${
          mobileOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        <div className="flex items-center justify-between border-b border-emerald-800/40 px-6 py-5">
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-gradient-to-tr from-emerald-500 to-teal-400 shadow-glow text-white">
              <Leaf className="h-6 w-6 -rotate-12" />
            </div>
            <div>
              <p className="font-bold tracking-tight text-white">{t('app.name')}</p>
              <p className="text-[10px] font-medium uppercase tracking-wider text-emerald-300">
                {t('org.portalBadge', { defaultValue: 'Organization Portal' })}
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => setMobileOpen(false)}
            className="rounded-lg p-1.5 text-emerald-200 hover:bg-emerald-800/40 lg:hidden"
            aria-label={t('org.nav.closeNav')}
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="flex-1 space-y-1.5 overflow-y-auto px-4 py-6">
          <p className="px-3 pb-2 text-[11px] font-semibold uppercase tracking-wider text-emerald-400/80">
            {t('org.nav.workspace', { defaultValue: 'Organization Workspace' })}
          </p>

          {orgNavItems.map(({ key, path, icon: Icon, labelKey, fallback }) => (
            <NavLink
              key={key}
              to={path}
              onClick={() => setMobileOpen(false)}
              className={({ isActive }) =>
                `flex items-center justify-between rounded-xl px-3.5 py-3 text-sm font-medium transition-all duration-200 group ${
                  isActive
                    ? 'bg-emerald-600 text-white shadow-md shadow-emerald-900/50'
                    : 'text-slate-300 hover:bg-emerald-800/40 hover:text-white'
                }`
              }
            >
              {({ isActive }) => (
                <>
                  <div className="flex items-center gap-3">
                    <Icon
                      className={`h-5 w-5 transition-transform duration-200 group-hover:scale-110 ${
                        isActive ? 'text-white' : 'text-emerald-400'
                      }`}
                    />
                    <span>{t(labelKey, { defaultValue: fallback })}</span>
                  </div>
                  <div className="flex items-center gap-1.5">
                    {key === 'notifications' && unreadCount > 0 && (
                      <span className="rounded-full bg-emerald-500 px-2 py-0.5 text-[10px] font-bold text-white shadow-sm">
                        {unreadCount > 99 ? '99+' : unreadCount}
                      </span>
                    )}
                    {isActive && <ChevronRight className="h-4 w-4 text-emerald-200" />}
                  </div>
                </>
              )}
            </NavLink>
          ))}
        </div>

        <div className="border-t border-emerald-800/40 bg-forest-950/80 p-4">
          {accountMenuOpen && (
            <div className="mb-2 space-y-1 rounded-xl border border-emerald-800/60 bg-emerald-950/95 p-1.5 shadow-lg">
              <button
                type="button"
                onClick={() => handleNavigate('/org/profile')}
                className="flex w-full items-center gap-2.5 rounded-lg px-3 py-2 text-left text-xs font-semibold text-emerald-100 hover:bg-emerald-800/60 hover:text-white transition-colors"
              >
                <Building2 className="h-4 w-4 text-emerald-400" />
                <span>{t('org.nav.profile', { defaultValue: 'Organization Profile' })}</span>
              </button>
              <button
                type="button"
                onClick={() => handleNavigate('/org/settings')}
                className="flex w-full items-center gap-2.5 rounded-lg px-3 py-2 text-left text-xs font-semibold text-emerald-100 hover:bg-emerald-800/60 hover:text-white transition-colors"
              >
                <Settings className="h-4 w-4 text-emerald-400" />
                <span>{t('org.nav.settings', { defaultValue: 'Settings' })}</span>
              </button>
            </div>
          )}

          <button
            type="button"
            onClick={() => setAccountMenuOpen((prev) => !prev)}
            className="mb-3 flex w-full items-center justify-between gap-2 rounded-xl border border-emerald-800/40 bg-emerald-900/30 p-3 text-left transition-colors hover:border-emerald-600/60 hover:bg-emerald-900/50 cursor-pointer"
            aria-expanded={accountMenuOpen}
            aria-label={t('org.nav.accountActions', { defaultValue: 'Organization account options' })}
          >
            <div className="flex min-w-0 items-center gap-3">
              <OrganizationLogo
                hasLogo={user?.hasLogo}
                logoUrl={user?.logoUrl}
                organizationName={user?.organizationName || user?.name}
                size="sm"
                dark
              />
              <div className="min-w-0">
                <p className="truncate text-xs font-bold text-white">
                  {user?.organizationName || user?.name || t('org.auth.organization')}
                </p>
                <p className="truncate text-[11px] text-emerald-200/70">{user?.email}</p>
              </div>
            </div>
            <ChevronUp
              className={`h-4 w-4 flex-shrink-0 text-emerald-300 transition-transform duration-200 ${
                accountMenuOpen ? '' : 'rotate-180'
              }`}
            />
          </button>

          <button
            type="button"
            onClick={handleSignOut}
            className="flex w-full items-center justify-center gap-2 rounded-xl px-3 py-2.5 text-sm font-semibold text-emerald-200 hover:bg-emerald-800/50 hover:text-white transition-colors"
          >
            <LogOut className="h-4 w-4" />
            <span>{t('nav.signOut')}</span>
          </button>
        </div>
      </aside>

      {/* Main Content */}
      <div className="lg:pl-72">
        <header className="sticky top-0 z-30 flex items-center justify-between border-b border-slate-200/80 bg-white/90 px-4 py-3.5 backdrop-blur-md sm:px-6 lg:px-8">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setMobileOpen(true)}
              className="rounded-xl p-2 text-slate-600 hover:bg-emerald-50 hover:text-emerald-700 lg:hidden"
              aria-label={t('org.nav.openNav')}
            >
              <Menu className="h-5 w-5" />
            </button>
            <div className="flex items-center gap-3">
              <OrganizationLogo
                hasLogo={user?.hasLogo}
                logoUrl={user?.logoUrl}
                organizationName={user?.organizationName || user?.name}
                size="sm"
              />
              <div>
                <p className="text-lg sm:text-xl font-bold tracking-tight text-slate-900">
                  {user?.organizationName || user?.name || t('org.portalBadge', { defaultValue: 'Organization Portal' })}
                </p>
                <p className="hidden sm:block text-xs text-slate-500">
                  {t('org.portalSubtitle', { defaultValue: 'Enterprise sustainability tracking and employee emissions insights' })}
                </p>
              </div>
            </div>
          </div>

          <div className="flex items-center gap-3">
            <LanguageSelector />
          </div>
        </header>

        <main
          className={`w-full ${
            location.pathname.startsWith('/org/notifications')
              ? 'max-w-none p-4 sm:p-6'
              : 'mx-auto max-w-7xl p-4 sm:p-6 lg:p-8'
          }`}
        >
          <ErrorBoundary>
            <Outlet />
          </ErrorBoundary>
        </main>
      </div>
      <OrganizationChatbotWidget />
    </div>
  );
};

export default OrganizationLayout;
