import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { Activity, Bell, Building2, FileCheck2, Headphones, LayoutDashboard, Leaf, LifeBuoy, LogOut, Menu, Scale, Settings, ShieldCheck, Users, X } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import notificationService from '../../services/notificationService';
import { adminService } from '../../services/adminService';
import LanguageSelector from '../common/LanguageSelector';
import AdminChatbotWidget from '../chatbot/AdminChatbotWidget';
import ErrorBoundary from '../common/ErrorBoundary';

const navDef = [
  { key: 'overview', path: '/admin/dashboard', icon: LayoutDashboard },
  { key: 'userManagement', path: '/admin/users', icon: Users },
  { key: 'organizationVerification', path: '/admin/organization-verification', icon: FileCheck2 },
  { key: 'organizationManagement', path: '/admin/organizations', icon: Building2 },
  { key: 'activityMonitoring', path: '/admin/activities', icon: Activity },
  { key: 'emissionFactors', path: '/admin/emission-factors', icon: Scale },
  { key: 'notifications', path: '/admin/notifications', icon: Bell },
  { key: 'supportCenter', path: '/admin/support', icon: Headphones },
  { key: 'profileSettings', path: '/admin/profile', icon: Settings },
];

const AdminLayout = () => {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);
  const [showNotifs, setShowNotifs] = useState(false);
  const [notifications, setNotifications] = useState([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [adminProfile, setAdminProfile] = useState(null);
  const [adminProfileLoading, setAdminProfileLoading] = useState(true);
  const [adminProfileError, setAdminProfileError] = useState('');
  const [avatarUrl, setAvatarUrl] = useState(null);
  const avatarUrlRef = useRef(null);
  const mountedRef = useRef(true);
  const { user, logout, updateUser } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  const replaceAvatarBlobUrl = useCallback((nextUrl) => {
    if (avatarUrlRef.current && avatarUrlRef.current !== nextUrl) {
      URL.revokeObjectURL(avatarUrlRef.current);
    }
    avatarUrlRef.current = nextUrl;
    setAvatarUrl(nextUrl);
  }, []);

  const syncAvatarForProfile = useCallback(
    async (hasProfilePhoto) => {
      if (!hasProfilePhoto) {
        replaceAvatarBlobUrl(null);
        return;
      }
      try {
        const blob = await adminService.fetchAdminProfilePhotoBlob();
        if (!mountedRef.current) return;
        const nextUrl = URL.createObjectURL(blob);
        replaceAvatarBlobUrl(nextUrl);
      } catch {
        if (mountedRef.current) {
          replaceAvatarBlobUrl(null);
        }
      }
    },
    [replaceAvatarBlobUrl]
  );

  const applyUpdatedAdminProfile = useCallback(
    async (updatedProfile, { reloadPhoto = false } = {}) => {
      if (!updatedProfile || !mountedRef.current) return updatedProfile;
      setAdminProfile(updatedProfile);
      setAdminProfileError('');
      updateUser({
        name: updatedProfile.name,
        preferredLanguage: updatedProfile.preferredLanguage,
      });
      if (reloadPhoto || !updatedProfile.hasProfilePhoto) {
        await syncAvatarForProfile(Boolean(updatedProfile.hasProfilePhoto));
      }
      return updatedProfile;
    },
    [syncAvatarForProfile, updateUser]
  );

  const refreshAdminProfile = useCallback(async () => {
    setAdminProfileLoading(true);
    setAdminProfileError('');
    try {
      const data = await adminService.getAdminProfile();
      if (!mountedRef.current) return data;
      setAdminProfile(data);
      updateUser({
        name: data.name,
        preferredLanguage: data.preferredLanguage,
      });
      await syncAvatarForProfile(Boolean(data.hasProfilePhoto));
      return data;
    } catch (err) {
      if (mountedRef.current) {
        setAdminProfileError(err.response?.data?.message || t('common.error'));
      }
      throw err;
    } finally {
      if (mountedRef.current) {
        setAdminProfileLoading(false);
      }
    }
  }, [syncAvatarForProfile, t, updateUser]);

  useEffect(() => {
    mountedRef.current = true;
    refreshAdminProfile().catch(() => {
      // Error state is handled cleanly inside refreshAdminProfile
    });
    return () => {
      mountedRef.current = false;
      if (avatarUrlRef.current) {
        URL.revokeObjectURL(avatarUrlRef.current);
        avatarUrlRef.current = null;
      }
    };
    // Run once when AdminLayout mounts; manual refreshes invoke refreshAdminProfile directly
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const outletContext = useMemo(
    () => ({
      adminProfile,
      adminProfileLoading,
      adminProfileError,
      avatarUrl,
      refreshAdminProfile,
      applyUpdatedAdminProfile,
    }),
    [
      adminProfile,
      adminProfileLoading,
      adminProfileError,
      avatarUrl,
      refreshAdminProfile,
      applyUpdatedAdminProfile,
    ]
  );

  useEffect(() => {
    let mounted = true;
    const fetchNotifs = async () => {
      try {
        const res = await notificationService.getNotifications({ roleScope: 'ADMIN', page: 0, size: 10 });
        if (mounted) {
          setNotifications(res.items || []);
          setUnreadCount(Number(res.unreadCount ?? 0));
        }
      } catch {
        // ignore polling error
      }
    };
    fetchNotifs();
    const timer = setInterval(fetchNotifs, 45000);
    window.addEventListener('carbon:notifications-updated', fetchNotifs);
    return () => {
      mounted = false;
      clearInterval(timer);
      window.removeEventListener('carbon:notifications-updated', fetchNotifs);
    };
  }, [location.pathname]);

  const handleMarkAllRead = async () => {
    try {
      await notificationService.markAllAsRead('ADMIN');
      setNotifications((prev) => prev.map((n) => ({ ...n, isRead: true })));
      setUnreadCount(0);
    } catch {
      // ignore
    }
  };

  const handleNotifClick = async (notif) => {
    if (!notif.isRead) {
      try {
        await notificationService.markAsRead('ADMIN', notif.id);
        setNotifications((prev) => prev.map((n) => (n.id === notif.id ? { ...n, isRead: true } : n)));
        setUnreadCount((c) => Math.max(0, c - 1));
      } catch {
        // ignore
      }
    }
    setShowNotifs(false);
    navigate(notif.actionUrl?.startsWith('/admin/') ? notif.actionUrl : '/admin/notifications');
  };

  const signOut = () => {
    logout();
    navigate('/login');
  };

  return (
    <div className="min-h-screen bg-slate-50">
      {open && <div className="fixed inset-0 z-40 bg-slate-950/50 lg:hidden" onClick={() => setOpen(false)} />}
      <aside className={`fixed inset-y-0 left-0 z-50 flex w-72 flex-col bg-gradient-to-b from-forest-950 via-emerald-950 to-forest-900 text-white shadow-xl transition-transform lg:translate-x-0 ${open ? 'translate-x-0' : '-translate-x-full'}`}>
        <div className="flex items-center justify-between border-b border-emerald-800/50 px-6 py-5">
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-gradient-to-tr from-emerald-500 to-teal-400"><Leaf className="h-6 w-6 -rotate-12" /></div>
            <div>
              <p className="font-bold tracking-tight">{t('app.name')}</p>
              <p className="text-[10px] uppercase tracking-wider text-emerald-300">{t('header.adminConsole')}</p>
            </div>
          </div>
          <button className="rounded-lg p-1.5 text-emerald-200 lg:hidden" onClick={() => setOpen(false)} aria-label={t('admin.layout.closeNav')}><X className="h-5 w-5" /></button>
        </div>
        <div className="flex-1 space-y-1 px-4 py-6">
          <p className="px-3 pb-2 text-[11px] font-semibold uppercase tracking-wider text-emerald-400/80">{t('nav.administration')}</p>
          {navDef.map(({ key, path, icon: Icon }) => (
            <NavLink key={path} to={path} onClick={() => setOpen(false)} className={({ isActive }) => `flex items-center justify-between gap-3 rounded-xl px-3.5 py-3 text-sm font-medium transition-colors ${isActive ? 'bg-emerald-600 text-white shadow-md' : 'text-slate-300 hover:bg-emerald-800/40 hover:text-white'}`}>
              <span className="flex items-center gap-3">
                <Icon className="h-5 w-5 text-emerald-300" />
                {t(`nav.${key}`)}
              </span>
              {key === 'notifications' && unreadCount > 0 && (
                <span className="rounded-full bg-emerald-500 px-2 py-0.5 text-[10px] font-bold text-white shadow-sm">
                  {unreadCount > 99 ? '99+' : unreadCount}
                </span>
              )}
            </NavLink>
          ))}
        </div>
        <div className="border-t border-emerald-800/50 p-4">
          <button
            type="button"
            onClick={() => {
              setOpen(false);
              navigate('/admin/profile');
            }}
            className={`mb-3 flex w-full items-center gap-3 rounded-xl p-3 text-left transition-colors ${
              location.pathname.startsWith('/admin/profile')
                ? 'bg-emerald-600/80 ring-1 ring-emerald-400/60'
                : 'bg-emerald-900/40 hover:bg-emerald-800/60'
            }`}
            title={t('nav.profileSettings', { defaultValue: 'Profile & Settings' })}
          >
            {avatarUrl ? (
              <img
                src={avatarUrl}
                alt={user?.name || t('admin.profile.accountTypeAdmin')}
                className="h-9 w-9 flex-shrink-0 rounded-lg object-cover ring-1 ring-emerald-400/50"
              />
            ) : (
              <div className="flex h-9 w-9 flex-shrink-0 items-center justify-center rounded-lg bg-emerald-800/80 text-emerald-200">
                <ShieldCheck className="h-5 w-5 text-emerald-300" />
              </div>
            )}
            <div className="min-w-0 flex-1">
              <p className="truncate text-xs font-bold text-white">{user?.name || t('admin.profile.accountTypeAdmin')}</p>
              <p className="truncate text-[11px] text-emerald-200/75">{user?.email}</p>
            </div>
          </button>
          <button onClick={signOut} className="flex w-full items-center gap-2 rounded-xl px-3 py-2.5 text-sm font-semibold text-emerald-200 hover:bg-emerald-800/50 hover:text-white"><LogOut className="h-4 w-4" />{t('nav.signOut')}</button>
        </div>
      </aside>
      <div className="lg:pl-72">
        <header className="sticky top-0 z-30 border-b border-slate-200/80 bg-white/90 px-4 py-3.5 backdrop-blur-md sm:px-6 lg:px-8 flex items-center justify-between">
          <div className="flex items-center gap-3">
            <button onClick={() => setOpen(true)} className="rounded-xl p-2 text-slate-600 hover:bg-emerald-50 hover:text-emerald-700 lg:hidden" aria-label={t('admin.layout.openNav')}><Menu className="h-5 w-5" /></button>
            <div className="hidden lg:block">
              <p className="text-xl font-bold tracking-tight text-slate-900">{t('admin.portalTitle')}</p>
              <p className="text-xs text-slate-500">{t('admin.portalSubtitle')}</p>
            </div>
          </div>
          <div className="flex items-center gap-3">
            <LanguageSelector />
            <div className="relative">
              <button
                onClick={() => setShowNotifs((v) => !v)}
                className="relative rounded-xl p-2 text-slate-500 transition-colors hover:bg-emerald-50 hover:text-emerald-700"
                aria-label={t('header.notifications')}
              >
                <Bell className="h-5 w-5" />
                {unreadCount > 0 && (
                  <span className="absolute right-1 top-1 flex min-w-[18px] items-center justify-center rounded-full bg-emerald-600 px-1 text-[10px] font-bold text-white ring-2 ring-white">
                    {unreadCount}
                  </span>
                )}
              </button>
              {showNotifs && (
                <div className="absolute right-0 z-50 mt-2 w-80 rounded-2xl border border-slate-200 bg-white py-3 shadow-xl animate-fade-in">
                  <div className="flex items-center justify-between border-b border-slate-100 px-4 pb-2">
                    <span className="text-xs font-bold uppercase tracking-wider text-slate-900">
                      {t('header.notifications')}
                    </span>
                    {unreadCount > 0 && (
                      <button
                        onClick={handleMarkAllRead}
                        className="text-[11px] font-semibold text-emerald-700 hover:text-emerald-900"
                      >
                        {t('header.markAllRead')}
                      </button>
                    )}
                  </div>
                  <div className="max-h-72 divide-y divide-slate-100 overflow-y-auto">
                    {notifications.length === 0 ? (
                      <div className="py-6 text-center text-xs text-slate-400">
                        {t('header.noNotifications')}
                      </div>
                    ) : (
                      notifications.slice(0, 6).map((n) => (
                        <div
                          key={n.id}
                          onClick={() => handleNotifClick(n)}
                          className={`flex cursor-pointer items-start gap-2.5 p-3 text-xs transition-colors hover:bg-slate-50 ${
                            !n.isRead ? 'bg-emerald-50/50' : ''
                          }`}
                        >
                          <LifeBuoy className="mt-0.5 h-4 w-4 flex-shrink-0 text-emerald-600" />
                          <div className="min-w-0 flex-1">
                            <p className="truncate font-semibold text-slate-900">{n.title || t('header.notifications')}</p>
                            <p className="mt-0.5 line-clamp-2 text-[11px] leading-relaxed text-slate-600">{n.message}</p>
                          </div>
                        </div>
                      ))
                    )}
                  </div>
                  <div className="border-t border-slate-100 px-4 pt-2 text-center">
                    <button
                      type="button"
                      onClick={() => {
                        setShowNotifs(false);
                        navigate('/admin/notifications');
                      }}
                      className="text-xs font-semibold text-emerald-700 hover:text-emerald-900"
                    >
                      {t('notificationsModule.viewAll')}
                    </button>
                  </div>
                </div>
              )}
            </div>
          </div>
        </header>
        <main
          className={`w-full ${
            location.pathname.startsWith('/admin/notifications')
              ? 'max-w-none p-4 sm:p-6'
              : 'mx-auto max-w-7xl p-4 sm:p-6 lg:p-8'
          }`}
        >
          <ErrorBoundary>
            <Outlet context={outletContext} />
          </ErrorBoundary>
        </main>
      </div>
      <AdminChatbotWidget />
    </div>
  );
};

export default AdminLayout;
