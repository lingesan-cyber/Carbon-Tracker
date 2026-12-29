import i18n from '../i18n/i18n';

/**
 * In-memory translation cache to avoid repeated lookups and keep calculations O(1)
 * Key: `${lang}:${type}:${value}`
 */
const dynamicCache = new Map();

/**
 * Translates an uppercase or lowercase category name (e.g. "TRANSPORTATION", "Energy")
 * using the current i18n language.
 */
export const translateCategory = (category) => {
  if (!category) return '';
  const lang = i18n.language || 'en';
  const cacheKey = `${lang}:cat:${category}`;
  if (dynamicCache.has(cacheKey)) {
    return dynamicCache.get(cacheKey);
  }

  const trimmed = category.trim();
  const upperKey = trimmed.toUpperCase();
  const lowerKey = trimmed.toLowerCase();

  let translated = '';
  if (i18n.exists(`categories.${upperKey}`)) {
    translated = i18n.t(`categories.${upperKey}`);
  } else if (i18n.exists(`categories.${lowerKey}`)) {
    translated = i18n.t(`categories.${lowerKey}`);
  } else {
    translated = i18n.t(`categories.${upperKey}`, { defaultValue: category });
    if (translated === `categories.${upperKey}`) {
      translated = category;
    }
  }
  dynamicCache.set(cacheKey, translated);
  return translated;
};

/**
 * Translates activity tip text for a given activityId with a fallback tip string.
 */
export const translateActivityTip = (activityId, fallbackTip = '') => {
  if (!activityId) return fallbackTip || '';
  const normalized = String(activityId).trim().toLowerCase();
  return i18n.t(`activityTips.${normalized}`, { defaultValue: fallbackTip || '' });
};

/**
 * Formats a date using the active i18n language.
 */
export const formatLocalizedDate = (date, options = { month: 'short', day: 'numeric', year: 'numeric' }) => {
  if (!date) return '';
  const lang = i18n.language || 'en';
  let parsed = date instanceof Date ? date : null;
  if (!parsed) {
    const raw = typeof date === 'string' ? date.trim() : String(date);
    if (/^\d{4}-\d{2}-\d{2}$/.test(raw)) {
      parsed = new Date(`${raw}T00:00:00`);
    } else if (typeof raw === 'string' && raw.includes('T') && options && !options.hour && !options.minute) {
      parsed = new Date(`${raw.split('T')[0]}T00:00:00`);
    } else {
      parsed = new Date(raw);
    }
  }
  if (!parsed || Number.isNaN(parsed.getTime())) return String(date);
  try {
    return new Intl.DateTimeFormat(lang, options).format(parsed);
  } catch {
    return parsed.toLocaleDateString(lang, options);
  }
};

/**
 * Translates standard activity types (e.g. "petrol_car", "grid_electricity", "beef_meal")
 */
export const translateActivityType = (rawType) => {
  if (!rawType) return '';
  const lang = i18n.language || 'en';
  const cacheKey = `${lang}:act:${rawType}`;
  if (dynamicCache.has(cacheKey)) {
    return dynamicCache.get(cacheKey);
  }

  const normalized = rawType.trim().toLowerCase();
  let translated = i18n.t(`activityTypes.${normalized}`, { defaultValue: '' });
  if (!translated || translated === `activityTypes.${normalized}`) {
    // Format camel or snake case
    translated = rawType
      .replace(/_/g, ' ')
      .replace(/\b\w/g, (c) => c.toUpperCase());
  }
  dynamicCache.set(cacheKey, translated);
  return translated;
};

/**
 * Translates unit of measure (e.g. "km", "kWh", "liters", "meals")
 */
export const translateUnit = (unit) => {
  if (!unit) return '';
  const lang = i18n.language || 'en';
  const cacheKey = `${lang}:unit:${unit}`;
  if (dynamicCache.has(cacheKey)) {
    return dynamicCache.get(cacheKey);
  }

  const clean = unit.trim().toLowerCase();
  let translated = i18n.t(`units.${clean}`, { defaultValue: unit });
  dynamicCache.set(cacheKey, translated);
  return translated;
};

/**
 * Translates goal status (e.g. "ON_TRACK", "BEHIND", "AT_RISK", "OFF_TRACK", "FAILED", "EXPIRED", "INSUFFICIENT_DATA", "IN_PROGRESS", "COMPLETED", "PAUSED")
 */
export const translateGoalStatus = (status) => {
  if (!status) return '';
  const upper = status.trim().toUpperCase();
  switch (upper) {
    case 'ON_TRACK':
      return i18n.t('goals.statusOnTrack', { defaultValue: 'On Track' });
    case 'NEEDS_IMPROVEMENT':
    case 'BEHIND':
      return i18n.t('goals.statusNeedsImprovement', { defaultValue: 'Needs Improvement' });
    case 'AT_RISK':
      return i18n.t('goals.statusAtRisk', { defaultValue: 'At Risk' });
    case 'OFF_TRACK':
      return i18n.t('goals.statusOffTrack', { defaultValue: 'Off Track' });
    case 'FAILED':
      return i18n.t('goals.statusFailed', { defaultValue: 'Goal Failed' });
    case 'EXPIRED':
      return i18n.t('goals.statusExpired', { defaultValue: 'Expired' });
    case 'INSUFFICIENT_DATA':
      return i18n.t('goals.statusInsufficientData', { defaultValue: 'Insufficient Data' });
    case 'IN_PROGRESS':
      return i18n.t('goals.inProgress', { defaultValue: 'In Progress' });
    case 'COMPLETED':
    case 'ACHIEVED':
      return i18n.t('goals.statusAchieved', { defaultValue: 'Achieved' });
    case 'PAUSED':
      return i18n.t('goals.statusPaused', { defaultValue: 'Paused' });
    case 'ACTIVE':
      return i18n.t('common.active', { defaultValue: 'Active' });
    default:
      return status;
  }
};

/**
 * Translates recommendation difficulty token ("Easy", "Medium", "Hard")
 */
export const translateDifficulty = (diff) => {
  if (!diff || typeof diff !== 'string') return '';
  const lang = i18n.language || 'en';
  const cacheKey = `${lang}:diff:${diff}`;
  if (dynamicCache.has(cacheKey)) {
    return dynamicCache.get(cacheKey);
  }

  const token = diff.charAt(0).toUpperCase() + diff.slice(1).toLowerCase();
  const translated = i18n.t(`aiRecommendations.difficulty.${token}`, { defaultValue: diff });
  dynamicCache.set(cacheKey, translated);
  return translated;
};

/**
 * Translates recommendation impact token ("Low", "Medium", "High")
 */
export const translateImpact = (impact) => {
  if (!impact || typeof impact !== 'string') return '';
  const lang = i18n.language || 'en';
  const cacheKey = `${lang}:imp:${impact}`;
  if (dynamicCache.has(cacheKey)) {
    return dynamicCache.get(cacheKey);
  }

  const token = impact.charAt(0).toUpperCase() + impact.slice(1).toLowerCase();
  const translated = i18n.t(`aiRecommendations.impact.${token}`, { defaultValue: `${token} Impact` });
  dynamicCache.set(cacheKey, translated);
  return translated;
};

/**
 * Translates badge title and description based on badge name, id or key
 */
export const translateBadge = (badge) => {
  if (!badge) return { name: '', description: '' };
  const keyFromName = badge.name
    ? badge.name.trim().toLowerCase().replace(/[^\w\s]/g, '').replace(/\s+/g, '_')
    : '';
  const id = (badge.badgeKey || keyFromName || badge.id || '')
    .toString()
    .trim()
    .toLowerCase()
    .replace(/\s+/g, '_');

  const nameKey = `badges.items.${id}.name`;
  const descKey = `badges.items.${id}.description`;

  const name = i18n.t(nameKey, { defaultValue: badge.name || id });
  const description = i18n.t(descKey, { defaultValue: badge.description || '' });

  return { name, description };
};

/**
 * Translates an eco level name (e.g. "Eco Beginner", "Eco Explorer")
 */
export const translateEcoLevel = (levelName) => {
  if (!levelName || typeof levelName !== 'string') return '';
  const lang = (i18n.language || 'en').split('-')[0];
  const cacheKey = `${lang}:lvl:${levelName}`;
  if (dynamicCache.has(cacheKey)) {
    return dynamicCache.get(cacheKey);
  }

  const normalized = levelName.trim().toLowerCase().replace(/[^a-z0-9]/g, '_');
  let translated = i18n.t(`badges.levels.${normalized}`, { defaultValue: levelName });
  if (!translated || translated === `badges.levels.${normalized}`) {
    translated = levelName;
  }
  dynamicCache.set(cacheKey, translated);
  return translated;
};

/**
 * Translates a badge tier ("BRONZE", "SILVER", "GOLD", "PLATINUM", "ALL")
 */
export const translateTier = (tier) => {
  if (!tier || typeof tier !== 'string') return '';
  const lang = (i18n.language || 'en').split('-')[0];
  const cacheKey = `${lang}:tier:${tier}`;
  if (dynamicCache.has(cacheKey)) {
    return dynamicCache.get(cacheKey);
  }

  const normalized = tier.trim().toLowerCase();
  let translated = i18n.t(`badges.tiers.${normalized}`, { defaultValue: tier });
  if (!translated || translated === `badges.tiers.${normalized}`) {
    translated = tier.charAt(0).toUpperCase() + tier.slice(1).toLowerCase();
  }
  dynamicCache.set(cacheKey, translated);
  return translated;
};

/**
 * Translates a daily mission object
 */
export const translateMission = (mission) => {
  if (!mission) return { title: '', description: '' };
  const id = mission.id || '';
  const title = i18n.t(`badges.missions.${id}.title`, { defaultValue: mission.title || '' });
  const description = i18n.t(`badges.missions.${id}.description`, { defaultValue: mission.description || '' });
  return { title, description };
};

/**
 * Translates personal milestones
 */
export const translateMilestone = (milestone) => {
  if (!milestone) return { title: '', description: '' };
  const rawTitle = (milestone.title || '').toLowerCase();
  let key = 'first_activity';
  if (rawTitle.includes('3-day') || rawTitle.includes('streak') || rawTitle.includes('3 দিন') || rawTitle.includes('3-நாள்') || rawTitle.includes('3-દિવસ')) {
    key = 'streak_3_days';
  } else if (rawTitle.includes('collector') || rawTitle.includes('5+') || rawTitle.includes('5 বা') || rawTitle.includes('5+ பேட்ஜ்கள்') || rawTitle.includes('5+ બેજ')) {
    key = 'badge_collector';
  } else if (rawTitle.includes('level 2') || rawTitle.includes('explorer') || rawTitle.includes('நிலை 2') || rawTitle.includes('स्तर 2') || rawTitle.includes('સ્તર ૨')) {
    key = 'eco_explorer_level';
  } else if (rawTitle.includes('target') || rawTitle.includes('लक्ष्य') || rawTitle.includes('இலக்கு') || rawTitle.includes('లక్ష్యం')) {
    key = 'target_achieved';
  }

  const title = i18n.t(`badges.milestones.${key}.title`, { defaultValue: milestone.title || '' });
  const description = i18n.t(`badges.milestones.${key}.description`, { defaultValue: milestone.description || '' });
  return { title, description };
};

/**
 * Translates criteria unit tokens
 */
export const translateCriteriaUnit = (unit) => {
  if (!unit || typeof unit !== 'string') return '';
  const lang = (i18n.language || 'en').split('-')[0];
  const cacheKey = `${lang}:cunit:${unit}`;
  if (dynamicCache.has(cacheKey)) {
    return dynamicCache.get(cacheKey);
  }

  const normalized = unit.trim().toLowerCase().replace(/[\s-]+/g, '_');
  let translated = i18n.t(`badges.criteriaUnits.${normalized}`, { defaultValue: '' });
  if (!translated || translated === `badges.criteriaUnits.${normalized}`) {
    translated = unit;
  }
  dynamicCache.set(cacheKey, translated);
  return translated;
};

/**
 * Translates or generates localized motivational message
 */
export const translateMotivationalMessage = (msg, badge, remaining, unit) => {
  const badgeObj = badge ? translateBadge(badge) : { name: '' };
  const badgeName = badgeObj.name || badge?.name || '';
  const localizedUnit = translateCriteriaUnit(unit || 'activities');

  if (remaining !== undefined && remaining > 0 && badgeName) {
    return `${badgeName} - ${remaining} ${localizedUnit} ${i18n.t('badges.remainingNeeded', { defaultValue: 'needed' })}!`;
  }
  return msg || i18n.t('badges.keepGoing', { defaultValue: 'Keep logging activities to unlock honors!' });
};

/**
 * Translates dynamic system/notification messages matching known patterns
 */
export const translateDynamicMessage = (msg) => {
  if (!msg || typeof msg !== 'string') return msg;

  const lang = i18n.language || 'en';
  const cacheKey = `${lang}:msg:${msg}`;
  if (dynamicCache.has(cacheKey)) {
    return dynamicCache.get(cacheKey);
  }

  let result = msg;

  if (/goal.*at\s*risk/i.test(msg)) {
    result = i18n.t('notifications.goalAlertAtRisk', { defaultValue: msg });
  } else if (/goal.*(achieved|completed)/i.test(msg)) {
    result = i18n.t('notifications.goalCompleted', { defaultValue: msg });
  } else if (/goal.*paused/i.test(msg)) {
    result = i18n.t('notifications.goalPaused', { defaultValue: msg });
  } else if (/goal.*resumed/i.test(msg)) {
    result = i18n.t('notifications.goalResumed', { defaultValue: msg });
  } else if (/goal.*deleted/i.test(msg)) {
    result = i18n.t('notifications.goalDeleted', { defaultValue: msg });
  } else if (/goal.*saved|goal.*created/i.test(msg)) {
    result = i18n.t('notifications.goalSaved', { defaultValue: msg });
  } else if (/routine.*(logged|executed)/i.test(msg)) {
    result = i18n.t('routines.historyStatus.autoLogged', { defaultValue: msg });
  } else if (/routine.*skipped/i.test(msg)) {
    result = i18n.t('routines.skippedSuccess', { defaultValue: msg });
  } else if (/routine.*paused/i.test(msg)) {
    result = i18n.t('routines.pausedSuccess', { defaultValue: msg });
  } else if (/routine.*resumed/i.test(msg)) {
    result = i18n.t('routines.resumedSuccess', { defaultValue: msg });
  } else if (/routine.*deleted/i.test(msg)) {
    result = i18n.t('routines.deletedSuccess', { defaultValue: msg });
  } else if (/routine.*created/i.test(msg)) {
    result = i18n.t('routines.createdSuccess', { defaultValue: msg });
  } else if (/routine.*updated/i.test(msg)) {
    result = i18n.t('routines.updatedSuccess', { defaultValue: msg });
  } else if (/routine.*failed/i.test(msg)) {
    result = i18n.t('routines.historyStatus.failed', { defaultValue: msg });
  } else if (/welcome\s*back/i.test(msg)) {
    result = i18n.t('notifications.welcomeBack', { defaultValue: msg });
  } else if (/activity.*logged/i.test(msg)) {
    result = i18n.t('notifications.activityLogged', { defaultValue: msg });
  } else if (/activity.*updated/i.test(msg)) {
    result = i18n.t('notifications.activityUpdated', { defaultValue: msg });
  } else if (/activity.*deleted/i.test(msg)) {
    result = i18n.t('notifications.activityDeleted', { defaultValue: msg });
  } else if (/profile.*updated/i.test(msg)) {
    result = i18n.t('notifications.profileUpdated', { defaultValue: msg });
  }

  dynamicCache.set(cacheKey, result);
  return result;
};

export default {
  translateCategory,
  translateActivityType,
  translateActivityTip,
  formatLocalizedDate,
  translateUnit,
  translateGoalStatus,
  translateDifficulty,
  translateImpact,
  translateBadge,
  translateEcoLevel,
  translateTier,
  translateMission,
  translateMilestone,
  translateCriteriaUnit,
  translateMotivationalMessage,
  translateDynamicMessage,
};
