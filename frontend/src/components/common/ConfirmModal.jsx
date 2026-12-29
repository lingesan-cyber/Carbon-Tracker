import React, { useEffect, useId } from 'react';
import { createPortal } from 'react-dom';
import { useTranslation } from 'react-i18next';
import { Trash2, AlertTriangle, X, RefreshCw } from 'lucide-react';

const VARIANT_STYLES = {
  danger: {
    iconWrap: 'bg-red-50 border-red-100 text-red-600',
    itemWrap: 'bg-red-50/50 border-red-100 text-slate-900',
    confirmBtn:
      'bg-red-600 hover:bg-red-700 focus-visible:ring-red-500 text-white shadow-sm shadow-red-600/20',
    Icon: Trash2,
  },
  warning: {
    iconWrap: 'bg-amber-50 border-amber-100 text-amber-600',
    itemWrap: 'bg-amber-50/60 border-amber-100 text-slate-900',
    confirmBtn:
      'bg-amber-600 hover:bg-amber-700 focus-visible:ring-amber-500 text-white shadow-sm shadow-amber-600/20',
    Icon: AlertTriangle,
  },
};

const ConfirmModal = ({
  isOpen,
  onClose,
  onConfirm,
  title,
  description,
  itemName = '',
  itemMeta = '',
  confirmText,
  loadingText,
  cancelText,
  variant = 'danger',
  isLoading = false,
  error = '',
  confirmIcon = null,
}) => {
  const { t } = useTranslation();
  const titleId = useId();
  const descId = useId();
  const resolvedTitle = title ?? t('common.confirmAction');
  const resolvedDescription = description ?? t('common.confirmProceed');
  const resolvedConfirmText = confirmText ?? t('common.delete');
  const resolvedLoadingText = loadingText ?? t('common.deleting');
  const resolvedCancelText = cancelText ?? t('common.cancel');

  useEffect(() => {
    if (!isOpen) return undefined;

    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !isLoading) {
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
  }, [isOpen, isLoading, onClose]);

  if (!isOpen) return null;

  const styles = VARIANT_STYLES[variant] || VARIANT_STYLES.danger;
  const BadgeIcon = styles.Icon;
  const ActionIcon = confirmIcon || (variant === 'danger' ? Trash2 : null);

  const handleBackdropClick = () => {
    if (!isLoading) {
      onClose();
    }
  };

  return createPortal(
    <div
      className="fixed inset-0 z-[9999] flex items-center justify-center p-4 bg-slate-900/55 backdrop-blur-sm animate-fade-in"
      onClick={handleBackdropClick}
    >
      <div
        role="alertdialog"
        aria-modal="true"
        aria-labelledby={titleId}
        aria-describedby={descId}
        className="relative w-full max-w-md bg-white rounded-2xl border border-slate-200/90 shadow-2xl overflow-hidden animate-fade-in"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Top Close Button */}
        <button
          type="button"
          onClick={onClose}
          disabled={isLoading}
          aria-label={t('common.closeDialog')}
          className="absolute top-4 right-4 p-1.5 rounded-lg text-slate-400 hover:text-slate-600 hover:bg-slate-100 transition-colors disabled:opacity-40 disabled:cursor-not-allowed"
        >
          <X className="w-4 h-4" />
        </button>

        {/* Body */}
        <div className="p-6 sm:p-7 space-y-4">
          <div
            className={`w-14 h-14 rounded-full border flex items-center justify-center shadow-xs ${styles.iconWrap}`}
          >
            <BadgeIcon className="w-6 h-6" />
          </div>

          <div className="space-y-1.5">
            <h3 id={titleId} className="text-lg font-bold text-slate-900 tracking-tight pr-6">
              {resolvedTitle}
            </h3>
            <p id={descId} className="text-sm text-slate-600 leading-relaxed">
              {resolvedDescription}
            </p>
          </div>

          {itemName && (
            <div className={`px-3.5 py-2.5 rounded-xl border ${styles.itemWrap}`}>
              <p className="text-sm font-semibold truncate">{itemName}</p>
              {itemMeta && (
                <p className="text-xs text-slate-500 mt-0.5 truncate">{itemMeta}</p>
              )}
            </div>
          )}

          {error && (
            <div
              role="alert"
              className="p-3 rounded-xl bg-red-50 border border-red-200 text-xs font-medium text-red-700 leading-relaxed"
            >
              {error}
            </div>
          )}
        </div>

        {/* Footer */}
        <div className="px-6 py-4 bg-slate-50/90 border-t border-slate-100 flex flex-col-reverse sm:flex-row sm:items-center sm:justify-end gap-2.5">
          <button
            type="button"
            onClick={onClose}
            disabled={isLoading}
            className="inline-flex items-center justify-center px-4 py-2.5 rounded-xl border border-slate-300 bg-white hover:bg-slate-100 text-sm font-semibold text-slate-700 transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-emerald-500/40 disabled:opacity-50 disabled:cursor-not-allowed"
          >
            {resolvedCancelText}
          </button>

          <button
            type="button"
            onClick={onConfirm}
            disabled={isLoading}
            className={`inline-flex items-center justify-center gap-2 px-4 py-2.5 rounded-xl text-sm font-semibold transition-all focus:outline-none focus-visible:ring-2 focus-visible:ring-offset-1 disabled:opacity-60 disabled:cursor-not-allowed ${styles.confirmBtn}`}
          >
            {isLoading ? (
              <>
                <RefreshCw className="w-4 h-4 animate-spin" />
                <span>{resolvedLoadingText}</span>
              </>
            ) : (
              <>
                {ActionIcon && <ActionIcon className="w-4 h-4" />}
                <span>{resolvedConfirmText}</span>
              </>
            )}
          </button>
        </div>
      </div>
    </div>,
    document.body
  );
};

export default ConfirmModal;
