import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import LanguageDetector from 'i18next-browser-languagedetector';

import en from './locales/en.json';

const SUPPORTED_LNGS = ['en', 'ta', 'hi', 'te', 'ml', 'kn', 'bn', 'mr', 'gu', 'pa', 'ur', 'or'];

// Lazy loaders keep initial load fast (especially over tunnels like ngrok)
// while preserving instant cached switching once a locale is loaded.
const localeLoaders = {
  ta: () => import('./locales/ta.json'),
  hi: () => import('./locales/hi.json'),
  te: () => import('./locales/te.json'),
  ml: () => import('./locales/ml.json'),
  kn: () => import('./locales/kn.json'),
  bn: () => import('./locales/bn.json'),
  mr: () => import('./locales/mr.json'),
  gu: () => import('./locales/gu.json'),
  pa: () => import('./locales/pa.json'),
  ur: () => import('./locales/ur.json'),
  or: () => import('./locales/or.json'),
};

const loadingLocales = new Map();

const normalizeLng = (lng) => {
  const base = String(lng || 'en').split('-')[0].toLowerCase();
  return SUPPORTED_LNGS.includes(base) ? base : 'en';
};

export const ensureLocaleLoaded = async (lng) => {
  const code = normalizeLng(lng);
  if (code === 'en' || i18n.hasResourceBundle(code, 'translation')) {
    return code;
  }
  const loader = localeLoaders[code];
  if (!loader) {
    return 'en';
  }
  if (!loadingLocales.has(code)) {
    const promise = loader()
      .then((mod) => {
        const bundle = mod?.default || mod;
        i18n.addResourceBundle(code, 'translation', bundle, true, true);
        i18n.emit('loaded', { [code]: ['translation'] });
      })
      .finally(() => {
        loadingLocales.delete(code);
      });
    loadingLocales.set(code, promise);
  }
  await loadingLocales.get(code);
  return code;
};

const resources = {
  en: { translation: en },
};

export const setLanguageDirection = (lng) => {
  const isRtl = normalizeLng(lng) === 'ur';
  document.documentElement.dir = isRtl ? 'rtl' : 'ltr';
  document.documentElement.lang = normalizeLng(lng);
};

i18n
  .use(LanguageDetector)
  .use(initReactI18next)
  .init({
    resources,
    fallbackLng: 'en',
    supportedLngs: SUPPORTED_LNGS,
    detection: {
      order: ['localStorage', 'navigator'],
      lookupLocalStorage: 'carbon_tracker_language',
      caches: ['localStorage'],
    },
    interpolation: {
      escapeValue: false, // React already protects against XSS
    },
  });

// Wrap changeLanguage so all existing callers automatically load the locale bundle first.
const originalChangeLanguage = i18n.changeLanguage.bind(i18n);
i18n.changeLanguage = async (lng, callback) => {
  const code = await ensureLocaleLoaded(lng);
  return originalChangeLanguage(code, callback);
};

// Handle initial and dynamic language direction updates
const initialLng = normalizeLng(i18n.language);
setLanguageDirection(initialLng);
if (initialLng !== 'en') {
  ensureLocaleLoaded(initialLng)
    .then((code) => {
      if (normalizeLng(i18n.language) === code) {
        i18n.emit('languageChanged', code);
      }
    })
    .catch((err) => {
      console.error(`Failed to load locale "${initialLng}":`, err);
    });
}

i18n.on('languageChanged', (lng) => {
  const code = normalizeLng(lng);
  setLanguageDirection(code);
  if (code !== 'en' && !i18n.hasResourceBundle(code, 'translation')) {
    ensureLocaleLoaded(code)
      .then(() => {
        if (normalizeLng(i18n.language) === code) {
          i18n.emit('languageChanged', code);
        }
      })
      .catch((err) => {
        console.error(`Failed to load locale "${code}":`, err);
      });
  }
  try {
    localStorage.setItem('carbon_tracker_language', code);
  } catch (err) {
    console.error('Failed to save language in localStorage:', err);
  }
});

export default i18n;
