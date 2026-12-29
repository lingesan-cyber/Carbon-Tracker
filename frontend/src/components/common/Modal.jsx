import React, { useEffect, useId } from 'react';
import { createPortal } from 'react-dom';
import { useTranslation } from 'react-i18next';
import { X } from 'lucide-react';

const Modal = ({
  isOpen,
  onClose,
  title,
  subtitle,
  children,
  footer = null,
  maxWidth = 'max-w-lg',
  centered = false,
  disableClose = false,
  icon: Icon = null,
  iconClassName = 'bg-emerald-50 border-emerald-100 text-emerald-800',
}) => {
  const { t } = useTranslation();
  const titleId = useId();
  const subtitleId = useId();

  useEffect(() => {
    if (!isOpen) return undefined;

    const handleKeyDown = (e) => {
      if (e.key === 'Escape' && !disableClose) {
        onClose();
      }
    };

    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    window.addEventListener('keydown', handleKeyDown);

    return () => {
      document.body.style.overflow = previousOverflow;
      window.removeEventListener('keydown', handleKeyDown);
    };
  }, [isOpen, onClose, disableClose]);

  if (!isOpen) return null;

  const handleBackdropClick = () => {
    if (!disableClose) {
      onClose();
    }
  };

  if (centered) {
    return createPortal(
      <div
        className="fixed inset-0 z-[9999] flex items-center justify-center p-3 sm:p-5 bg-slate-900/55 backdrop-blur-[2px] animate-modal-backdrop"
        onClick={handleBackdropClick}
      >
        {/* Centered Modal Dialog Box */}
        <div
          role="dialog"
          aria-modal="true"
          aria-labelledby={titleId}
          aria-describedby={subtitle ? subtitleId : undefined}
          className={`relative w-full ${maxWidth} max-h-[85vh] bg-white rounded-2xl shadow-2xl border border-slate-200/90 flex flex-col overflow-hidden animate-modal-dialog`}
          onClick={(e) => e.stopPropagation()}
        >
          {/* Header - Fixed */}
          <div className="flex items-start justify-between gap-4 px-5 sm:px-6 py-4 border-b border-slate-200/80 bg-white flex-shrink-0">
            <div className="flex items-start gap-3 min-w-0">
              {Icon && (
                <div
                  className={`flex h-10 w-10 flex-shrink-0 items-center justify-center rounded-xl border ${iconClassName}`}
                >
                  <Icon className="h-5 w-5" />
                </div>
              )}
              <div className="min-w-0">
                <h3
                  id={titleId}
                  className="text-base sm:text-lg font-bold text-slate-900 leading-snug tracking-tight"
                >
                  {title}
                </h3>
                {subtitle && (
                  <p id={subtitleId} className="text-xs text-slate-500 mt-0.5 leading-relaxed">
                    {subtitle}
                  </p>
                )}
              </div>
            </div>
            <button
              type="button"
              disabled={disableClose}
              onClick={handleBackdropClick}
              className="p-2 -mr-1.5 -mt-1 text-slate-400 hover:text-slate-700 hover:bg-slate-100 rounded-lg transition-colors flex-shrink-0 disabled:opacity-40 disabled:cursor-not-allowed focus:outline-none focus-visible:ring-2 focus-visible:ring-emerald-700/30"
              aria-label={t('common.close', { defaultValue: 'Close modal' })}
            >
              <X className="w-5 h-5" />
            </button>
          </div>

          {/* Scrollable Body */}
          <div className="px-5 sm:px-6 py-5 overflow-y-auto flex-1 min-h-0 overscroll-contain">
            {children}
          </div>

          {/* Optional Footer - Fixed */}
          {footer && (
            <div className="flex-shrink-0 bg-slate-50 border-t border-slate-200/80 px-5 sm:px-6 py-4 flex flex-col-reverse sm:flex-row sm:items-center sm:justify-end gap-2.5">
              {footer}
            </div>
          )}
        </div>
      </div>,
      document.body
    );
  }

  return createPortal(
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby={titleId}
      className="fixed inset-0 z-[9999] overflow-y-auto bg-slate-900/60 backdrop-blur-sm flex items-start justify-center p-2 sm:p-4 pt-3 sm:pt-6 md:pt-8"
    >
      {/* Backdrop click dismiss */}
      <div className="fixed inset-0 -z-10" onClick={handleBackdropClick} aria-hidden="true" />

      {/* Modal Dialog Box - Pinned toward top of viewport, fully responsive */}
      <div
        className={`relative w-full ${maxWidth} max-h-[calc(100vh-2rem)] sm:max-h-[calc(100vh-3.5rem)] bg-white rounded-2xl shadow-2xl border border-slate-200 z-10 flex flex-col overflow-hidden my-0`}
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header - Fixed & Always Visible */}
        <div className="flex items-center justify-between px-5 py-3 border-b border-slate-100 bg-slate-50/90 flex-shrink-0">
          <div>
            <h3 id={titleId} className="font-bold text-slate-900 text-base leading-tight">{title}</h3>
            {subtitle && <p className="text-[11px] text-slate-500 mt-0.5">{subtitle}</p>}
          </div>
          <button
            type="button"
            disabled={disableClose}
            onClick={handleBackdropClick}
            className="p-1.5 text-slate-400 hover:text-slate-600 hover:bg-slate-100 rounded-lg transition-colors ml-3 flex-shrink-0 disabled:opacity-40 disabled:cursor-not-allowed"
            aria-label={t('common.close', { defaultValue: 'Close modal' })}
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* Scrollable Body - Content scrolls smoothly while header & footer stay fixed */}
        <div className="p-4 sm:p-5 overflow-y-auto flex-1 overscroll-contain">
          {children}
        </div>

        {/* Optional Footer - Fixed & Always Visible at bottom */}
        {footer && (
          <div className="flex-shrink-0 bg-slate-50/95 backdrop-blur-sm border-t border-slate-100 px-5 py-3 flex items-center justify-end gap-2.5">
            {footer}
          </div>
        )}
      </div>
    </div>,
    document.body
  );
};

export default Modal;
