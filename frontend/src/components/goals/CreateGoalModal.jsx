import React, { useState, useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import Modal from '../common/Modal';
import Button from '../common/Button';
import { goalService } from '../../services/goalService';
import {
  getLocalDateString,
  parseLocalDate,
  normalizeDateString,
} from '../../utils/emissionCalculator';
import {
  Target,
  AlertCircle,
  Calendar,
  Clock,
  TrendingDown,
  Calculator,
  Car,
  Zap,
  Utensils,
  Trash,
  ShoppingBag,
  Layers,
  Sparkles,
  RefreshCw,
} from 'lucide-react';

const CATEGORY_OPTIONS = [
  { id: 'ALL', labelKey: 'goals.categoryAll', label: 'All Categories', icon: Layers, descKey: 'goals.categoryDesc.ALL', desc: 'Overall carbon footprint' },
  { id: 'TRANSPORTATION', labelKey: 'categories.TRANSPORTATION', label: 'Transportation', icon: Car, descKey: 'goals.categoryDesc.TRANSPORTATION', desc: 'Vehicles, transit, flights' },
  { id: 'ENERGY', labelKey: 'categories.ENERGY', label: 'Home Energy', icon: Zap, descKey: 'goals.categoryDesc.ENERGY', desc: 'Electricity, heating gas' },
  { id: 'FOOD', labelKey: 'categories.FOOD', label: 'Food & Diet', icon: Utensils, descKey: 'goals.categoryDesc.FOOD', desc: 'Meals, groceries, meat' },
  { id: 'WASTE', labelKey: 'categories.WASTE', label: 'Waste & Recycling', icon: Trash, descKey: 'goals.categoryDesc.WASTE', desc: 'Landfill, packaging' },
  { id: 'SHOPPING', labelKey: 'categories.SHOPPING', label: 'Goods & Services', icon: ShoppingBag, descKey: 'goals.categoryDesc.SHOPPING', desc: 'Consumer goods, deliveries' },
];

const DURATION_PRESETS = [
  { labelKey: 'goals.durations.7d', label: '7 Days', days: 7 },
  { labelKey: 'goals.durations.30d', label: '30 Days', days: 30 },
  { labelKey: 'goals.durations.60d', label: '60 Days', days: 60 },
  { labelKey: 'goals.durations.90d', label: '90 Days', days: 90 },
  { labelKey: 'goals.durations.180d', label: '6 Months', days: 180 },
  { labelKey: 'goals.durations.custom', label: 'Custom', days: 'custom' },
];

const REDUCTION_PRESETS = [10, 15, 20, 30, 50];

const calculateEndDate = (startDateStr, days) => {
  if (!startDateStr || days === 'custom') return '';
  const parsed = parseLocalDate(startDateStr);
  if (!parsed || isNaN(parsed.getTime())) return '';
  const d = new Date(parsed.getFullYear(), parsed.getMonth(), parsed.getDate());
  d.setDate(d.getDate() + Number(days));
  return getLocalDateString(d);
};

const getDiffDays = (startDateStr, endDateStr) => {
  if (!startDateStr || !endDateStr) return 30;
  const dStart = parseLocalDate(startDateStr);
  const dEnd = parseLocalDate(endDateStr);
  if (!dStart || !dEnd || isNaN(dStart.getTime()) || isNaN(dEnd.getTime())) return 30;
  const diff = Math.round((dEnd.getTime() - dStart.getTime()) / (1000 * 60 * 60 * 24));
  return Math.max(1, diff);
};

export const CreateGoalModal = ({ isOpen, onClose, onSuccess, initialGoal = null }) => {
  const { t } = useTranslation();
  const [title, setTitle] = useState(initialGoal?.title || '');
  const [description, setDescription] = useState(initialGoal?.description || '');
  const [category, setCategory] = useState(initialGoal?.category || 'ALL');

  const [startDate, setStartDate] = useState(() =>
    initialGoal?.startDate ? normalizeDateString(initialGoal.startDate) : getLocalDateString()
  );
  const [durationOption, setDurationOption] = useState(
    initialGoal?.durationDays ? String(initialGoal.durationDays) : '30'
  );
  const [customDays, setCustomDays] = useState(initialGoal?.durationDays || 30);
  const [endDate, setEndDate] = useState(() => {
    if (initialGoal?.endDate || initialGoal?.targetDate) {
      return normalizeDateString(initialGoal.endDate || initialGoal.targetDate);
    }
    const currentStart = initialGoal?.startDate ? normalizeDateString(initialGoal.startDate) : getLocalDateString();
    return calculateEndDate(currentStart, 30);
  });

  const [baselineKg, setBaselineKg] = useState(initialGoal?.baselineKg || 100);
  const [targetReductionPct, setTargetReductionPct] = useState(
    initialGoal?.targetReductionPercentage || 20
  );
  const [targetKg, setTargetKg] = useState(initialGoal?.targetKg || 80);

  const [baselineLoading, setBaselineLoading] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [error, setError] = useState('');

  // Fetch baseline from actual database activities for this user and selected category
  const loadBaselineFromLogs = async (cat = category, date = startDate) => {
    try {
      setBaselineLoading(true);
      const data = await goalService.getBaseline(date, cat);
      if (data && data.baselineEmissions) {
        const val = Number(data.baselineEmissions);
        setBaselineKg(val);
      }
    } catch (err) {
      console.error('Failed to fetch baseline:', err);
    } finally {
      setBaselineLoading(false);
    }
  };

  // Synchronize modal state on open or when initialGoal changes
  useEffect(() => {
    if (!isOpen) return;

    if (initialGoal) {
      setTitle(initialGoal.title || '');
      setDescription(initialGoal.description || '');
      setCategory(initialGoal.category || 'ALL');

      const start = initialGoal.startDate ? normalizeDateString(initialGoal.startDate) : getLocalDateString();
      setStartDate(start);

      let end = initialGoal.endDate || initialGoal.targetDate;
      if (end) {
        end = normalizeDateString(end);
      }
      let days = initialGoal.durationDays;

      if (!days && start && end) {
        days = getDiffDays(start, end);
      } else if (!days) {
        days = 30;
      }

      if (!end) {
        end = calculateEndDate(start, days);
      }
      setEndDate(end);

      const matchedPreset = [7, 30, 60, 90, 180].includes(Number(days));
      if (matchedPreset) {
        setDurationOption(String(days));
        setCustomDays(Number(days));
      } else {
        setDurationOption('custom');
        setCustomDays(Number(days));
      }

      const bl = initialGoal.baselineKg ?? initialGoal.baselineEmissions ?? 100;
      setBaselineKg(Number(bl));

      const red = initialGoal.targetReductionPercentage ?? 20;
      setTargetReductionPct(Number(red));

      const tgt = initialGoal.targetKg ?? initialGoal.targetEmissions ?? Math.max(0, Math.round(Number(bl) * (1 - Number(red) / 100) * 10) / 10);
      setTargetKg(Number(tgt));
      setError('');
    } else {
      setTitle('');
      setDescription('');
      setCategory('ALL');
      const today = getLocalDateString();
      setStartDate(today);
      setDurationOption('30');
      setCustomDays(30);
      setEndDate(calculateEndDate(today, 30));
      setBaselineKg(100);
      setTargetReductionPct(20);
      setTargetKg(80);
      setError('');
      loadBaselineFromLogs('ALL', today);
    }
  }, [isOpen, initialGoal]);

  // Recalculate target footprint using exact formula: Baseline * (1 - Target Reduction / 100)
  useEffect(() => {
    const base = Number(baselineKg) || 0;
    const red = Number(targetReductionPct) || 0;
    const calculatedTarget = Math.max(0, Math.round(base * (1 - red / 100) * 10) / 10);
    setTargetKg(calculatedTarget);
  }, [baselineKg, targetReductionPct]);

  const handleDurationChange = (val) => {
    setDurationOption(val);
    if (val === 'custom') {
      const calculatedEnd = calculateEndDate(startDate, customDays);
      setEndDate(calculatedEnd);
    } else {
      const days = Number(val);
      setCustomDays(days);
      const calculatedEnd = calculateEndDate(startDate, days);
      setEndDate(calculatedEnd);
    }
  };

  const handleStartDateChange = (newStart) => {
    setStartDate(newStart);
    if (!newStart) return;
    if (durationOption === 'custom') {
      setEndDate(calculateEndDate(newStart, customDays));
    } else {
      setEndDate(calculateEndDate(newStart, Number(durationOption)));
    }
  };

  const handleCustomDaysChange = (days) => {
    const parsed = Math.max(1, Number(days) || 1);
    setCustomDays(parsed);
    setEndDate(calculateEndDate(startDate, parsed));
  };

  const handleEndDateChange = (newEnd) => {
    setEndDate(newEnd);
    if (!newEnd || !startDate) return;
    const diff = getDiffDays(startDate, newEnd);
    setCustomDays(diff);
    if ([7, 30, 60, 90, 180].includes(diff)) {
      setDurationOption(String(diff));
    } else {
      setDurationOption('custom');
    }
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    if (!title.trim()) {
      setError(t('goals.validationTitleRequired', { defaultValue: 'Goal name is required.' }));
      return;
    }

    const base = Number(baselineKg);
    if (isNaN(base) || base <= 0) {
      setError(t('goals.validationBaselineRequired', { defaultValue: 'Baseline footprint must be greater than 0.' }));
      return;
    }

    const red = Number(targetReductionPct);
    if (isNaN(red) || red <= 0 || red >= 100) {
      setError(t('goals.validationReductionRequired', { defaultValue: 'Target reduction must be between 1% and 99%.' }));
      return;
    }

    if (!endDate || endDate <= startDate) {
      setError(t('goals.validationEndDateRequired', { defaultValue: 'End date must be after the start date.' }));
      return;
    }

    const effectiveDuration =
      durationOption === 'custom'
        ? Number(customDays)
        : Number(durationOption);

    const payload = {
      title: title.trim(),
      description: description.trim(),
      category: category === 'ALL' ? null : category,
      baselineEmissions: base,
      targetReductionPercentage: red,
      targetValue: targetKg,
      currentValue: initialGoal?.currentKg || 0,
      unit: 'kg CO2e',
      startDate,
      endDate,
      durationDays: effectiveDuration,
    };

    try {
      setIsSubmitting(true);
      if (initialGoal) {
        await goalService.updateGoal(initialGoal.id, payload);
      } else {
        await goalService.createGoal(payload);
      }
      window.dispatchEvent(new CustomEvent('carbon:goal-updated'));
      onSuccess();
      onClose();
    } catch (err) {
      console.error('Failed to save goal:', err);
      setError(err.response?.data?.message || t('common.error', { defaultValue: 'Failed to save goal.' }));
    } finally {
      setIsSubmitting(false);
    }
  };

  const expectedReductionKg = Math.max(0, Number(baselineKg) - Number(targetKg));
  const dailyTargetKg = Math.round((Number(targetKg) / 30) * 10) / 10;

  return (
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      title={initialGoal ? t('goals.editGoal', { defaultValue: 'Edit Carbon Goal' }) : t('goals.createNewGoal', { defaultValue: 'Create Smart Carbon Reduction Goal' })}
      maxWidth="max-w-2xl"
    >
      <form onSubmit={handleSubmit} className="space-y-6">
        {error && (
          <div className="p-3.5 rounded-xl bg-red-50 border border-red-200 text-red-800 text-xs flex items-start gap-2 animate-fade-in">
            <AlertCircle className="w-4 h-4 flex-shrink-0 mt-0.5 text-red-600" />
            <span>{error}</span>
          </div>
        )}

        {/* Section 1: Goal Details */}
        <div className="space-y-3">
          <div>
            <label className="block text-xs font-bold text-slate-700 uppercase tracking-wider mb-1">
              {t('goals.goalName', { defaultValue: 'Goal Name' })} *
            </label>
            <input
              type="text"
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder={t('goals.namePlaceholder', { defaultValue: 'e.g., Cut Commute Carbon by 20%' })}
              className="w-full px-3.5 py-2.5 rounded-xl border border-slate-200 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-transparent text-sm"
              required
            />
          </div>

          <div>
            <label className="block text-xs font-bold text-slate-700 uppercase tracking-wider mb-1">
              {t('goals.descriptionOptional', { defaultValue: 'Description (Optional)' })}
            </label>
            <textarea
              rows={2}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder={t('goals.descPlaceholder', { defaultValue: 'Specific actions you plan to take to reach this reduction...' })}
              className="w-full px-3.5 py-2 rounded-xl border border-slate-200 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-transparent text-sm resize-none"
            />
          </div>
        </div>

        {/* Section 2: Category Selection */}
        <div>
          <label className="block text-xs font-bold text-slate-700 uppercase tracking-wider mb-2">
            {t('goals.selectCategory', { defaultValue: 'Category Focus' })}
          </label>
          <div className="grid grid-cols-2 sm:grid-cols-3 gap-2">
            {CATEGORY_OPTIONS.map((cat) => {
              const Icon = cat.icon;
              const isSelected = category === cat.id;
              return (
                <button
                  key={cat.id}
                  type="button"
                  onClick={() => setCategory(cat.id)}
                  className={`p-2.5 rounded-xl border text-left transition-all flex items-start gap-2.5 ${
                    isSelected
                      ? 'bg-emerald-50/80 border-emerald-500 text-emerald-950 shadow-sm'
                      : 'bg-white border-slate-200 text-slate-700 hover:border-slate-300'
                  }`}
                >
                  <div
                    className={`p-1.5 rounded-lg flex-shrink-0 ${
                      isSelected ? 'bg-emerald-600 text-white' : 'bg-slate-100 text-slate-600'
                    }`}
                  >
                    <Icon className="w-3.5 h-3.5" />
                  </div>
                  <div>
                    <span className="text-xs font-bold block">{t(cat.labelKey, { defaultValue: cat.label })}</span>
                    <span className="text-[10px] text-slate-400 block line-clamp-1">{t(cat.descKey, { defaultValue: cat.desc })}</span>
                  </div>
                </button>
              );
            })}
          </div>
        </div>

        {/* Section 3: Baseline & Target Percentage */}
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div>
            <div className="flex items-center justify-between mb-1">
              <label className="text-xs font-bold text-slate-700 uppercase tracking-wider">
                {t('goals.baselineFootprint', { defaultValue: 'Baseline Footprint' })} *
              </label>
              <button
                type="button"
                onClick={() => loadBaselineFromLogs()}
                disabled={baselineLoading}
                className="text-[11px] text-emerald-700 hover:text-emerald-800 font-semibold inline-flex items-center gap-1"
                title={t('goals.autoDetectTooltip', { defaultValue: 'Calculate from past 30 days of logged activities' })}
              >
                <RefreshCw className={`w-3 h-3 ${baselineLoading ? 'animate-spin' : ''}`} />
                {t('goals.autoDetect', { defaultValue: 'Auto-detect' })}
              </button>
            </div>
            <div className="relative">
              <input
                type="number"
                step="0.1"
                min="1"
                value={baselineKg}
                onChange={(e) => setBaselineKg(e.target.value)}
                className="w-full px-3.5 py-2.5 rounded-xl border border-slate-200 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-transparent text-sm pr-16"
                required
              />
              <span className="absolute right-3.5 top-2.5 text-xs text-slate-400 font-semibold pointer-events-none">
                {t('common.kgCO2e')}
              </span>
            </div>
            <span className="text-[11px] text-slate-400 mt-1 block">
              {t('goals.baselineHint', { defaultValue: 'Your monthly baseline footprint for this category.' })}
            </span>
          </div>

          <div>
            <label className="block text-xs font-bold text-slate-700 uppercase tracking-wider mb-1">
              {t('goals.targetReductionPct', { defaultValue: 'Target Reduction (%)' })} *
            </label>
            <div className="flex items-center gap-1.5 mb-2">
              {REDUCTION_PRESETS.map((pct) => (
                <button
                  key={pct}
                  type="button"
                  onClick={() => setTargetReductionPct(pct)}
                  className={`flex-1 py-1 rounded-lg text-xs font-bold transition-all border ${
                    Number(targetReductionPct) === pct
                      ? 'bg-emerald-600 text-white border-emerald-600 shadow-sm'
                      : 'bg-slate-50 text-slate-700 border-slate-200 hover:border-slate-300'
                  }`}
                >
                  {pct}%
                </button>
              ))}
            </div>
            <div className="relative">
              <input
                type="number"
                step="1"
                min="1"
                max="90"
                value={targetReductionPct}
                onChange={(e) => setTargetReductionPct(e.target.value)}
                className="w-full px-3.5 py-2 rounded-xl border border-slate-200 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-transparent text-sm pr-10"
                required
              />
              <span className="absolute right-3.5 top-2 text-xs text-slate-400 font-bold pointer-events-none">
                %
              </span>
            </div>
          </div>
        </div>

        {/* Section 4: Duration & Dates */}
        <div className="space-y-3">
          <div>
            <label className="block text-xs font-bold text-slate-700 uppercase tracking-wider mb-1.5">
              {t('goals.duration', { defaultValue: 'Goal Duration' })}
            </label>
            <div className="grid grid-cols-3 sm:grid-cols-6 gap-1.5">
              {DURATION_PRESETS.map((dur) => (
                <button
                  key={dur.days}
                  type="button"
                  onClick={() => handleDurationChange(String(dur.days))}
                  className={`py-1.5 rounded-xl text-xs font-semibold border transition-all ${
                    durationOption === String(dur.days)
                      ? 'bg-emerald-600 text-white border-emerald-600 shadow-sm'
                      : 'bg-white text-slate-700 border-slate-200 hover:border-slate-300'
                  }`}
                >
                  {t(dur.labelKey, { defaultValue: dur.label })}
                </button>
              ))}
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-xs font-bold text-slate-700 uppercase tracking-wider mb-1">
                {t('goals.startDate', { defaultValue: 'Start Date' })}
              </label>
              <input
                type="date"
                value={startDate}
                onChange={(e) => handleStartDateChange(e.target.value)}
                className="w-full px-3.5 py-2 rounded-xl border border-slate-200 focus:outline-none focus:ring-2 focus:ring-emerald-500 text-sm"
                required
              />
            </div>

            <div>
              <label className="block text-xs font-bold text-slate-700 uppercase tracking-wider mb-1">
                {t('goals.targetDeadline', { defaultValue: 'Target Deadline' })}
              </label>
              {durationOption === 'custom' ? (
                <input
                  type="date"
                  value={endDate}
                  onChange={(e) => handleEndDateChange(e.target.value)}
                  min={startDate}
                  className="w-full px-3.5 py-2 rounded-xl border border-slate-200 focus:outline-none focus:ring-2 focus:ring-emerald-500 text-sm"
                  required
                />
              ) : (
                <div className="px-3.5 py-2 rounded-xl bg-slate-50 border border-slate-200 text-sm text-slate-800 font-semibold flex items-center justify-between">
                  <span>{endDate}</span>
                  <Calendar className="w-4 h-4 text-slate-400" />
                </div>
              )}
            </div>
          </div>
        </div>

        {/* Section 5: LIVE CALCULATION PREVIEW BOX */}
        <div className="p-4 rounded-2xl bg-gradient-to-br from-emerald-50/80 via-white to-emerald-50/40 border border-emerald-200 shadow-sm">
          <div className="flex items-center gap-2 mb-2">
            <Calculator className="w-4 h-4 text-emerald-700" />
            <h4 className="text-xs font-bold uppercase tracking-wider text-emerald-950">
              {t('goals.targetCalculationPreview', { defaultValue: 'Goal Calculation Preview' })}
            </h4>
          </div>

          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-center my-2">
            <div className="p-2 rounded-xl bg-white border border-emerald-100">
              <span className="text-[10px] text-slate-400 uppercase font-semibold block">{t('goals.baseline', { defaultValue: 'Baseline' })}</span>
              <span className="text-base font-bold text-slate-800">{Number(baselineKg).toFixed(1)}</span>
              <span className="text-[10px] text-slate-400">kg CO₂e</span>
            </div>

            <div className="p-2 rounded-xl bg-emerald-600 text-white">
              <span className="text-[10px] text-emerald-100 uppercase font-semibold block">{t('goals.targetFootprint', { defaultValue: 'Target Footprint' })}</span>
              <span className="text-base font-bold">{targetKg.toFixed(1)}</span>
              <span className="text-[10px] text-emerald-200">kg CO₂e</span>
            </div>

            <div className="p-2 rounded-xl bg-white border border-emerald-100">
              <span className="text-[10px] text-slate-400 uppercase font-semibold block">{t('goals.expectedReduction', { defaultValue: 'Total Reduction' })}</span>
              <span className="text-base font-bold text-emerald-700">-{expectedReductionKg.toFixed(1)}</span>
              <span className="text-[10px] text-emerald-600 font-bold">(-{targetReductionPct}%)</span>
            </div>

            <div className="p-2 rounded-xl bg-white border border-emerald-100">
              <span className="text-[10px] text-slate-400 uppercase font-semibold block">{t('goals.dailyTarget', { defaultValue: 'Daily Pace' })}</span>
              <span className="text-base font-bold text-slate-800">{dailyTargetKg.toFixed(1)}</span>
              <span className="text-[10px] text-slate-400">{t('goals.kgPerDay', { defaultValue: 'kg/day' })}</span>
            </div>
          </div>

          <p className="text-xs text-emerald-900 mt-2 text-center font-medium">
            {t('goals.calculationStatement', {
              baseline: Number(baselineKg).toFixed(1),
              target: targetKg.toFixed(1),
              reduction: expectedReductionKg.toFixed(1),
              percentage: targetReductionPct,
              defaultValue: `Your target is to reduce emissions from ${Number(baselineKg).toFixed(1)} kg to ${targetKg.toFixed(1)} kg CO₂e (saving ~${expectedReductionKg.toFixed(1)} kg CO₂e).`,
            })}
          </p>
        </div>

        {/* Modal Actions */}
        <div className="flex items-center justify-end gap-3 pt-4 border-t border-slate-100">
          <Button type="button" variant="outline" onClick={onClose}>
            {t('common.cancel', { defaultValue: 'Cancel' })}
          </Button>
          <Button type="submit" variant="primary" isLoading={isSubmitting} icon={Target}>
            {initialGoal
              ? t('goals.saveChanges', { defaultValue: 'Save Changes' })
              : t('goals.createGoalBtn', { defaultValue: 'Create Goal' })}
          </Button>
        </div>
      </form>
    </Modal>
  );
};

export default CreateGoalModal;
