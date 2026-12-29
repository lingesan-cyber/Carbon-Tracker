import React, { useState, useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { Sparkles, Leaf, Compass, RefreshCw } from 'lucide-react';

const LOADING_STEPS = [
  'aiRecommendations.analyzingFootprint',
  'aiRecommendations.identifyingHotspots',
  'aiRecommendations.tailoringSolutions',
];

const DEFAULT_STEPS = [
  'Analyzing your 30-day carbon footprint...',
  'Identifying high-emission lifestyle hotspots...',
  'Gemini AI tailoring practical reduction strategies...',
];

export const RecommendationLoadingState = () => {
  const { t } = useTranslation();
  const [stepIndex, setStepIndex] = useState(0);

  useEffect(() => {
    const interval = setInterval(() => {
      setStepIndex((prev) => (prev + 1) % 3);
    }, 2400);
    return () => clearInterval(interval);
  }, []);

  return (
    <div className="bg-white rounded-3xl border border-slate-200/80 p-8 sm:p-12 shadow-sm text-center max-w-2xl mx-auto my-6 animate-fade-in">
      <div className="relative w-16 h-16 mx-auto mb-5">
        <div className="absolute inset-0 rounded-2xl bg-emerald-100 animate-ping opacity-30" />
        <div className="relative w-16 h-16 rounded-2xl bg-emerald-50 border border-emerald-200 flex items-center justify-center text-emerald-700 shadow-sm">
          <Sparkles className="w-8 h-8 animate-pulse text-emerald-600" />
        </div>
      </div>

      <h3 className="text-lg sm:text-xl font-bold text-slate-900 tracking-tight">
        {t('aiRecommendations.generating', { defaultValue: 'Generating AI Sustainability Insights' })}
      </h3>

      <div className="h-6 mt-2 flex items-center justify-center">
        <p className="text-sm text-slate-600 animate-fade-in key={stepIndex}">
          {t(LOADING_STEPS[stepIndex], { defaultValue: DEFAULT_STEPS[stepIndex] })}
        </p>
      </div>

      <div className="w-48 h-1.5 bg-slate-100 rounded-full mx-auto mt-6 overflow-hidden">
        <div className="h-full bg-emerald-600 rounded-full animate-indeterminate" />
      </div>

      <p className="text-xs text-slate-400 mt-4">
        {t('aiRecommendations.generatingMessage', {
          defaultValue: 'Personalized recommendations generated based on your actual logged activities.',
        })}
      </p>
    </div>
  );
};

export default RecommendationLoadingState;
