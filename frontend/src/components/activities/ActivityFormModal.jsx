import React, { useState, useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Car,
  Zap,
  Utensils,
  Trash2,
  ShoppingBag,
  Calculator,
  AlertCircle,
  HelpCircle,
  Sparkles,
} from 'lucide-react';
import Modal from '../common/Modal';
import Button from '../common/Button';
import { CATEGORIES, ACTIVITY_TYPES } from '../../utils/constants';
import { calculateEmission, getLocalDateString } from '../../utils/emissionCalculator';
import { activityService } from '../../services/activityService';
import { translateCategory, translateActivityType, translateActivityTip, translateUnit } from '../../utils/dynamicTranslation';

const categoryIconMap = {
  TRANSPORTATION: Car,
  ENERGY: Zap,
  FOOD: Utensils,
  WASTE: Trash2,
  SHOPPING: ShoppingBag,
};

const ActivityFormModal = ({
  isOpen,
  onClose,
  onSuccess,
  initialData = null,
  inline = false,
}) => {
  const { t } = useTranslation();
  const isEditing = !!initialData;
  const [category, setCategory] = useState(initialData?.category || 'TRANSPORTATION');
  const [activityType, setActivityType] = useState(initialData?.activityType || 'petrol_car');
  const [quantity, setQuantity] = useState(initialData?.quantity || 15);
  const [date, setDate] = useState(
    () => initialData?.date || initialData?.logDate || getLocalDateString()
  );
  const [notes, setNotes] = useState(initialData?.notes || '');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [error, setError] = useState('');

  // Filter available activity types by selected category
  const filteredTypes = ACTIVITY_TYPES.filter((item) => item.category === category);

  // Keep activityType valid when category changes
  useEffect(() => {
    if (!filteredTypes.some((item) => item.id === activityType)) {
      if (filteredTypes.length > 0) {
        setActivityType(filteredTypes[0].id);
      }
    }
  }, [category]);

  const selectedDef = ACTIVITY_TYPES.find((item) => item.id === activityType) || filteredTypes[0];
  const calculatedEmissions = calculateEmission(activityType, quantity);

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!quantity || Number(quantity) <= 0) {
      setError(t('logActivity.errorInvalidQuantity'));
      return;
    }
    setError('');
    setIsSubmitting(true);

    try {
      const payload = {
        category,
        activityType,
        name: selectedDef?.name || 'Logged Activity',
        quantity: Number(quantity),
        unit: selectedDef?.unit || 'units',
        logDate: date,
      };

      if (isEditing) {
        await activityService.updateActivity(initialData.id, payload);
      } else {
        await activityService.addActivity(payload);
      }

      onSuccess();
    } catch (err) {
      setError(err.message || t('logActivity.saveError', { defaultValue: 'Failed to save activity' }));
    } finally {
      setIsSubmitting(false);
    }
  };

  const formContent = (
    <form onSubmit={handleSubmit} className="space-y-5">
        {error && (
          <div className="p-3 rounded-xl bg-rose-50 border border-rose-200 text-rose-700 text-xs flex items-center gap-2">
            <AlertCircle className="w-4 h-4 flex-shrink-0" />
            <span>{error}</span>
          </div>
        )}

        {/* 1. Category Selection */}
        <div>
          <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-2">
            1. {t('logActivity.selectCategory')}
          </label>
          <div className="grid grid-cols-2 sm:grid-cols-5 gap-2">
            {Object.entries(CATEGORIES).map(([catKey]) => {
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
                  <Icon
                    className={`w-5 h-5 mb-1 ${
                      isSelected ? 'text-emerald-700' : 'text-slate-400'
                    }`}
                  />
                  <span className="text-[11px] font-semibold truncate w-full">{translateCategory(catKey)}</span>
                </button>
              );
            })}
          </div>
        </div>

        {/* 2. Activity Type */}
        <div>
          <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-2">
            2. {t('logActivity.activityType')}
          </label>
          <select
            value={activityType}
            onChange={(e) => setActivityType(e.target.value)}
            className="w-full px-3.5 py-2.5 bg-white border border-slate-300 rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-emerald-500"
          >
            {filteredTypes.map((type) => (
              <option key={type.id} value={type.id}>
                {translateActivityType(type.id)} ({translateUnit(type.unit)})
              </option>
            ))}
          </select>
          {selectedDef?.tip && (
            <p className="mt-1 text-[11px] text-slate-500 flex items-center gap-1">
              <HelpCircle className="w-3.5 h-3.5 text-emerald-600" />
              <span>{translateActivityTip(selectedDef.id, selectedDef.tip)}</span>
            </p>
          )}
        </div>

        {/* 3. Quantity & Date */}
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div>
            <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-2">
              3. {t('logActivity.quantity')} ({translateUnit(selectedDef?.unit) || 'units'})
            </label>
            <div className="relative">
              <input
                type="number"
                step="any"
                min="0.01"
                required
                value={quantity}
                onChange={(e) => setQuantity(e.target.value)}
                placeholder={t('logActivity.quantityPlaceholder', { defaultValue: 'e.g. 25' })}
                className="w-full px-3.5 py-2.5 bg-white border border-slate-300 rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-emerald-500 pr-14"
              />
              <span className="absolute right-3.5 top-1/2 -translate-y-1/2 text-xs font-semibold text-slate-400 uppercase">
                {translateUnit(selectedDef?.unit)}
              </span>
            </div>
          </div>

          <div>
            <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-2">
              4. {t('common.date')}
            </label>
            <div className="relative">
              <input
                type="date"
                required
                value={date}
                onChange={(e) => setDate(e.target.value)}
                className="w-full px-3.5 py-2.5 bg-white border border-slate-300 rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-emerald-500"
              />
            </div>
          </div>
        </div>

        {/* Optional Notes */}
        <div>
          <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
            {t('logActivity.notes')} <span className="font-normal text-slate-400">{t('logActivity.optional')}</span>
          </label>
          <input
            type="text"
            value={notes}
            onChange={(e) => setNotes(e.target.value)}
            placeholder={t('logActivity.notesPlaceholder', { defaultValue: 'e.g. Commute to office' })}
            className="w-full px-3.5 py-2 bg-white border border-slate-300 rounded-xl text-sm text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-emerald-500 placeholder:text-slate-400"
          />
        </div>

        {/* Real-time Emission Calculator Callout */}
        <div className="p-4 rounded-xl bg-gradient-to-br from-emerald-50 to-teal-50 border border-emerald-200">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2 text-emerald-900 font-semibold text-sm">
              <Calculator className="w-4 h-4 text-emerald-700" />
              <span>{t('logActivity.liveFootprint')}</span>
            </div>
            <div className="text-right">
              <span className="text-2xl font-extrabold text-emerald-800 tracking-tight">
                {calculatedEmissions < 0 ? calculatedEmissions : `+${calculatedEmissions}`}
              </span>
              <span className="text-xs font-semibold text-emerald-700 ml-1">{t('common.kgCO2e')}</span>
            </div>
          </div>
          <div className="mt-2 pt-2 border-t border-emerald-200/60 flex items-center justify-between text-[11px] text-emerald-800">
            <span>
              {t('logActivity.calculationFormula')}: {quantity || 0} {translateUnit(selectedDef?.unit)} × {selectedDef?.factor} {t('common.kgCO2e')}/{translateUnit(selectedDef?.unit)}
            </span>
          </div>
        </div>

        {/* Actions */}
        <div className="flex items-center justify-end gap-3 pt-2">
          <Button type="button" variant="outline" onClick={onClose} disabled={isSubmitting}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" variant="primary" isLoading={isSubmitting}>
            {isEditing ? t('common.save') : t('logActivity.submit')}
          </Button>
        </div>
    </form>
  );

  if (inline) {
    return (
      <section className="rounded-2xl border border-slate-200/90 bg-white p-5 shadow-sm sm:p-6">
        <div className="mb-5">
          <h3 className="text-xl font-bold tracking-tight text-slate-900">{t('logActivity.title')}</h3>
          <p className="mt-1 text-sm text-slate-500">
            {t('logActivity.subtitle')}
          </p>
        </div>
        {formContent}
      </section>
    );
  }

  return (
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      title={isEditing ? t('logActivity.editActivity', { defaultValue: 'Edit Carbon Activity' }) : t('logActivity.title')}
      subtitle={t('logActivity.subtitle')}
      maxWidth="max-w-xl"
    >
      {formContent}
    </Modal>
  );
};

export default ActivityFormModal;
