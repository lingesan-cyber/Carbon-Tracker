import React, { useEffect, useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Car,
  Zap,
  Utensils,
  Trash2,
  ShoppingBag,
  Calculator,
  AlertCircle,
  Sparkles,
  Repeat,
  Clock,
} from 'lucide-react';
import Modal from '../common/Modal';
import Button from '../common/Button';
import { CATEGORIES, ACTIVITY_TYPES } from '../../utils/constants';
import { getLocalDateString } from '../../utils/emissionCalculator';
import { translateCategory, translateActivityType, translateUnit } from '../../utils/dynamicTranslation';
import routineService from '../../services/routineService';

const WEEKDAYS = [
  { key: 'MONDAY', short: 'Mon' },
  { key: 'TUESDAY', short: 'Tue' },
  { key: 'WEDNESDAY', short: 'Wed' },
  { key: 'THURSDAY', short: 'Thu' },
  { key: 'FRIDAY', short: 'Fri' },
  { key: 'SATURDAY', short: 'Sat' },
  { key: 'SUNDAY', short: 'Sun' },
];

const DEFAULT_WEEKDAYS = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY'];

const categoryIconMap = {
  TRANSPORTATION: Car,
  ENERGY: Zap,
  FOOD: Utensils,
  WASTE: Trash2,
  SHOPPING: ShoppingBag,
};

const RoutineFormModal = ({
  isOpen,
  onClose,
  onSaved,
  initialRoutine = null,
  emissionFactors = [],
}) => {
  const { t } = useTranslation();
  const isEditing = Boolean(initialRoutine);

  const [routineName, setRoutineName] = useState(initialRoutine?.routineName || '');
  const [category, setCategory] = useState(initialRoutine?.category || 'TRANSPORTATION');
  const [activityType, setActivityType] = useState(initialRoutine?.activityType || 'petrol_car');
  const [quantity, setQuantity] = useState(initialRoutine?.quantity ?? 15);
  const [repeatFrequency, setRepeatFrequency] = useState(initialRoutine?.repeatFrequency || 'WEEKLY');
  const [daysOfWeek, setDaysOfWeek] = useState(
    initialRoutine?.daysOfWeek?.length ? initialRoutine.daysOfWeek : DEFAULT_WEEKDAYS
  );
  const [startDate, setStartDate] = useState(initialRoutine?.startDate || getLocalDateString());
  const [endDate, setEndDate] = useState(initialRoutine?.endDate || '');
  const [loggingTime, setLoggingTime] = useState(
    initialRoutine?.loggingTime ? String(initialRoutine.loggingTime).slice(0, 5) : '09:00'
  );
  const [autoLogEnabled, setAutoLogEnabled] = useState(
    initialRoutine?.autoLogEnabled !== undefined ? Boolean(initialRoutine.autoLogEnabled) : true
  );
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [error, setError] = useState('');

  // Prefer live DB emission factors; fall back cleanly to static definitions
  const availableTypes = useMemo(() => {
    const dbMatching = (emissionFactors || [])
      .filter((f) => String(f.category || '').toUpperCase() === category)
      .map((f) => ({
        id: f.activityType,
        category: String(f.category).toUpperCase(),
        unit: f.unit,
        factor: Number(f.kgCo2ePerUnit ?? 0),
      }));

    if (dbMatching.length > 0) {
      return dbMatching;
    }
    return ACTIVITY_TYPES.filter((a) => a.category === category);
  }, [emissionFactors, category]);

  useEffect(() => {
    if (!availableTypes.some((a) => a.id === activityType)) {
      if (availableTypes.length > 0) {
        setActivityType(availableTypes[0].id);
      }
    }
  }, [category, availableTypes, activityType]);

  const selectedDef = availableTypes.find((a) => a.id === activityType) || availableTypes[0];
  const estimatedEmission = useMemo(() => {
    const qty = Number(quantity || 0);
    const factor = Number(selectedDef?.factor || 0);
    if (!Number.isFinite(qty) || qty <= 0) return 0;
    return Math.round(qty * factor * 100) / 100;
  }, [quantity, selectedDef]);

  const handleFrequencyChange = (freq) => {
    setRepeatFrequency(freq);
    if (freq === 'DAILY') {
      setDaysOfWeek(WEEKDAYS.map((d) => d.key));
    } else if (daysOfWeek.length === 7) {
      setDaysOfWeek(DEFAULT_WEEKDAYS);
    }
  };

  const toggleDay = (dayKey) => {
    if (repeatFrequency === 'DAILY') {
      setRepeatFrequency('WEEKLY');
      setDaysOfWeek(WEEKDAYS.map((d) => d.key).filter((k) => k !== dayKey));
      return;
    }
    setDaysOfWeek((prev) => {
      if (prev.includes(dayKey)) {
        return prev.length > 1 ? prev.filter((k) => k !== dayKey) : prev;
      }
      return [...prev, dayKey];
    });
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    if (!routineName.trim()) {
      setError(t('routines.errors.nameRequired', { defaultValue: 'Please enter a routine name.' }));
      return;
    }
    if (!selectedDef) {
      setError(t('routines.errors.factorUnavailable', { defaultValue: 'No active emission factor found for this category.' }));
      return;
    }
    const numericQty = Number(quantity);
    if (!Number.isFinite(numericQty) || numericQty <= 0) {
      setError(t('routines.errors.invalidQuantity', { defaultValue: 'Please enter a valid quantity greater than 0.' }));
      return;
    }
    if (!startDate) {
      setError(t('routines.errors.startDateRequired', { defaultValue: 'Please select a start date.' }));
      return;
    }
    if (endDate && endDate < startDate) {
      setError(t('routines.errors.invalidDateRange', { defaultValue: 'End date cannot be earlier than start date.' }));
      return;
    }
    if (repeatFrequency === 'WEEKLY' && daysOfWeek.length === 0) {
      setError(t('routines.errors.daysRequired', { defaultValue: 'Select at least one weekday.' }));
      return;
    }

    const payload = {
      routineName: routineName.trim(),
      category,
      activityType: selectedDef.id,
      quantity: numericQty,
      unit: selectedDef.unit,
      repeatFrequency,
      daysOfWeek: repeatFrequency === 'DAILY' ? WEEKDAYS.map((d) => d.key) : daysOfWeek,
      startDate,
      endDate: endDate || null,
      loggingTime: loggingTime ? `${loggingTime}:00` : null,
      autoLogEnabled,
    };

    try {
      setIsSubmitting(true);
      const saved = isEditing
        ? await routineService.updateRoutine(initialRoutine.id, payload)
        : await routineService.createRoutine(payload);
      onSaved(saved, isEditing);
    } catch (err) {
      setError(
        err.response?.data?.detail ||
          err.response?.data?.message ||
          t('common.error', { defaultValue: 'Failed to save routine. Please try again.' })
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      title={
        isEditing
          ? t('routines.editRoutine', { defaultValue: 'Edit Daily Routine' })
          : t('routines.createRoutine', { defaultValue: 'Create New Routine' })
      }
      subtitle={t('routines.formSubtitle', {
        defaultValue: 'Configure a recurring activity to log automatically on your selected schedule.',
      })}
      maxWidth="max-w-2xl"
    >
      <form onSubmit={handleSubmit} className="space-y-5">
        {error && (
          <div className="p-3 rounded-xl bg-rose-50 border border-rose-200 text-rose-700 text-xs font-medium flex items-start gap-2">
            <AlertCircle className="w-4 h-4 flex-shrink-0 mt-0.5" />
            <span>{error}</span>
          </div>
        )}

        {/* Routine Name */}
        <div>
          <label htmlFor="routine-name" className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
            {t('routines.fields.name', { defaultValue: 'Routine Name' })} <span className="text-rose-500">*</span>
          </label>
          <input
            id="routine-name"
            type="text"
            required
            maxLength={120}
            value={routineName}
            onChange={(e) => setRoutineName(e.target.value)}
            placeholder={t('routines.fields.namePlaceholder', { defaultValue: 'e.g. Office Commute' })}
            className="w-full px-3.5 py-2.5 bg-white border border-slate-300 rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500/30 focus:border-emerald-500"
          />
        </div>

        {/* Category Picker */}
        <div>
          <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-2">
            {t('routines.fields.category', { defaultValue: 'Activity Category' })}
          </label>
          <div className="grid grid-cols-2 sm:grid-cols-5 gap-2">
            {Object.keys(CATEGORIES).map((catKey) => {
              const Icon = categoryIconMap[catKey] || Sparkles;
              const isSelected = category === catKey;
              return (
                <button
                  type="button"
                  key={catKey}
                  onClick={() => setCategory(catKey)}
                  className={`flex flex-col items-center justify-center p-2.5 rounded-xl border text-center transition-all ${
                    isSelected
                      ? 'bg-emerald-50 border-emerald-600 text-emerald-800 ring-2 ring-emerald-500/20 shadow-sm'
                      : 'bg-white border-slate-200 text-slate-600 hover:border-slate-300 hover:bg-slate-50'
                  }`}
                >
                  <Icon className={`w-4 h-4 mb-1 ${isSelected ? 'text-emerald-700' : 'text-slate-400'}`} />
                  <span className="text-[11px] font-semibold truncate w-full">{translateCategory(catKey)}</span>
                </button>
              );
            })}
          </div>
        </div>

        {/* Activity Type + Quantity/Unit */}
        <div className="grid grid-cols-1 sm:grid-cols-12 gap-4">
          <div className="sm:col-span-7">
            <label htmlFor="routine-activity-type" className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
              {t('routines.fields.activityType', { defaultValue: 'Activity Type' })}
            </label>
            <select
              id="routine-activity-type"
              value={activityType}
              onChange={(e) => setActivityType(e.target.value)}
              className="w-full px-3.5 py-2.5 bg-white border border-slate-300 rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500/30 focus:border-emerald-500"
            >
              {availableTypes.map((type) => (
                <option key={`${type.id}-${type.unit}`} value={type.id}>
                  {translateActivityType(type.id)} ({translateUnit(type.unit)})
                </option>
              ))}
            </select>
          </div>

          <div className="sm:col-span-5">
            <label htmlFor="routine-quantity" className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
              {t('routines.fields.quantity', { defaultValue: 'Quantity' })} ({translateUnit(selectedDef?.unit)})
            </label>
            <div className="relative">
              <input
                id="routine-quantity"
                type="number"
                step="any"
                min="0.01"
                required
                value={quantity}
                onChange={(e) => setQuantity(e.target.value)}
                className="w-full px-3.5 py-2.5 pr-16 bg-white border border-slate-300 rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500/30 focus:border-emerald-500"
              />
              <span className="absolute right-3 top-1/2 -translate-y-1/2 text-xs font-semibold text-slate-400">
                {translateUnit(selectedDef?.unit)}
              </span>
            </div>
          </div>
        </div>

        {/* Schedule Configuration */}
        <div className="p-4 rounded-xl bg-slate-50/80 border border-slate-200/80 space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <span className="text-xs font-bold uppercase tracking-wider text-slate-700 inline-flex items-center gap-1.5">
              <Repeat className="w-3.5 h-3.5 text-emerald-600" />
              {t('routines.fields.schedule', { defaultValue: 'Schedule Configuration' })}
            </span>

            <div className="inline-flex p-1 rounded-xl bg-white border border-slate-200 text-xs font-semibold">
              <button
                type="button"
                onClick={() => handleFrequencyChange('DAILY')}
                className={`px-3 py-1 rounded-lg transition-all ${
                  repeatFrequency === 'DAILY'
                    ? 'bg-emerald-600 text-white shadow-sm'
                    : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                {t('routines.frequency.daily', { defaultValue: 'Daily' })}
              </button>
              <button
                type="button"
                onClick={() => handleFrequencyChange('WEEKLY')}
                className={`px-3 py-1 rounded-lg transition-all ${
                  repeatFrequency === 'WEEKLY'
                    ? 'bg-emerald-600 text-white shadow-sm'
                    : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                {t('routines.frequency.weekly', { defaultValue: 'Weekly' })}
              </button>
            </div>
          </div>

          {/* Individual Weekday Pills */}
          <div className="grid grid-cols-7 gap-1.5">
            {WEEKDAYS.map((day) => {
              const active = repeatFrequency === 'DAILY' || daysOfWeek.includes(day.key);
              return (
                <button
                  key={day.key}
                  type="button"
                  onClick={() => toggleDay(day.key)}
                  className={`py-2 rounded-lg text-xs font-bold border transition-all ${
                    active
                      ? 'bg-emerald-600 text-white border-emerald-600 shadow-xs'
                      : 'bg-white text-slate-500 border-slate-200 hover:border-emerald-300 hover:text-emerald-700'
                  }`}
                >
                  {t(`routines.weekdays.${day.key.toLowerCase()}`, { defaultValue: day.short })}
                </button>
              );
            })}
          </div>

          {/* Date Range + Optional Time */}
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <div>
              <label htmlFor="routine-start-date" className="block text-[11px] font-semibold text-slate-600 mb-1">
                {t('routines.fields.startDate', { defaultValue: 'Start Date' })} <span className="text-rose-500">*</span>
              </label>
              <input
                id="routine-start-date"
                type="date"
                required
                value={startDate}
                onChange={(e) => setStartDate(e.target.value)}
                className="w-full px-3 py-2 bg-white border border-slate-300 rounded-xl text-xs font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500/30 focus:border-emerald-500"
              />
            </div>

            <div>
              <label htmlFor="routine-end-date" className="block text-[11px] font-semibold text-slate-600 mb-1">
                {t('routines.fields.endDate', { defaultValue: 'End Date (optional)' })}
              </label>
              <input
                id="routine-end-date"
                type="date"
                value={endDate}
                min={startDate}
                onChange={(e) => setEndDate(e.target.value)}
                className="w-full px-3 py-2 bg-white border border-slate-300 rounded-xl text-xs font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500/30 focus:border-emerald-500"
              />
            </div>

            <div>
              <label htmlFor="routine-time" className="block text-[11px] font-semibold text-slate-600 mb-1 inline-flex items-center gap-1">
                <Clock className="w-3 h-3 text-slate-400" />
                {t('routines.fields.loggingTime', { defaultValue: 'Logging Time' })}
              </label>
              <input
                id="routine-time"
                type="time"
                value={loggingTime}
                onChange={(e) => setLoggingTime(e.target.value)}
                className="w-full px-3 py-2 bg-white border border-slate-300 rounded-xl text-xs font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500/30 focus:border-emerald-500"
              />
            </div>
          </div>
        </div>

        {/* Automation Toggle */}
        <div className="p-3.5 rounded-xl bg-white border border-slate-200 flex items-center justify-between gap-4">
          <div>
            <p className="text-xs font-bold text-slate-800">
              {t('routines.fields.autoLogTitle', { defaultValue: 'Automatic Activity Logging' })}
            </p>
            <p className="text-[11px] text-slate-500 mt-0.5">
              {t('routines.fields.autoLogDesc', {
                defaultValue: 'Automatically generate an activity record on scheduled dates without duplicating entries.',
              })}
            </p>
          </div>
          <button
            type="button"
            role="switch"
            aria-checked={autoLogEnabled}
            onClick={() => setAutoLogEnabled((prev) => !prev)}
            className={`relative inline-flex h-6 w-11 flex-shrink-0 cursor-pointer rounded-full border-2 border-transparent transition-colors duration-200 ${
              autoLogEnabled ? 'bg-emerald-600' : 'bg-slate-300'
            }`}
          >
            <span
              className={`pointer-events-none inline-block h-5 w-5 transform rounded-full bg-white shadow transition duration-200 ${
                autoLogEnabled ? 'translate-x-5' : 'translate-x-0'
              }`}
            />
          </button>
        </div>

        {/* Emission Estimate Preview */}
        <div className="p-3.5 rounded-xl bg-gradient-to-br from-emerald-50 to-teal-50 border border-emerald-200/80 flex items-center justify-between gap-3">
          <div className="flex items-center gap-2 text-emerald-900 font-semibold text-xs">
            <Calculator className="w-4 h-4 text-emerald-700" />
            <span>{t('routines.estimatedPerRun', { defaultValue: 'Estimated CO₂e per scheduled day' })}</span>
          </div>
          <div className="text-right">
            <span className="text-lg font-extrabold text-emerald-800">
              {estimatedEmission.toFixed(2)}
            </span>
            <span className="text-xs font-semibold text-emerald-700 ml-1">
              {t('common.kgCO2e', { defaultValue: 'kg CO₂e' })}
            </span>
          </div>
        </div>

        {/* Actions */}
        <div className="flex flex-col-reverse sm:flex-row sm:justify-end gap-2.5 pt-2 border-t border-slate-100">
          <Button type="button" variant="outline" onClick={onClose} disabled={isSubmitting}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" variant="primary" isLoading={isSubmitting}>
            {isEditing
              ? t('common.save', { defaultValue: 'Save Changes' })
              : t('routines.createRoutine', { defaultValue: 'Create New Routine' })}
          </Button>
        </div>
      </form>
    </Modal>
  );
};

export default RoutineFormModal;
