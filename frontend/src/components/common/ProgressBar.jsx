import React from 'react';

const ProgressBar = ({
  progress = 0,
  max = 100,
  label,
  valueText,
  color = 'emerald',
  size = 'md',
  showPercent = true,
  animate = true,
}) => {
  const percentage = Math.min(100, Math.max(0, Math.round((progress / max) * 100)));

  const sizeClasses = {
    sm: 'h-1.5',
    md: 'h-2.5',
    lg: 'h-4',
  };

  const colorGradients = {
    emerald: 'bg-gradient-to-r from-emerald-500 to-teal-500',
    forest: 'bg-gradient-to-r from-emerald-700 to-forest-800',
    amber: 'bg-gradient-to-r from-amber-400 to-amber-500',
    sky: 'bg-gradient-to-r from-sky-400 to-blue-500',
    rose: 'bg-gradient-to-r from-rose-400 to-rose-600',
    purple: 'bg-gradient-to-r from-purple-400 to-indigo-500',
  };

  return (
    <div className="w-full">
      {(label || valueText || showPercent) && (
        <div className="flex justify-between items-center mb-1.5 text-xs font-medium">
          {label && <span className="text-slate-700">{label}</span>}
          <div className="flex items-center gap-1.5 ml-auto">
            {valueText && <span className="text-slate-500">{valueText}</span>}
            {showPercent && (
              <span className="font-semibold text-slate-800">{percentage}%</span>
            )}
          </div>
        </div>
      )}
      <div className={`w-full bg-slate-100 rounded-full overflow-hidden ${sizeClasses[size]}`}>
        <div
          className={`h-full rounded-full ${colorGradients[color] || colorGradients.emerald} ${
            animate ? 'transition-all duration-700 ease-out' : ''
          }`}
          style={{ width: `${percentage}%` }}
        />
      </div>
    </div>
  );
};

export default ProgressBar;
