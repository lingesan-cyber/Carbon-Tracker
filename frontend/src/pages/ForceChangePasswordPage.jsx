import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  AlertCircle,
  CheckCircle2,
  Eye,
  EyeOff,
  Leaf,
  Lock,
  LogOut,
  ShieldCheck,
} from 'lucide-react';
import Button from '../components/common/Button';
import LanguageSelector from '../components/common/LanguageSelector';
import { useAuth } from '../context/AuthContext';
import { useNotification } from '../context/NotificationContext';
import { userService } from '../services/userService';

const ForceChangePasswordPage = () => {
  const { t } = useTranslation();
  const { user, updateUser, logout } = useAuth();
  const { showNotification } = useNotification();
  const navigate = useNavigate();

  const [form, setForm] = useState({
    currentPassword: '',
    newPassword: '',
    confirmPassword: '',
  });
  const [visible, setVisible] = useState({});
  const [error, setError] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);

  const toggle = (field) => setVisible((prev) => ({ ...prev, [field]: !prev[field] }));

  const hasLength = form.newPassword.length >= 8;
  const hasLetter = /[A-Za-z]/.test(form.newPassword);
  const hasNumber = /\d/.test(form.newPassword);
  const matches = form.newPassword.length > 0 && form.newPassword === form.confirmPassword;

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    if (!form.currentPassword) {
      setError(t('auth.forceChange.currentRequired', { defaultValue: 'Please enter your temporary password.' }));
      return;
    }
    if (!hasLength || !hasLetter || !hasNumber) {
      setError(t('auth.forceChange.strengthError', {
        defaultValue: 'New password must be at least 8 characters and include letters and numbers.',
      }));
      return;
    }
    if (form.newPassword === form.currentPassword) {
      setError(t('auth.forceChange.samePassword', {
        defaultValue: 'New password must be different from your temporary password.',
      }));
      return;
    }
    if (!matches) {
      setError(t('profile.passwordsDoNotMatch', { defaultValue: 'New passwords do not match.' }));
      return;
    }

    try {
      setIsSubmitting(true);
      await userService.changePassword(form);
      updateUser({ mustChangePassword: false });
      showNotification(
        t('auth.forceChange.success', {
          defaultValue: 'Password updated! Welcome to Carbon Tracker.',
        }),
        'success'
      );
      navigate('/dashboard', { replace: true });
    } catch (err) {
      const msg = err.response?.data?.message || t('common.error', { defaultValue: 'Unable to update password.' });
      setError(msg);
      showNotification(msg, 'error');
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleSignOut = () => {
    logout();
    navigate('/login', { replace: true });
  };

  const renderInput = (label, name, placeholder) => (
    <div>
      <label className="mb-1.5 block text-xs font-bold uppercase tracking-wider text-slate-700">
        {label}
      </label>
      <div className="relative">
        <input
          type={visible[name] ? 'text' : 'password'}
          required
          value={form[name]}
          onChange={(e) => setForm((prev) => ({ ...prev, [name]: e.target.value }))}
          placeholder={placeholder}
          className="w-full rounded-xl border border-slate-300 bg-slate-50 px-3.5 py-2.5 pr-10 text-sm text-slate-900 focus:bg-white focus:outline-none focus:ring-2 focus:ring-emerald-500"
        />
        <button
          type="button"
          onClick={() => toggle(name)}
          className="absolute right-3 top-2.5 text-slate-500 hover:text-slate-700"
          aria-label={t('common.toggleLabel', { label })}
        >
          {visible[name] ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
        </button>
      </div>
    </div>
  );

  return (
    <div className="min-h-screen bg-slate-50 flex flex-col justify-center py-12 px-4 sm:px-6 lg:px-8 relative">
      <div className="absolute top-6 left-6 right-6 flex items-center justify-between">
        <div className="flex items-center gap-2.5">
          <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-tr from-emerald-600 to-teal-500 text-white shadow-sm">
            <Leaf className="h-5 w-5 -rotate-12" />
          </div>
          <span className="font-bold text-slate-900">{t('app.name')}</span>
        </div>
        <div className="flex items-center gap-3">
          <LanguageSelector />
          <Button type="button" variant="outline" size="sm" icon={LogOut} onClick={handleSignOut}>
            {t('nav.signOut', { defaultValue: 'Sign Out' })}
          </Button>
        </div>
      </div>

      <div className="mx-auto w-full max-w-md mt-12 rounded-2xl border border-slate-200 bg-white p-6 sm:p-8 shadow-xl space-y-6 animate-fade-in">
        <div className="text-center space-y-2">
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-emerald-50 text-emerald-700 border border-emerald-200">
            <ShieldCheck className="h-6 w-6" />
          </div>
          <h1 className="text-2xl font-extrabold tracking-tight text-slate-900">
            {t('auth.forceChange.title', { defaultValue: 'Create Your New Password' })}
          </h1>
          <p className="text-xs sm:text-sm text-slate-600">
            {t('auth.forceChange.subtitle', {
              email: user?.email || '',
              defaultValue: `For your security, please replace your temporary password for ${user?.email || 'your account'} before accessing your dashboard.`,
            })}
          </p>
        </div>

        <form onSubmit={handleSubmit} className="space-y-4">
          {error && (
            <div className="flex items-center gap-2 rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs text-rose-700">
              <AlertCircle className="h-4 w-4 flex-shrink-0" />
              <span>{error}</span>
            </div>
          )}

          {renderInput(
            t('auth.forceChange.tempPassword', { defaultValue: 'Temporary Password' }),
            'currentPassword',
            t('auth.forceChange.tempPasswordPlaceholder', { defaultValue: 'Enter the temporary password from your email' })
          )}

          {renderInput(
            t('profile.form.newPassword', { defaultValue: 'New Password' }),
            'newPassword',
            t('auth.forceChange.newPasswordPlaceholder', { defaultValue: 'Minimum 8 characters with letters and numbers' })
          )}

          {renderInput(
            t('profile.form.confirmNewPassword', { defaultValue: 'Confirm New Password' }),
            'confirmPassword',
            t('auth.forceChange.confirmPlaceholder', { defaultValue: 'Re-enter your new password' })
          )}

          <div className="rounded-xl border border-slate-200 bg-slate-50/80 p-3 space-y-1.5 text-xs">
            <div className={`flex items-center gap-2 ${hasLength ? 'text-emerald-700 font-semibold' : 'text-slate-500'}`}>
              <CheckCircle2 className="h-3.5 w-3.5" />
              <span>{t('auth.forceChange.ruleLength', { defaultValue: 'At least 8 characters' })}</span>
            </div>
            <div className={`flex items-center gap-2 ${hasLetter && hasNumber ? 'text-emerald-700 font-semibold' : 'text-slate-500'}`}>
              <CheckCircle2 className="h-3.5 w-3.5" />
              <span>{t('auth.forceChange.ruleMix', { defaultValue: 'Contains both letters and numbers' })}</span>
            </div>
            <div className={`flex items-center gap-2 ${matches ? 'text-emerald-700 font-semibold' : 'text-slate-500'}`}>
              <CheckCircle2 className="h-3.5 w-3.5" />
              <span>{t('auth.forceChange.ruleMatch', { defaultValue: 'Passwords match' })}</span>
            </div>
          </div>

          <Button type="submit" variant="primary" icon={Lock} isLoading={isSubmitting} className="w-full justify-center">
            {t('auth.forceChange.submit', { defaultValue: 'Set Password & Continue' })}
          </Button>
        </form>
      </div>
    </div>
  );
};

export default ForceChangePasswordPage;
