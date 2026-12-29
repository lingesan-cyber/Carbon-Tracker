import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  AlertCircle,
  AlertTriangle,
  Bell,
  Building2,
  Eye,
  EyeOff,
  Globe,
  Lock,
  LogOut,
  Power,
  RefreshCw,
  Save,
  ShieldCheck,
} from 'lucide-react';
import Card from '../../components/common/Card';
import Button from '../../components/common/Button';
import LanguageSelector from '../../components/common/LanguageSelector';
import OrganizationAccountForm from '../../components/org/OrganizationAccountForm';
import organizationService from '../../services/organizationService';
import { useAuth } from '../../context/AuthContext';
import { useNotification } from '../../context/NotificationContext';

const OrgSettingsPage = () => {
  const { t, i18n } = useTranslation();
  const { logout, updateUser } = useAuth();
  const { showNotification } = useNotification();
  const navigate = useNavigate();

  const [profile, setProfile] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // Security / Change Password
  const [passwordForm, setPasswordForm] = useState({
    currentPassword: '',
    newPassword: '',
    confirmPassword: '',
  });
  const [visiblePasswords, setVisiblePasswords] = useState({});
  const [passwordError, setPasswordError] = useState('');
  const [savingPassword, setSavingPassword] = useState(false);

  // Notification Preferences
  const [notifications, setNotifications] = useState({
    notifyEmployeeActivity: true,
    notifyAnalyticsUpdates: true,
    notifyAccountAlerts: true,
  });
  const [savingNotifications, setSavingNotifications] = useState(false);

  // Account Deactivation modal
  const [deactivateOpen, setDeactivateOpen] = useState(false);
  const [deactivatePassword, setDeactivatePassword] = useState('');
  const [deactivateError, setDeactivateError] = useState('');
  const [deactivating, setDeactivating] = useState(false);

  const loadSettings = async () => {
    try {
      setLoading(true);
      setError('');
      const data = await organizationService.getProfile();
      setProfile(data);
      updateUser(data);
      setNotifications({
        notifyEmployeeActivity: data.notifyEmployeeActivity ?? true,
        notifyAnalyticsUpdates: data.notifyAnalyticsUpdates ?? true,
        notifyAccountAlerts: data.notifyAccountAlerts ?? true,
      });
    } catch (err) {
      setError(err.response?.data?.message || t('common.error'));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadSettings();
  }, []);

  const handlePasswordSubmit = async (e) => {
    e.preventDefault();
    setPasswordError('');

    if (!passwordForm.currentPassword) {
      setPasswordError(t('org.settings.security.currentRequired', { defaultValue: 'Current password is required.' }));
      return;
    }
    if (passwordForm.newPassword.length < 8) {
      setPasswordError(t('profile.passwordMinLength', { defaultValue: 'New password must be at least 8 characters long' }));
      return;
    }
    if (!/(?=.*[A-Za-z])(?=.*\d)/.test(passwordForm.newPassword)) {
      setPasswordError(t('org.settings.security.weakPassword', {
        defaultValue: 'New password must include at least one letter and one number.',
      }));
      return;
    }
    if (passwordForm.newPassword !== passwordForm.confirmPassword) {
      setPasswordError(t('profile.passwordsDoNotMatch', { defaultValue: 'New passwords do not match' }));
      return;
    }

    try {
      setSavingPassword(true);
      await organizationService.changePassword(passwordForm);
      setPasswordForm({ currentPassword: '', newPassword: '', confirmPassword: '' });
      showNotification(
        t('profile.passwordUpdatedSuccess', { defaultValue: 'Password updated successfully!' }),
        'success'
      );
    } catch (err) {
      const serverMsg = err.response?.data?.message || t('common.error');
      setPasswordError(serverMsg);
      showNotification(serverMsg, 'error');
    } finally {
      setSavingPassword(false);
    }
  };

  const handleSaveNotifications = async () => {
    try {
      setSavingNotifications(true);
      const updated = await organizationService.updateNotificationPreferences(notifications);
      setProfile(updated);
      updateUser(updated);
      showNotification(
        t('org.settings.notifications.savedSuccess', { defaultValue: 'Notification preferences saved.' }),
        'success'
      );
    } catch (err) {
      showNotification(err.response?.data?.message || t('common.error'), 'error');
    } finally {
      setSavingNotifications(false);
    }
  };

  const handleSignOut = () => {
    logout();
    navigate('/login?mode=organization');
  };

  const handleDeactivateConfirm = async (e) => {
    e.preventDefault();
    if (!deactivatePassword.trim()) {
      setDeactivateError(t('org.settings.security.currentRequired', { defaultValue: 'Current password is required.' }));
      return;
    }
    try {
      setDeactivating(true);
      setDeactivateError('');
      await organizationService.deactivateOrganization(deactivatePassword);
      showNotification(
        t('org.settings.account.deactivatedSuccess', { defaultValue: 'Organization account deactivated.' }),
        'success'
      );
      logout();
      navigate('/login?mode=organization');
    } catch (err) {
      const msg = err.response?.data?.message || t('common.error');
      setDeactivateError(msg);
    } finally {
      setDeactivating(false);
    }
  };

  const formatDate = (value) => {
    if (!value) return '—';
    try {
      return new Date(value).toLocaleDateString(i18n.language || 'en', {
        year: 'numeric',
        month: 'long',
        day: 'numeric',
      });
    } catch {
      return '—';
    }
  };

  if (loading) {
    return (
      <div className="space-y-6 animate-fade-in">
        {[...Array(3)].map((_, i) => (
          <div key={i} className="h-52 rounded-2xl bg-white border border-slate-200 animate-pulse" />
        ))}
      </div>
    );
  }

  if (error && !profile) {
    return (
      <div className="py-16 text-center space-y-4">
        <p className="font-semibold text-rose-700">{error}</p>
        <Button onClick={loadSettings} icon={RefreshCw}>
          {t('common.refresh')}
        </Button>
      </div>
    );
  }

  const notificationItems = [
    {
      key: 'notifyEmployeeActivity',
      title: t('org.settings.notifications.employeeActivity', { defaultValue: 'Employee activity notifications' }),
      desc: t('org.settings.notifications.employeeActivityDesc', {
        defaultValue: 'Receive updates when employees join, update activity logs, or change status.',
      }),
    },
    {
      key: 'notifyAnalyticsUpdates',
      title: t('org.settings.notifications.analyticsUpdates', { defaultValue: 'Organization analytics updates' }),
      desc: t('org.settings.notifications.analyticsUpdatesDesc', {
        defaultValue: 'Receive periodic sustainability summaries and emission milestone insights.',
      }),
    },
    {
      key: 'notifyAccountAlerts',
      title: t('org.settings.notifications.accountAlerts', { defaultValue: 'Important account notifications' }),
      desc: t('org.settings.notifications.accountAlertsDesc', {
        defaultValue: 'Receive security notices, password updates, and account status alerts.',
      }),
    },
  ];

  const renderPasswordInput = (label, fieldKey) => (
    <div>
      <label className="mb-1.5 block text-xs font-bold uppercase tracking-wider text-slate-700">{label}</label>
      <div className="relative">
        <input
          type={visiblePasswords[fieldKey] ? 'text' : 'password'}
          required
          value={passwordForm[fieldKey]}
          onChange={(e) => setPasswordForm((prev) => ({ ...prev, [fieldKey]: e.target.value }))}
          className="w-full rounded-xl border border-slate-300 bg-slate-50 px-3.5 py-2.5 pr-10 text-sm text-slate-800 focus:bg-white focus:outline-none focus:ring-2 focus:ring-emerald-500"
        />
        <button
          type="button"
          onClick={() => setVisiblePasswords((prev) => ({ ...prev, [fieldKey]: !prev[fieldKey] }))}
          className="absolute right-3 top-2.5 text-slate-500 hover:text-slate-700"
          aria-label={t('common.toggleLabel', { label })}
        >
          {visiblePasswords[fieldKey] ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
        </button>
      </div>
    </div>
  );

  return (
    <div className="space-y-6 pb-10 animate-fade-in">
      {/* Page Title */}
      <div className="rounded-2xl border border-emerald-900/80 bg-gradient-to-br from-forest-950 via-emerald-950 to-forest-900 p-6 sm:p-8 text-white shadow-card">
        <h1 className="text-2xl sm:text-3xl font-extrabold tracking-tight text-white">
          {t('org.settings.title', { defaultValue: 'Organization Settings' })}
        </h1>
        <p className="mt-1 text-sm text-emerald-100/80">
          {t('org.settings.subtitle', {
            defaultValue: 'Manage your organization account details, password security, notification preferences, and language.',
          })}
        </p>
      </div>

      {/* A. Account Settings */}
      <Card
        title={t('org.settings.sections.accountTitle', { defaultValue: 'Account Settings' })}
        subtitle={t('org.settings.sections.accountSubtitle', {
          defaultValue: 'Review your account metadata and update your organization details.',
        })}
        icon={Building2}
      >
        <div className="mb-6 grid grid-cols-1 sm:grid-cols-3 gap-4 rounded-xl border border-slate-200 bg-slate-50/70 p-4 text-sm">
          <div>
            <p className="text-xs font-bold uppercase tracking-wider text-slate-500">
              {t('org.profile.fields.organizationEmail', { defaultValue: 'Organization Email' })}
            </p>
            <p className="mt-1 font-semibold text-slate-900 break-all">{profile?.email}</p>
          </div>
          <div>
            <p className="text-xs font-bold uppercase tracking-wider text-slate-500">
              {t('org.profile.metrics.createdDate', { defaultValue: 'Created On' })}
            </p>
            <p className="mt-1 font-semibold text-slate-900">{formatDate(profile?.createdAt)}</p>
          </div>
          <div>
            <p className="text-xs font-bold uppercase tracking-wider text-slate-500">
              {t('org.profile.metrics.accountStatus', { defaultValue: 'Account Status' })}
            </p>
            <p className="mt-1 inline-flex items-center gap-1.5 font-semibold text-emerald-700">
              <ShieldCheck className="h-4 w-4" />
              {profile?.status === 'ACTIVE'
                ? t('org.profile.statusActive', { defaultValue: 'Active' })
                : t('org.profile.statusInactive', { defaultValue: 'Inactive' })}
            </p>
          </div>
        </div>

        <OrganizationAccountForm
          profile={profile}
          onUpdated={(updated) => setProfile(updated)}
        />
      </Card>

      {/* B. Security Settings */}
      <Card
        title={t('org.settings.sections.securityTitle', { defaultValue: 'Security Settings' })}
        subtitle={t('org.settings.sections.securitySubtitle', {
          defaultValue: 'Update your organization administrator password.',
        })}
        icon={Lock}
      >
        <form onSubmit={handlePasswordSubmit} className="space-y-4">
          {passwordError && (
            <div className="flex items-center gap-2 rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs text-rose-700">
              <AlertCircle className="h-4 w-4 flex-shrink-0" />
              <span>{passwordError}</span>
            </div>
          )}

          {renderPasswordInput(t('profile.form.currentPassword', { defaultValue: 'Current Password' }), 'currentPassword')}

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            {renderPasswordInput(t('profile.form.newPassword', { defaultValue: 'New Password' }), 'newPassword')}
            {renderPasswordInput(t('profile.form.confirmNewPassword', { defaultValue: 'Confirm New Password' }), 'confirmPassword')}
          </div>

          <div className="flex justify-end pt-2">
            <Button type="submit" variant="primary" icon={Save} isLoading={savingPassword}>
              {t('profile.form.updatePassword', { defaultValue: 'Update Password' })}
            </Button>
          </div>
        </form>
      </Card>

      {/* C. Notification Preferences */}
      <Card
        title={t('org.settings.sections.notificationsTitle', { defaultValue: 'Notification Preferences' })}
        subtitle={t('org.settings.sections.notificationsSubtitle', {
          defaultValue: 'Choose which organization updates are enabled for your portal.',
        })}
        icon={Bell}
      >
        <div className="space-y-4">
          {notificationItems.map((item) => {
            const checked = Boolean(notifications[item.key]);
            return (
              <div
                key={item.key}
                className="flex items-center justify-between gap-4 rounded-xl border border-slate-200 bg-slate-50/70 p-4"
              >
                <div>
                  <p className="text-sm font-bold text-slate-900">{item.title}</p>
                  <p className="text-xs text-slate-500 mt-0.5">{item.desc}</p>
                </div>
                <button
                  type="button"
                  role="switch"
                  aria-checked={checked}
                  aria-label={item.title}
                  onClick={() => setNotifications((prev) => ({ ...prev, [item.key]: !prev[item.key] }))}
                  className={`relative inline-flex h-6 w-11 flex-shrink-0 cursor-pointer rounded-full border-2 border-transparent transition-colors duration-200 focus:outline-none focus:ring-2 focus:ring-emerald-500 ${
                    checked ? 'bg-emerald-600' : 'bg-slate-300'
                  }`}
                >
                  <span
                    className={`pointer-events-none inline-block h-5 w-5 transform rounded-full bg-white shadow transition duration-200 ${
                      checked ? 'translate-x-5' : 'translate-x-0'
                    }`}
                  />
                </button>
              </div>
            );
          })}

          <div className="flex justify-end pt-2">
            <Button
              type="button"
              variant="primary"
              icon={Save}
              onClick={handleSaveNotifications}
              isLoading={savingNotifications}
            >
              {t('org.settings.notifications.saveButton', { defaultValue: 'Save Preferences' })}
            </Button>
          </div>
        </div>
      </Card>

      {/* D. Language Preferences */}
      <Card
        title={t('org.settings.sections.languageTitle', { defaultValue: 'Language Preferences' })}
        subtitle={t('org.settings.sections.languageSubtitle', {
          defaultValue: 'Select your preferred interface language across the entire Organization Portal.',
        })}
        icon={Globe}
      >
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 rounded-xl border border-slate-200 bg-slate-50/70 p-4">
          <div>
            <p className="text-sm font-bold text-slate-900">
              {t('org.settings.language.label', { defaultValue: 'Application Language' })}
            </p>
            <p className="text-xs text-slate-500 mt-0.5">
              {t('org.settings.language.hint', {
                defaultValue: 'Changes apply immediately across Dashboard, Employees, Analytics, Profile, and Settings.',
              })}
            </p>
          </div>
          <LanguageSelector />
        </div>
      </Card>

      {/* E. Account Management */}
      <Card
        title={t('org.settings.sections.managementTitle', { defaultValue: 'Account Management' })}
        subtitle={t('org.settings.sections.managementSubtitle', {
          defaultValue: 'Session controls and safe organization account status management.',
        })}
        icon={Power}
      >
        <div className="space-y-4">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 rounded-xl border border-slate-200 bg-slate-50/70 p-4">
            <div>
              <p className="text-sm font-bold text-slate-900">
                {t('org.settings.account.sessionTitle', { defaultValue: 'Active Organization Session' })}
              </p>
              <p className="text-xs text-slate-500 mt-0.5">
                {t('org.settings.account.sessionDesc', {
                  defaultValue: 'Sign out safely from this device and return to Organization Sign In.',
                })}
              </p>
            </div>
            <Button type="button" variant="outline" icon={LogOut} onClick={handleSignOut}>
              {t('nav.signOut', { defaultValue: 'Sign Out' })}
            </Button>
          </div>

          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 rounded-xl border border-rose-200 bg-rose-50/60 p-4">
            <div>
              <p className="text-sm font-bold text-rose-900 flex items-center gap-1.5">
                <AlertTriangle className="h-4 w-4 text-rose-600" />
                {t('org.settings.account.deactivateTitle', { defaultValue: 'Deactivate Organization Account' })}
              </p>
              <p className="text-xs text-rose-700 mt-0.5">
                {t('org.settings.account.deactivateDesc', {
                  defaultValue: 'Suspends organization portal sign-in without deleting your organization, employees, or historical emission records.',
                })}
              </p>
            </div>
            <Button
              type="button"
              variant="outline"
              onClick={() => {
                setDeactivatePassword('');
                setDeactivateError('');
                setDeactivateOpen(true);
              }}
            >
              {t('org.settings.account.deactivateButton', { defaultValue: 'Deactivate Account' })}
            </Button>
          </div>
        </div>
      </Card>

      {/* Deactivation Confirmation Dialog */}
      {deactivateOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4 backdrop-blur-sm">
          <form
            onSubmit={handleDeactivateConfirm}
            className="w-full max-w-md rounded-2xl bg-white p-6 shadow-2xl border border-slate-200 space-y-4"
          >
            <div className="flex items-start gap-3">
              <div className="flex h-10 w-10 flex-shrink-0 items-center justify-center rounded-xl bg-rose-100 text-rose-600">
                <AlertTriangle className="h-5 w-5" />
              </div>
              <div>
                <h3 className="text-lg font-bold text-slate-900">
                  {t('org.settings.account.confirmDeactivateTitle', { defaultValue: 'Deactivate Organization Account?' })}
                </h3>
                <p className="mt-1 text-xs text-slate-600">
                  {t('org.settings.account.confirmDeactivateDesc', {
                    defaultValue: 'Your organization account status will be set to INACTIVE and organization portal login will be disabled. Employee accounts and historical records will not be deleted.',
                  })}
                </p>
              </div>
            </div>

            {deactivateError && (
              <div className="flex items-center gap-2 rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs text-rose-700">
                <AlertCircle className="h-4 w-4 flex-shrink-0" />
                <span>{deactivateError}</span>
              </div>
            )}

            <div>
              <label className="mb-1.5 block text-xs font-bold uppercase tracking-wider text-slate-700">
                {t('org.settings.account.enterPassword', { defaultValue: 'Confirm Current Password' })}
              </label>
              <input
                type="password"
                required
                value={deactivatePassword}
                onChange={(e) => setDeactivatePassword(e.target.value)}
                className="w-full rounded-xl border border-slate-300 bg-slate-50 px-3.5 py-2.5 text-sm text-slate-800 focus:bg-white focus:outline-none focus:ring-2 focus:ring-rose-500"
              />
            </div>

            <div className="flex justify-end gap-3 pt-2">
              <Button
                type="button"
                variant="outline"
                onClick={() => setDeactivateOpen(false)}
                disabled={deactivating}
              >
                {t('common.cancel', { defaultValue: 'Cancel' })}
              </Button>
              <Button type="submit" variant="primary" isLoading={deactivating}>
                {t('org.settings.account.confirmDeactivateBtn', { defaultValue: 'Confirm Deactivation' })}
              </Button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};

export default OrgSettingsPage;
