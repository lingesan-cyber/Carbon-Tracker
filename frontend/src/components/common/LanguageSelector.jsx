import React, { useState, useRef, useEffect, useMemo } from 'react';
import { useTranslation } from 'react-i18next';
import { Globe, ChevronDown, Check, Search, X } from 'lucide-react';
import { SUPPORTED_LANGUAGES, getLanguageConfig } from '../../i18n/languages';
import { userService } from '../../services/userService';

const LanguageSelector = ({ variant = 'default', className = '' }) => {
  const { t, i18n } = useTranslation();
  const [isOpen, setIsOpen] = useState(false);
  const [searchQuery, setSearchQuery] = useState('');
  const dropdownRef = useRef(null);
  const searchInputRef = useRef(null);

  const currentLangCode = i18n.language ? i18n.language.split('-')[0] : 'en';
  const currentLang = getLanguageConfig(currentLangCode);

  // Close dropdown on click outside or escape key
  useEffect(() => {
    const handleClickOutside = (event) => {
      if (dropdownRef.current && !dropdownRef.current.contains(event.target)) {
        setIsOpen(false);
      }
    };
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        setIsOpen(false);
      }
    };

    if (isOpen) {
      document.addEventListener('mousedown', handleClickOutside);
      document.addEventListener('keydown', handleKeyDown);
    }
    return () => {
      document.removeEventListener('mousedown', handleClickOutside);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [isOpen]);

  // Focus search input on dropdown open; reset search on close
  useEffect(() => {
    if (isOpen) {
      const timer = setTimeout(() => {
        searchInputRef.current?.focus();
      }, 50);
      return () => clearTimeout(timer);
    } else {
      setSearchQuery('');
    }
  }, [isOpen]);

  // Filter languages by native name, English name, or language code
  const filteredLanguages = useMemo(() => {
    const query = searchQuery.trim().toLowerCase();
    if (!query) return SUPPORTED_LANGUAGES;

    return SUPPORTED_LANGUAGES.filter((lang) => {
      const englishName = (lang.name || '').toLowerCase();
      const nativeName = (lang.nativeName || '').toLowerCase();
      const code = (lang.code || '').toLowerCase();

      return (
        englishName.includes(query) ||
        nativeName.includes(query) ||
        code === query ||
        code.startsWith(query)
      );
    });
  }, [searchQuery]);

  const handleSelectLanguage = (code) => {
    i18n.changeLanguage(code);
    setIsOpen(false);
    setSearchQuery('');

    try {
      const token = localStorage.getItem('carbon_tracker_token');
      const storedUser = JSON.parse(localStorage.getItem('carbon_tracker_user') || '{}');
      if (token && storedUser?.role && storedUser.role !== 'ORGANIZATION' && !storedUser?.mustChangePassword) {
        userService.updatePreferences({ preferredLanguage: code }).catch(() => {});
      }
    } catch {
      // Ignore silent preference sync error
    }
  };

  const handleSearchKeyDown = (e) => {
    if (e.key === 'Enter' && filteredLanguages.length > 0) {
      e.preventDefault();
      handleSelectLanguage(filteredLanguages[0].code);
    }
  };

  const isDarkVariant = variant === 'dark';

  return (
    <div className={`relative inline-block text-left ${className}`} ref={dropdownRef}>
      {/* Selector Trigger Button */}
      <button
        type="button"
        onClick={() => setIsOpen(!isOpen)}
        className={`inline-flex items-center gap-2 px-3 py-1.5 rounded-xl text-xs font-semibold transition-all duration-200 border cursor-pointer ${
          isDarkVariant
            ? 'bg-emerald-900/60 border-emerald-700/80 text-emerald-100 hover:bg-emerald-800/80 hover:text-white'
            : 'bg-white hover:bg-slate-50 border-slate-200/90 text-slate-700 shadow-sm hover:border-emerald-300'
        }`}
        aria-expanded={isOpen}
        aria-haspopup="true"
        title={t('languageSelector.changeLanguage')}
      >
        <Globe className={`w-3.5 h-3.5 ${isDarkVariant ? 'text-emerald-300' : 'text-emerald-600'}`} />
        <span className="max-w-[85px] sm:max-w-none truncate font-medium">
          {currentLang.nativeName}
        </span>
        <ChevronDown
          className={`w-3.5 h-3.5 transition-transform duration-200 opacity-60 ${
            isOpen ? 'rotate-180' : ''
          }`}
        />
      </button>

      {/* Language Options Dropdown Menu */}
      {isOpen && (
        <div className="absolute right-0 mt-2 w-64 sm:w-72 bg-white rounded-2xl shadow-xl border border-slate-200/90 z-50 animate-fade-in flex flex-col overflow-hidden">
          {/* Top Search Header - Fixed and visible while list scrolls */}
          <div className="p-2.5 bg-slate-50/70 border-b border-slate-100">
            <div className="relative flex items-center">
              <Search className="w-3.5 h-3.5 absolute left-2.5 text-slate-400 pointer-events-none" />
              <input
                ref={searchInputRef}
                type="text"
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                onKeyDown={handleSearchKeyDown}
                placeholder={t('languageSelector.searchPlaceholder')}
                className="w-full pl-8 pr-7 py-1.5 text-xs bg-white text-slate-800 placeholder-slate-400 rounded-xl border border-slate-200 focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-500/20 transition-all duration-150"
                autoComplete="off"
                spellCheck="false"
              />
              {searchQuery && (
                <button
                  type="button"
                  onClick={() => {
                    setSearchQuery('');
                    searchInputRef.current?.focus();
                  }}
                  className="absolute right-2 p-0.5 rounded-full text-slate-400 hover:text-slate-600 hover:bg-slate-200/60 transition-colors cursor-pointer"
                  aria-label={t('admin.clearSearch')}
                >
                  <X className="w-3.5 h-3.5" />
                </button>
              )}
            </div>

            <div className="flex items-center justify-between mt-2 px-1 text-[10px] font-bold uppercase tracking-wider text-slate-400">
              <span>{t('languageSelector.selectLanguage')}</span>
              <span className="font-semibold text-slate-500 lowercase tracking-normal">
                {filteredLanguages.length}{' '}
                {filteredLanguages.length === 1
                  ? t('languageSelector.langSingular')
                  : t('languageSelector.langPlural')}
              </span>
            </div>
          </div>

          {/* Vertically Scrollable Language List */}
          <div className="py-1 max-h-56 sm:max-h-64 overflow-y-auto overscroll-contain divide-y divide-slate-50 scrollbar-thin scrollbar-thumb-slate-200 hover:scrollbar-thumb-slate-300">
            {filteredLanguages.length === 0 ? (
              <div className="py-6 px-4 text-center select-none">
                <Search className="w-5 h-5 mx-auto text-slate-300 mb-1.5 opacity-60" />
                <p className="text-xs font-semibold text-slate-600">{t('languageSelector.noResults')}</p>
                <p className="text-[11px] text-slate-400 mt-0.5">{t('languageSelector.tryAgain')}</p>
              </div>
            ) : (
              filteredLanguages.map((lang) => {
                const isSelected = lang.code === currentLangCode;
                return (
                  <button
                    key={lang.code}
                    type="button"
                    onClick={() => handleSelectLanguage(lang.code)}
                    className={`w-full flex items-center justify-between px-3.5 py-2.5 text-xs transition-colors text-left group cursor-pointer ${
                      isSelected
                        ? 'bg-emerald-50 text-emerald-900 font-bold'
                        : 'text-slate-700 hover:bg-slate-50 hover:text-emerald-800'
                    }`}
                    dir={lang.dir}
                  >
                    <div className="flex items-center gap-2 min-w-0">
                      <span
                        className={`text-sm font-semibold truncate ${
                          isSelected ? 'text-emerald-950 font-bold' : 'text-slate-900 group-hover:text-emerald-900'
                        }`}
                      >
                        {lang.nativeName}
                      </span>
                      <span
                        className={`text-[11px] font-normal ${
                          isSelected ? 'text-emerald-700/80 font-medium' : 'text-slate-400'
                        }`}
                      >
                        ({lang.name})
                      </span>
                    </div>

                    {isSelected && (
                      <Check className="w-4 h-4 text-emerald-600 flex-shrink-0 ml-2" />
                    )}
                  </button>
                );
              })
            )}
          </div>
        </div>
      )}
    </div>
  );
};

export default LanguageSelector;
