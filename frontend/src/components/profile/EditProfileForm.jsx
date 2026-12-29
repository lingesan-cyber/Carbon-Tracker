import React, { useEffect, useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  UserCheck,
  Leaf,
  AlertCircle,
  Save,
  Info,
  Car,
  Utensils,
  Target,
  CheckCircle2,
} from 'lucide-react';
import Button from '../common/Button';
import { userService } from '../../services/userService';
import { useAuth } from '../../context/AuthContext';
import { useNotification } from '../../context/NotificationContext';

const TRANSPORT_SUGGESTION_KEYS = [
  { key: 'publicTransit', fallback: 'Public transit' },
  { key: 'electricVehicle', fallback: 'Electric vehicle' },
  { key: 'bicycle', fallback: 'Bicycle' },
  { key: 'walking', fallback: 'Walking' },
  { key: 'carpool', fallback: 'Carpool' },
  { key: 'twoWheeler', fallback: 'Two-wheeler' },
  { key: 'petrolCar', fallback: 'Petrol car' },
];

const DIET_SUGGESTION_KEYS = [
  { key: 'vegan', fallback: 'Vegan' },
  { key: 'vegetarian', fallback: 'Vegetarian' },
  { key: 'plantForward', fallback: 'Plant-forward' },
  { key: 'pescatarian', fallback: 'Pescatarian' },
  { key: 'flexitarian', fallback: 'Flexitarian' },
  { key: 'omnivore', fallback: 'Omnivore' },
];

const buildFormState = (user) => ({
  name: user?.name || '',
  email: user?.email || '',
  city: user?.city || '',
  country: user?.country || '',
  preferredTransportationMode: user?.preferredTransportationMode || '',
  preferredDietType: user?.preferredDietType || '',
  householdSize: user?.householdSize ?? '',
  sustainabilityGoal: user?.sustainabilityGoal || '',
  targetCarbonReductionPercentage: user?.targetCarbonReductionPercentage ?? '',
});

const EditProfileForm = ({
  user,
  mode = 'personal', // 'personal' | 'sustainability'
  onUpdated,
  autoFocusFieldRef = null,
}) => {
  const { t } = useTranslation();
  const { updateUser } = useAuth();
  const { showNotification } = useNotification();

  const [form, setForm] = useState(() => buildFormState(user));
  const [baseline, setBaseline] = useState(() => buildFormState(user));
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [successMsg, setSuccessMsg] = useState('');

  useEffect(() => {
    const next = buildFormState(user);
    setForm(next);
    setBaseline(next);
    setError('');
  }, [user]);

  const setField = (field) => (event) => {
    const value = event.target.value;
    setForm((current) => ({ ...current, [field]: value }));
    if (successMsg) setSuccessMsg('');
    if (error) setError('');
  };

  const isDirty = useMemo(() => {
    const keys = mode === 'personal'
      ? ['name', 'email', 'city', 'country', 'householdSize']
      : ['preferredTransportationMode', 'preferredDietType', 'targetCarbonReductionPercentage', 'sustainabilityGoal'];
    return keys.some((k) => String(form[k] ?? '') !== String(baseline[k] ?? ''));
  }, [form, baseline, mode]);

  const emailChanged = form.email.trim().toLowerCase() !== String(baseline.email || '').trim().toLowerCase();

  const handleReset = () => {
    setForm(baseline);
    setError('');
    setSuccessMsg('');
  };

  const validate = () => {
    if (!form.name.trim()) {
      return t('profile.validation.nameRequired', { defaultValue: 'Full name is required.' });
    }
    if (!form.email.trim() || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())) {
      return t('profile.validation.invalidEmail', { defaultValue: 'Please enter a valid email address.' });
    }
    if (form.householdSize !== '') {
      const size = Number(form.householdSize);
      if (!Number.isInteger(size) || size < 1 || size > 100) {
        return t('profile.validation.householdRange', { defaultValue: 'Household size must be a whole number between 1 and 100.' });
      }
    }
    if (form.targetCarbonReductionPercentage !== '') {
      const pct = Number(form.targetCarbonReductionPercentage);
      if (Number.isNaN(pct) || pct < 0 || pct > 100) {
        return t('profile.validation.targetRange', { defaultValue: 'Target carbon reduction must be between 0% and 100%.' });
      }
    }
    return '';
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    const validationError = validate();
    if (validationError) {
      setError(validationError);
      return;
    }

    setError('');
    setSuccessMsg('');
    setIsSubmitting(true);
    try {
      const payload = {
        name: form.name.trim(),
        email: form.email.trim(),
        city: form.city.trim(),
        country: form.country.trim(),
        preferredTransportationMode: form.preferredTransportationMode.trim(),
        preferredDietType: form.preferredDietType.trim(),
        householdSize: form.householdSize === '' ? null : Number(form.householdSize),
        sustainabilityGoal: form.sustainabilityGoal.trim(),
        targetCarbonReductionPercentage:
          form.targetCarbonReductionPercentage === ''
            ? null
            : Number(form.targetCarbonReductionPercentage),
      };
      const result = await userService.updateProfile(payload);
      updateUser(result);
      const next = buildFormState(result);
      setForm(next);
      setBaseline(next);
      const message = t('notifications.profileUpdated', { defaultValue: 'Profile updated successfully!' });
      setSuccessMsg(message);
      showNotification(message, 'success');
      if (onUpdated) onUpdated(result);
    } catch (err) {
      setError(
        err.response?.data?.detail ||
          err.response?.data?.message ||
          err.message ||
          t('profile.updateError', { defaultValue: 'Failed to update profile' })
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  const inputClass =
    'w-full px-3.5 py-2.5 bg-white border border-slate-300/90 rounded-xl text-sm font-medium text-slate-800 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-emerald-500/30 focus:border-emerald-500 transition-all';
  const labelClass = 'block text-xs font-semibold text-slate-700 mb-1.5';
  const helpClass = 'text-[11px] text-slate-500 mt-1 leading-snug';

  const isPersonal = mode === 'personal';
  const HeaderIcon = isPersonal ? UserCheck : Leaf;
  const targetPctValue = Number(form.targetCarbonReductionPercentage);
  const clampedTargetPct =
    form.targetCarbonReductionPercentage !== '' && Number.isFinite(targetPctValue)
      ? Math.max(0, Math.min(100, targetPctValue))
      : 0;

  return (
    <div className="bg-white rounded-2xl border border-slate-200/90 shadow-sm overflow-hidden">
      {/* Section Header */}
      <div className="px-6 py-4 border-b border-slate-100 flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3 min-w-0">
          <div className="p-2 rounded-xl bg-emerald-50 text-emerald-700 border border-emerald-100 flex-shrink-0">
            <HeaderIcon className="w-5 h-5" />
          </div>
          <div className="min-w-0">
            <h2 className="text-base font-bold text-slate-900 tracking-tight">
              {isPersonal
                ? t('profile.personalInfo', { defaultValue: 'Personal Information' })
                : t('profile.tabs.sustainability', { defaultValue: 'Sustainability Profile' })}
            </h2>
            <p className="text-xs text-slate-500 mt-0.5">
              {isPersonal
                ? t('profile.personalSubtitle', { defaultValue: 'Manage your identity, contact email, location, and household details.' })
                : t('profile.sustainabilitySubtitle', { defaultValue: 'Customize lifestyle preferences and targets to personalize carbon insights and AI tips.' })}
            </p>
          </div>
        </div>

        {isDirty && (
          <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full bg-amber-50 text-amber-800 border border-amber-200 text-[11px] font-semibold">
            <span className="w-1.5 h-1.5 rounded-full bg-amber-500" />
            {t('profile.unsavedChanges', { defaultValue: 'Unsaved changes' })}
          </span>
        )}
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

        {isPersonal ? (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-5">
            <div>
              <label htmlFor="profile-name" className={labelClass}>
                {t('profile.form.fullName')} <span className="text-rose-500">*</span>
              </label>
              <input
                ref={autoFocusFieldRef}
                id="profile-name"
                required
                maxLength="100"
                placeholder={t('profile.placeholders.fullName', { defaultValue: 'Enter your full name' })}
                value={form.name}
                onChange={setField('name')}
                className={inputClass}
              />
            </div>

            <div>
              <label htmlFor="profile-email" className={labelClass}>
                {t('profile.form.emailAddress')} <span className="text-rose-500">*</span>
              </label>
              <input
                id="profile-email"
                required
                type="email"
                maxLength="255"
                placeholder={t('profile.placeholders.email', { defaultValue: 'you@example.com' })}
                value={form.email}
                onChange={setField('email')}
                className={inputClass}
              />
              {emailChanged ? (
                <p className="text-[11px] text-amber-700 mt-1 flex items-start gap-1">
                  <Info className="w-3.5 h-3.5 flex-shrink-0 mt-0.5" />
                  <span>{t('profile.help.emailChanged', { defaultValue: 'Changing your email updates your login address. You may need to sign in again afterward.' })}</span>
                </p>
              ) : (
                <p className={helpClass}>{t('profile.help.email', { defaultValue: 'Used for sign-in, password recovery, and account notifications.' })}</p>
              )}
            </div>

            <div>
              <label htmlFor="profile-city" className={labelClass}>
                {t('profile.form.cityRegion')}
              </label>
              <input
                id="profile-city"
                maxLength="100"
                placeholder={t('profile.placeholders.city', { defaultValue: 'e.g. Bengaluru' })}
                value={form.city}
                onChange={setField('city')}
                className={inputClass}
              />
            </div>

            <div>
              <label htmlFor="profile-country" className={labelClass}>
                {t('profile.form.country')}
              </label>
              <input
                id="profile-country"
                maxLength="100"
                placeholder={t('profile.placeholders.country', { defaultValue: 'e.g. India' })}
                value={form.country}
                onChange={setField('country')}
                className={inputClass}
              />
            </div>

            <div className="md:col-span-2 lg:col-span-1">
              <label htmlFor="profile-household" className={labelClass}>
                {t('profile.form.householdSize')}
              </label>
              <input
                id="profile-household"
                type="number"
                min="1"
                max="100"
                step="1"
                placeholder={t('profile.placeholders.householdSize', { defaultValue: 'e.g. 3' })}
                value={form.householdSize}
                onChange={setField('householdSize')}
                className={inputClass}
              />
              <p className={helpClass}>
                {t('profile.help.householdSize', { defaultValue: 'Number of people in your household (1–100). Helps contextualize shared energy and food footprints.' })}
              </p>
            </div>
          </div>
        ) : (
          <div className="space-y-5">
            <div className="grid grid-cols-1 md:grid-cols-2 gap-5">
              <div>
                <label htmlFor="profile-transport" className={`${labelClass} inline-flex items-center gap-1.5`}>
                  <Car className="w-3.5 h-3.5 text-emerald-600" />
                  <span>{t('profile.form.preferredTransport')}</span>
                </label>
                <input
                  id="profile-transport"
                  list="transport-mode-suggestions"
                  maxLength="50"
                  placeholder={t('profile.form.preferredTransportPlaceholder')}
                  value={form.preferredTransportationMode}
                  onChange={setField('preferredTransportationMode')}
                  className={inputClass}
                />
                <datalist id="transport-mode-suggestions">
                  {TRANSPORT_SUGGESTION_KEYS.map((item) => (
                    <option key={item.key} value={t(`profile.suggestions.transport.${item.key}`, { defaultValue: item.fallback })} />
                  ))}
                </datalist>
                <p className={helpClass}>
                  {t('profile.help.transport', { defaultValue: 'Your typical commute mode helps tailor transportation suggestions and benchmarks.' })}
                </p>
              </div>

              <div>
                <label htmlFor="profile-diet" className={`${labelClass} inline-flex items-center gap-1.5`}>
                  <Utensils className="w-3.5 h-3.5 text-emerald-600" />
                  <span>{t('profile.form.preferredDiet')}</span>
                </label>
                <input
                  id="profile-diet"
                  list="diet-type-suggestions"
                  maxLength="50"
                  placeholder={t('profile.form.preferredDietPlaceholder')}
                  value={form.preferredDietType}
                  onChange={setField('preferredDietType')}
                  className={inputClass}
                />
                <datalist id="diet-type-suggestions">
                  {DIET_SUGGESTION_KEYS.map((item) => (
                    <option key={item.key} value={t(`profile.suggestions.diet.${item.key}`, { defaultValue: item.fallback })} />
                  ))}
                </datalist>
                <p className={helpClass}>
                  {t('profile.help.diet', { defaultValue: 'Used to personalize dietary emission guidance and low-carbon meal recommendations.' })}
                </p>
              </div>

              <div className="md:col-span-2">
                <label htmlFor="profile-target" className={`${labelClass} inline-flex items-center gap-1.5`}>
                  <Target className="w-3.5 h-3.5 text-emerald-600" />
                  <span>{t('profile.form.targetReduction')}</span>
                </label>
                <div className="grid grid-cols-1 md:grid-cols-12 items-center gap-4">
                  <div className="md:col-span-4">
                    <input
                      id="profile-target"
                      type="number"
                      min="0"
                      max="100"
                      step="0.01"
                      placeholder={t('profile.placeholders.targetReduction', { defaultValue: 'e.g. 20' })}
                      value={form.targetCarbonReductionPercentage}
                      onChange={setField('targetCarbonReductionPercentage')}
                      className={inputClass}
                    />
                  </div>
                  <div className="md:col-span-8 p-3 rounded-xl bg-emerald-50/70 border border-emerald-100 space-y-1.5">
                    <div className="flex items-center justify-between text-xs font-semibold">
                      <span className="text-emerald-900">{t('profile.targetReductionPreview', { defaultValue: 'Target Reduction Preview' })}</span>
                      <span className="text-emerald-700 font-bold">
                        {form.targetCarbonReductionPercentage !== '' ? `${clampedTargetPct}%` : t('profile.notSet', { defaultValue: 'Not set' })}
                      </span>
                    </div>
                    <div className="w-full h-2 rounded-full bg-emerald-100 overflow-hidden">
                      <div
                        className="h-full rounded-full bg-emerald-600 transition-all duration-200"
                        style={{ width: `${clampedTargetPct}%` }}
                      />
                    </div>
                  </div>
                </div>
                <p className={helpClass}>
                  {t('profile.help.targetReduction', { defaultValue: 'Your desired percentage reduction (0–100%) compared with your footprint benchmark.' })}
                </p>
              </div>

              <div className="md:col-span-2">
                <div className="flex items-center justify-between mb-1.5">
                  <label htmlFor="profile-goal" className="text-xs font-semibold text-slate-700">
                    {t('profile.form.sustainabilityGoal')}
                  </label>
                  <span className="text-[11px] text-slate-400 font-medium">
                    {(form.sustainabilityGoal || '').length} / 255
                  </span>
                </div>
                <textarea
                  id="profile-goal"
                  maxLength="255"
                  rows="3"
                  placeholder={t('profile.placeholders.sustainabilityGoal', { defaultValue: 'Describe what you want to achieve, e.g. Cut weekday car commutes in half and switch to LED lighting.' })}
                  value={form.sustainabilityGoal}
                  onChange={setField('sustainabilityGoal')}
                  className={`${inputClass} resize-none`}
                />
                <p className={helpClass}>
                  {t('profile.help.sustainabilityGoal', { defaultValue: 'A concise personal commitment to keep your sustainability plan focused.' })}
                </p>
              </div>
            </div>
          </div>
        )}

        {/* Footer Actions */}
        <div className="pt-4 border-t border-slate-100 flex flex-col-reverse sm:flex-row sm:items-center justify-between gap-3">
          <p className="text-xs text-slate-500">
            {isPersonal
              ? t('profile.personalFooterNote', { defaultValue: 'Changes apply immediately to your Carbon Tracker account.' })
              : t('profile.sustainabilityFooterNote', { defaultValue: 'Preferences help personalize recommendations and benchmarks.' })}
          </p>
          <div className="flex flex-col sm:flex-row items-stretch sm:items-center gap-2.5">
            {isDirty && (
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={handleReset}
                disabled={isSubmitting}
                className="justify-center"
              >
                {t('common.cancel')}
              </Button>
            )}
            <Button
              type="submit"
              variant="primary"
              icon={Save}
              isLoading={isSubmitting}
              disabled={isSubmitting}
              className="justify-center sm:min-w-[150px]"
            >
              {isPersonal
                ? t('profile.form.saveChanges')
                : t('profile.form.savePreferences', { defaultValue: 'Save Preferences' })}
            </Button>
          </div>
        </div>
      </form>
    </div>
  );
};

export default EditProfileForm;
