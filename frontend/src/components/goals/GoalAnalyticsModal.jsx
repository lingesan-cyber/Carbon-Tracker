import React, { useState, useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import {
  ResponsiveContainer,
  ComposedChart,
  Bar,
  Line,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  Legend,
  ReferenceLine,
} from 'recharts';
import {
  X,
  Calendar,
  Clock,
  TrendingDown,
  TrendingUp,
  Target,
  Sparkles,
  AlertTriangle,
  AlertCircle,
  CheckCircle2,
  Award,
  Flame,
  Info,
  Layers,
  ArrowRight,
  ShieldAlert,
} from 'lucide-react';
import Button from '../common/Button';
import { goalService } from '../../services/goalService';
import { formatLocalizedDate, translateCategory, translateGoalStatus } from '../../utils/dynamicTranslation';

const formatDate = (dateString) => {
  if (!dateString) return '';
  return formatLocalizedDate(dateString, { month: 'short', day: 'numeric' });
};

export const GoalAnalyticsModal = ({ goal, onClose, currentLang = 'en' }) => {
  const { t } = useTranslation();
  const [weeklyProgress, setWeeklyProgress] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (!goal?.id) return;
    const fetchProgress = async () => {
      try {
        setLoading(true);
        const data = await goalService.getWeeklyProgress(goal.id);
        setWeeklyProgress(data || []);
      } catch (err) {
        console.error('Failed to load weekly progress:', err);
      } finally {
        setLoading(false);
      }
    };
    fetchProgress();
  }, [goal?.id]);

  useEffect(() => {
    const handleKeyDown = (e) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [onClose]);

  if (!goal) return null;

  const baselineKg = Number(goal.baselineKg || 0);
  const targetKg = Number(goal.targetKg || 0);
  const currentKg = Number(goal.currentKg || 0);
  const targetReductionPct = Number(goal.targetReductionPercentage || 20);
  const currentReductionPct = Number(goal.currentReductionPercentage || 0);
  const isIncrease = goal.isEmissionIncrease || currentReductionPct < 0;
  const daysRemaining = Number(goal.daysRemaining ?? 0);
  const duration = Number(goal.durationDays || 30);
  const totalWeeks = Math.max(1, Math.ceil(duration / 7));

  // Compute Smart Insights from actual weekly progress records
  const recordedWeeks = weeklyProgress.filter((w) => Number(w.actualEmission) > 0 || w.isCompleted);
  let bestWeek = null;
  let worstWeek = null;
  let totalRecordedEmissions = 0;

  if (recordedWeeks.length > 0) {
    bestWeek = recordedWeeks.reduce((prev, curr) =>
      Number(curr.actualEmission) < Number(prev.actualEmission) ? curr : prev
    );
    worstWeek = recordedWeeks.reduce((prev, curr) =>
      Number(curr.actualEmission) > Number(prev.actualEmission) ? curr : prev
    );
    totalRecordedEmissions = recordedWeeks.reduce(
      (sum, curr) => sum + Number(curr.actualEmission || 0),
      0
    );
  }

  const avgWeeklyEmissions = recordedWeeks.length > 0
    ? totalRecordedEmissions / recordedWeeks.length
    : 0;

  // Format data for Recharts chart
  const chartData = weeklyProgress.map((w) => {
    const actual = Number(w.actualEmission || 0);
    const expected = Number(w.expectedEmission || 0);
    const trend = Number(w.targetTrendEmission || w.expectedEmission || 0);
    const baseline = Number(w.baselineEmission || (baselineKg / totalWeeks));

    return {
      week: `W${w.weekNumber}`,
      weekLabel: t('goals.weekLabel', { number: w.weekNumber, defaultValue: `Week ${w.weekNumber}` }),
      actual: actual,
      expected: expected,
      trend: trend,
      baseline: baseline,
      dates: `${formatDate(w.weekStartDate, currentLang)} - ${formatDate(w.weekEndDate, currentLang)}`,
      status: w.progressStatus,
    };
  });

  return (
    <div className="fixed inset-0 z-50 overflow-y-auto bg-slate-900/60 backdrop-blur-sm flex items-center justify-center p-4 sm:p-6 animate-fade-in">
      <div
        className="relative bg-white rounded-3xl max-w-5xl w-full max-h-[92vh] overflow-y-auto shadow-2xl border border-slate-200"
        role="dialog"
        aria-modal="true"
      >
        {/* Sticky Header */}
        <div className="sticky top-0 z-10 bg-white/95 backdrop-blur-md px-6 py-5 border-b border-slate-200/80 flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-2xl bg-emerald-50 text-emerald-700 border border-emerald-200 flex items-center justify-center shadow-sm">
              <Target className="w-5 h-5 text-emerald-600" />
            </div>
            <div>
              <div className="flex items-center gap-2">
                <h3 className="text-lg font-bold text-slate-900">{goal.title}</h3>
                <span className="text-xs font-semibold px-2 py-0.5 rounded-full bg-slate-100 text-slate-700">
                  {goal.category ? translateCategory(goal.category) : t('goals.categoryAll', { defaultValue: 'All Categories' })}
                </span>
              </div>
              <p className="text-xs text-slate-500 mt-0.5 flex items-center gap-2">
                <span>{goal.startDate} – {goal.endDate}</span>
                <span>•</span>
                <span>{duration} {t('goals.days', { defaultValue: 'days' })}</span>
                <span>•</span>
                <span className="font-semibold text-emerald-700">
                  -{targetReductionPct}% {t('goals.target', { defaultValue: 'Target' })}
                </span>
              </p>
            </div>
          </div>

          <button
            type="button"
            onClick={onClose}
            className="p-2 rounded-xl text-slate-400 hover:text-slate-600 hover:bg-slate-100 transition-colors"
            aria-label={t('common.close', { defaultValue: 'Close' })}
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Modal Body */}
        <div className="p-6 sm:p-8 space-y-8">
          {/* Section: Prediction Banner & Trajectory Status */}
          <div
            className={`p-4 rounded-2xl border flex items-start gap-3.5 shadow-sm ${
              goal.predictionStatus === 'ACHIEVED'
                ? 'bg-emerald-50 border-emerald-200 text-emerald-950'
                : goal.predictionStatus === 'ON_TRACK'
                ? 'bg-emerald-50/70 border-emerald-200 text-emerald-900'
                : goal.predictionStatus === 'AT_RISK'
                ? 'bg-amber-50 border-amber-200 text-amber-900'
                : goal.predictionStatus === 'OFF_TRACK'
                ? 'bg-red-50 border-red-200 text-red-950'
                : 'bg-slate-50 border-slate-200 text-slate-800'
            }`}
          >
            {goal.predictionStatus === 'ACHIEVED' ? (
              <CheckCircle2 className="w-5 h-5 text-emerald-600 flex-shrink-0 mt-0.5" />
            ) : goal.predictionStatus === 'ON_TRACK' ? (
              <TrendingDown className="w-5 h-5 text-emerald-600 flex-shrink-0 mt-0.5" />
            ) : goal.predictionStatus === 'AT_RISK' ? (
              <AlertTriangle className="w-5 h-5 text-amber-600 flex-shrink-0 mt-0.5" />
            ) : goal.predictionStatus === 'OFF_TRACK' ? (
              <AlertCircle className="w-5 h-5 text-red-600 flex-shrink-0 mt-0.5" />
            ) : (
              <Sparkles className="w-5 h-5 text-slate-500 flex-shrink-0 mt-0.5" />
            )}
            <div className="text-xs sm:text-sm">
              <div className="flex items-center gap-2">
                <span className="font-bold uppercase tracking-wider text-xs">
                  {t('goals.trajectoryPrediction', { defaultValue: 'Goal Status & Trajectory' })}:
                </span>
                <span className="font-extrabold">{translateGoalStatus(goal.predictionStatus)}</span>
              </div>
              <p className="mt-1 leading-relaxed">
                {goal.predictionExplanation || t('goals.predictionDefaultExplanation', { defaultValue: 'Keep logging activities to establish your trajectory.' })}
              </p>
            </div>
          </div>

          {/* Section: Key Summary Metric Cards */}
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 sm:gap-4">
            <div className="p-4 rounded-2xl bg-slate-50 border border-slate-200 text-center">
              <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-400 block">
                {t('goals.baseline', { defaultValue: 'Baseline' })}
              </span>
              <span className="text-xl font-bold text-slate-900 mt-1 block">{baselineKg.toFixed(1)}</span>
              <span className="text-xs text-slate-400">kg CO₂e</span>
            </div>

            <div className="p-4 rounded-2xl bg-emerald-50 border border-emerald-200 text-center">
              <span className="text-[11px] font-semibold uppercase tracking-wider text-emerald-800 block">
                {t('goals.targetFootprint', { defaultValue: 'Target Footprint' })}
              </span>
              <span className="text-xl font-bold text-emerald-900 mt-1 block">{targetKg.toFixed(1)}</span>
              <span className="text-xs text-emerald-700">-{targetReductionPct}%</span>
            </div>

            <div className="p-4 rounded-2xl bg-slate-50 border border-slate-200 text-center">
              <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-400 block">
                {t('goals.currentRunRate', { defaultValue: 'Current Emissions' })}
              </span>
              <span className="text-xl font-bold text-slate-900 mt-1 block">{currentKg.toFixed(1)}</span>
              <span className="text-xs text-slate-400">kg CO₂e</span>
            </div>

            <div
              className={`p-4 rounded-2xl border text-center ${
                isIncrease ? 'bg-amber-50 border-amber-200' : 'bg-emerald-50 border-emerald-200'
              }`}
            >
              <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-500 block">
                {isIncrease
                  ? t('goals.emissionIncrease', { defaultValue: 'Increase Above Baseline' })
                  : t('goals.reductionAchieved', { defaultValue: 'Reduction Achieved' })}
              </span>
              <span
                className={`text-xl font-bold mt-1 block ${
                  isIncrease ? 'text-amber-800' : 'text-emerald-800'
                }`}
              >
                {isIncrease ? `+${Math.abs(currentReductionPct).toFixed(1)}%` : `+${currentReductionPct.toFixed(1)}%`}
              </span>
              <span className="text-xs text-slate-500">
                {daysRemaining > 0
                  ? t('goals.daysRemaining', { count: daysRemaining, defaultValue: `${daysRemaining} days remaining` })
                  : t('common.ended', { defaultValue: 'Ended' })}
              </span>
            </div>
          </div>

          {/* Section C: Weekly Progress Analytics Recharts Chart */}
          <div className="space-y-3">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
              <div>
                <h4 className="text-sm font-bold text-slate-900 uppercase tracking-wider">
                  {t('goals.weeklyEmissionTrend', { defaultValue: 'Weekly CO₂e Emission Trend' })}
                </h4>
                <p className="text-xs text-slate-500 mt-0.5">
                  {t('goals.chartSubtitle', { defaultValue: 'Actual weekly emissions versus target trajectory and baseline' })}
                </p>
              </div>

              <div className="flex items-center gap-4 text-xs">
                <span className="flex items-center gap-1.5 font-medium text-slate-600">
                  <span className="w-3 h-3 rounded bg-emerald-600 inline-block" />
                  {t('goals.actualWeekly', { defaultValue: 'Actual Emissions' })}
                </span>
                <span className="flex items-center gap-1.5 font-medium text-slate-600">
                  <span className="w-3 h-0.5 bg-emerald-500 inline-block" />
                  {t('goals.targetTrajectory', { defaultValue: 'Target Trajectory' })}
                </span>
              </div>
            </div>

            <div className="h-64 w-full bg-slate-50/50 p-4 rounded-2xl border border-slate-200/80">
              {loading ? (
                <div className="h-full flex items-center justify-center text-xs text-slate-400">
                  {t('common.loading', { defaultValue: 'Loading weekly progress data...' })}
                </div>
              ) : chartData.length > 0 ? (
                <ResponsiveContainer width="100%" height="100%">
                  <ComposedChart data={chartData} margin={{ top: 10, right: 10, left: -10, bottom: 0 }}>
                    <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#e2e8f0" />
                    <XAxis dataKey="week" tickLine={false} tick={{ fontSize: 11, fill: '#64748b' }} />
                    <YAxis tickLine={false} tick={{ fontSize: 11, fill: '#64748b' }} unit={` ${t('units.kg')}`} />
                    <Tooltip
                      content={({ active, payload }) => {
                        if (!active || !payload || !payload.length) return null;
                        const d = payload[0].payload;
                        return (
                          <div className="bg-slate-900 text-white text-xs p-3 rounded-xl shadow-xl space-y-1">
                            <span className="font-bold block text-emerald-300">{d.weekLabel}</span>
                            <span className="text-slate-400 block text-[10px]">{d.dates}</span>
                            <div className="pt-1 space-y-0.5">
                              <div>{t('goals.actual', { defaultValue: 'Actual' })}: <span className="font-bold">{d.actual.toFixed(1)} {t('common.kgCO2e')}</span></div>
                              <div>{t('goals.target', { defaultValue: 'Target' })}: <span className="font-bold text-emerald-400">{d.expected.toFixed(1)} {t('common.kgCO2e')}</span></div>
                            </div>
                          </div>
                        );
                      }}
                    />
                    <Bar
                      dataKey="actual"
                      fill="#059669"
                      radius={[6, 6, 0, 0]}
                      maxBarSize={38}
                    />
                    <Line
                      type="monotone"
                      dataKey="trend"
                      stroke="#10b981"
                      strokeWidth={2.5}
                      dot={{ r: 3, fill: '#059669' }}
                    />
                  </ComposedChart>
                </ResponsiveContainer>
              ) : (
                <div className="h-full flex items-center justify-center text-xs text-slate-400">
                  {t('goals.noWeeklyData', { defaultValue: 'No weekly data recorded yet.' })}
                </div>
              )}
            </div>
          </div>

          {/* Section: Week-over-Week Metrics Table */}
          <div className="space-y-3">
            <h4 className="text-sm font-bold text-slate-900 uppercase tracking-wider">
              {t('goals.weeklyBreakdown', { defaultValue: 'Weekly Progress Breakdown' })}
            </h4>
            <div className="overflow-x-auto rounded-2xl border border-slate-200/80">
              <table className="w-full text-left text-xs text-slate-600">
                <thead className="bg-slate-50 text-[11px] font-semibold uppercase text-slate-500 border-b border-slate-200/80">
                  <tr>
                    <th className="py-3 px-4">{t('goals.week', { defaultValue: 'Week' })}</th>
                    <th className="py-3 px-4">{t('goals.dates', { defaultValue: 'Dates' })}</th>
                    <th className="py-3 px-4">{t('goals.weeklyEmissions', { defaultValue: 'Emissions' })}</th>
                    <th className="py-3 px-4">{t('goals.wowChange', { defaultValue: 'WoW Change' })}</th>
                    <th className="py-3 px-4">{t('goals.cumulative', { defaultValue: 'Cumulative' })}</th>
                    <th className="py-3 px-4">{t('goals.reductionVsBaseline', { defaultValue: 'Reduction vs Baseline' })}</th>
                    <th className="py-3 px-4 text-right">{t('common.status', { defaultValue: 'Status' })}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {weeklyProgress.map((w) => {
                    const actual = Number(w.actualEmission || 0);
                    const wowKg = Number(w.weekOverWeekChangeKg || 0);
                    const reduction = Number(w.reductionPercentage || 0);
                    const isDown = wowKg < 0;

                    return (
                      <tr key={w.weekNumber} className="hover:bg-slate-50/60 transition-colors">
                        <td className="py-3 px-4 font-bold text-slate-900">
                          {t('goals.weekLabel', { number: w.weekNumber, defaultValue: `Week ${w.weekNumber}` })}
                        </td>
                        <td className="py-3 px-4 text-slate-500 whitespace-nowrap">
                          {formatDate(w.weekStartDate, currentLang)} – {formatDate(w.weekEndDate, currentLang)}
                        </td>
                        <td className="py-3 px-4 font-semibold text-slate-800">
                          {actual.toFixed(1)} kg CO₂e
                        </td>
                        <td className="py-3 px-4 whitespace-nowrap">
                          {w.previousWeekEmission != null ? (
                            <span
                              className={`inline-flex items-center gap-1 font-semibold ${
                                isDown ? 'text-emerald-700' : 'text-amber-700'
                              }`}
                            >
                              {isDown ? <TrendingDown className="w-3 h-3" /> : <TrendingUp className="w-3 h-3" />}
                              {isDown ? `${wowKg.toFixed(1)} kg` : `+${wowKg.toFixed(1)} kg`}
                            </span>
                          ) : (
                            <span className="text-slate-400">–</span>
                          )}
                        </td>
                        <td className="py-3 px-4 text-slate-600 font-medium">
                          {Number(w.cumulativeEmission || actual).toFixed(1)} kg
                        </td>
                        <td className="py-3 px-4">
                          <span
                            className={`font-semibold ${
                              reduction >= 0 ? 'text-emerald-700' : 'text-amber-700'
                            }`}
                          >
                            {reduction >= 0 ? `+${reduction.toFixed(1)}%` : `${reduction.toFixed(1)}%`}
                          </span>
                        </td>
                        <td className="py-3 px-4 text-right">
                          <span className="inline-block text-[11px] font-bold px-2 py-0.5 rounded-full bg-slate-100 text-slate-700">
                            {translateGoalStatus(w.progressStatus)}
                          </span>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </div>

          {/* Section D: Goal Milestones Timeline */}
          <div className="space-y-3">
            <h4 className="text-sm font-bold text-slate-900 uppercase tracking-wider">
              {t('goals.goalMilestonesTimeline', { defaultValue: 'Goal Milestones Timeline' })}
            </h4>
            <div className="p-5 rounded-2xl bg-slate-50 border border-slate-200/80">
              <div className="flex items-center justify-between overflow-x-auto gap-3 pb-2">
                <div className="flex flex-col items-center text-center min-w-[70px]">
                  <div className="w-8 h-8 rounded-full bg-emerald-600 text-white flex items-center justify-center text-xs font-bold shadow-sm">
                    ✓
                  </div>
                  <span className="text-[11px] font-bold text-slate-800 mt-1">{t('goals.milestoneStart', { defaultValue: 'Start' })}</span>
                  <span className="text-[10px] text-slate-400">{formatDate(goal.startDate, currentLang)}</span>
                </div>

                {weeklyProgress.slice(0, 6).map((w) => {
                  const isPast = w.isCompleted;
                  const isCurrent = w.isCurrentWeek;

                  return (
                    <React.Fragment key={w.weekNumber}>
                      <div className={`h-0.5 flex-1 min-w-[20px] ${isPast ? 'bg-emerald-600' : 'bg-slate-200'}`} />
                      <div className="flex flex-col items-center text-center min-w-[70px]">
                        <div
                          className={`w-8 h-8 rounded-full flex items-center justify-center text-xs font-bold transition-all ${
                            isPast
                              ? 'bg-emerald-600 text-white shadow-sm'
                              : isCurrent
                              ? 'bg-amber-500 text-white ring-4 ring-amber-100 animate-pulse'
                              : 'bg-white border-2 border-slate-300 text-slate-400'
                          }`}
                        >
                          W{w.weekNumber}
                        </div>
                        <span className="text-[11px] font-bold text-slate-800 mt-1">
                          {t('goals.weekLabel', { number: w.weekNumber, defaultValue: `Week ${w.weekNumber}` })}
                        </span>
                        <span className="text-[10px] text-slate-400">
                          {formatDate(w.weekEndDate, currentLang)}
                        </span>
                      </div>
                    </React.Fragment>
                  );
                })}

                <div className="h-0.5 flex-1 min-w-[20px] bg-slate-200" />
                <div className="flex flex-col items-center text-center min-w-[70px]">
                  <div
                    className={`w-8 h-8 rounded-full flex items-center justify-center text-xs font-bold ${
                      goal.status === 'ACHIEVED'
                        ? 'bg-emerald-600 text-white shadow-sm'
                        : 'bg-white border-2 border-slate-300 text-slate-400'
                    }`}
                  >
                    🎯
                  </div>
                  <span className="text-[11px] font-bold text-slate-800 mt-1">{t('goals.milestoneDeadline', { defaultValue: 'Deadline' })}</span>
                  <span className="text-[10px] text-slate-400">{formatDate(goal.endDate, currentLang)}</span>
                </div>
              </div>
            </div>
          </div>

          {/* Section E: Smart Insights Panel */}
          <div className="space-y-3">
            <h4 className="text-sm font-bold text-slate-900 uppercase tracking-wider flex items-center gap-2">
              <Sparkles className="w-4 h-4 text-emerald-600" />
              {t('goals.smartInsights', { defaultValue: 'Smart Reduction Insights' })}
            </h4>
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
              <div className="p-4 rounded-2xl bg-white border border-slate-200/80 shadow-sm">
                <span className="text-xs font-bold text-slate-400 uppercase tracking-wider block">
                  {t('goals.bestWeek', { defaultValue: 'Lowest Emission Week' })}
                </span>
                <p className="text-base font-bold text-slate-900 mt-1">
                  {bestWeek
                    ? `${t('goals.weekLabel', { number: bestWeek.weekNumber, defaultValue: `Week ${bestWeek.weekNumber}` })} (${Number(bestWeek.actualEmission).toFixed(1)} ${t('units.kg')})`
                    : '–'}
                </p>
                <span className="text-xs text-emerald-700 mt-0.5 block">
                  {bestWeek
                    ? t('goals.achievedReductionPct', {
                        percent: Number(bestWeek.reductionPercentage).toFixed(1),
                        defaultValue: `Achieved ${Number(bestWeek.reductionPercentage).toFixed(1)}% reduction`,
                      })
                    : t('goals.logWeeklyHint', { defaultValue: 'Log weekly activities' })}
                </span>
              </div>

              <div className="p-4 rounded-2xl bg-white border border-slate-200/80 shadow-sm">
                <span className="text-xs font-bold text-slate-400 uppercase tracking-wider block">
                  {t('goals.avgWeeklyEmissions', { defaultValue: 'Average Weekly Emissions' })}
                </span>
                <p className="text-base font-bold text-slate-900 mt-1">
                  {avgWeeklyEmissions > 0 ? `${avgWeeklyEmissions.toFixed(1)} ${t('common.kgCO2e')}` : '–'}
                </p>
                <span className="text-xs text-slate-500 mt-0.5 block">
                  {t('goals.basedOnRecordedWeeks', {
                    count: recordedWeeks.length,
                    defaultValue: `Based on ${recordedWeeks.length} recorded weeks`,
                  })}
                </span>
              </div>

              <div className="p-4 rounded-2xl bg-white border border-slate-200/80 shadow-sm">
                <span className="text-xs font-bold text-slate-400 uppercase tracking-wider block">
                  {t('goals.requiredWeeklyPace', { defaultValue: 'Required Weekly Pace' })}
                </span>
                <p className="text-base font-bold text-slate-900 mt-1">
                  ~{(targetKg / totalWeeks).toFixed(1)} {t('goals.kgPerWeek', { defaultValue: 'kg / week' })}
                </p>
                <span className="text-xs text-emerald-700 mt-0.5 block">
                  {t('goals.toHitTargetBeforeDeadline', {
                    target: targetKg.toFixed(1),
                    defaultValue: `To hit target ${targetKg.toFixed(1)} kg before deadline`,
                  })}
                </span>
              </div>
            </div>
          </div>
        </div>

        {/* Modal Footer */}
        <div className="px-6 py-4 bg-slate-50 border-t border-slate-200/80 flex justify-end">
          <Button variant="outline" onClick={onClose}>
            {t('common.close', { defaultValue: 'Close' })}
          </Button>
        </div>
      </div>
    </div>
  );
};

export default GoalAnalyticsModal;
