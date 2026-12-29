import React, { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  AreaChart,
  Area,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  ResponsiveContainer,
  BarChart,
  Bar,
  Legend,
} from 'recharts';
import Card from '../common/Card';
import { TrendingDown } from 'lucide-react';

const CustomTooltip = ({ active, payload, label, t }) => {
  if (active && payload && payload.length) {
    return (
      <div className="bg-slate-900 text-white p-3 rounded-xl shadow-xl text-xs border border-slate-700">
        <p className="font-bold text-slate-200 mb-1">{label}</p>
        <div className="flex items-center gap-2 text-emerald-400 font-semibold">
          <span className="w-2 h-2 rounded-full bg-emerald-400" />
          <span>{t('charts.emissions')}: {payload[0].value} {t('common.kgCO2e')}</span>
        </div>
        {payload[1] && (
          <div className="flex items-center gap-2 text-slate-400 mt-0.5">
            <span className="w-2 h-2 rounded-full bg-slate-500" />
            <span>{t('goals.target')}: {payload[1].value} {t('units.kg')}</span>
          </div>
        )}
      </div>
    );
  }
  return null;
};

const EmissionsChart = ({ trendData = [], monthlyHistory = [] }) => {
  const { t } = useTranslation();
  const [viewMode, setViewMode] = useState('weekly'); // 'weekly' | 'monthly'

  return (
    <Card
      stretch
      className="h-full"
      title={viewMode === 'weekly' ? t('charts.weeklyTrend') : t('charts.monthlyComparison')}
      subtitle={
        viewMode === 'weekly'
          ? t('charts.weeklySubtitle')
          : t('charts.monthlySubtitle')
      }
      icon={TrendingDown}
      action={
        <div className="flex items-center bg-slate-100 p-1 rounded-xl text-xs font-semibold">
          <button
            type="button"
            onClick={() => setViewMode('weekly')}
            className={`px-3 py-1 rounded-lg transition-all whitespace-nowrap ${
              viewMode === 'weekly'
                ? 'bg-white text-emerald-800 shadow-sm'
                : 'text-slate-600 hover:text-slate-900'
            }`}
          >
            {t('charts.past7Days')}
          </button>
          <button
            type="button"
            onClick={() => setViewMode('monthly')}
            className={`px-3 py-1 rounded-lg transition-all whitespace-nowrap ${
              viewMode === 'monthly'
                ? 'bg-white text-emerald-800 shadow-sm'
                : 'text-slate-600 hover:text-slate-900'
            }`}
          >
            {t('charts.history6Month')}
          </button>
        </div>
      }
    >
      <div className="flex-1 flex flex-col justify-center min-h-[260px]">
        <div className="h-64 sm:h-72 w-full">
          <ResponsiveContainer width="100%" height="100%">
          {viewMode === 'weekly' ? (
            <AreaChart data={trendData} margin={{ top: 10, right: 10, left: -20, bottom: 0 }}>
              <defs>
                <linearGradient id="emissionGradient" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="5%" stopColor="#059669" stopOpacity={0.4} />
                  <stop offset="95%" stopColor="#059669" stopOpacity={0.0} />
                </linearGradient>
              </defs>
              <CartesianGrid strokeDasharray="3 3" stroke="#f1f5f9" vertical={false} />
              <XAxis
                dataKey="day"
                tick={{ fill: '#64748b', fontSize: 12 }}
                axisLine={{ stroke: '#e2e8f0' }}
                tickLine={false}
              />
              <YAxis
                tick={{ fill: '#64748b', fontSize: 12 }}
                axisLine={false}
                tickLine={false}
              />
              <Tooltip content={<CustomTooltip t={t} />} />
              <Area
                type="monotone"
                dataKey="emissions"
                stroke="#059669"
                strokeWidth={2.5}
                fillOpacity={1}
                fill="url(#emissionGradient)"
                name={t('charts.emissions')}
              />
              <Area
                type="monotone"
                dataKey="target"
                stroke="#94a3b8"
                strokeDasharray="4 4"
                strokeWidth={1.5}
                fill="none"
                name={t('charts.dailyTarget')}
              />
            </AreaChart>
          ) : (
            <BarChart data={monthlyHistory} margin={{ top: 10, right: 10, left: -20, bottom: 0 }}>
              <CartesianGrid strokeDasharray="3 3" stroke="#f1f5f9" vertical={false} />
              <XAxis
                dataKey="month"
                tick={{ fill: '#64748b', fontSize: 12 }}
                axisLine={{ stroke: '#e2e8f0' }}
                tickLine={false}
              />
              <YAxis
                tick={{ fill: '#64748b', fontSize: 12 }}
                axisLine={false}
                tickLine={false}
              />
              <Tooltip
                contentStyle={{
                  backgroundColor: '#0f172a',
                  borderRadius: '12px',
                  border: 'none',
                  color: '#fff',
                  fontSize: '12px',
                }}
              />
              <Legend wrapperStyle={{ fontSize: '12px', paddingTop: '10px' }} />
              <Bar dataKey="emissions" fill="#10b981" radius={[6, 6, 0, 0]} name={`${t('charts.actualEmissions')} (${t('units.kg')})`} />
              <Bar dataKey="baseline" fill="#cbd5e1" radius={[6, 6, 0, 0]} name={`${t('charts.baselineThreshold')} (${t('units.kg')})`} />
            </BarChart>
          )}
          </ResponsiveContainer>
        </div>
      </div>

      <div className="mt-auto pt-3 border-t border-slate-100 flex flex-wrap items-center justify-between gap-2 text-xs text-slate-500">
        <span className="flex items-center gap-1.5">
          <span className="w-2.5 h-2.5 rounded-full bg-emerald-600 flex-shrink-0" />
          <span>{t('charts.lowerImpactNote')}</span>
        </span>
        <span className="font-semibold text-emerald-700">{t('charts.monthlyTargetNote')}</span>
      </div>
    </Card>
  );
};

export default EmissionsChart;
