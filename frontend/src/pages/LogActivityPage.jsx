import React, { useState, useEffect, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router-dom';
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
  ArrowRight,
  ArrowLeft,
  CheckCircle2,
  Leaf,
  Trees,
  Smartphone,
  Fuel,
  Info,
  ShieldCheck,
} from 'lucide-react';
import Button from '../components/common/Button';
import { CATEGORIES, ACTIVITY_TYPES } from '../utils/constants';
import { calculateEmission, calculateEquivalents, getLocalDateString } from '../utils/emissionCalculator';
import { activityService } from '../services/activityService';
import { useNotification } from '../context/NotificationContext';
import { translateActivityType, translateActivityTip, translateCategory, translateUnit } from '../utils/dynamicTranslation';

const categoryIconMap = {
  TRANSPORTATION: Car,
  ENERGY: Zap,
  FOOD: Utensils,
  WASTE: Trash2,
  SHOPPING: ShoppingBag,
};

// Smooth animated counter component
const AnimatedNumber = ({ value }) => {
  const [displayValue, setDisplayValue] = useState(value);
  const prevValueRef = useRef(value);
  const frameRef = useRef(null);

  useEffect(() => {
    const startValue = prevValueRef.current;
    const endValue = value;
    prevValueRef.current = value;

    if (startValue === endValue) {
      setDisplayValue(endValue);
      return;
    }

    const duration = 400; // ms
    const startTime = performance.now();

    const animate = (currentTime) => {
      const elapsed = currentTime - startTime;
      const progress = Math.min(elapsed / duration, 1);
      // Ease-out cubic curve
      const ease = 1 - Math.pow(1 - progress, 3);
      const current = startValue + (endValue - startValue) * ease;
      setDisplayValue(current);

      if (progress < 1) {
        frameRef.current = requestAnimationFrame(animate);
      } else {
        setDisplayValue(endValue);
      }
    };

    frameRef.current = requestAnimationFrame(animate);
    return () => {
      if (frameRef.current) {
        cancelAnimationFrame(frameRef.current);
      }
    };
  }, [value]);

  return <span>{displayValue.toFixed(2)}</span>;
};

const LogActivityPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { showNotification } = useNotification();

  // Form State
  const [category, setCategory] = useState('TRANSPORTATION');
  const [activityType, setActivityType] = useState('petrol_car');
  const [quantity, setQuantity] = useState(15);
  const [date, setDate] = useState(getLocalDateString);
  const [notes, setNotes] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [isPulsing, setIsPulsing] = useState(false);
  const pulseTimerRef = useRef(null);

  const triggerPulse = () => {
    setIsPulsing(true);
    if (pulseTimerRef.current) clearTimeout(pulseTimerRef.current);
    pulseTimerRef.current = setTimeout(() => setIsPulsing(false), 500);
  };

  useEffect(() => {
    return () => {
      if (pulseTimerRef.current) clearTimeout(pulseTimerRef.current);
    };
  }, []);

  // Filter available activity types by selected category
  const filteredTypes = ACTIVITY_TYPES.filter((item) => item.category === category);

  const handleCategorySelect = (newCat) => {
    setCategory(newCat);
    const typesInCat = ACTIVITY_TYPES.filter((item) => item.category === newCat);
    if (typesInCat.length > 0 && !typesInCat.some((item) => item.id === activityType)) {
      setActivityType(typesInCat[0].id);
    }
    triggerPulse();
  };

  const handleActivityTypeChange = (newType) => {
    setActivityType(newType);
    triggerPulse();
  };

  const handleQuantityChange = (val) => {
    setQuantity(val);
    triggerPulse();
  };

  const selectedDef = ACTIVITY_TYPES.find((item) => item.id === activityType) || filteredTypes[0];
  const calculatedEmissions = calculateEmission(activityType, quantity);
  const equivalents = calculateEquivalents(calculatedEmissions);

  // Determine Impact Level Badge
  const getImpactBadge = () => {
    if (calculatedEmissions <= 0) {
      return {
        label: t('logActivity.impactZero'),
        bg: 'bg-emerald-50 text-emerald-800 border-emerald-300',
        dot: 'bg-emerald-500',
      };
    }
    if (calculatedEmissions < 3) {
      return {
        label: t('logActivity.impactLow'),
        bg: 'bg-teal-50 text-teal-800 border-teal-300',
        dot: 'bg-teal-500',
      };
    }
    if (calculatedEmissions < 10) {
      return {
        label: t('logActivity.impactModerate'),
        bg: 'bg-amber-50 text-amber-800 border-amber-300',
        dot: 'bg-amber-500',
      };
    }
    return {
      label: t('logActivity.impactHigh'),
      bg: 'bg-rose-50 text-rose-800 border-rose-300',
      dot: 'bg-rose-500',
    };
  };

  const impactBadge = getImpactBadge();

  // Form Submission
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

      await activityService.addActivity(payload);

      showNotification(t('notifications.activityLogged'), 'success');
      window.dispatchEvent(new CustomEvent('carbon:activity-updated'));

      // Reset form fields so the user can log another activity immediately
      setCategory('TRANSPORTATION');
      setActivityType('petrol_car');
      setQuantity('');
      setDate(getLocalDateString());
      setNotes('');
      setError('');
      triggerPulse();
    } catch (err) {
      console.error('Failed to log activity:', err);
      const msg = err.response?.data?.message || err.message || t('logActivity.saveError', { defaultValue: 'Failed to save activity' });
      setError(msg);
      showNotification(msg, 'error');
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="space-y-8 animate-fade-in pb-16 max-w-7xl mx-auto">
      {/* 1. Sustainability Intro Header */}
      <div className="relative overflow-hidden rounded-3xl bg-gradient-to-r from-emerald-900 via-forest-900 to-emerald-950 p-6 sm:p-8 text-white shadow-card border border-emerald-800/50">
        <div className="absolute top-0 right-0 -mt-10 -mr-10 w-72 h-72 rounded-full bg-emerald-500/10 blur-3xl pointer-events-none" />
        <div className="relative z-10 flex flex-col md:flex-row md:items-center justify-between gap-6">
          <div className="space-y-2 max-w-2xl">
            <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-emerald-800/80 text-emerald-200 border border-emerald-700/60 text-xs font-semibold">
              <Leaf className="w-3.5 h-3.5 text-emerald-400" />
              <span>{t('logActivity.ghgProtocolNotice')}</span>
            </div>
            <h1 className="text-2xl sm:text-3xl font-extrabold tracking-tight text-white">
              {t('logActivity.title')}
            </h1>
            <p className="text-sm text-emerald-100/90 leading-relaxed font-normal">
              {t('logActivity.subtitle')}
            </p>
          </div>

          <div className="flex flex-wrap sm:flex-nowrap items-center gap-3">
            <div className="bg-emerald-800/50 backdrop-blur-sm border border-emerald-700/50 rounded-2xl px-4 py-3 text-center min-w-[120px]">
              <span className="block text-[11px] font-medium uppercase tracking-wider text-emerald-300">
                {t('logActivity.precisionModel')}
              </span>
              <span className="text-sm font-bold text-white flex items-center justify-center gap-1 mt-0.5">
                <ShieldCheck className="w-4 h-4 text-emerald-400" /> {t('logActivity.ipccFactors')}
              </span>
            </div>
            <div className="bg-emerald-800/50 backdrop-blur-sm border border-emerald-700/50 rounded-2xl px-4 py-3 text-center min-w-[120px]">
              <span className="block text-[11px] font-medium uppercase tracking-wider text-emerald-300">
                {t('logActivity.calculationMode')}
              </span>
              <span className="text-sm font-bold text-white flex items-center justify-center gap-1 mt-0.5">
                <Sparkles className="w-4 h-4 text-emerald-400" /> {t('logActivity.realtime')}
              </span>
            </div>
          </div>
        </div>
      </div>

      {/* 2. Visual Step Indicator */}
      <div className="bg-white rounded-2xl border border-slate-200/90 shadow-sm p-4 sm:p-5">
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
          {/* Step 1 */}
          <div className="flex items-center gap-3 p-2.5 rounded-xl bg-emerald-50/70 border border-emerald-200/60">
            <div className="w-8 h-8 rounded-lg bg-emerald-600 text-white flex items-center justify-center font-bold text-xs shadow-sm flex-shrink-0">
              1
            </div>
            <div className="min-w-0">
              <span className="block text-[10px] font-bold uppercase tracking-wider text-emerald-700">
                {t('logActivity.step1')}
              </span>
              <span className="block text-xs font-semibold text-slate-800 truncate">
                {t('logActivity.stepCategory')}
              </span>
            </div>
          </div>

          {/* Step 2 */}
          <div className="flex items-center gap-3 p-2.5 rounded-xl bg-emerald-50/70 border border-emerald-200/60">
            <div className="w-8 h-8 rounded-lg bg-emerald-600 text-white flex items-center justify-center font-bold text-xs shadow-sm flex-shrink-0">
              2
            </div>
            <div className="min-w-0">
              <span className="block text-[10px] font-bold uppercase tracking-wider text-emerald-700">
                {t('logActivity.step2')}
              </span>
              <span className="block text-xs font-semibold text-slate-800 truncate">
                {t('logActivity.stepType')}
              </span>
            </div>
          </div>

          {/* Step 3 */}
          <div className="flex items-center gap-3 p-2.5 rounded-xl bg-emerald-50/70 border border-emerald-200/60">
            <div className="w-8 h-8 rounded-lg bg-emerald-600 text-white flex items-center justify-center font-bold text-xs shadow-sm flex-shrink-0">
              3
            </div>
            <div className="min-w-0">
              <span className="block text-[10px] font-bold uppercase tracking-wider text-emerald-700">
                {t('logActivity.step3')}
              </span>
              <span className="block text-xs font-semibold text-slate-800 truncate">
                {t('logActivity.stepQtyDate')}
              </span>
            </div>
          </div>

          {/* Step 4 */}
          <div className="flex items-center gap-3 p-2.5 rounded-xl bg-teal-50/70 border border-teal-200/60">
            <div className="w-8 h-8 rounded-lg bg-teal-600 text-white flex items-center justify-center font-bold text-xs shadow-sm flex-shrink-0">
              4
            </div>
            <div className="min-w-0">
              <span className="block text-[10px] font-bold uppercase tracking-wider text-teal-700">
                {t('logActivity.step4')}
              </span>
              <span className="block text-xs font-semibold text-slate-800 truncate">
                {t('logActivity.stepResult')}
              </span>
            </div>
          </div>
        </div>
      </div>

      {/* 3. Main Two-Column Layout */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
        {/* Left Column: Activity Form (7 Cols) */}
        <div className="lg:col-span-7 bg-white rounded-3xl border border-slate-200/90 shadow-sm p-6 sm:p-8 space-y-7">
          <div className="border-b border-slate-100 pb-4 flex items-center justify-between">
            <div>
              <h2 className="text-lg font-bold text-slate-900 tracking-tight">
                {t('logActivity.activityDetails')}
              </h2>
              <p className="text-xs text-slate-500 mt-0.5">
                {t('logActivity.fillParameters')}
              </p>
            </div>
            <span className="text-xs font-semibold text-emerald-700 bg-emerald-50 border border-emerald-200 px-3 py-1 rounded-full">
              {t('logActivity.optionsAvailable', { count: filteredTypes.length })}
            </span>
          </div>

          <form onSubmit={handleSubmit} className="space-y-6">
            {error && (
              <div className="p-4 rounded-2xl bg-rose-50 border border-rose-200 text-rose-800 text-xs flex items-center gap-3 animate-fade-in">
                <AlertCircle className="w-5 h-5 flex-shrink-0 text-rose-600" />
                <span className="font-medium">{error}</span>
              </div>
            )}

            {/* 1. Category Selection Grid */}
            <div className="space-y-2.5">
              <div className="flex items-center justify-between">
                <label className="block text-xs font-bold uppercase tracking-wider text-slate-700">
                  1. {t('logActivity.selectCategory')}
                </label>
                <span className="text-[11px] font-medium text-slate-400">
                  {t('logActivity.emissionDomains')}
                </span>
              </div>

              <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-5 gap-2.5">
                {Object.entries(CATEGORIES).map(([catKey, cat]) => {
                  const Icon = categoryIconMap[catKey] || Sparkles;
                  const isSelected = category === catKey;
                  return (
                    <button
                      type="button"
                      key={catKey}
                      onClick={() => handleCategorySelect(catKey)}
                      className={`flex flex-col items-center justify-center p-3 rounded-2xl border text-center transition-all duration-200 group ${
                        isSelected
                          ? 'bg-emerald-50/90 border-emerald-600 text-emerald-900 ring-2 ring-emerald-500/20 shadow-sm scale-[1.02]'
                          : 'bg-white border-slate-200 text-slate-600 hover:border-slate-300 hover:bg-slate-50'
                      }`}
                    >
                      <div
                        className={`w-9 h-9 rounded-xl flex items-center justify-center mb-1.5 transition-colors ${
                          isSelected
                            ? 'bg-emerald-600 text-white shadow-sm'
                            : 'bg-slate-100 text-slate-500 group-hover:bg-slate-200'
                        }`}
                      >
                        <Icon className="w-5 h-5" />
                      </div>
                      <span className="text-xs font-bold truncate w-full">
                        {translateCategory(catKey)}
                      </span>
                    </button>
                  );
                })}
              </div>
            </div>

            {/* 2. Activity Type Selection */}
            <div className="space-y-2">
              <div className="flex items-center justify-between">
                <label className="block text-xs font-bold uppercase tracking-wider text-slate-700">
                  2. {t('logActivity.selectType')}
                </label>
                <span className="text-[11px] font-semibold text-emerald-700">
                  {t('logActivity.factor')} {selectedDef?.factor} {t('common.kgCO2e')} / {translateUnit(selectedDef?.unit)}
                </span>
              </div>

              <div className="relative">
                <select
                  value={activityType}
                  onChange={(e) => handleActivityTypeChange(e.target.value)}
                  className="w-full px-4 py-3 bg-white border border-slate-300 rounded-2xl text-sm font-semibold text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-emerald-500 transition-all appearance-none cursor-pointer"
                >
                  {filteredTypes.map((type) => (
                    <option key={type.id} value={type.id}>
                      {translateActivityType(type.id)} — ({translateUnit(type.unit)}) [{t('logActivity.factor')} {type.factor}]
                    </option>
                  ))}
                </select>
                <div className="pointer-events-none absolute right-4 top-1/2 -translate-y-1/2 text-slate-400">
                  <ArrowRight className="w-4 h-4 rotate-90" />
                </div>
              </div>

              {selectedDef?.tip && (
                <div className="p-3 rounded-xl bg-slate-50 border border-slate-200/80 text-xs text-slate-600 flex items-start gap-2 mt-1.5">
                  <HelpCircle className="w-4 h-4 text-emerald-600 flex-shrink-0 mt-0.5" />
                  <span className="leading-relaxed">{translateActivityTip(selectedDef.id, selectedDef.tip)}</span>
                </div>
              )}
            </div>

            {/* 3. Quantity & Date */}
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div className="space-y-2">
                <label className="block text-xs font-bold uppercase tracking-wider text-slate-700">
                  3. {t('logActivity.quantity')} ({translateUnit(selectedDef?.unit, t) || 'units'})
                </label>
                <div className="relative">
                  <input
                    type="number"
                    step="any"
                    min="0.01"
                    required
                    value={quantity}
                    onChange={(e) => handleQuantityChange(e.target.value)}
                    placeholder={t('logActivity.quantityPlaceholder', { defaultValue: 'e.g. 25' })}
                    className="w-full px-4 py-3 bg-white border border-slate-300 rounded-2xl text-base font-bold text-slate-900 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-emerald-500 pr-16 transition-all"
                  />
                  <span className="absolute right-4 top-1/2 -translate-y-1/2 text-xs font-bold text-slate-400 uppercase tracking-wider">
                    {translateUnit(selectedDef?.unit, t)}
                  </span>
                </div>
                <p className="text-[11px] text-slate-400 font-normal">
                  {t('logActivity.enterQuantityPrompt')}
                </p>
              </div>

              <div className="space-y-2">
                <label className="block text-xs font-bold uppercase tracking-wider text-slate-700">
                  4. {t('logActivity.activityDate')}
                </label>
                <div className="relative">
                  <input
                    type="date"
                    required
                    value={date}
                    onChange={(e) => setDate(e.target.value)}
                    className="w-full px-4 py-3 bg-white border border-slate-300 rounded-2xl text-sm font-semibold text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-emerald-500 transition-all cursor-pointer"
                  />
                </div>
                <p className="text-[11px] text-slate-400 font-normal">
                  {t('logActivity.defaultCurrentDate')}
                </p>
              </div>
            </div>

            {/* 4. Optional Route / Notes */}
            <div className="space-y-2">
              <label className="block text-xs font-bold uppercase tracking-wider text-slate-700">
                5. {t('logActivity.notes')}
              </label>
              <input
                type="text"
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                placeholder={t('logActivity.notesPlaceholder')}
                className="w-full px-4 py-2.5 bg-white border border-slate-300 rounded-2xl text-sm text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-emerald-500 placeholder:text-slate-400 transition-all"
              />
            </div>

            {/* 5. Action Buttons */}
            <div className="pt-4 border-t border-slate-100 flex items-center justify-between gap-3">
              <Button
                type="button"
                variant="outline"
                size="md"
                onClick={() => navigate('/dashboard')}
                disabled={isSubmitting}
                icon={ArrowLeft}
              >
                {t('common.cancel')}
              </Button>

              <Button
                type="submit"
                variant="primary"
                size="md"
                isLoading={isSubmitting}
                icon={CheckCircle2}
                className="px-6 shadow-md shadow-emerald-700/20"
              >
                {t('logActivity.logButton')}
              </Button>
            </div>
          </form>
        </div>

        {/* Right Column: Live Animated Carbon Footprint Preview (5 Cols) */}
        <div className="lg:col-span-5 space-y-6 lg:sticky lg:top-24">
          {/* Animated Carbon Result Card */}
          <div
            className={`rounded-3xl bg-gradient-to-br from-forest-950 via-emerald-950 to-forest-900 text-white p-6 sm:p-7 shadow-card border border-emerald-800/60 relative overflow-hidden transition-all duration-300 ${
              isPulsing ? 'ring-2 ring-emerald-400/60 scale-[1.01]' : ''
            }`}
          >
            {/* Background Glow */}
            <div className="absolute top-0 right-0 -mt-6 -mr-6 w-44 h-44 rounded-full bg-emerald-500/15 blur-2xl pointer-events-none" />

            <div className="relative z-10 space-y-5">
              {/* Header Badge */}
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2 text-emerald-300 font-bold text-xs uppercase tracking-wider">
                  <Calculator className="w-4 h-4 text-emerald-400" />
                  <span>{t('logActivity.liveFootprint')}</span>
                </div>
                <div className={`px-2.5 py-0.5 rounded-full border text-[11px] font-bold flex items-center gap-1.5 ${impactBadge.bg}`}>
                  <span className={`w-1.5 h-1.5 rounded-full ${impactBadge.dot}`} />
                  <span>{impactBadge.label}</span>
                </div>
              </div>

              {/* Animated Display Value */}
              <div className="py-2">
                <div className="flex items-baseline gap-2">
                  <span className="text-4xl sm:text-5xl font-black tracking-tight text-white font-mono">
                    {calculatedEmissions < 0 ? '' : '+'}
                    <AnimatedNumber value={calculatedEmissions} />
                  </span>
                  <span className="text-sm sm:text-base font-bold text-emerald-300">
                    {t('common.kgCO2e')}
                  </span>
                </div>
                <p className="text-xs text-emerald-200/70 mt-1">
                  {t('logActivity.totalGhgEquivalent', { defaultValue: 'Total greenhouse gas equivalent for this activity' })}
                </p>
              </div>

              {/* Exact Formula Breakdown */}
              <div className="p-4 rounded-2xl bg-white/5 border border-white/10 backdrop-blur-sm space-y-2">
                <div className="text-[11px] font-bold uppercase tracking-wider text-emerald-300 flex items-center justify-between">
                  <span>{t('logActivity.calculationFormula')}</span>
                  <span className="text-[10px] text-slate-300">{t('logActivity.ghgProtocolLabel', { defaultValue: 'GHG Protocol' })}</span>
                </div>
                <div className="text-xs font-mono text-white bg-black/20 p-2.5 rounded-xl border border-white/5 leading-relaxed">
                  <span className="text-emerald-300 font-bold">{quantity || 0} {translateUnit(selectedDef?.unit)}</span>
                  {' '}&times;{' '}
                  <span className="text-teal-300 font-bold">{selectedDef?.factor} {t('common.kgCO2e')}/{translateUnit(selectedDef?.unit)}</span>
                  {' '}={' '}
                  <span className="text-white font-bold">{calculatedEmissions} {t('common.kgCO2e')}</span>
                </div>
                <div className="flex items-center justify-between text-[11px] text-emerald-200/80 pt-1">
                  <span>{t('logActivity.factor')}</span>
                  <span className="font-semibold text-white">{selectedDef?.factor} {t('common.kgCO2e')} / {translateUnit(selectedDef?.unit)}</span>
                </div>
              </div>

              {/* Environmental Equivalents */}
              <div className="space-y-2 pt-1">
                <span className="text-[11px] font-bold uppercase tracking-wider text-emerald-300 block">
                  {t('logActivity.equivalentsTitle')}
                </span>

                <div className="grid grid-cols-3 gap-2">
                  <div className="p-2.5 rounded-xl bg-white/5 border border-white/10 text-center">
                    <Trees className="w-4 h-4 text-emerald-400 mx-auto mb-1" />
                    <span className="block text-xs font-bold text-white">
                      {equivalents.treesNeeded}
                    </span>
                    <span className="block text-[10px] text-emerald-200/70 truncate">
                      {t('ecoProgress.treeYears')}
                    </span>
                  </div>

                  <div className="p-2.5 rounded-xl bg-white/5 border border-white/10 text-center">
                    <Smartphone className="w-4 h-4 text-sky-400 mx-auto mb-1" />
                    <span className="block text-xs font-bold text-white">
                      {equivalents.smartphoneCharges}
                    </span>
                    <span className="block text-[10px] text-emerald-200/70 truncate">
                      {t('ecoProgress.phoneCharges')}
                    </span>
                  </div>

                  <div className="p-2.5 rounded-xl bg-white/5 border border-white/10 text-center">
                    <Fuel className="w-4 h-4 text-amber-400 mx-auto mb-1" />
                    <span className="block text-xs font-bold text-white">
                      {equivalents.gasolineLiters} L
                    </span>
                    <span className="block text-[10px] text-emerald-200/70 truncate">
                      {t('ecoProgress.gasolineLiters')}
                    </span>
                  </div>
                </div>
              </div>
            </div>
          </div>

          {/* Educational Science Card: How Emissions Are Calculated */}
          <div className="bg-white rounded-3xl border border-slate-200/90 shadow-sm p-6 space-y-4">
            <div className="flex items-center gap-2.5 text-slate-900">
              <div className="w-8 h-8 rounded-xl bg-emerald-100 text-emerald-800 flex items-center justify-center flex-shrink-0">
                <Info className="w-4 h-4" />
              </div>
              <div>
                <h3 className="text-sm font-bold text-slate-900">
                  {t('logActivity.howFactorsWork')}
                </h3>
                <p className="text-[11px] text-slate-500">
                  {t('logActivity.accountingMethodology')}
                </p>
              </div>
            </div>

            <p className="text-xs text-slate-600 leading-relaxed">
              {t('logActivity.factorsExplanation')}
            </p>

            <div className="p-3 rounded-2xl bg-slate-50 border border-slate-100 text-xs space-y-1.5 font-sans">
              <div className="flex items-center justify-between text-slate-700">
                <span className="font-semibold text-slate-900">{t('logActivity.ghgStandard')}</span>
                <span>{t('logActivity.scopeReporting')}</span>
              </div>
              <div className="flex items-center justify-between text-slate-700">
                <span className="font-semibold text-slate-900">{t('logActivity.dataSource')}</span>
                <span>{t('logActivity.officialFactors')}</span>
              </div>
              <div className="flex items-center justify-between text-slate-700">
                <span className="font-semibold text-slate-900">{t('logActivity.unitBasis')}</span>
                <span>{t('logActivity.co2eBasis')}</span>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};

export default LogActivityPage;
