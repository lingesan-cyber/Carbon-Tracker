import React, { useCallback, useEffect, useRef, useState } from 'react';
import { useOutletContext } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  Activity,
  AlertCircle,
  BadgeCheck,
  Bell,
  Calendar,
  Camera,
  Check,
  CheckCircle2,
  Clock,
  Eye,
  EyeOff,
  Globe,
  Hash,
  History,
  Lock,
  Mail,
  Palette,
  Pencil,
  Phone,
  RefreshCw,
  Save,
  Shield,
  ShieldCheck,
  Trash2,
  User,
  X,
} from 'lucide-react';
import Card from '../../components/common/Card';
import Button from '../../components/common/Button';
import { SUPPORTED_LANGUAGES } from '../../i18n/languages';
import { adminService } from '../../services/adminService';
import { useAuth } from '../../context/AuthContext';
import { useNotification } from '../../context/NotificationContext';
import { formatDate } from '../../utils/emissionCalculator';

const TABS = [
  { id: 'profile', labelKey: 'admin.profile.tabs.profile', defaultLabel: 'Profile', icon: User },
  { id: 'security', labelKey: 'admin.profile.tabs.security', defaultLabel: 'Security', icon: Lock },
  { id: 'preferences', labelKey: 'admin.profile.tabs.preferences', defaultLabel: 'Preferences', icon: Bell },
  { id: 'account', labelKey: 'admin.profile.tabs.account', defaultLabel: 'Account Information', icon: Shield },
];

const formatDateTime = (value, fallback = 'Not recorded yet') => {
  if (!value) return fallback;
  try {
    return new Intl.DateTimeFormat(undefined, {
      dateStyle: 'medium',
      timeStyle: 'short',
    }).format(new Date(value));
  } catch {
    return formatDate(value);
  }
};

const AdminProfilePage = () => {
  const { t, i18n } = useTranslation();
  const outletContext = useOutletContext() || null;
  const hasLayoutContext = Boolean(outletContext?.refreshAdminProfile);
  const { user, updateUser } = useAuth();
  const { showNotification } = useNotification();
  const fileInputRef = useRef(null);
  const standaloneLoadedRef = useRef(false);
  const standalonePhotoRef = useRef(null);

  const [activeTab, setActiveTab] = useState('profile');
  const [standaloneProfile, setStandaloneProfile] = useState(null);
  const [standaloneLoading, setStandaloneLoading] = useState(!hasLayoutContext);
  const [standaloneError, setStandaloneError] = useState('');
  const [standalonePhotoUrl, setStandalonePhotoUrl] = useState(null);
  const [refreshing, setRefreshing] = useState(false);

  const profile = hasLayoutContext ? outletContext.adminProfile : standaloneProfile;
  const loading = hasLayoutContext ? Boolean(outletContext.adminProfileLoading && !profile) : standaloneLoading;
  const error = hasLayoutContext ? outletContext.adminProfileError : standaloneError;
  const photoUrl = hasLayoutContext ? outletContext.avatarUrl : standalonePhotoUrl;

  const [uploadingPhoto, setUploadingPhoto] = useState(false);
  const [confirmRemovePhotoOpen, setConfirmRemovePhotoOpen] = useState(false);
  const [removingPhoto, setRemovingPhoto] = useState(false);

  // Profile edit mode
  const [isEditingProfile, setIsEditingProfile] = useState(false);
  const [profileForm, setProfileForm] = useState({ name: '', phone: '' });
  const [profileError, setProfileError] = useState('');
  const [savingProfile, setSavingProfile] = useState(false);

  // Security / Change Password
  const [passwordForm, setPasswordForm] = useState({
    currentPassword: '',
    newPassword: '',
    confirmPassword: '',
  });
  const [showPasswordFields, setShowPasswordFields] = useState({});
  const [passwordError, setPasswordError] = useState('');
  const [confirmPasswordModalOpen, setConfirmPasswordModalOpen] = useState(false);
  const [savingPassword, setSavingPassword] = useState(false);

  // Preferences (Language + Notification toggles)
  const [prefsForm, setPrefsForm] = useState({
    preferredLanguage: i18n.language ? i18n.language.split('-')[0] : 'en',
    adminEmailNotifications: true,
    adminInAppNotifications: true,
    orgVerificationNotifications: true,
    supportTicketNotifications: true,
  });
  const [savingPrefs, setSavingPrefs] = useState(false);

  const loadStandalonePhotoBlob = useCallback(async (hasPhoto) => {
    if (!hasPhoto) {
      if (standalonePhotoRef.current) {
        URL.revokeObjectURL(standalonePhotoRef.current);
        standalonePhotoRef.current = null;
      }
      setStandalonePhotoUrl(null);
      return;
    }
    try {
      const blob = await adminService.fetchAdminProfilePhotoBlob();
      const nextUrl = URL.createObjectURL(blob);
      if (standalonePhotoRef.current && standalonePhotoRef.current !== nextUrl) {
        URL.revokeObjectURL(standalonePhotoRef.current);
      }
      standalonePhotoRef.current = nextUrl;
      setStandalonePhotoUrl(nextUrl);
    } catch {
      setStandalonePhotoUrl(null);
    }
  }, []);

  useEffect(() => {
    return () => {
      if (standalonePhotoRef.current) {
        URL.revokeObjectURL(standalonePhotoRef.current);
        standalonePhotoRef.current = null;
      }
    };
  }, []);

  // Keep editable form defaults aligned with loaded profile without triggering API fetches
  useEffect(() => {
    if (!profile) return;
    if (!isEditingProfile) {
      setProfileForm({
        name: profile.name || '',
        phone: profile.phone || '',
      });
    }
    setPrefsForm({
      preferredLanguage: profile.preferredLanguage || 'en',
      adminEmailNotifications: profile.preferences?.adminEmailNotifications ?? true,
      adminInAppNotifications: profile.preferences?.adminInAppNotifications ?? true,
      orgVerificationNotifications: profile.preferences?.orgVerificationNotifications ?? true,
      supportTicketNotifications: profile.preferences?.supportTicketNotifications ?? true,
    });
  }, [profile, isEditingProfile]);

  const loadStandaloneProfile = useCallback(async () => {
    try {
      setStandaloneLoading(true);
      setStandaloneError('');
      const data = await adminService.getAdminProfile();
      setStandaloneProfile(data);
      updateUser({ name: data.name, preferredLanguage: data.preferredLanguage });
      await loadStandalonePhotoBlob(Boolean(data.hasProfilePhoto));
      return data;
    } catch (err) {
      setStandaloneError(err.response?.data?.message || t('common.error'));
      throw err;
    } finally {
      setStandaloneLoading(false);
    }
  }, [loadStandalonePhotoBlob, t, updateUser]);

  // Standalone fallback load when rendered outside AdminLayout
  useEffect(() => {
    if (hasLayoutContext || standaloneLoadedRef.current) {
      return;
    }
    standaloneLoadedRef.current = true;
    loadStandaloneProfile().catch(() => {
      // Error surfaced via standaloneError state
    });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [hasLayoutContext]);

  const applyProfileUpdate = useCallback(
    async (updated, { reloadPhoto = false } = {}) => {
      if (hasLayoutContext && outletContext?.applyUpdatedAdminProfile) {
        await outletContext.applyUpdatedAdminProfile(updated, { reloadPhoto });
        return;
      }
      setStandaloneProfile(updated);
      updateUser({ name: updated.name, preferredLanguage: updated.preferredLanguage });
      if (reloadPhoto || !updated.hasProfilePhoto) {
        await loadStandalonePhotoBlob(Boolean(updated.hasProfilePhoto));
      }
    },
    [hasLayoutContext, loadStandalonePhotoBlob, outletContext, updateUser]
  );

  const handleRefreshProfile = async () => {
    if (refreshing) return;
    try {
      setRefreshing(true);
      if (hasLayoutContext && outletContext?.refreshAdminProfile) {
        await outletContext.refreshAdminProfile();
      } else {
        await loadStandaloneProfile();
      }
    } catch (err) {
      showNotification(err.response?.data?.message || t('common.error'), 'error');
    } finally {
      setRefreshing(false);
    }
  };

  const handleStartEditProfile = () => {
    setProfileError('');
    setProfileForm({
      name: profile?.name || '',
      phone: profile?.phone || '',
    });
    setIsEditingProfile(true);
  };

  const handleCancelEditProfile = () => {
    setProfileError('');
    setProfileForm({
      name: profile?.name || '',
      phone: profile?.phone || '',
    });
    setIsEditingProfile(false);
  };

  const handleSaveProfile = async (e) => {
    e.preventDefault();
    const trimmedName = profileForm.name.trim();
    const trimmedPhone = profileForm.phone.trim();

    if (trimmedName.length < 2 || trimmedName.length > 100) {
      setProfileError(
        t('admin.profile.validation.nameLength', {
          defaultValue: 'Full name must be between 2 and 100 characters.',
        })
      );
      return;
    }
    if (trimmedPhone && !/^[0-9+\-()\s]{6,25}$/.test(trimmedPhone)) {
      setProfileError(
        t('admin.profile.validation.phoneInvalid', {
          defaultValue: 'Please enter a valid phone number (6–25 digits or +, -, parentheses).',
        })
      );
      return;
    }

    try {
      setSavingProfile(true);
      setProfileError('');
      const updated = await adminService.updateAdminProfile({
        name: trimmedName,
        phone: trimmedPhone,
      });
      await applyProfileUpdate(updated);
      setIsEditingProfile(false);
      showNotification(
        t('admin.profile.messages.profileSaved', {
          defaultValue: 'Administrator profile updated successfully.',
        }),
        'success'
      );
    } catch (err) {
      const msg = err.response?.data?.message || t('common.error');
      setProfileError(msg);
      showNotification(msg, 'error');
    } finally {
      setSavingProfile(false);
    }
  };

  const handlePhotoSelected = async (e) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;

    const allowedTypes = ['image/png', 'image/jpeg', 'image/jpg', 'image/webp'];
    if (!allowedTypes.includes(file.type.toLowerCase())) {
      showNotification(
        t('admin.profile.validation.photoFormat', {
          defaultValue: 'Please choose a PNG, JPG, JPEG, or WebP image.',
        }),
        'error'
      );
      return;
    }
    if (file.size > 2 * 1024 * 1024) {
      showNotification(
        t('admin.profile.validation.photoSize', {
          defaultValue: 'Profile photo size must not exceed 2 MB.',
        }),
        'error'
      );
      return;
    }

    try {
      setUploadingPhoto(true);
      const updated = await adminService.uploadAdminProfilePhoto(file);
      await applyProfileUpdate(updated, { reloadPhoto: true });
      showNotification(
        t('admin.profile.messages.photoUpdated', {
          defaultValue: 'Profile photo updated successfully.',
        }),
        'success'
      );
    } catch (err) {
      showNotification(err.response?.data?.message || t('common.error'), 'error');
    } finally {
      setUploadingPhoto(false);
    }
  };

  const handleConfirmRemovePhoto = async () => {
    try {
      setRemovingPhoto(true);
      const updated = await adminService.deleteAdminProfilePhoto();
      await applyProfileUpdate(updated, { reloadPhoto: false });
      setConfirmRemovePhotoOpen(false);
      showNotification(
        t('admin.profile.messages.photoRemoved', {
          defaultValue: 'Profile photo removed.',
        }),
        'success'
      );
    } catch (err) {
      showNotification(err.response?.data?.message || t('common.error'), 'error');
    } finally {
      setRemovingPhoto(false);
    }
  };

  const passwordHasMinLength = passwordForm.newPassword.length >= 8;
  const passwordHasLetterAndNumber = /^(?=.*[A-Za-z])(?=.*\d).+$/.test(passwordForm.newPassword);
  const passwordsMatch =
    Boolean(passwordForm.newPassword) && passwordForm.newPassword === passwordForm.confirmPassword;

  const handleRequestPasswordSubmit = (e) => {
    e.preventDefault();
    setPasswordError('');

    if (!passwordForm.currentPassword) {
      setPasswordError(
        t('admin.profile.validation.currentPasswordRequired', {
          defaultValue: 'Please enter your current password.',
        })
      );
      return;
    }
    if (!passwordHasMinLength) {
      setPasswordError(
        t('profile.passwordMinLength', {
          defaultValue: 'New password must be at least 8 characters long.',
        })
      );
      return;
    }
    if (!passwordHasLetterAndNumber) {
      setPasswordError(
        t('admin.profile.validation.passwordStrength', {
          defaultValue: 'New password must include at least one letter and one number.',
        })
      );
      return;
    }
    if (!passwordsMatch) {
      setPasswordError(
        t('profile.passwordsDoNotMatch', {
          defaultValue: 'New passwords do not match.',
        })
      );
      return;
    }

    setConfirmPasswordModalOpen(true);
  };

  const handleConfirmPasswordChange = async () => {
    try {
      setSavingPassword(true);
      setPasswordError('');
      await adminService.changeAdminPassword(passwordForm);
      setPasswordForm({ currentPassword: '', newPassword: '', confirmPassword: '' });
      setConfirmPasswordModalOpen(false);
      showNotification(
        t('profile.passwordUpdatedSuccess', {
          defaultValue: 'Password updated successfully!',
        }),
        'success'
      );
    } catch (err) {
      const msg = err.response?.data?.message || err.response?.data?.detail || t('common.error');
      setConfirmPasswordModalOpen(false);
      setPasswordError(msg);
      showNotification(msg, 'error');
    } finally {
      setSavingPassword(false);
    }
  };

  const handleLanguageChange = async (nextLang) => {
    setPrefsForm((prev) => ({ ...prev, preferredLanguage: nextLang }));
    i18n.changeLanguage(nextLang);
    try {
      const updated = await adminService.updateAdminPreferences({ preferredLanguage: nextLang });
      await applyProfileUpdate(updated);
      showNotification(
        t('admin.profile.messages.languageSaved', {
          defaultValue: 'Language preference saved.',
        }),
        'success'
      );
    } catch (err) {
      showNotification(err.response?.data?.message || t('common.error'), 'error');
    }
  };

  const handleSavePreferences = async () => {
    try {
      setSavingPrefs(true);
      const updated = await adminService.updateAdminPreferences(prefsForm);
      await applyProfileUpdate(updated);
      if (updated.preferredLanguage && updated.preferredLanguage !== i18n.language?.split('-')[0]) {
        i18n.changeLanguage(updated.preferredLanguage);
      }
      showNotification(
        t('admin.profile.messages.preferencesSaved', {
          defaultValue: 'Administrator preferences saved successfully.',
        }),
        'success'
      );
    } catch (err) {
      showNotification(err.response?.data?.message || t('common.error'), 'error');
    } finally {
      setSavingPrefs(false);
    }
  };

  const handleResetPreferencesForm = () => {
    if (!profile) return;
    setPrefsForm({
      preferredLanguage: profile.preferredLanguage || 'en',
      adminEmailNotifications: profile.preferences?.adminEmailNotifications ?? true,
      adminInAppNotifications: profile.preferences?.adminInAppNotifications ?? true,
      orgVerificationNotifications: profile.preferences?.orgVerificationNotifications ?? true,
      supportTicketNotifications: profile.preferences?.supportTicketNotifications ?? true,
    });
  };

  const inputClass =
    'w-full rounded-xl border border-slate-300 bg-slate-50 px-3.5 py-2.5 text-sm font-medium text-slate-800 focus:bg-white focus:outline-none focus:ring-2 focus:ring-emerald-500 disabled:bg-slate-100 disabled:text-slate-500';
  const labelClass = 'mb-1.5 block text-xs font-bold uppercase tracking-wider text-slate-700';

  if (loading && !profile) {
    return (
      <div className="space-y-6 animate-pulse pb-10">
        <div className="h-36 rounded-2xl bg-emerald-950/20" />
        <div className="h-12 rounded-xl bg-slate-200" />
        <div className="h-72 rounded-2xl bg-slate-100" />
      </div>
    );
  }

  if (error && !profile) {
    return (
      <Card>
        <div className="py-12 text-center space-y-3">
          <AlertCircle className="mx-auto h-10 w-10 text-rose-600" />
          <p className="font-semibold text-rose-700">{error}</p>
          <Button type="button" icon={RefreshCw} className="cursor-pointer" onClick={handleRefreshProfile} isLoading={refreshing}>
            {t('common.refresh', { defaultValue: 'Retry' })}
          </Button>
        </div>
      </Card>
    );
  }

  const displayName = profile?.name || user?.name || t('admin.profile.accountTypeAdmin');
  const displayEmail = profile?.email || user?.email || '';
  const initialLetter = displayName.trim().charAt(0).toUpperCase() || 'A';

  return (
    <div className="space-y-6 pb-10 animate-fade-in">
      {/* Top Dark Emerald Header */}
      <div className="rounded-2xl border border-emerald-900/80 bg-gradient-to-br from-forest-950 via-emerald-950 to-forest-900 p-6 sm:p-8 text-white shadow-card">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-5">
          <div className="flex items-center gap-4">
            {photoUrl ? (
              <img
                src={photoUrl}
                alt={displayName}
                className="h-16 w-16 sm:h-20 sm:w-20 rounded-2xl object-cover ring-2 ring-emerald-400/60 shadow-lg bg-white"
              />
            ) : (
              <div className="flex h-16 w-16 sm:h-20 sm:w-20 items-center justify-center rounded-2xl bg-gradient-to-tr from-emerald-500 to-teal-400 text-2xl sm:text-3xl font-extrabold text-white shadow-lg ring-2 ring-emerald-400/40">
                {initialLetter}
              </div>
            )}
            <div className="min-w-0">
              <div className="flex flex-wrap items-center gap-2">
                <h1 className="text-2xl sm:text-3xl font-extrabold tracking-tight truncate">
                  {t('admin.profile.title', { defaultValue: 'Admin Profile & Settings' })}
                </h1>
                <span className="inline-flex items-center gap-1 rounded-full border border-emerald-400/40 bg-emerald-500/20 px-2.5 py-0.5 text-xs font-bold text-emerald-200">
                  <ShieldCheck className="h-3.5 w-3.5" />
                  {profile?.role || 'ADMIN'}
                </span>
                <span
                  className={`inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-xs font-bold ${
                    profile?.active !== false
                      ? 'bg-emerald-500/20 text-emerald-200 border border-emerald-400/30'
                      : 'bg-rose-500/20 text-rose-200 border border-rose-400/30'
                  }`}
                >
                  {profile?.active !== false
                    ? t('common.active', { defaultValue: 'Active' })
                    : t('common.inactive', { defaultValue: 'Inactive' })}
                </span>
              </div>
              <p className="mt-1 text-sm text-emerald-100/85 truncate">
                {displayName} · {displayEmail}
              </p>
            </div>
          </div>

          <Button
            type="button"
            variant="secondary"
            icon={RefreshCw}
            className="cursor-pointer"
            onClick={handleRefreshProfile}
            isLoading={refreshing}
          >
            {t('common.refresh', { defaultValue: 'Refresh' })}
          </Button>
        </div>
      </div>

      {/* Navigation Tabs */}
      <div className="flex flex-wrap gap-2 rounded-2xl border border-slate-200 bg-white p-2 shadow-sm">
        {TABS.map(({ id, labelKey, defaultLabel, icon: Icon }) => {
          const isActive = activeTab === id;
          return (
            <button
              key={id}
              type="button"
              onClick={() => setActiveTab(id)}
              className={`inline-flex items-center gap-2 rounded-xl px-4 py-2.5 text-sm font-semibold transition-colors ${
                isActive
                  ? 'bg-emerald-600 text-white shadow-sm'
                  : 'text-slate-600 hover:bg-emerald-50 hover:text-emerald-800'
              }`}
            >
              <Icon className="h-4 w-4" />
              <span>{t(labelKey, { defaultValue: defaultLabel })}</span>
            </button>
          );
        })}
      </div>

      {/* TAB 1: PROFILE */}
      {activeTab === 'profile' && (
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
          {/* Avatar Photo Card */}
          <div className="lg:col-span-4 space-y-6">
            <Card
              title={t('admin.profile.photoCardTitle', { defaultValue: 'Profile Avatar' })}
              subtitle={t('admin.profile.photoCardSubtitle', {
                defaultValue: 'Displayed in your Admin Console sidebar and account header.',
              })}
              icon={Camera}
            >
              <div className="flex flex-col items-center text-center space-y-4 py-2">
                {photoUrl ? (
                  <img
                    src={photoUrl}
                    alt={displayName}
                    className="h-28 w-28 rounded-2xl object-cover border-2 border-emerald-200 shadow-md"
                  />
                ) : (
                  <div className="flex h-28 w-28 items-center justify-center rounded-2xl bg-gradient-to-tr from-emerald-700 to-teal-500 text-4xl font-extrabold text-white shadow-md">
                    {initialLetter}
                  </div>
                )}

                <input
                  ref={fileInputRef}
                  type="file"
                  accept="image/png,image/jpeg,image/webp"
                  onChange={handlePhotoSelected}
                  className="hidden"
                />

                <div className="flex flex-wrap items-center justify-center gap-2">
                  <Button
                    type="button"
                    variant="primary"
                    size="sm"
                    icon={Camera}
                    isLoading={uploadingPhoto}
                    onClick={() => fileInputRef.current?.click()}
                  >
                    {profile?.hasProfilePhoto
                      ? t('admin.profile.actions.changePhoto', { defaultValue: 'Change Photo' })
                      : t('admin.profile.actions.uploadPhoto', { defaultValue: 'Upload Photo' })}
                  </Button>
                  {profile?.hasProfilePhoto && (
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      icon={Trash2}
                      onClick={() => setConfirmRemovePhotoOpen(true)}
                    >
                      {t('common.remove', { defaultValue: 'Remove' })}
                    </Button>
                  )}
                </div>

                <p className="text-xs text-slate-500">
                  {t('admin.profile.photoHint', {
                    defaultValue: 'PNG, JPG, JPEG, or WebP · Max size 2 MB',
                  })}
                </p>
              </div>
            </Card>
          </div>

          {/* Personal Information Card */}
          <div className="lg:col-span-8">
            <Card
              title={t('admin.profile.personalTitle', { defaultValue: 'Personal Information' })}
              subtitle={t('admin.profile.personalSubtitle', {
                defaultValue: 'Manage your administrator display name, contact number, and verified identity.',
              })}
              icon={User}
              action={
                !isEditingProfile && (
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    icon={Pencil}
                    onClick={handleStartEditProfile}
                  >
                    {t('admin.profile.actions.editProfile', { defaultValue: 'Edit Profile' })}
                  </Button>
                )
              }
            >
              {profileError && (
                <div className="mb-4 flex items-center gap-2 rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs text-rose-700">
                  <AlertCircle className="h-4 w-4 flex-shrink-0" />
                  <span>{profileError}</span>
                </div>
              )}

              <form onSubmit={handleSaveProfile} className="space-y-5">
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                  <div>
                    <label className={labelClass}>
                      {t('profile.form.fullName', { defaultValue: 'Full Name' })} *
                    </label>
                    <input
                      type="text"
                      required
                      maxLength={100}
                      disabled={!isEditingProfile || savingProfile}
                      value={isEditingProfile ? profileForm.name : profile?.name || ''}
                      onChange={(e) => setProfileForm((f) => ({ ...f, name: e.target.value }))}
                      className={inputClass}
                    />
                  </div>

                  <div>
                    <label className={labelClass}>
                      {t('admin.profile.fields.phone', { defaultValue: 'Phone Number' })}
                    </label>
                    <div className="relative">
                      <Phone className="pointer-events-none absolute left-3.5 top-3 h-4 w-4 text-slate-400" />
                      <input
                        type="tel"
                        maxLength={40}
                        disabled={!isEditingProfile || savingProfile}
                        placeholder={t('admin.profile.placeholders.phone', {
                          defaultValue: '+91 98765 43210',
                        })}
                        value={isEditingProfile ? profileForm.phone : profile?.phone || ''}
                        onChange={(e) => setProfileForm((f) => ({ ...f, phone: e.target.value }))}
                        className={`${inputClass} pl-10`}
                      />
                    </div>
                  </div>

                  <div className="sm:col-span-2">
                    <label className={labelClass}>
                      {t('profile.form.emailAddress', { defaultValue: 'Email Address' })}
                    </label>
                    <div className="relative">
                      <Mail className="pointer-events-none absolute left-3.5 top-3 h-4 w-4 text-slate-400" />
                      <input
                        type="email"
                        disabled
                        readOnly
                        value={profile?.email || ''}
                        className={`${inputClass} pl-10`}
                      />
                    </div>
                    <p className="mt-1 text-[11px] text-slate-500">
                      {t('admin.profile.emailReadOnlyNotice', {
                        defaultValue:
                          'Administrator email cannot be changed directly without dedicated identity verification.',
                      })}
                    </p>
                  </div>

                  <div>
                    <label className={labelClass}>
                      {t('admin.profile.fields.role', { defaultValue: 'Account Role' })}
                    </label>
                    <div className="flex items-center gap-2 rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm font-semibold text-slate-700">
                      <ShieldCheck className="h-4 w-4 text-emerald-600" />
                      <span>{profile?.role || 'ADMIN'}</span>
                    </div>
                  </div>

                  <div>
                    <label className={labelClass}>
                      {t('admin.profile.fields.status', { defaultValue: 'Account Status' })}
                    </label>
                    <div className="flex items-center gap-2 rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm font-semibold text-slate-700">
                      <BadgeCheck
                        className={`h-4 w-4 ${
                          profile?.active !== false ? 'text-emerald-600' : 'text-rose-600'
                        }`}
                      />
                      <span>
                        {profile?.active !== false
                          ? t('common.active', { defaultValue: 'Active' })
                          : t('common.inactive', { defaultValue: 'Inactive' })}
                      </span>
                    </div>
                  </div>

                  <div>
                    <label className={labelClass}>
                      {t('admin.profile.fields.userId', { defaultValue: 'User ID' })}
                    </label>
                    <div className="flex items-center gap-2 rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm font-mono font-semibold text-slate-700">
                      <Hash className="h-4 w-4 text-slate-400" />
                      <span>{profile?.id ?? '—'}</span>
                    </div>
                  </div>

                  <div>
                    <label className={labelClass}>
                      {t('admin.profile.fields.createdAt', { defaultValue: 'Account Created' })}
                    </label>
                    <div className="flex items-center gap-2 rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm text-slate-700">
                      <Calendar className="h-4 w-4 text-emerald-600" />
                      <span>{formatDateTime(profile?.createdAt, t('admin.profile.notRecordedYet'))}</span>
                    </div>
                  </div>

                  <div className="sm:col-span-2">
                    <label className={labelClass}>
                      {t('admin.profile.fields.lastLoginAt', { defaultValue: 'Last Login' })}
                    </label>
                    <div className="flex items-center gap-2 rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm text-slate-700">
                      <Clock className="h-4 w-4 text-emerald-600" />
                      <span>
                        {formatDateTime(
                          profile?.lastLoginAt,
                          t('admin.profile.notRecordedYet', { defaultValue: 'Not recorded yet' })
                        )}
                      </span>
                    </div>
                  </div>
                </div>

                {isEditingProfile && (
                  <div className="flex justify-end gap-3 border-t border-slate-100 pt-4">
                    <Button
                      type="button"
                      variant="outline"
                      onClick={handleCancelEditProfile}
                      disabled={savingProfile}
                    >
                      {t('common.cancel', { defaultValue: 'Cancel' })}
                    </Button>
                    <Button type="submit" variant="primary" icon={Save} isLoading={savingProfile}>
                      {t('admin.profile.actions.saveChanges', { defaultValue: 'Save Changes' })}
                    </Button>
                  </div>
                )}
              </form>
            </Card>
          </div>
        </div>
      )}

      {/* TAB 2: SECURITY */}
      {activeTab === 'security' && (
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
          <div className="lg:col-span-8">
            <Card
              title={t('admin.profile.securityTitle', { defaultValue: 'Change Password' })}
              subtitle={t('admin.profile.securitySubtitle', {
                defaultValue:
                  'Protect your administrator account with a strong password. Your current session will remain active.',
              })}
              icon={Lock}
            >
              <form onSubmit={handleRequestPasswordSubmit} className="space-y-4">
                {passwordError && (
                  <div className="flex items-center gap-2 rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs text-rose-700">
                    <AlertCircle className="h-4 w-4 flex-shrink-0" />
                    <span>{passwordError}</span>
                  </div>
                )}

                {[
                  {
                    key: 'currentPassword',
                    label: t('profile.form.currentPassword', { defaultValue: 'Current Password' }),
                  },
                  {
                    key: 'newPassword',
                    label: t('profile.form.newPassword', { defaultValue: 'New Password' }),
                  },
                  {
                    key: 'confirmPassword',
                    label: t('profile.form.confirmNewPassword', { defaultValue: 'Confirm New Password' }),
                  },
                ].map(({ key, label }) => (
                  <div key={key}>
                    <label className={labelClass}>{label} *</label>
                    <div className="relative">
                      <input
                        required
                        type={showPasswordFields[key] ? 'text' : 'password'}
                        value={passwordForm[key]}
                        onChange={(e) => {
                          setPasswordError('');
                          setPasswordForm((f) => ({ ...f, [key]: e.target.value }));
                        }}
                        className={`${inputClass} pr-10`}
                      />
                      <button
                        type="button"
                        onClick={() =>
                          setShowPasswordFields((prev) => ({ ...prev, [key]: !prev[key] }))
                        }
                        aria-label={t('admin.profile.actions.togglePassword', { label })}
                        className="absolute right-3 top-2.5 text-slate-500 hover:text-slate-700"
                      >
                        {showPasswordFields[key] ? (
                          <EyeOff className="h-4 w-4" />
                        ) : (
                          <Eye className="h-4 w-4" />
                        )}
                      </button>
                    </div>
                  </div>
                ))}

                {/* Password Strength Rules */}
                <div className="rounded-xl border border-slate-200 bg-slate-50 p-3.5 space-y-2 text-xs">
                  <p className="font-bold uppercase tracking-wider text-slate-600">
                    {t('admin.profile.passwordChecklistTitle', { defaultValue: 'Password Requirements' })}
                  </p>
                  <div className="grid grid-cols-1 sm:grid-cols-3 gap-2">
                    {[
                      {
                        ok: passwordHasMinLength,
                        text: t('auth.forceChange.ruleLength', { defaultValue: 'At least 8 characters' }),
                      },
                      {
                        ok: passwordHasLetterAndNumber,
                        text: t('auth.forceChange.ruleMix', {
                          defaultValue: 'Contains both letters and numbers',
                        }),
                      },
                      {
                        ok: passwordsMatch,
                        text: t('auth.forceChange.ruleMatch', { defaultValue: 'Passwords match' }),
                      },
                    ].map(({ ok, text }) => (
                      <div
                        key={text}
                        className={`flex items-center gap-1.5 font-medium ${
                          ok ? 'text-emerald-700' : 'text-slate-500'
                        }`}
                      >
                        <CheckCircle2
                          className={`h-4 w-4 flex-shrink-0 ${
                            ok ? 'text-emerald-600' : 'text-slate-300'
                          }`}
                        />
                        <span>{text}</span>
                      </div>
                    ))}
                  </div>
                </div>

                <div className="flex justify-end gap-3 pt-2">
                  <Button
                    type="button"
                    variant="outline"
                    onClick={() => {
                      setPasswordError('');
                      setPasswordForm({ currentPassword: '', newPassword: '', confirmPassword: '' });
                    }}
                  >
                    {t('common.cancel', { defaultValue: 'Cancel' })}
                  </Button>
                  <Button type="submit" variant="primary" icon={Lock} isLoading={savingPassword}>
                    {t('profile.form.updatePassword', { defaultValue: 'Update Password' })}
                  </Button>
                </div>
              </form>
            </Card>
          </div>

          <div className="lg:col-span-4">
            <Card
              title={t('admin.profile.securityStatusTitle', { defaultValue: 'Session & Access Policy' })}
              icon={ShieldCheck}
            >
              <div className="space-y-3 text-xs text-slate-600 leading-relaxed">
                <div className="rounded-xl border border-emerald-200 bg-emerald-50/70 p-3 text-emerald-900">
                  <p className="font-bold">
                    {t('admin.profile.rbacBadge', { defaultValue: 'Role-Based Access: ROLE_ADMIN' })}
                  </p>
                  <p className="mt-1">
                    {t('admin.profile.rbacNotice', {
                      defaultValue:
                        'Every profile and verification action is authenticated via signed JWT and restricted strictly to the active administrator identity.',
                    })}
                  </p>
                </div>
                <p>
                  {t('admin.profile.securityStaySignedIn', {
                    defaultValue:
                      'Changing your password hashes the new credential with BCrypt and logs an account security alert notification while keeping your current session active.',
                  })}
                </p>
              </div>
            </Card>
          </div>
        </div>
      )}

      {/* TAB 3: PREFERENCES */}
      {activeTab === 'preferences' && (
        <div className="space-y-6">
          <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
            {/* Language Preference */}
            <Card
              title={t('admin.profile.languageTitle', { defaultValue: 'Language Preferences' })}
              subtitle={t('admin.profile.languageSubtitle', {
                defaultValue: 'Choose your preferred interface language. Synced across refreshes and logins.',
              })}
              icon={Globe}
            >
              <div className="space-y-3">
                <label className={labelClass}>
                  {t('profile.preferredLanguage', { defaultValue: 'Preferred Language' })}
                </label>
                <select
                  value={prefsForm.preferredLanguage}
                  onChange={(e) => handleLanguageChange(e.target.value)}
                  className={inputClass}
                >
                  {SUPPORTED_LANGUAGES.map((lang) => (
                    <option key={lang.code} value={lang.code}>
                      {lang.nativeName} ({lang.name})
                    </option>
                  ))}
                </select>
                <p className="text-xs text-slate-500">
                  {t('admin.profile.currentLanguageLabel', { defaultValue: 'Active locale:' })}{' '}
                  <span className="font-semibold text-emerald-700">{prefsForm.preferredLanguage.toUpperCase()}</span>
                </p>
              </div>
            </Card>

            {/* Appearance */}
            <Card
              title={t('admin.profile.appearanceTitle', { defaultValue: 'Appearance' })}
              subtitle={t('admin.profile.appearanceSubtitle', {
                defaultValue: 'Platform display styling applied to the Admin Console.',
              })}
              icon={Palette}
            >
              <div className="flex items-center justify-between rounded-xl border border-emerald-200 bg-emerald-50/60 p-4">
                <div>
                  <p className="text-sm font-bold text-slate-900">
                    {t('admin.profile.appearanceThemeName', {
                      defaultValue: 'Carbon Tracker Emerald Enterprise',
                    })}
                  </p>
                  <p className="mt-1 text-xs text-slate-600">
                    {t('admin.profile.appearanceThemeDesc', {
                      defaultValue: 'Standard high-contrast forest green navigation and white workspace surfaces.',
                    })}
                  </p>
                </div>
                <span className="inline-flex items-center gap-1 rounded-full bg-emerald-600 px-3 py-1 text-xs font-bold text-white">
                  <Check className="h-3.5 w-3.5" />
                  {t('common.active', { defaultValue: 'Active' })}
                </span>
              </div>
            </Card>
          </div>

          {/* Admin Notification Preferences */}
          <Card
            title={t('admin.profile.notificationsTitle', { defaultValue: 'Notification Preferences' })}
            subtitle={t('admin.profile.notificationsSubtitle', {
              defaultValue: 'Control optional email and in-app alerts delivered to your administrator account.',
            })}
            icon={Bell}
          >
            <div className="divide-y divide-slate-100">
              {[
                {
                  key: 'adminEmailNotifications',
                  title: t('admin.profile.notifItems.emailTitle', {
                    defaultValue: 'Admin Email Notifications',
                  }),
                  desc: t('admin.profile.notifItems.emailDesc', {
                    defaultValue: 'Receive administrative verification email alerts at your registered inbox.',
                  }),
                },
                {
                  key: 'adminInAppNotifications',
                  title: t('admin.profile.notifItems.inAppTitle', {
                    defaultValue: 'In-App Notifications',
                  }),
                  desc: t('admin.profile.notifItems.inAppDesc', {
                    defaultValue: 'Display activity updates inside the Admin Portal notification bell and center.',
                  }),
                },
                {
                  key: 'orgVerificationNotifications',
                  title: t('admin.profile.notifItems.orgVerifTitle', {
                    defaultValue: 'Organization Verification Notifications',
                  }),
                  desc: t('admin.profile.notifItems.orgVerifDesc', {
                    defaultValue: 'Notify when organizations submit verification applications or status changes occur.',
                  }),
                },
                {
                  key: 'supportTicketNotifications',
                  title: t('admin.profile.notifItems.supportTitle', {
                    defaultValue: 'Support Ticket Notifications',
                  }),
                  desc: t('admin.profile.notifItems.supportDesc', {
                    defaultValue: 'Notify when users open new support tickets or post replies.',
                  }),
                },
              ].map(({ key, title, desc }) => {
                const enabled = Boolean(prefsForm[key]);
                return (
                  <div key={key} className="flex items-center justify-between gap-4 py-4 first:pt-0">
                    <div>
                      <p className="text-sm font-bold text-slate-900">{title}</p>
                      <p className="text-xs text-slate-500 mt-0.5">{desc}</p>
                    </div>
                    <button
                      type="button"
                      role="switch"
                      aria-checked={enabled}
                      aria-label={title}
                      onClick={() => setPrefsForm((p) => ({ ...p, [key]: !p[key] }))}
                      className={`relative inline-flex h-6 w-11 flex-shrink-0 cursor-pointer rounded-full border-2 border-transparent transition-colors duration-200 ${
                        enabled ? 'bg-emerald-600' : 'bg-slate-300'
                      }`}
                    >
                      <span
                        className={`pointer-events-none inline-block h-5 w-5 transform rounded-full bg-white shadow transition duration-200 ${
                          enabled ? 'translate-x-5' : 'translate-x-0'
                        }`}
                      />
                    </button>
                  </div>
                );
              })}

              {/* Mandatory Account & Security Alerts (Non-disableable) */}
              <div className="flex items-center justify-between gap-4 pt-4">
                <div>
                  <div className="flex items-center gap-2">
                    <p className="text-sm font-bold text-slate-900">
                      {t('admin.profile.notifItems.securityTitle', {
                        defaultValue: 'Important Account & Security Notifications',
                      })}
                    </p>
                    <span className="rounded-full bg-amber-50 border border-amber-200 px-2 py-0.5 text-[10px] font-bold uppercase text-amber-800">
                      {t('admin.profile.mandatoryBadge', { defaultValue: 'Mandatory' })}
                    </span>
                  </div>
                  <p className="text-xs text-slate-500 mt-0.5">
                    {t('admin.profile.notifItems.securityDesc', {
                      defaultValue:
                        'Password updates and critical security alerts are always enabled to protect your admin account.',
                    })}
                  </p>
                </div>
                <button
                  type="button"
                  role="switch"
                  disabled
                  aria-checked="true"
                  aria-label={t('admin.profile.notifItems.securityTitle', {
                    defaultValue: 'Important Account & Security Notifications',
                  })}
                  className="relative inline-flex h-6 w-11 flex-shrink-0 cursor-not-allowed rounded-full border-2 border-transparent bg-emerald-600 opacity-75"
                >
                  <span className="pointer-events-none inline-block h-5 w-5 translate-x-5 transform rounded-full bg-white shadow" />
                </button>
              </div>
            </div>

            <div className="flex justify-end gap-3 border-t border-slate-100 pt-5 mt-4">
              <Button type="button" variant="outline" onClick={handleResetPreferencesForm} disabled={savingPrefs}>
                {t('common.cancel', { defaultValue: 'Cancel' })}
              </Button>
              <Button type="button" variant="primary" icon={Save} isLoading={savingPrefs} onClick={handleSavePreferences}>
                {t('admin.profile.actions.savePreferences', { defaultValue: 'Save Preferences' })}
              </Button>
            </div>
          </Card>
        </div>
      )}

      {/* TAB 4: ACCOUNT INFORMATION & ACTIVITY */}
      {activeTab === 'account' && (
        <div className="space-y-6">
          <Card
            title={t('admin.profile.accountOverviewTitle', { defaultValue: 'Account Information' })}
            subtitle={t('admin.profile.accountOverviewSubtitle', {
              defaultValue: 'Verified metadata recorded for your Carbon Tracker administrator account.',
            })}
            icon={Shield}
          >
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
              {[
                {
                  label: t('admin.profile.fields.accountType', { defaultValue: 'Account Type' }),
                  value: t('admin.profile.accountTypeAdmin', { defaultValue: 'Administrator' }),
                },
                {
                  label: t('admin.profile.fields.status', { defaultValue: 'Account Status' }),
                  value:
                    profile?.active !== false
                      ? t('common.active', { defaultValue: 'Active' })
                      : t('common.inactive', { defaultValue: 'Inactive' }),
                },
                {
                  label: t('admin.profile.fields.userId', { defaultValue: 'User ID' }),
                  value: `#${profile?.id ?? '—'}`,
                },
                {
                  label: t('admin.profile.fields.registrationDate', { defaultValue: 'Registration Date' }),
                  value: formatDateTime(profile?.createdAt, t('admin.profile.notRecordedYet')),
                },
                {
                  label: t('admin.profile.fields.lastLoginAt', { defaultValue: 'Last Login' }),
                  value: formatDateTime(
                    profile?.lastLoginAt,
                    t('admin.profile.notRecordedYet', { defaultValue: 'Not recorded yet' })
                  ),
                },
                {
                  label: t('admin.profile.fields.lastUpdated', { defaultValue: 'Last Profile Update' }),
                  value: formatDateTime(profile?.updatedAt, t('admin.profile.notRecordedYet')),
                },
              ].map(({ label, value }) => (
                <div key={label} className="rounded-xl border border-slate-200 bg-slate-50/80 p-4">
                  <p className="text-[11px] font-bold uppercase tracking-wider text-slate-500">{label}</p>
                  <p className="mt-1.5 text-sm font-bold text-slate-900">{value}</p>
                </div>
              ))}
            </div>
          </Card>

          <Card
            title={t('admin.profile.activityTitle', { defaultValue: 'Recent Administrator Activity' })}
            subtitle={t('admin.profile.activitySubtitle', {
              defaultValue: 'Recent organization reviews, account audits, and support updates performed by you.',
            })}
            icon={History}
          >
            {!profile?.recentActivity || profile.recentActivity.length === 0 ? (
              <div className="py-10 text-center space-y-2 rounded-2xl border border-dashed border-slate-300 bg-slate-50/70">
                <Activity className="mx-auto h-9 w-9 text-slate-400" />
                <p className="text-sm font-bold text-slate-700">
                  {t('admin.profile.activityEmptyTitle', { defaultValue: 'No recorded admin activity yet' })}
                </p>
                <p className="text-xs text-slate-500">
                  {t('admin.profile.activityEmptyDesc', {
                    defaultValue:
                      'Organization verifications, organization audit actions, and support ticket transitions you perform will appear here.',
                  })}
                </p>
              </div>
            ) : (
              <div className="divide-y divide-slate-100">
                {profile.recentActivity.map((item) => (
                  <div key={item.id} className="flex flex-col sm:flex-row sm:items-center justify-between gap-2 py-3.5 first:pt-0 last:pb-0">
                    <div className="space-y-0.5">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="rounded-full bg-emerald-50 border border-emerald-200 px-2.5 py-0.5 text-[10px] font-bold uppercase text-emerald-700">
                          {t(`admin.profile.actionsEnum.${item.action}`, { defaultValue: item.action })}
                        </span>
                        <span className="text-sm font-bold text-slate-900">{item.target}</span>
                      </div>
                      <p className="text-xs text-slate-600">{item.summary}</p>
                    </div>
                    <span className="text-xs text-slate-500 whitespace-nowrap">
                      {formatDateTime(item.timestamp, t('admin.profile.notRecordedYet'))}
                    </span>
                  </div>
                ))}
              </div>
            )}
          </Card>
        </div>
      )}

      {/* Confirmation Modal: Change Password */}
      {confirmPasswordModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4 backdrop-blur-sm">
          <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 shadow-2xl space-y-4">
            <div className="flex items-start justify-between gap-3">
              <div className="flex items-start gap-3">
                <div className="flex h-10 w-10 flex-shrink-0 items-center justify-center rounded-xl bg-emerald-100 text-emerald-700">
                  <Lock className="h-5 w-5" />
                </div>
                <div>
                  <h3 className="text-lg font-bold text-slate-900">
                    {t('admin.profile.confirmPasswordTitle', { defaultValue: 'Confirm Password Change?' })}
                  </h3>
                  <p className="mt-1 text-xs text-slate-600 leading-relaxed">
                    {t('admin.profile.confirmPasswordDesc', {
                      defaultValue:
                        'Your administrator password will be updated immediately. You will remain signed in for this session.',
                    })}
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => !savingPassword && setConfirmPasswordModalOpen(false)}
                className="rounded-lg p-1 text-slate-400 hover:bg-slate-100"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            <div className="flex justify-end gap-3 pt-2">
              <Button
                type="button"
                variant="outline"
                onClick={() => setConfirmPasswordModalOpen(false)}
                disabled={savingPassword}
              >
                {t('common.cancel', { defaultValue: 'Cancel' })}
              </Button>
              <Button
                type="button"
                variant="primary"
                onClick={handleConfirmPasswordChange}
                isLoading={savingPassword}
              >
                {t('admin.profile.actions.confirmUpdatePassword', { defaultValue: 'Confirm & Update' })}
              </Button>
            </div>
          </div>
        </div>
      )}

      {/* Confirmation Modal: Remove Profile Photo */}
      {confirmRemovePhotoOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4 backdrop-blur-sm">
          <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 shadow-2xl space-y-4">
            <div className="flex items-start gap-3">
              <div className="flex h-10 w-10 flex-shrink-0 items-center justify-center rounded-xl bg-rose-100 text-rose-700">
                <Trash2 className="h-5 w-5" />
              </div>
              <div>
                <h3 className="text-lg font-bold text-slate-900">
                  {t('admin.profile.confirmRemovePhotoTitle', { defaultValue: 'Remove Profile Photo?' })}
                </h3>
                <p className="mt-1 text-xs text-slate-600">
                  {t('admin.profile.confirmRemovePhotoDesc', {
                    defaultValue: 'Your uploaded avatar image will be removed and replaced with your initials badge.',
                  })}
                </p>
              </div>
            </div>
            <div className="flex justify-end gap-3 pt-2">
              <Button
                type="button"
                variant="outline"
                onClick={() => setConfirmRemovePhotoOpen(false)}
                disabled={removingPhoto}
              >
                {t('common.cancel', { defaultValue: 'Cancel' })}
              </Button>
              <Button
                type="button"
                variant="danger"
                onClick={handleConfirmRemovePhoto}
                isLoading={removingPhoto}
              >
                {t('common.remove', { defaultValue: 'Remove' })}
              </Button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

export default AdminProfilePage;
