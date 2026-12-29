import { ACTIVITY_TYPES } from './constants';

/**
 * Calculates CO2e emissions in kilograms based on activity type and quantity
 * @param {string} activityTypeId
 * @param {number} quantity
 * @returns {number} emissions in kg CO2e
 */
export const calculateEmission = (activityTypeId, quantity) => {
  const activity = ACTIVITY_TYPES.find((a) => a.id === activityTypeId);
  if (!activity) return 0;
  const qty = parseFloat(quantity) || 0;
  return Number((qty * activity.factor).toFixed(2));
};

/**
 * Formats a kg CO2 value nicely with unit
 * @param {number} kg
 * @returns {string} e.g. "124.5 kg CO₂" or "1.24 t CO₂"
 */
export const formatEmission = (kg) => {
  const val = Number(kg) || 0;
  if (Math.abs(val) >= 1000) {
    return `${(val / 1000).toFixed(2)} t CO₂e`;
  }
  return `${val.toFixed(1)} kg CO₂e`;
};

/**
 * Formats carbon impact equivalents for intuitive understanding
 * @param {number} totalKg
 */
export const calculateEquivalents = (totalKg) => {
  const kg = Math.max(0, Number(totalKg) || 0);
  // Average mature tree absorbs ~22 kg CO2 per year (~1.83 kg per month)
  const treesNeeded = (kg / 22).toFixed(1);
  // Average petrol car emits ~0.192 kg CO2/km
  const carKmEquivalent = Math.round(kg / 0.192);
  // Average smartphone charge = ~0.00822 kg CO2
  const smartphoneCharges = Math.round(kg / 0.00822);
  // 1 liter of gasoline = ~2.31 kg CO2
  const gasolineLiters = (kg / 2.31).toFixed(1);

  return {
    treesNeeded: Number(treesNeeded),
    carKmEquivalent,
    smartphoneCharges,
    gasolineLiters: Number(gasolineLiters),
  };
};

/**
 * Safely parses any date string (YYYY-MM-DD or ISO) into a local Date without UTC shift
 * @param {Date|string} dateString
 * @returns {Date|null}
 */
export const parseLocalDate = (dateString) => {
  if (!dateString) return null;
  if (dateString instanceof Date) return dateString;
  const str = String(dateString).split('T')[0];
  const parts = str.split('-');
  if (parts.length === 3) {
    const y = parseInt(parts[0], 10);
    const m = parseInt(parts[1], 10) - 1;
    const d = parseInt(parts[2], 10);
    if (!isNaN(y) && !isNaN(m) && !isNaN(d)) {
      return new Date(y, m, d);
    }
  }
  return new Date(dateString);
};

/**
 * Formats date into readable string (e.g. "Nov 4, 2026")
 */
export const formatDate = (dateString) => {
  if (!dateString) return '';
  const date = parseLocalDate(dateString);
  if (!date || isNaN(date.getTime())) return String(dateString);
  return new Intl.DateTimeFormat('en-US', {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
  }).format(date);
};

/**
 * Returns formatted relative time like "Today", "Yesterday", or "X days ago"
 */
export const getRelativeTime = (dateString) => {
  if (!dateString) return '';
  const date = new Date(dateString);
  const now = new Date();
  const diffDays = Math.round((now - date) / (1000 * 60 * 60 * 24));

  if (diffDays === 0) return 'Today';
  if (diffDays === 1) return 'Yesterday';
  if (diffDays > 1 && diffDays < 7) return `${diffDays} days ago`;
  return formatDate(dateString);
};

/**
 * Returns a date string formatted as YYYY-MM-DD in the user's local timezone.
 * Avoids the UTC-shift bug caused by new Date().toISOString().
 * @param {Date|string} [d]
 * @returns {string} e.g. "2026-11-14"
 */
export const getLocalDateString = (d) => {
  const date = d ? (d instanceof Date ? d : new Date(d)) : new Date();
  if (isNaN(date.getTime())) return '';
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
};

/**
 * Date filtering presets for Activity Tracking
 */
export const DATE_FILTER_PRESETS = [
  { id: 'ALL', label: 'All Dates' },
  { id: 'TODAY', label: 'Today' },
  { id: 'YESTERDAY', label: 'Yesterday' },
  { id: 'THIS_WEEK', label: 'This Week' },
  { id: 'THIS_MONTH', label: 'This Month' },
  { id: 'CUSTOM', label: 'Custom Date Range' },
];

/**
 * Normalizes any date value (ISO string or Date) to YYYY-MM-DD
 * @param {Date|string} d
 * @returns {string}
 */
export const normalizeDateString = (d) => {
  if (!d) return '';
  if (typeof d === 'string') {
    const match = d.match(/^\d{4}-\d{2}-\d{2}/);
    if (match) return match[0];
  }
  return getLocalDateString(d);
};

/**
 * Calculates start and end YYYY-MM-DD strings and user-friendly labels for presets
 * @param {string} preset
 * @param {Date} [refDate]
 * @returns {{ startDate: string, endDate: string, label: string }}
 */
export const getDatePresetBounds = (preset, refDate = new Date()) => {
  const now = refDate instanceof Date ? refDate : new Date(refDate);
  const todayStr = getLocalDateString(now);

  if (preset === 'TODAY') {
    return {
      startDate: todayStr,
      endDate: todayStr,
      label: `Today (${formatDate(todayStr)})`,
    };
  }

  if (preset === 'YESTERDAY') {
    const y = new Date(now);
    y.setDate(now.getDate() - 1);
    const yStr = getLocalDateString(y);
    return {
      startDate: yStr,
      endDate: yStr,
      label: `Yesterday (${formatDate(yStr)})`,
    };
  }

  if (preset === 'THIS_WEEK') {
    // Current calendar week: Monday to Sunday
    const day = (now.getDay() + 6) % 7;
    const startW = new Date(now);
    startW.setDate(now.getDate() - day);
    const endW = new Date(startW);
    endW.setDate(startW.getDate() + 6);
    const sStr = getLocalDateString(startW);
    const eStr = getLocalDateString(endW);
    return {
      startDate: sStr,
      endDate: eStr,
      label: `This Week (${formatDate(sStr)} – ${formatDate(eStr)})`,
    };
  }

  if (preset === 'THIS_MONTH') {
    const startM = new Date(now.getFullYear(), now.getMonth(), 1);
    const endM = new Date(now.getFullYear(), now.getMonth() + 1, 0);
    const sStr = getLocalDateString(startM);
    const eStr = getLocalDateString(endM);
    const monthName = new Intl.DateTimeFormat('en-US', { month: 'short', year: 'numeric' }).format(now);
    return {
      startDate: sStr,
      endDate: eStr,
      label: `This Month (${monthName})`,
    };
  }

  return {
    startDate: '',
    endDate: '',
    label: 'All Dates',
  };
};
