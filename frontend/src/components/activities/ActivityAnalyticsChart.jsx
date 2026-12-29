import React, { useMemo } from 'react';
import { useTranslation } from 'react-i18next';
import {
  ResponsiveContainer,
  AreaChart,
  Area,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
} from 'recharts';
import {
  TrendingUp,
  Calendar,
  Sparkles,
  BarChart2,
  Zap,
} from 'lucide-react';
import { formatDate, formatEmission, normalizeDateString } from '../../utils/emissionCalculator';
import { translateCategory } from '../../utils/dynamicTranslation';

const CustomChartTooltip = ({ active, payload, label }) => {
  const { t } = useTranslation();
  if (active && payload && payload.length) {
    const data = payload[0].payload;
    return (
      <div className="bg-slate-900/95 backdrop-blur-md text-white p-3.5 rounded-xl border border-emerald-800/60 shadow-xl text-xs space-y-2 min-w-[200px]">
        <div className="flex items-center gap-1.5 pb-1.5 border-b border-slate-800 text-slate-300">
          <Calendar className="w-3.5 h-3.5 text-emerald-400" />
          <span className="font-semibold text-white">{data.displayDate}</span>
        </div>
        <div className="space-y-1">
          <div className="flex items-center justify-between">
            <span className="text-slate-400">{t('activityTracking.colEmissions')}:</span>
            <span className="font-bold text-emerald-400 text-sm">
              +{formatEmission(data.co2e)}
            </span>
          </div>
          <div className="flex items-center justify-between text-[11px] text-slate-400">
            <span>{t('dashboard.recentActivities')}:</span>
            <span className="font-medium text-slate-200">
              {t('activityTracking.activityCountLabel', {
                count: data.count,
                defaultValue: `${data.count} ${data.count === 1 ? 'activity' : 'activities'}`,
              })}
            </span>
          </div>
          {data.categories && data.categories.length > 0 && (
            <div className="pt-1 text-[10px] text-emerald-300/80 truncate">
              {data.categories.map((cat) => translateCategory(cat)).join(' • ')}
            </div>
          )}
        </div>
      </div>
    );
  }
  return null;
};

const ActivityAnalyticsChart = ({
  activities = [],
  activeDateLabel = 'All Dates',
  selectedCategory = 'ALL',
}) => {
  const { t } = useTranslation();

  // Aggregate emissions by date chronologically
  const chartData = useMemo(() => {
    if (!activities || activities.length === 0) return [];

    const dateMap = new Map();

    for (const act of activities) {
      const rawDate = normalizeDateString(act.date);
      if (!rawDate) continue;

      const emission = Number(act.emission) || 0;
      const cat = act.category || 'GENERAL';

      if (!dateMap.has(rawDate)) {
        dateMap.set(rawDate, {
          rawDate,
          co2e: 0,
          count: 0,
          categories: new Set(),
        });
      }

      const entry = dateMap.get(rawDate);
      entry.co2e += emission;
      entry.count += 1;
      entry.categories.add(cat);
    }

    // Sort chronologically ascending
    const sorted = Array.from(dateMap.values()).sort((a, b) =>
      a.rawDate.localeCompare(b.rawDate)
    );

    return sorted.map((item) => ({
      rawDate: item.rawDate,
      displayDate: formatDate(item.rawDate),
      shortDate: formatDate(item.rawDate).replace(/, \d{4}/, ''), // e.g., "Nov 22"
      co2e: Math.round(item.co2e * 100) / 100,
      count: item.count,
      categories: Array.from(item.categories),
    }));
  }, [activities]);

  // Summary statistics for chart header
  const stats = useMemo(() => {
    if (chartData.length === 0) {
      return { total: 0, average: 0, peak: 0, peakDate: '-', days: 0 };
    }

    let total = 0;
    let peak = -Infinity;
    let peakDate = '-';

    for (const d of chartData) {
      total += d.co2e;
      if (d.co2e > peak) {
        peak = d.co2e;
        peakDate = d.displayDate;
      }
    }

    const days = chartData.length;
    const average = days > 0 ? total / days : 0;

    return {
      total: Math.round(total * 100) / 100,
      average: Math.round(average * 100) / 100,
      peak: Math.round(peak * 100) / 100,
      peakDate,
      days,
    };
  }, [chartData]);

  if (!activities || activities.length === 0) {
    return (
      <div className="bg-white rounded-2xl border border-slate-200/90 shadow-sm p-8 text-center animate-fade-in">
        <div className="w-12 h-12 rounded-xl bg-emerald-50 text-emerald-600 mx-auto flex items-center justify-center mb-3">
          <BarChart2 className="w-6 h-6" />
        </div>
        <h4 className="text-sm font-bold text-slate-800">
          {t('activityTracking.noChartData', { defaultValue: 'No emissions data to display' })}
        </h4>
        <p className="text-xs text-slate-400 max-w-sm mx-auto mt-1">
          {t('activityTracking.chartEmptyHint', {
            defaultValue: 'Log new activities or adjust your filters to view the emission timeline.',
          })}
        </p>
      </div>
    );
  }

  return (
    <div className="bg-white rounded-2xl border border-slate-200/90 shadow-sm overflow-hidden animate-fade-in">
      {/* Chart Header */}
      <div className="px-6 py-5 border-b border-slate-100 flex flex-col md:flex-row md:items-center justify-between gap-4 bg-gradient-to-r from-slate-50/80 via-white to-emerald-50/20">
        <div className="space-y-1">
          <div className="flex items-center gap-2">
            <div className="p-1.5 rounded-lg bg-emerald-100 text-emerald-800">
              <TrendingUp className="w-4 h-4" />
            </div>
            <h3 className="text-base font-bold text-slate-900 tracking-tight">
              {t('activityTracking.chartTitle', { defaultValue: 'Carbon Emissions Timeline & Trend' })}
            </h3>
          </div>
          <p className="text-xs text-slate-500 pl-8">
            {t('activityTracking.chartSubtitle', {
              defaultValue: 'Daily carbon footprint trajectory for the selected timeframe and filters',
            })}
          </p>
        </div>

        {/* Quick Summary Chips */}
        <div className="flex items-center gap-2.5 flex-wrap pl-8 md:pl-0">
          <div className="px-3 py-1.5 rounded-xl bg-emerald-50 border border-emerald-200/70 text-xs">
            <span className="text-slate-500">{t('activityTracking.dailyAverage', { defaultValue: 'Daily Avg' })}: </span>
            <span className="font-bold text-emerald-900">
              {formatEmission(stats.average)}
            </span>
          </div>

          <div className="px-3 py-1.5 rounded-xl bg-slate-100 border border-slate-200/80 text-xs">
            <span className="text-slate-500">{t('activityTracking.peakDay', { defaultValue: 'Peak' })}: </span>
            <span className="font-bold text-slate-800">
              {formatEmission(stats.peak)}
            </span>
          </div>

          <div className="px-3 py-1.5 rounded-xl bg-emerald-950 text-white text-xs flex items-center gap-1.5 shadow-sm">
            <Sparkles className="w-3 h-3 text-emerald-400" />
            <span className="text-emerald-200 font-medium">
              {stats.days} {t('activityTracking.activeDaysCount', { defaultValue: 'Active Days' })}
            </span>
          </div>
        </div>
      </div>

      {/* Chart Canvas */}
      <div className="p-5 sm:p-6">
        <div className="h-72 sm:h-80 w-full">
          <ResponsiveContainer width="100%" height="100%">
            <AreaChart
              data={chartData}
              margin={{ top: 16, right: 16, left: -10, bottom: 0 }}
            >
              <defs>
                <linearGradient id="emissionGradient" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="0%" stopColor="#10b981" stopOpacity={0.38} />
                  <stop offset="70%" stopColor="#10b981" stopOpacity={0.06} />
                  <stop offset="100%" stopColor="#10b981" stopOpacity={0.0} />
                </linearGradient>
              </defs>

              <CartesianGrid
                strokeDasharray="3 3"
                stroke="#f1f5f9"
                vertical={false}
              />

              <XAxis
                dataKey="shortDate"
                tick={{ fontSize: 11, fill: '#64748b' }}
                stroke="#cbd5e1"
                tickLine={false}
                axisLine={{ stroke: '#e2e8f0' }}
              />

              <YAxis
                tick={{ fontSize: 11, fill: '#64748b' }}
                stroke="#cbd5e1"
                tickLine={false}
                axisLine={{ stroke: '#e2e8f0' }}
                unit={` ${t('units.kg')}`}
              />

              <Tooltip content={<CustomChartTooltip />} />

              <Area
                type="monotone"
                dataKey="co2e"
                stroke="#059669"
                strokeWidth={2.5}
                fill="url(#emissionGradient)"
                activeDot={{
                  r: 6,
                  fill: '#047857',
                  stroke: '#ffffff',
                  strokeWidth: 2,
                }}
              />
            </AreaChart>
          </ResponsiveContainer>
        </div>

        {/* Chart Footer Sub-notes */}
        <div className="mt-3 pt-3 border-t border-slate-100 flex items-center justify-between text-[11px] text-slate-400">
          <div className="flex items-center gap-1.5">
            <span className="w-2 h-2 rounded-full bg-emerald-500 inline-block" />
            <span>{t('activityTracking.filteredTimeline', { defaultValue: 'Showing filtered emissions over time' })}</span>
          </div>
          <span>
            {activeDateLabel} • {selectedCategory === 'ALL' ? t('goals.categoryAll', { defaultValue: 'All Categories' }) : translateCategory(selectedCategory)}
          </span>
        </div>
      </div>
    </div>
  );
};

export default ActivityAnalyticsChart;
