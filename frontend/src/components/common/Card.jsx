import React from 'react';

const Card = ({
  children,
  className = '',
  headerClassName = '',
  bodyClassName = '',
  stretch = false,
  title,
  subtitle,
  action,
  headerBorder = true,
  icon: Icon,
  variant = 'white', // 'white', 'forest', 'gradient'
}) => {
  let bgStyles = 'bg-white border-slate-200/80 text-slate-800 shadow-sm';
  if (variant === 'forest') {
    bgStyles = 'bg-gradient-to-br from-emerald-950 via-emerald-900 to-forest-900 border-emerald-800/40 text-white shadow-card';
  } else if (variant === 'gradient') {
    bgStyles = 'bg-gradient-to-br from-emerald-50 via-white to-teal-50 border-emerald-100 text-slate-800 shadow-sm';
  }

  return (
    <div
      className={`rounded-2xl border transition-all duration-200 ${bgStyles} ${
        stretch ? 'flex flex-col min-w-0' : ''
      } ${className}`}
    >
      {(title || subtitle || action) && (
        <div
          className={`flex items-center justify-between px-6 ${
            stretch ? 'py-4 flex-wrap gap-3' : 'py-4.5'
          } ${
            headerBorder
              ? variant === 'forest'
                ? 'border-b border-emerald-800/60'
                : 'border-b border-slate-100'
              : ''
          } ${headerClassName}`}
        >
          <div className="flex items-center gap-3 min-w-0">
            {Icon && (
              <div
                className={`p-2 rounded-xl flex-shrink-0 ${
                  variant === 'forest'
                    ? 'bg-emerald-800/50 text-emerald-300'
                    : 'bg-emerald-50 text-emerald-700'
                }`}
              >
                <Icon className="w-5 h-5" />
              </div>
            )}
            <div className="min-w-0">
              {title && (
                <h3
                  className={`font-semibold text-base tracking-tight ${
                    variant === 'forest' ? 'text-white' : 'text-slate-900'
                  }`}
                >
                  {title}
                </h3>
              )}
              {subtitle && (
                <p
                  className={`text-xs mt-0.5 ${
                    variant === 'forest' ? 'text-emerald-200/70' : 'text-slate-500'
                  }`}
                >
                  {subtitle}
                </p>
              )}
            </div>
          </div>
          {action && <div className="flex items-center gap-2 flex-shrink-0">{action}</div>}
        </div>
      )}
      <div className={`p-6 ${stretch ? 'flex-1 flex flex-col min-h-0' : ''} ${bodyClassName}`}>
        {children}
      </div>
    </div>
  );
};

export default Card;
