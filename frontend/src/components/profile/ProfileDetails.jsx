import React, { useMemo } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Mail,
  MapPin,
  Building2,
  Pencil,
  LogOut,
  CheckCircle2,
  ShieldCheck,
} from 'lucide-react';
import Button from '../common/Button';

const getInitials = (name) => {
  if (!name || typeof name !== 'string') return 'U';
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return 'U';
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
};

const isFieldFilled = (value) => {
  if (value === null || value === undefined) return false;
  if (typeof value === 'string') return value.trim().length > 0;
  return true;
};

const ProfileDetails = ({ user, onEditProfile, onLogout }) => {
  const { t } = useTranslation();

  const completion = useMemo(() => {
    const fields = [
      user?.name,
      user?.email,
      user?.city,
      user?.country,
      user?.householdSize,
      user?.preferredTransportationMode,
      user?.preferredDietType,
      user?.targetCarbonReductionPercentage,
      user?.sustainabilityGoal,
    ];
    const completed = fields.filter(isFieldFilled).length;
    const total = fields.length;
    const percent = Math.round((completed / total) * 100);
    return { completed, total, percent };
  }, [user]);

  const locationLabel = [user?.city, user?.country].filter(Boolean).join(', ');
  const isActive = user?.active !== false;
  const roleLabel = user?.role ? String(user.role).toUpperCase() : 'USER';

  return (
    <div className="bg-white rounded-2xl border border-slate-200/90 shadow-sm overflow-hidden">
      {/* Subtle Top Brand Accent */}
      <div className="h-1.5 w-full bg-gradient-to-r from-emerald-700 via-emerald-500 to-teal-500" />

      <div className="p-5 sm:p-6 flex flex-col xl:flex-row xl:items-center justify-between gap-5">
        {/* Left: Avatar + Primary Identity */}
        <div className="flex flex-col sm:flex-row items-start sm:items-center gap-4 min-w-0">
          <div className="w-16 h-16 sm:w-[72px] sm:h-[72px] rounded-2xl bg-gradient-to-br from-emerald-700 via-emerald-600 to-teal-500 flex items-center justify-center text-white text-2xl font-extrabold shadow-sm ring-4 ring-emerald-50 flex-shrink-0 select-none">
            {getInitials(user?.name)}
          </div>

          <div className="min-w-0 space-y-1.5">
            <div className="flex flex-wrap items-center gap-2">
              <h1 className="text-xl sm:text-2xl font-bold text-slate-900 tracking-tight truncate">
                {user?.name || t('nav.profile')}
              </h1>
              <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-md bg-slate-100 text-slate-700 border border-slate-200 text-[11px] font-bold uppercase tracking-wider">
                <ShieldCheck className="w-3 h-3 text-emerald-600" />
                {roleLabel}
              </span>
              <span
                className={`inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-[11px] font-semibold border ${
                  isActive
                    ? 'bg-emerald-50 text-emerald-800 border-emerald-200'
                    : 'bg-slate-100 text-slate-600 border-slate-200'
                }`}
              >
                <span
                  className={`w-1.5 h-1.5 rounded-full ${
                    isActive ? 'bg-emerald-500' : 'bg-slate-400'
                  }`}
                />
                {isActive ? t('common.active') : t('common.inactive')}
              </span>
            </div>

            <div className="flex flex-wrap items-center gap-x-4 gap-y-1.5 text-xs text-slate-500">
              <span className="inline-flex items-center gap-1.5 min-w-0">
                <Mail className="w-3.5 h-3.5 text-emerald-600 flex-shrink-0" />
                <span className="truncate">{user?.email || '—'}</span>
              </span>

              <span className="inline-flex items-center gap-1.5">
                <MapPin className="w-3.5 h-3.5 text-emerald-600 flex-shrink-0" />
                <span>{locationLabel || t('profile.locationNotSet', { defaultValue: 'Location not set' })}</span>
              </span>

              {user?.organizationName && (
                <span className="inline-flex items-center gap-1.5 px-2 py-0.5 rounded-md bg-emerald-50 text-emerald-800 border border-emerald-200/80 font-semibold">
                  <Building2 className="w-3.5 h-3.5 text-emerald-600 flex-shrink-0" />
                  <span className="truncate">
                    {t('profile.organizationBadge', { defaultValue: 'Organization' })}: {user.organizationName}
                  </span>
                </span>
              )}
            </div>
          </div>
        </div>

        {/* Right: Profile Completion + Actions */}
        <div className="flex flex-col sm:flex-row xl:items-center gap-4 pt-4 xl:pt-0 border-t xl:border-t-0 border-slate-100 flex-shrink-0">
          {/* Profile Completion Meter */}
          <div className="min-w-[200px] sm:min-w-[220px] p-3.5 rounded-xl bg-slate-50/80 border border-slate-200/70">
            <div className="flex items-center justify-between gap-2 text-xs mb-1.5">
              <span className="font-semibold text-slate-700 inline-flex items-center gap-1.5">
                <CheckCircle2 className="w-3.5 h-3.5 text-emerald-600" />
                {t('profile.completionTitle', { defaultValue: 'Profile completion' })}
              </span>
              <span className="font-extrabold text-emerald-700">{completion.percent}%</span>
            </div>
            <div className="w-full h-2 rounded-full bg-slate-200/80 overflow-hidden">
              <div
                className="h-full rounded-full bg-gradient-to-r from-emerald-600 to-teal-500 transition-all duration-300"
                style={{ width: `${Math.max(4, completion.percent)}%` }}
              />
            </div>
            <p className="text-[11px] text-slate-500 mt-1.5">
              {completion.completed === completion.total
                ? t('profile.allFieldsCompleted', { defaultValue: 'All profile fields completed' })
                : t('profile.fieldsCompletedCount', {
                    completed: completion.completed,
                    total: completion.total,
                    defaultValue: `${completion.completed} of ${completion.total} fields completed`,
                  })}
            </p>
          </div>

          {/* Primary & Secondary Actions */}
          <div className="flex flex-col sm:flex-row items-stretch sm:items-center gap-2.5">
            {onEditProfile && (
              <Button
                variant="primary"
                size="sm"
                icon={Pencil}
                onClick={onEditProfile}
                className="justify-center whitespace-nowrap"
              >
                {t('profile.editProfileBtn', { defaultValue: 'Edit Profile' })}
              </Button>
            )}
            {onLogout && (
              <Button
                variant="outline"
                size="sm"
                icon={LogOut}
                onClick={onLogout}
                className="justify-center whitespace-nowrap text-slate-700 hover:text-rose-700 hover:border-rose-300 hover:bg-rose-50"
              >
                {t('nav.signOut')}
              </Button>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};

export default ProfileDetails;
