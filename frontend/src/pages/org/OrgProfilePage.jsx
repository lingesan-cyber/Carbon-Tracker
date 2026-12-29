import React, { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  AlertCircle,
  Briefcase,
  Building2,
  Calendar,
  Edit3,
  Globe,
  Hash,
  Image as ImageIcon,
  Mail,
  MapPin,
  Phone,
  RefreshCw,
  Settings,
  ShieldCheck,
  Trash2,
  Upload,
  UserCheck,
  Users,
  X,
} from 'lucide-react';
import Card from '../../components/common/Card';
import Button from '../../components/common/Button';
import OrganizationLogo from '../../components/org/OrganizationLogo';
import OrganizationAccountForm from '../../components/org/OrganizationAccountForm';
import organizationService from '../../services/organizationService';
import { useAuth } from '../../context/AuthContext';
import { useNotification } from '../../context/NotificationContext';

const ALLOWED_LOGO_TYPES = ['image/png', 'image/jpeg', 'image/jpg', 'image/webp'];
const MAX_LOGO_SIZE_BYTES = 2 * 1024 * 1024; // 2 MB

const OrgProfilePage = () => {
  const { t, i18n } = useTranslation();
  const { updateUser } = useAuth();
  const { showNotification } = useNotification();

  const [profile, setProfile] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [editing, setEditing] = useState(false);

  const fileInputRef = useRef(null);
  const [selectedLogoFile, setSelectedLogoFile] = useState(null);
  const [logoPreviewUrl, setLogoPreviewUrl] = useState(null);
  const [logoError, setLogoError] = useState('');
  const [uploadingLogo, setUploadingLogo] = useState(false);
  const [confirmRemoveLogoOpen, setConfirmRemoveLogoOpen] = useState(false);

  const loadProfile = async () => {
    try {
      setLoading(true);
      setError('');
      const data = await organizationService.getProfile();
      setProfile(data);
      updateUser(data);
    } catch (err) {
      setError(err.response?.data?.message || t('common.error'));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadProfile();
  }, []);

  useEffect(() => {
    return () => {
      if (logoPreviewUrl) {
        URL.revokeObjectURL(logoPreviewUrl);
      }
    };
  }, [logoPreviewUrl]);

  const clearStagedLogo = () => {
    if (logoPreviewUrl) {
      URL.revokeObjectURL(logoPreviewUrl);
    }
    setSelectedLogoFile(null);
    setLogoPreviewUrl(null);
    setLogoError('');
    if (fileInputRef.current) {
      fileInputRef.current.value = '';
    }
  };

  const handleFileSelected = (event) => {
    const file = event.target.files?.[0];
    if (!file) return;

    setLogoError('');
    const mime = String(file.type || '').toLowerCase();
    if (!ALLOWED_LOGO_TYPES.includes(mime)) {
      const msg = t('org.profile.logo.invalidFormat', {
        defaultValue: 'Please select a valid PNG, JPG, JPEG, or WebP image file.',
      });
      setLogoError(msg);
      showNotification(msg, 'error');
      event.target.value = '';
      return;
    }

    if (file.size > MAX_LOGO_SIZE_BYTES) {
      const msg = t('org.profile.logo.tooLarge', {
        defaultValue: 'Logo file size must not exceed 2 MB.',
      });
      setLogoError(msg);
      showNotification(msg, 'error');
      event.target.value = '';
      return;
    }

    if (logoPreviewUrl) {
      URL.revokeObjectURL(logoPreviewUrl);
    }
    setSelectedLogoFile(file);
    setLogoPreviewUrl(URL.createObjectURL(file));
  };

  const handleUploadLogo = async () => {
    if (!selectedLogoFile) return;
    try {
      setUploadingLogo(true);
      setLogoError('');
      const updated = await organizationService.uploadLogo(selectedLogoFile);
      setProfile(updated);
      updateUser(updated);
      clearStagedLogo();
      showNotification(
        t('org.profile.logo.uploadSuccess', { defaultValue: 'Organization logo updated successfully.' }),
        'success'
      );
    } catch (err) {
      const msg = err.response?.data?.message || t('org.profile.logo.uploadError', { defaultValue: 'Failed to upload logo.' });
      setLogoError(msg);
      showNotification(msg, 'error');
    } finally {
      setUploadingLogo(false);
    }
  };

  const handleRemoveLogo = async () => {
    try {
      setUploadingLogo(true);
      const updated = await organizationService.deleteLogo();
      setProfile(updated);
      updateUser(updated);
      clearStagedLogo();
      setConfirmRemoveLogoOpen(false);
      showNotification(
        t('org.profile.logo.removeSuccess', { defaultValue: 'Organization logo removed.' }),
        'success'
      );
    } catch (err) {
      const msg = err.response?.data?.message || t('common.error');
      showNotification(msg, 'error');
    } finally {
      setUploadingLogo(false);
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
        <div className="h-44 rounded-2xl bg-white border border-slate-200 animate-pulse" />
        <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
          <div className="h-72 rounded-2xl bg-white border border-slate-200 animate-pulse" />
          <div className="h-72 rounded-2xl bg-white border border-slate-200 animate-pulse" />
        </div>
      </div>
    );
  }

  if (error && !profile) {
    return (
      <div className="py-16 text-center space-y-4">
        <p className="font-semibold text-rose-700">{error}</p>
        <Button onClick={loadProfile} icon={RefreshCw}>
          {t('common.refresh')}
        </Button>
      </div>
    );
  }

  const isActive = profile?.status === 'ACTIVE';

  return (
    <div className="space-y-6 pb-10 animate-fade-in">
      {/* Header Banner */}
      <div className="relative overflow-hidden rounded-2xl border border-emerald-900/80 bg-gradient-to-br from-forest-950 via-emerald-950 to-forest-900 p-6 sm:p-8 text-white shadow-card">
        <div className="absolute -right-12 -top-12 h-48 w-48 rounded-full bg-emerald-500/15 blur-2xl pointer-events-none" />
        <div className="relative z-10 flex flex-col md:flex-row md:items-center justify-between gap-6">
          <div className="flex items-center gap-5">
            <OrganizationLogo
              hasLogo={profile?.hasLogo}
              logoUrl={profile?.logoUrl}
              previewUrl={logoPreviewUrl}
              organizationName={profile?.organizationName}
              size="xl"
              dark
            />
            <div className="space-y-1.5 min-w-0">
              <div className="flex flex-wrap items-center gap-2">
                <span className="inline-flex items-center gap-1.5 rounded-full border border-emerald-500/30 bg-emerald-900/60 px-2.5 py-0.5 text-xs font-semibold text-emerald-200">
                  <Hash className="h-3.5 w-3.5" />
                  {t('org.profile.orgIdLabel', { defaultValue: 'Org ID' })}: #{profile?.id}
                </span>
                <span
                  className={`inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-xs font-semibold ${
                    isActive
                      ? 'bg-emerald-500/20 text-emerald-200 border border-emerald-400/30'
                      : 'bg-amber-500/20 text-amber-200 border border-amber-400/30'
                  }`}
                >
                  <ShieldCheck className="h-3.5 w-3.5" />
                  {isActive
                    ? t('org.profile.statusActive', { defaultValue: 'Active' })
                    : t('org.profile.statusInactive', { defaultValue: 'Inactive' })}
                </span>
              </div>
              <h1 className="text-2xl sm:text-3xl font-extrabold tracking-tight text-white truncate">
                {profile?.organizationName}
              </h1>
              <p className="text-sm text-emerald-100/80 flex items-center gap-1.5 truncate">
                <Mail className="h-4 w-4 text-emerald-300 flex-shrink-0" />
                {profile?.email}
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-3">
            <Button
              type="button"
              variant="secondary"
              icon={editing ? X : Edit3}
              onClick={() => setEditing((prev) => !prev)}
            >
              {editing
                ? t('common.cancel', { defaultValue: 'Cancel' })
                : t('org.profile.actions.editProfile', { defaultValue: 'Edit Profile' })}
            </Button>
            <Link
              to="/org/settings"
              className="inline-flex items-center gap-2 rounded-xl border border-emerald-600/50 bg-emerald-900/50 px-4 py-2.5 text-sm font-semibold text-emerald-100 hover:bg-emerald-800/60 transition-colors"
            >
              <Settings className="h-4 w-4" />
              <span>{t('org.nav.settings', { defaultValue: 'Settings' })}</span>
            </Link>
          </div>
        </div>
      </div>

      {/* Key Metrics */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-slate-500">
            <span>{t('org.profile.metrics.totalEmployees', { defaultValue: 'Total Employees' })}</span>
            <Users className="h-4 w-4 text-emerald-600" />
          </div>
          <p className="mt-2 text-2xl font-extrabold text-slate-900">{profile?.employeeCount ?? 0}</p>
        </div>

        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-slate-500">
            <span>{t('org.profile.metrics.activeEmployees', { defaultValue: 'Active Employees' })}</span>
            <UserCheck className="h-4 w-4 text-emerald-600" />
          </div>
          <p className="mt-2 text-2xl font-extrabold text-emerald-700">{profile?.activeEmployeeCount ?? 0}</p>
        </div>

        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-slate-500">
            <span>{t('org.profile.metrics.createdDate', { defaultValue: 'Created On' })}</span>
            <Calendar className="h-4 w-4 text-emerald-600" />
          </div>
          <p className="mt-2 text-base font-bold text-slate-900">{formatDate(profile?.createdAt)}</p>
        </div>

        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-slate-500">
            <span>{t('org.profile.metrics.accountStatus', { defaultValue: 'Account Status' })}</span>
            <ShieldCheck className="h-4 w-4 text-emerald-600" />
          </div>
          <p className="mt-2 text-base font-bold text-slate-900">
            {isActive
              ? t('org.profile.statusActive', { defaultValue: 'Active' })
              : t('org.profile.statusInactive', { defaultValue: 'Inactive' })}
          </p>
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* Organization Logo Management */}
        <Card
          title={t('org.profile.logo.title', { defaultValue: 'Organization Logo' })}
          subtitle={t('org.profile.logo.subtitle', { defaultValue: 'PNG, JPG, JPEG, or WebP (max 2 MB)' })}
          icon={ImageIcon}
        >
          <div className="flex flex-col items-center text-center space-y-4">
            <OrganizationLogo
              hasLogo={profile?.hasLogo}
              logoUrl={profile?.logoUrl}
              previewUrl={logoPreviewUrl}
              organizationName={profile?.organizationName}
              size="xl"
            />

            {logoPreviewUrl && (
              <p className="rounded-full bg-emerald-50 px-3 py-1 text-xs font-semibold text-emerald-700 border border-emerald-200">
                {t('org.profile.logo.previewReady', { defaultValue: 'Preview ready — save to apply' })}
              </p>
            )}

            {logoError && (
              <div className="w-full flex items-center gap-2 rounded-xl border border-rose-200 bg-rose-50 p-3 text-left text-xs text-rose-700">
                <AlertCircle className="h-4 w-4 flex-shrink-0" />
                <span>{logoError}</span>
              </div>
            )}

            <input
              ref={fileInputRef}
              type="file"
              accept=".png,.jpg,.jpeg,.webp,image/png,image/jpeg,image/webp"
              onChange={handleFileSelected}
              className="hidden"
            />

            <div className="flex flex-wrap items-center justify-center gap-2.5 w-full">
              <Button
                type="button"
                variant="outline"
                icon={Upload}
                onClick={() => fileInputRef.current?.click()}
                disabled={uploadingLogo}
              >
                {profile?.hasLogo
                  ? t('org.profile.logo.replace', { defaultValue: 'Replace Logo' })
                  : t('org.profile.logo.choose', { defaultValue: 'Choose Logo' })}
              </Button>

              {selectedLogoFile && (
                <>
                  <Button
                    type="button"
                    variant="primary"
                    onClick={handleUploadLogo}
                    isLoading={uploadingLogo}
                  >
                    {t('org.profile.logo.saveLogo', { defaultValue: 'Save Logo' })}
                  </Button>
                  <Button
                    type="button"
                    variant="outline"
                    icon={X}
                    onClick={clearStagedLogo}
                    disabled={uploadingLogo}
                  >
                    {t('common.cancel', { defaultValue: 'Cancel' })}
                  </Button>
                </>
              )}

              {profile?.hasLogo && !selectedLogoFile && (
                <Button
                  type="button"
                  variant="outline"
                  icon={Trash2}
                  onClick={() => setConfirmRemoveLogoOpen(true)}
                  disabled={uploadingLogo}
                >
                  {t('org.profile.logo.remove', { defaultValue: 'Remove' })}
                </Button>
              )}
            </div>
          </div>
        </Card>

        {/* Organization Details / Edit Profile */}
        <div className="lg:col-span-2">
          <Card
            title={
              editing
                ? t('org.profile.editTitle', { defaultValue: 'Edit Organization Profile' })
                : t('org.profile.detailsTitle', { defaultValue: 'Organization Information' })
            }
            subtitle={
              editing
                ? t('org.profile.editSubtitle', { defaultValue: 'Update your organization name and contact details' })
                : t('org.profile.detailsSubtitle', { defaultValue: 'Verified organization profile stored in PostgreSQL' })
            }
            icon={Building2}
          >
            {editing ? (
              <OrganizationAccountForm
                profile={profile}
                showCancel
                onCancel={() => setEditing(false)}
                onUpdated={(updated) => {
                  setProfile(updated);
                  setEditing(false);
                }}
              />
            ) : (
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-sm">
                <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-4">
                  <p className="text-xs font-bold uppercase tracking-wider text-slate-500">
                    {t('org.profile.fields.organizationName', { defaultValue: 'Organization Name' })}
                  </p>
                  <p className="mt-1 font-semibold text-slate-900">{profile?.organizationName || '—'}</p>
                </div>

                <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-4">
                  <p className="text-xs font-bold uppercase tracking-wider text-slate-500">
                    {t('org.profile.fields.organizationEmail', { defaultValue: 'Organization Email' })}
                  </p>
                  <p className="mt-1 font-semibold text-slate-900 break-all">{profile?.email || '—'}</p>
                </div>

                <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-4">
                  <p className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
                    <Briefcase className="h-3.5 w-3.5 text-emerald-600" />
                    {t('org.profile.fields.industry', { defaultValue: 'Industry' })}
                  </p>
                  <p className="mt-1 font-medium text-slate-800">{profile?.industry || '—'}</p>
                </div>

                <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-4">
                  <p className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
                    <Mail className="h-3.5 w-3.5 text-emerald-600" />
                    {t('org.profile.fields.contactEmail', { defaultValue: 'Contact Email' })}
                  </p>
                  <p className="mt-1 font-medium text-slate-800 break-all">{profile?.contactEmail || '—'}</p>
                </div>

                <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-4">
                  <p className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
                    <Phone className="h-3.5 w-3.5 text-emerald-600" />
                    {t('org.profile.fields.contactPhone', { defaultValue: 'Contact Phone' })}
                  </p>
                  <p className="mt-1 font-medium text-slate-800">{profile?.contactPhone || '—'}</p>
                </div>

                <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-4">
                  <p className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
                    <Globe className="h-3.5 w-3.5 text-emerald-600" />
                    {t('org.profile.fields.website', { defaultValue: 'Website' })}
                  </p>
                  <p className="mt-1 font-medium text-slate-800 break-all">{profile?.website || '—'}</p>
                </div>

                <div className="sm:col-span-2 rounded-xl border border-slate-200 bg-slate-50/70 p-4">
                  <p className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
                    <MapPin className="h-3.5 w-3.5 text-emerald-600" />
                    {t('org.profile.fields.address', { defaultValue: 'Office Address' })}
                  </p>
                  <p className="mt-1 font-medium text-slate-800">{profile?.address || '—'}</p>
                </div>
              </div>
            )}
          </Card>
        </div>
      </div>

      {/* Confirm Logo Removal Modal */}
      {confirmRemoveLogoOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4 backdrop-blur-sm">
          <div className="w-full max-w-md rounded-2xl bg-white p-6 shadow-2xl border border-slate-200 space-y-4">
            <h3 className="text-lg font-bold text-slate-900">
              {t('org.profile.logo.confirmRemoveTitle', { defaultValue: 'Remove Organization Logo?' })}
            </h3>
            <p className="text-sm text-slate-600">
              {t('org.profile.logo.confirmRemoveDesc', {
                defaultValue: 'Your organization profile and sidebar will revert to the default emblem until you upload a new logo.',
              })}
            </p>
            <div className="flex justify-end gap-3 pt-2">
              <Button
                type="button"
                variant="outline"
                onClick={() => setConfirmRemoveLogoOpen(false)}
                disabled={uploadingLogo}
              >
                {t('common.cancel', { defaultValue: 'Cancel' })}
              </Button>
              <Button
                type="button"
                variant="primary"
                onClick={handleRemoveLogo}
                isLoading={uploadingLogo}
              >
                {t('org.profile.logo.remove', { defaultValue: 'Remove' })}
              </Button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

export default OrgProfilePage;
