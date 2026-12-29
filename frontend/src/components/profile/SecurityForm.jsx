import React, { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Eye,
  EyeOff,
  Lock,
  AlertCircle,
  CheckCircle2,
  Mail,
  ShieldCheck,
  Building2,
  LogOut,
  AlertTriangle,
} from 'lucide-react';
import Button from '../common/Button';
import { userService } from '../../services/userService';
import { useNotification } from '../../context/NotificationContext';

const SecurityForm = ({ user, onLogout }) => {
  const { t } = useTranslation();
  const { showNotification } = useNotification();
  const [form, setForm] = useState({ currentPassword: '', newPassword: '', confirmPassword: '' });
  const [visible, setVisible] = useState({});
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [successMsg, setSuccessMsg] = useState('');

  const update = (field) => (event) => {
    setForm((current) => ({ ...current, [field]: event.target.value }));
    if (error) setError('');
    if (successMsg) setSuccessMsg('');
  };
  const toggle = (field) => setVisible((current) => ({ ...current, [field]: !current[field] }));

  const hasMinLength = form.newPassword.length >= 8 && form.newPassword.length <= 72;
  const hasLetter = /[A-Za-z]/.test(form.newPassword);
  const hasNumber = /\d/.test(form.newPassword);
  const matchesConfirm = form.confirmPassword.length > 0 && form.newPassword === form.confirmPassword;

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (!hasMinLength) {
      return setError(t('profile.passwordMinLength', { defaultValue: 'New password must be between 8 and 72 characters long.' }));
    }
    if (!hasLetter || !hasNumber) {
      return setError(t('profile.security.passwordMixError', { defaultValue: 'New password must include both letters and numbers.' }));
    }
    if (form.newPassword !== form.confirmPassword) {
      return setError(t('profile.passwordsDoNotMatch', { defaultValue: 'New passwords do not match.' }));
    }

    setError('');
    setSuccessMsg('');
    setIsSubmitting(true);
    try {
      await userService.changePassword(form);
      setForm({ currentPassword: '', newPassword: '', confirmPassword: '' });
      const msg = t('profile.passwordUpdatedSuccess', { defaultValue: 'Password updated successfully!' });
      setSuccessMsg(msg);
      showNotification(msg, 'success');
    } catch (err) {
      const status = err.response?.status;
      const serverMessage = err.response?.data?.detail || err.response?.data?.message;
      if (status === 400 && serverMessage) {
        if (serverMessage === 'Current password is incorrect') {
          setError(t('profile.currentPasswordIncorrect', { defaultValue: 'Current password is incorrect.' }));
        } else if (serverMessage === 'New passwords do not match') {
          setError(t('profile.passwordsDoNotMatch', { defaultValue: 'New password and confirmation do not match.' }));
        } else {
          setError(serverMessage);
        }
      } else if (status === 401) {
        setError(t('profile.sessionExpired', { defaultValue: 'Your session has expired. Please sign in again.' }));
      } else if (status === 403) {
        setError(t('profile.notAuthorized', { defaultValue: 'You are not authorized to change this password.' }));
      } else if (!err.response) {
        setError(t('profile.networkError', { defaultValue: 'Unable to connect to the server. Please try again.' }));
      } else {
        setError(t('common.error', { defaultValue: 'Something went wrong. Please try again later.' }));
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  const renderPasswordInput = (label, name, placeholder) => (
    <div>
      <label htmlFor={`sec-${name}`} className="block text-xs font-semibold text-slate-700 mb-1.5">
        {label} <span className="text-rose-500">*</span>
      </label>
      <div className="relative">
        <input
          id={`sec-${name}`}
          required
          type={visible[name] ? 'text' : 'password'}
          placeholder={placeholder}
          value={form[name]}
          onChange={update(name)}
          className="w-full px-3.5 py-2.5 pr-10 bg-white border border-slate-300/90 rounded-xl text-sm text-slate-800 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-emerald-500/30 focus:border-emerald-500 transition-all"
        />
        <button
          type="button"
          aria-label={t('profile.security.toggleVisibility', { label, defaultValue: `Toggle ${label} visibility` })}
          onClick={() => toggle(name)}
          className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600 transition-colors"
        >
          {visible[name] ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
        </button>
      </div>
    </div>
  );

  const reqItem = (met, label) => (
    <div
      className={`inline-flex items-center gap-1.5 text-[11px] font-medium px-2.5 py-1 rounded-full border ${
        met
          ? 'bg-emerald-50 text-emerald-800 border-emerald-200'
          : 'bg-slate-50 text-slate-500 border-slate-200'
      }`}
    >
      <CheckCircle2 className={`w-3.5 h-3.5 ${met ? 'text-emerald-600' : 'text-slate-300'}`} />
      <span>{label}</span>
    </div>
  );

  const isActive = user?.active !== false;

  return (
    <div className="space-y-6">
      {/* Account Summary Card */}
      <div className="bg-white rounded-2xl border border-slate-200/90 shadow-sm overflow-hidden">
        <div className="px-6 py-4 border-b border-slate-100 flex items-center gap-3">
          <div className="p-2 rounded-xl bg-emerald-50 text-emerald-700 border border-emerald-100 flex-shrink-0">
            <ShieldCheck className="w-5 h-5" />
          </div>
          <div>
            <h2 className="text-base font-bold text-slate-900 tracking-tight">
              {t('profile.security.accountOverviewTitle', { defaultValue: 'Account Overview' })}
            </h2>
            <p className="text-xs text-slate-500 mt-0.5">
              {t('profile.security.accountOverviewDesc', { defaultValue: 'Registered sign-in identity and current account standing.' })}
            </p>
          </div>
        </div>

        <div className="p-6 space-y-4">
          {user?.mustChangePassword && (
            <div className="p-3.5 rounded-xl bg-amber-50 border border-amber-200 text-amber-900 text-xs flex items-start gap-2.5">
              <AlertTriangle className="w-4 h-4 text-amber-600 flex-shrink-0 mt-0.5" />
              <span>
                {t('profile.security.tempPasswordWarning', {
                  defaultValue: 'You are currently using a temporary password. Please update your password below to secure your account.',
                })}
              </span>
            </div>
          )}

          <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
            <div className="p-4 rounded-xl bg-slate-50/80 border border-slate-200/70">
              <div className="flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                <Mail className="w-3.5 h-3.5 text-emerald-600" />
                <span>{t('profile.security.registeredEmail', { defaultValue: 'Registered Email' })}</span>
              </div>
              <p className="text-sm font-semibold text-slate-900 mt-1.5 truncate">{user?.email || '—'}</p>
            </div>

            <div className="p-4 rounded-xl bg-slate-50/80 border border-slate-200/70">
              <div className="flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                <ShieldCheck className="w-3.5 h-3.5 text-emerald-600" />
                <span>{t('profile.security.accountStatus', { defaultValue: 'Account Status' })}</span>
              </div>
              <div className="mt-1.5 flex items-center gap-2">
                <span
                  className={`inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-xs font-semibold border ${
                    isActive
                      ? 'bg-emerald-50 text-emerald-800 border-emerald-200'
                      : 'bg-slate-100 text-slate-600 border-slate-200'
                  }`}
                >
                  <span className={`w-1.5 h-1.5 rounded-full ${isActive ? 'bg-emerald-500' : 'bg-slate-400'}`} />
                  {isActive ? t('common.active') : t('common.inactive')}
                </span>
                <span className="text-xs font-semibold text-slate-500 uppercase">
                  {user?.role || 'USER'}
                </span>
              </div>
            </div>

            <div className="p-4 rounded-xl bg-slate-50/80 border border-slate-200/70">
              <div className="flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                <Building2 className="w-3.5 h-3.5 text-emerald-600" />
                <span>{t('profile.security.accountType', { defaultValue: 'Account Type' })}</span>
              </div>
              <p className="text-sm font-semibold text-slate-900 mt-1.5 truncate">
                {user?.organizationName
                  ? `${t('profile.organizationBadge', { defaultValue: 'Organization' })}: ${user.organizationName}`
                  : t('profile.security.individualAccount', { defaultValue: 'Individual Account' })}
              </p>
            </div>
          </div>
        </div>
      </div>

      {/* Password Management Card */}
      <div className="bg-white rounded-2xl border border-slate-200/90 shadow-sm overflow-hidden">
        <div className="px-6 py-4 border-b border-slate-100 flex items-center gap-3">
          <div className="p-2 rounded-xl bg-emerald-50 text-emerald-700 border border-emerald-100 flex-shrink-0">
            <Lock className="w-5 h-5" />
          </div>
          <div>
            <h2 className="text-base font-bold text-slate-900 tracking-tight">
              {t('profile.securitySettings')}
            </h2>
            <p className="text-xs text-slate-500 mt-0.5">
              {t('profile.security.passwordSubtitle', { defaultValue: 'Update your password regularly to keep your account protected.' })}
            </p>
          </div>
        </div>

        <form onSubmit={handleSubmit} className="p-6 space-y-5">
          {error && (
            <div className="p-3.5 rounded-xl bg-rose-50 border border-rose-200 text-rose-700 text-xs font-medium flex items-start gap-2.5">
              <AlertCircle className="w-4 h-4 flex-shrink-0 mt-0.5" />
              <span>{error}</span>
            </div>
          )}

          {successMsg && !error && (
            <div className="p-3.5 rounded-xl bg-emerald-50 border border-emerald-200 text-emerald-800 text-xs font-medium flex items-start gap-2.5">
              <CheckCircle2 className="w-4 h-4 flex-shrink-0 mt-0.5 text-emerald-600" />
              <span>{successMsg}</span>
            </div>
          )}

          <div className="grid grid-cols-1 md:grid-cols-2 gap-5">
            <div className="md:col-span-2 lg:col-span-1">
              {renderPasswordInput(
                t('profile.form.currentPassword'),
                'currentPassword',
                t('profile.security.currentPasswordPlaceholder', { defaultValue: 'Enter current password' })
              )}
            </div>
            <div className="hidden lg:block" />
            {renderPasswordInput(
              t('profile.form.newPassword'),
              'newPassword',
              t('profile.security.newPasswordPlaceholder', { defaultValue: 'Create a strong password' })
            )}
            {renderPasswordInput(
              t('profile.form.confirmNewPassword'),
              'confirmPassword',
              t('profile.security.confirmPasswordPlaceholder', { defaultValue: 'Re-enter new password' })
            )}
          </div>

          {/* Live Password Requirements */}
          <div className="flex flex-wrap gap-2 pt-1">
            {reqItem(hasMinLength, t('profile.security.reqLength', { defaultValue: '8–72 characters' }))}
            {reqItem(hasLetter, t('profile.security.reqLetter', { defaultValue: 'At least one letter' }))}
            {reqItem(hasNumber, t('profile.security.reqNumber', { defaultValue: 'At least one number' }))}
            {reqItem(matchesConfirm, t('profile.security.reqMatch', { defaultValue: 'Passwords match' }))}
          </div>

          <div className="pt-4 border-t border-slate-100 flex flex-col-reverse sm:flex-row sm:items-center justify-between gap-3">
            {onLogout ? (
              <button
                type="button"
                onClick={onLogout}
                className="inline-flex items-center justify-center sm:justify-start gap-1.5 text-xs font-semibold text-rose-600 hover:text-rose-700 transition-colors py-1"
              >
                <LogOut className="w-3.5 h-3.5" />
                <span>{t('profile.security.signOutSession', { defaultValue: 'Sign out of this session' })}</span>
              </button>
            ) : (
              <div />
            )}

            <Button
              type="submit"
              variant="primary"
              isLoading={isSubmitting}
              disabled={isSubmitting}
              className="justify-center sm:min-w-[160px]"
            >
              {t('profile.form.updatePassword')}
            </Button>
          </div>
        </form>
      </div>
    </div>
  );
};

export default SecurityForm;
