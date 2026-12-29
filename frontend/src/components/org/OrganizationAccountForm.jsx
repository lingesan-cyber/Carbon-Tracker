import React, { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { AlertCircle, Save, X } from 'lucide-react';
import Button from '../common/Button';
import organizationService from '../../services/organizationService';
import { useAuth } from '../../context/AuthContext';
import { useNotification } from '../../context/NotificationContext';

const OrganizationAccountForm = ({
  profile,
  onUpdated,
  onCancel,
  showCancel = false,
}) => {
  const { t } = useTranslation();
  const { updateUser } = useAuth();
  const { showNotification } = useNotification();
  const [form, setForm] = useState({
    organizationName: '',
    contactEmail: '',
    contactPhone: '',
    website: '',
    address: '',
    industry: '',
  });
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    setForm({
      organizationName: profile?.organizationName || profile?.name || '',
      contactEmail: profile?.contactEmail || '',
      contactPhone: profile?.contactPhone || '',
      website: profile?.website || '',
      address: profile?.address || '',
      industry: profile?.industry || '',
    });
  }, [profile]);

  const setField = (key) => (e) => {
    setForm((prev) => ({ ...prev, [key]: e.target.value }));
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    const trimmedName = form.organizationName.trim();
    if (trimmedName.length < 2 || trimmedName.length > 150) {
      setError(t('org.profile.validation.nameLength', {
        defaultValue: 'Organization name must be between 2 and 150 characters.',
      }));
      return;
    }

    const trimmedEmail = form.contactEmail.trim();
    if (trimmedEmail && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmedEmail)) {
      setError(t('org.profile.validation.contactEmail', {
        defaultValue: 'Please enter a valid contact email address.',
      }));
      return;
    }

    try {
      setSaving(true);
      setError('');
      const updated = await organizationService.updateProfile({
        organizationName: trimmedName,
        contactEmail: trimmedEmail || null,
        contactPhone: form.contactPhone.trim() || null,
        website: form.website.trim() || null,
        address: form.address.trim() || null,
        industry: form.industry.trim() || null,
      });
      updateUser(updated);
      showNotification(
        t('org.profile.messages.updatedSuccess', { defaultValue: 'Organization profile updated successfully.' }),
        'success'
      );
      if (onUpdated) onUpdated(updated);
    } catch (err) {
      const msg = err.response?.data?.message || t('common.error');
      setError(msg);
      showNotification(msg, 'error');
    } finally {
      setSaving(false);
    }
  };

  const inputClass =
    'w-full rounded-xl border border-slate-300 bg-slate-50 px-3.5 py-2.5 text-sm font-medium text-slate-800 focus:bg-white focus:outline-none focus:ring-2 focus:ring-emerald-500';
  const labelClass = 'mb-1.5 block text-xs font-bold uppercase tracking-wider text-slate-700';

  return (
    <form onSubmit={handleSubmit} className="space-y-4">
      {error && (
        <div className="flex items-center gap-2 rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs text-rose-700">
          <AlertCircle className="h-4 w-4 flex-shrink-0" />
          <span>{error}</span>
        </div>
      )}

      <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
        <div>
          <label className={labelClass}>
            {t('org.profile.fields.organizationName', { defaultValue: 'Organization Name' })} *
          </label>
          <input
            type="text"
            required
            maxLength={150}
            value={form.organizationName}
            onChange={setField('organizationName')}
            className={inputClass}
          />
        </div>

        <div>
          <label className={labelClass}>
            {t('org.profile.fields.industry', { defaultValue: 'Industry' })}
          </label>
          <input
            type="text"
            maxLength={100}
            placeholder={t('org.profile.placeholders.industry', { defaultValue: 'e.g. Clean Technology' })}
            value={form.industry}
            onChange={setField('industry')}
            className={inputClass}
          />
        </div>

        <div>
          <label className={labelClass}>
            {t('org.profile.fields.contactEmail', { defaultValue: 'Contact Email' })}
          </label>
          <input
            type="email"
            maxLength={255}
            placeholder={t('org.profile.placeholders.contactEmail', { defaultValue: 'sustainability@company.com' })}
            value={form.contactEmail}
            onChange={setField('contactEmail')}
            className={inputClass}
          />
        </div>

        <div>
          <label className={labelClass}>
            {t('org.profile.fields.contactPhone', { defaultValue: 'Contact Phone' })}
          </label>
          <input
            type="text"
            maxLength={40}
            placeholder="+1 (555) 234-5678"
            value={form.contactPhone}
            onChange={setField('contactPhone')}
            className={inputClass}
          />
        </div>

        <div>
          <label className={labelClass}>
            {t('org.profile.fields.website', { defaultValue: 'Website' })}
          </label>
          <input
            type="text"
            maxLength={255}
            placeholder="https://company.com"
            value={form.website}
            onChange={setField('website')}
            className={inputClass}
          />
        </div>

        <div>
          <label className={labelClass}>
            {t('org.profile.fields.address', { defaultValue: 'Office Address' })}
          </label>
          <input
            type="text"
            maxLength={255}
            placeholder={t('org.profile.placeholders.address', { defaultValue: 'City, State, Country' })}
            value={form.address}
            onChange={setField('address')}
            className={inputClass}
          />
        </div>
      </div>

      <div className="flex flex-wrap items-center justify-end gap-3 pt-2">
        {showCancel && onCancel && (
          <Button type="button" variant="outline" icon={X} onClick={onCancel} disabled={saving}>
            {t('common.cancel', { defaultValue: 'Cancel' })}
          </Button>
        )}
        <Button type="submit" variant="primary" icon={Save} isLoading={saving}>
          {t('org.profile.actions.saveChanges', { defaultValue: 'Save Changes' })}
        </Button>
      </div>
    </form>
  );
};

export default OrganizationAccountForm;
