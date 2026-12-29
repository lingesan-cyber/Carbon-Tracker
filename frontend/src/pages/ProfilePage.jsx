import React, { useState, useEffect, useRef } from 'react';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  UserCheck,
  Leaf,
  Bell,
  Globe,
  Shield,
  RefreshCw,
  AlertCircle,
  BarChart3,
  Users,
  Target,
  Mail,
} from 'lucide-react';
import Button from '../components/common/Button';
import ProfileDetails from '../components/profile/ProfileDetails';
import EditProfileForm from '../components/profile/EditProfileForm';
import SecurityForm from '../components/profile/SecurityForm';
import { userService } from '../services/userService';
import { useAuth } from '../context/AuthContext';
import { useNotification } from '../context/NotificationContext';

const TABS = [
  { key: 'personal', labelKey: 'profile.tabs.personal', defaultLabel: 'Personal Information', icon: UserCheck },
  { key: 'sustainability', labelKey: 'profile.tabs.sustainability', defaultLabel: 'Sustainability Profile', icon: Leaf },
  { key: 'notifications', labelKey: 'profile.tabs.notifications', defaultLabel: 'Notifications', icon: Bell },
  { key: 'security', labelKey: 'profile.tabs.security', defaultLabel: 'Account & Security', icon: Shield },
];

const ProfilePage = () => {
  const { t } = useTranslation();
  const { user, logout, updateUser } = useAuth();
  const { showNotification } = useNotification();
  const navigate = useNavigate();
  const nameInputRef = useRef(null);

  const [profileData, setProfileData] = useState(user);
  const [activeTab, setActiveTab] = useState('personal');
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [savingEmailPref, setSavingEmailPref] = useState(false);

  const fetchProfile = async () => {
    try {
      setLoadError('');
      const data = await userService.getProfile();
      setProfileData(data);
      updateUser(data);
    } catch (err) {
      console.error('Failed to load profile:', err);
      setLoadError(err.response?.data?.message || t('profile.loadError', { defaultValue: 'Unable to refresh your latest profile details.' }));
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    fetchProfile();
  }, []);

  const handleEditProfileClick = () => {
    setActiveTab('personal');
    setTimeout(() => {
      nameInputRef.current?.focus();
      nameInputRef.current?.scrollIntoView({ behavior: 'smooth', block: 'center' });
    }, 60);
  };

  const handleToggleEmailGoalNotifications = async () => {
    if (savingEmailPref) return;
    const current = (profileData || user)?.emailGoalNotifications !== false;
    const next = !current;
    try {
      setSavingEmailPref(true);
      const updated = await userService.updatePreferences({ emailGoalNotifications: next });
      setProfileData(updated);
      updateUser(updated);
      showNotification(
        t('profile.emailNotificationsSaved', { defaultValue: 'Goal completion email preference updated.' }),
        'success'
      );
    } catch (err) {
      showNotification(err.response?.data?.message || t('common.error'), 'error');
    } finally {
      setSavingEmailPref(false);
    }
  };

  const handleLogout = () => {
    if (window.confirm(t('common.confirmLogout', { defaultValue: 'Are you sure you want to log out of Carbon Tracker?' }))) {
      logout();
      showNotification(t('notifications.loggedOut', { defaultValue: 'Logged out successfully' }), 'info');
      navigate('/login');
    }
  };

  const activeProfile = profileData || user;
  const emailNotificationsEnabled = activeProfile?.emailGoalNotifications !== false;
  const hasTargetReduction =
    activeProfile?.targetCarbonReductionPercentage !== null &&
    activeProfile?.targetCarbonReductionPercentage !== undefined &&
    activeProfile?.targetCarbonReductionPercentage !== '';
  const targetReductionPct = hasTargetReduction
    ? Math.max(0, Math.min(100, Number(activeProfile.targetCarbonReductionPercentage) || 0))
    : 0;

  if (isLoading && !activeProfile) {
    return (
      <div className="flex items-center justify-center min-h-[60vh]">
        <div className="flex flex-col items-center gap-3">
          <RefreshCw className="w-8 h-8 text-emerald-600 animate-spin" />
          <p className="text-sm font-semibold text-slate-600">{t('common.loading')}</p>
        </div>
      </div>
    );
  }

  return (
    <div className="w-full space-y-6 animate-fade-in pb-12 min-w-0">
      {/* Error Banner (non-blocking if cached user exists) */}
      {loadError && (
        <div className="p-3.5 rounded-2xl bg-rose-50 border border-rose-200 text-rose-800 text-xs font-medium flex items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <AlertCircle className="w-4 h-4 text-rose-600 flex-shrink-0" />
            <span>{loadError}</span>
          </div>
          <Button variant="outline" size="sm" onClick={fetchProfile} icon={RefreshCw}>
            {t('common.refresh')}
          </Button>
        </div>
      )}

      {/* TOP: Compact Premium Profile Overview Header */}
      <ProfileDetails
        user={activeProfile}
        onEditProfile={handleEditProfileClick}
        onLogout={handleLogout}
      />

      {/* SECTION NAVIGATION */}
      <nav
        aria-label={t('profile.tabsAriaLabel', { defaultValue: 'Profile settings sections' })}
        className="bg-white rounded-2xl border border-slate-200/90 shadow-sm p-1.5 overflow-x-auto"
      >
        <div className="flex items-center gap-1 min-w-max">
          {TABS.map((tab) => {
            const Icon = tab.icon;
            const isActive = activeTab === tab.key;
            return (
              <button
                key={tab.key}
                type="button"
                onClick={() => setActiveTab(tab.key)}
                className={`inline-flex items-center gap-2 px-4 py-2.5 rounded-xl text-xs sm:text-sm font-semibold transition-all duration-150 whitespace-nowrap cursor-pointer ${
                  isActive
                    ? 'bg-emerald-700 text-white shadow-sm'
                    : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
                }`}
              >
                <Icon className="w-4 h-4 flex-shrink-0" />
                <span>{t(tab.labelKey, { defaultValue: tab.defaultLabel })}</span>
              </button>
            );
          })}
        </div>
      </nav>

      {/* ACTIVE SECTION CONTENT (Full Width) */}
      <section className="min-w-0">
        {activeTab === 'personal' && (
          <EditProfileForm
            key="personal"
            user={activeProfile}
            mode="personal"
            onUpdated={setProfileData}
            autoFocusFieldRef={nameInputRef}
          />
        )}

        {activeTab === 'sustainability' && (
          <EditProfileForm
            key="sustainability"
            user={activeProfile}
            mode="sustainability"
            onUpdated={setProfileData}
          />
        )}

        {activeTab === 'notifications' && (
          <div className="bg-white rounded-2xl border border-slate-200/90 shadow-sm overflow-hidden">
            <div className="px-6 py-4 border-b border-slate-100 flex items-center gap-3">
              <div className="p-2 rounded-xl bg-emerald-50 text-emerald-700 border border-emerald-100 flex-shrink-0">
                <Bell className="w-5 h-5" />
              </div>
              <div>
                <h2 className="text-base font-bold text-slate-900 tracking-tight">
                  {t('profile.notificationsTitle', { defaultValue: 'Notification Preferences' })}
                </h2>
                <p className="text-xs text-slate-500 mt-0.5">
                  {t('profile.notificationsSubtitle', { defaultValue: 'Control which email notifications Carbon Tracker sends to your registered address.' })}
                </p>
              </div>
            </div>

            <div className="p-6 space-y-4">
              {/* Goal Completion Emails Toggle (Connected to PATCH /api/users/preferences) */}
              <div className="p-5 rounded-xl bg-slate-50/70 border border-slate-200/80 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
                <div className="flex items-start gap-3.5 min-w-0">
                  <div className="p-2 rounded-xl bg-white text-emerald-600 border border-slate-200 flex-shrink-0">
                    <Mail className="w-4 h-4" />
                  </div>
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <p className="text-sm font-bold text-slate-900">
                        {t('profile.emailNotificationsTitle', { defaultValue: 'Goal Completion Emails' })}
                      </p>
                      <span
                        className={`text-[10px] font-bold uppercase tracking-wider px-2 py-0.5 rounded-full border ${
                          emailNotificationsEnabled
                            ? 'bg-emerald-100 text-emerald-800 border-emerald-200'
                            : 'bg-slate-100 text-slate-600 border-slate-200'
                        }`}
                      >
                        {emailNotificationsEnabled ? t('profile.enabled', { defaultValue: 'Enabled' }) : t('profile.off', { defaultValue: 'Off' })}
                      </span>
                    </div>
                    <p className="text-xs text-slate-600 mt-1 leading-relaxed">
                      {t('profile.emailNotificationsDesc', {
                        defaultValue: 'Receive congratulatory email notifications when you complete a goal.',
                      })}
                    </p>
                  </div>
                </div>

                <div className="flex items-center gap-2.5 self-end sm:self-center flex-shrink-0">
                  {savingEmailPref && (
                    <RefreshCw className="w-4 h-4 text-emerald-600 animate-spin" />
                  )}
                  <button
                    type="button"
                    role="switch"
                    disabled={savingEmailPref}
                    aria-checked={emailNotificationsEnabled}
                    aria-label={t('profile.emailNotificationsTitle', { defaultValue: 'Goal Completion Emails' })}
                    onClick={handleToggleEmailGoalNotifications}
                    className={`relative inline-flex h-6 w-11 flex-shrink-0 cursor-pointer rounded-full border-2 border-transparent transition-colors duration-200 disabled:opacity-60 ${
                      emailNotificationsEnabled ? 'bg-emerald-600' : 'bg-slate-300'
                    }`}
                  >
                    <span
                      className={`pointer-events-none inline-block h-5 w-5 transform rounded-full bg-white shadow transition duration-200 ${
                        emailNotificationsEnabled ? 'translate-x-5' : 'translate-x-0'
                      }`}
                    />
                  </button>
                </div>
              </div>

              <div className="p-4 rounded-xl bg-emerald-50/50 border border-emerald-100 text-xs text-slate-600 leading-relaxed">
                {t('profile.emailDeliveryNote', {
                  email: activeProfile?.email || t('profile.registeredEmailFallback', { defaultValue: 'your registered email' }),
                  defaultValue: `Emails are delivered to ${activeProfile?.email || 'your registered email'}. Changes save automatically to your account.`,
                })}
              </div>
            </div>
          </div>
        )}

        {activeTab === 'security' && (
          <SecurityForm user={activeProfile} onLogout={handleLogout} />
        )}
      </section>

      {/* DEDICATED FULL-WIDTH SUSTAINABILITY BENCHMARK SECTION */}
      <section className="bg-white rounded-2xl border border-slate-200/90 shadow-sm overflow-hidden">
        <div className="px-6 py-4 border-b border-slate-100 flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <div className="p-2 rounded-xl bg-emerald-50 text-emerald-700 border border-emerald-100 flex-shrink-0">
              <BarChart3 className="w-5 h-5" />
            </div>
            <div>
              <h2 className="text-base font-bold text-slate-900 tracking-tight">
                {t('profile.benchmarkTitle')}
              </h2>
              <p className="text-xs text-slate-500 mt-0.5">
                {t('profile.benchmarkDesc', { defaultValue: 'Compare your saved reduction target with the reference national annual footprint.' })}
              </p>
            </div>
          </div>

          <span className="text-xs font-semibold px-2.5 py-1 rounded-full bg-slate-100 text-slate-600 border border-slate-200">
            {t('profile.referenceOnly')}
          </span>
        </div>

        <div className="p-6 space-y-6">
          {/* 3-Column Real Summary Metrics */}
          <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
            <div className="p-4 rounded-xl bg-slate-50/80 border border-slate-200/70">
              <div className="flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                <Globe className="w-3.5 h-3.5 text-slate-400" />
                <span>{t('profile.nationalAverage')}</span>
              </div>
              <p className="text-xl font-extrabold text-slate-900 mt-1.5 tracking-tight">
                {t('profile.perYear')}
              </p>
              <p className="text-[11px] text-slate-500 mt-1">{t('profile.referenceOnly')}</p>
            </div>

            <div className="p-4 rounded-xl bg-emerald-50/70 border border-emerald-200/80">
              <div className="flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-emerald-800">
                <Target className="w-3.5 h-3.5 text-emerald-600" />
                <span>{t('profile.yourBaseline')}</span>
              </div>
              <p className="text-xl font-extrabold text-emerald-900 mt-1.5 tracking-tight">
                {hasTargetReduction ? `${targetReductionPct}%` : t('profile.notSet', { defaultValue: 'Not set' })}
              </p>
              <p className="text-[11px] text-emerald-700 mt-1">
                {hasTargetReduction
                  ? t('profile.configuredTarget', { defaultValue: 'Configured target carbon reduction' })
                  : t('profile.setTargetHint', { defaultValue: 'Set a target in Sustainability Profile' })}
              </p>
            </div>

            <div className="p-4 rounded-xl bg-slate-50/80 border border-slate-200/70">
              <div className="flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                <Users className="w-3.5 h-3.5 text-emerald-600" />
                <span>{t('profile.form.householdSize')}</span>
              </div>
              <p className="text-xl font-extrabold text-slate-900 mt-1.5 tracking-tight">
                {activeProfile?.householdSize ?? 1}{' '}
                <span className="text-xs font-medium text-slate-500">
                  {(activeProfile?.householdSize ?? 1) === 1
                    ? t('profile.memberSingular', { defaultValue: 'member' })
                    : t('profile.memberPlural', { defaultValue: 'members' })}
                </span>
              </p>
              <p className="text-[11px] text-slate-500 mt-1">{t('profile.householdContext', { defaultValue: 'Saved household context' })}</p>
            </div>
          </div>

          {/* Visual Comparison Bars */}
          <div className="space-y-4 pt-1">
            <div>
              <div className="flex items-center justify-between text-xs font-semibold mb-1.5">
                <span className="text-slate-700">{t('profile.nationalAverage')}</span>
                <span className="text-slate-600">
                  {t('profile.perYear')} · 100%
                </span>
              </div>
              <div className="w-full h-3 rounded-full bg-slate-100 overflow-hidden">
                <div className="h-full rounded-full bg-slate-400" style={{ width: '100%' }} />
              </div>
            </div>

            <div>
              <div className="flex items-center justify-between text-xs font-semibold mb-1.5">
                <span className="text-emerald-900">{t('profile.yourBaseline')}</span>
                <span className="text-emerald-700 font-bold">
                  {hasTargetReduction ? `${targetReductionPct}%` : '0%'}
                </span>
              </div>
              <div className="w-full h-3 rounded-full bg-emerald-50 border border-emerald-100 overflow-hidden">
                <div
                  className="h-full rounded-full bg-gradient-to-r from-emerald-600 to-teal-500 transition-all duration-300"
                  style={{ width: `${targetReductionPct}%` }}
                />
              </div>
            </div>
          </div>
        </div>
      </section>
    </div>
  );
};

export default ProfilePage;
