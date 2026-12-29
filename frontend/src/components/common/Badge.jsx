import React from 'react';

const Badge = ({
  children,
  variant = 'emerald',
  size = 'md',
  icon: Icon,
  className = '',
}) => {
  const variants = {
    emerald: 'bg-emerald-50 text-emerald-800 border-emerald-200/60',
    forest: 'bg-emerald-900 text-emerald-100 border-emerald-800',
    sky: 'bg-sky-50 text-sky-800 border-sky-200/60',
    amber: 'bg-amber-50 text-amber-800 border-amber-200/60',
    purple: 'bg-purple-50 text-purple-800 border-purple-200/60',
    rose: 'bg-rose-50 text-rose-800 border-rose-200/60',
    slate: 'bg-slate-100 text-slate-700 border-slate-200',
    gold: 'bg-amber-100 text-amber-900 border-amber-300 font-semibold',
  };

  const sizes = {
    sm: 'text-[11px] px-2 py-0.5 gap-1',
    md: 'text-xs px-2.5 py-1 gap-1.5',
    lg: 'text-sm px-3 py-1.5 gap-2',
  };

  return (
    <span
      className={`inline-flex items-center font-medium rounded-full border ${variants[variant] || variants.emerald} ${sizes[size] || sizes.md} ${className}`}
    >
      {Icon && <Icon className="w-3.5 h-3.5 flex-shrink-0" />}
      {children}
    </span>
  );
};

export default Badge;
