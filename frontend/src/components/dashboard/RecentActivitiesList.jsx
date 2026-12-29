import React from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router-dom';
import {
  Car,
  Zap,
  Utensils,
  Trash2,
  ShoppingBag,
  ArrowRight,
  Clock,
  Sparkles,
} from 'lucide-react';
import Card from '../common/Card';
import { CATEGORIES } from '../../utils/constants';
import { getRelativeTime } from '../../utils/emissionCalculator';
import { translateDynamicMessage, translateUnit } from '../../utils/dynamicTranslation';

const iconMap = {
  TRANSPORTATION: Car,
  ENERGY: Zap,
  FOOD: Utensils,
  WASTE: Trash2,
  SHOPPING: ShoppingBag,
};

const RecentActivitiesList = ({ activities = [] }) => {
  const { t } = useTranslation();
  return (
    <Card
      stretch
      className="h-full"
      title={t('dashboard.recentActivities')}
      subtitle={t('dashboard.recentActivitiesDesc')}
      icon={Clock}
    >
      <div className="flex-1 flex flex-col">
        {activities.length === 0 ? (
          <div className="flex-1 flex flex-col items-center justify-center text-center py-8 px-4 gap-3 rounded-xl bg-slate-50/70 border border-dashed border-slate-200">
            <div className="w-11 h-11 rounded-2xl bg-emerald-50 text-emerald-600 border border-emerald-100 flex items-center justify-center">
              <Clock className="w-5 h-5" />
            </div>
            <div className="space-y-1 max-w-xs">
              <p className="text-sm font-semibold text-slate-700">
                {t('dashboard.noActivitiesYet')}
              </p>
              <p className="text-xs text-slate-500">
                {t('dashboard.recentActivitiesDesc')}
              </p>
            </div>
            <Link
              to="/log-activity"
              className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-semibold transition-colors shadow-sm"
            >
              <span>{t('dashboard.quickLog')}</span>
              <ArrowRight className="w-3.5 h-3.5" />
            </Link>
          </div>
        ) : (
          <div className="space-y-2.5 flex-1">
            {activities.map((activity) => {
              const cat = CATEGORIES[activity.category] || CATEGORIES.TRANSPORTATION;
              const Icon = iconMap[activity.category] || Sparkles;
              const emission = Number(activity.emission) || 0;
              const isNegative = emission < 0;

              return (
                <div
                  key={activity.id}
                  className="flex items-center justify-between gap-3 p-3 rounded-xl bg-slate-50/60 hover:bg-slate-50 border border-slate-100 hover:border-slate-200/80 transition-all"
                >
                  <div className="flex items-center gap-3 min-w-0">
                    <div className={`p-2.5 rounded-xl border flex-shrink-0 ${cat.bgColor}`}>
                      <Icon className="w-4 h-4" />
                    </div>
                    <div className="min-w-0">
                      <p className="text-xs sm:text-sm font-semibold text-slate-800 truncate">
                        {translateDynamicMessage(activity.name, t)}
                      </p>
                      <div className="flex flex-wrap items-center gap-x-2 gap-y-0.5 mt-0.5 text-[11px] text-slate-500">
                        <span>{getRelativeTime(activity.date)}</span>
                        <span>•</span>
                        <span>
                          {activity.quantity} {translateUnit(activity.unit, t)}
                        </span>
                      </div>
                    </div>
                  </div>

                  <div className="text-right flex-shrink-0">
                    <span
                      className={`inline-block px-2.5 py-1 rounded-lg text-xs font-bold whitespace-nowrap ${
                        isNegative
                          ? 'bg-teal-50 text-teal-700 border border-teal-200'
                          : emission > 5
                          ? 'bg-rose-50 text-rose-700 border border-rose-200'
                          : 'bg-emerald-50 text-emerald-700 border border-emerald-200'
                      }`}
                    >
                      {isNegative ? `${emission} ${t('units.kg')}` : `+${emission.toFixed(2)} ${t('units.kg')}`}
                    </span>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {activities.length > 0 && (
        <div className="mt-4 pt-3 border-t border-slate-100 flex flex-wrap items-center justify-between gap-2 text-xs text-slate-500">
          <span>
            {t('dashboard.showingRecentCount', {
              count: activities.length,
              defaultValue: `Showing ${activities.length} recent ${activities.length === 1 ? 'activity' : 'activities'}`,
            })}
          </span>
          <Link
            to="/activities"
            className="font-semibold text-emerald-700 hover:text-emerald-800 hover:underline inline-flex items-center gap-1"
          >
            <span>{t('dashboard.viewAllActivities')}</span>
            <ArrowRight className="w-3 h-3" />
          </Link>
        </div>
      )}
    </Card>
  );
};

export default RecentActivitiesList;
