import React from 'react';
import { useTranslation } from 'react-i18next';
import {
  PieChart,
  Pie,
  Cell,
  Tooltip,
  ResponsiveContainer,
} from 'recharts';
import Card from '../common/Card';
import { PieChart as PieIcon, Car, Zap, Utensils, Trash2, ShoppingBag } from 'lucide-react';
import { CATEGORIES } from '../../utils/constants';
import { translateCategory } from '../../utils/dynamicTranslation';

const categoryIconMap = {
  TRANSPORTATION: Car,
  ENERGY: Zap,
  FOOD: Utensils,
  WASTE: Trash2,
  SHOPPING: ShoppingBag,
};

const CustomTooltip = ({ active, payload, t }) => {
  if (active && payload && payload.length) {
    const data = payload[0].payload;
    const catName = translateCategory(data.key || data.name);
    return (
      <div className="bg-slate-900 text-white p-2.5 rounded-xl shadow-xl text-xs border border-slate-700">
        <p className="font-bold text-slate-100">{catName}</p>
        <p className="text-emerald-400 font-semibold mt-0.5">
          {data.value} {t('common.kgCO2e')} ({data.percentage}%)
        </p>
      </div>
    );
  }
  return null;
};

const CategoryPieChart = ({ categoryBreakdown = [], totalEmissions = 0 }) => {
  const { t } = useTranslation();
  const chartData = categoryBreakdown.map((item) => ({
    ...item,
    displayName: translateCategory(item.key || item.name),
  }));

  const activeData = chartData.filter((item) => Number(item.value) > 0);
  const topCategory = [...activeData].sort((a, b) => Number(b.value) - Number(a.value))[0] || null;
  const formattedTotal = Number.isFinite(Number(totalEmissions))
    ? Number(totalEmissions).toFixed(Number(totalEmissions) % 1 === 0 ? 0 : 1)
    : totalEmissions;

  return (
    <Card
      stretch
      className="h-full"
      title={t('dashboard.categoryBreakdown')}
      subtitle={t('dashboard.breakdown')}
      icon={PieIcon}
    >
      <div className="flex-1 flex flex-col justify-center gap-4">
        {/* Centered Donut Chart */}
        <div className="w-full max-w-[230px] h-48 sm:h-52 mx-auto relative flex items-center justify-center flex-shrink-0">
          {activeData.length > 0 ? (
            <ResponsiveContainer width="100%" height="100%">
              <PieChart>
                <Tooltip content={<CustomTooltip t={t} />} />
                <Pie
                  data={activeData}
                  innerRadius={56}
                  outerRadius={82}
                  paddingAngle={activeData.length > 1 ? 4 : 0}
                  dataKey="value"
                >
                  {activeData.map((entry, index) => (
                    <Cell
                      key={`cell-${index}`}
                      fill={entry.color || CATEGORIES[entry.key]?.color || '#059669'}
                      strokeWidth={0}
                    />
                  ))}
                </Pie>
              </PieChart>
            </ResponsiveContainer>
          ) : (
            <div className="w-40 h-40 rounded-full border-[12px] border-dashed border-slate-200/80" />
          )}

          {/* Centered Total Callout */}
          <div className="absolute inset-0 flex flex-col items-center justify-center pointer-events-none text-center px-6">
            <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
              {t('charts.total')}
            </span>
            <span className="text-xl font-extrabold text-slate-900 tracking-tight leading-tight">
              {formattedTotal}
            </span>
            <span className="text-[10px] font-medium text-slate-500">{t('common.kgCO2e')}</span>
          </div>
        </div>

        {/* Category Legend */}
        {chartData.length > 0 ? (
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-1 gap-1.5 w-full">
            {chartData.map((item) => {
              const Icon = categoryIconMap[item.key] || PieIcon;
              const color = item.color || CATEGORIES[item.key]?.color || '#059669';
              return (
                <div
                  key={item.key || item.name}
                  className="flex items-center justify-between gap-2 px-2.5 py-2 rounded-xl bg-slate-50/70 hover:bg-slate-100/80 border border-slate-100 transition-colors text-xs"
                >
                  <div className="flex items-center gap-2 min-w-0">
                    <span
                      className="w-2.5 h-2.5 rounded-full flex-shrink-0"
                      style={{ backgroundColor: color }}
                    />
                    <Icon className="w-3.5 h-3.5 text-slate-400 flex-shrink-0" />
                    <span className="font-semibold text-slate-700 truncate">{item.displayName}</span>
                  </div>
                  <div className="flex items-center gap-2 flex-shrink-0 text-right">
                    <span className="font-bold text-slate-900">
                      {item.value} {t('units.kg')}
                    </span>
                    <span className="text-[11px] text-slate-500 w-9 text-right font-medium">
                      {item.percentage}%
                    </span>
                  </div>
                </div>
              );
            })}
          </div>
        ) : (
          <p className="text-xs text-slate-500 text-center py-2">
            {t('dashboard.noActivitiesYet')}
          </p>
        )}
      </div>

      {/* Matching footer strip for row alignment with EmissionsChart */}
      <div className="mt-4 pt-3 border-t border-slate-100 flex flex-wrap items-center justify-between gap-2 text-xs text-slate-500">
        <span>
          {activeData.length > 0
            ? t('dashboard.categoriesTracked', {
                count: activeData.length,
                defaultValue: `${activeData.length} ${activeData.length === 1 ? 'category' : 'categories'} tracked`,
              })
            : t('dashboard.noCategoriesLogged', { defaultValue: 'No categories logged yet' })}
        </span>
        <span className="font-semibold text-emerald-700 truncate">
          {topCategory
            ? t('dashboard.topCategorySummary', {
                name: topCategory.displayName,
                percentage: topCategory.percentage,
                defaultValue: `Top: ${topCategory.displayName} (${topCategory.percentage}%)`,
              })
            : `0 ${t('common.kgCO2e')}`}
        </span>
      </div>
    </Card>
  );
};

export default CategoryPieChart;
