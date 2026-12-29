import React from 'react';
import { useTranslation } from 'react-i18next';
import {
  Zap,
  Train,
  SunMedium,
  Leaf,
  Flame,
  CheckCircle2,
  Clock,
  Sparkles,
} from 'lucide-react';
import { translateMission } from '../../utils/dynamicTranslation';

const missionIconMap = {
  mission_transit: Train,
  mission_energy: SunMedium,
  mission_food_waste: Leaf,
  mission_streak: Flame,
};

const defaultMissions = [
  {
    id: 'mission_transit',
    title: 'Clean Commuter',
    description: 'Log a public transit, cycling or walking commute today',
    category: 'TRANSPORTATION',
    currentProgress: 0,
    targetProgress: 1,
    completed: false,
    xpReward: 25,
  },
  {
    id: 'mission_energy',
    title: 'Energy Mindfulness',
    description: 'Record your household electricity or natural gas usage today',
    category: 'ENERGY',
    currentProgress: 0,
    targetProgress: 1,
    completed: false,
    xpReward: 20,
  },
  {
    id: 'mission_food_waste',
    title: 'Sustainable Choices',
    description: 'Log a plant-based meal, compost, or recycling activity today',
    category: 'FOOD',
    currentProgress: 0,
    targetProgress: 1,
    completed: false,
    xpReward: 25,
  },
  {
    id: 'mission_streak',
    title: 'Daily Habit Keeper',
    description: 'Record at least one carbon activity today to sustain your streak',
    category: 'STREAK',
    currentProgress: 0,
    targetProgress: 1,
    completed: false,
    xpReward: 15,
  },
];

const DailyMissions = ({ dailyMissions }) => {
  const { t } = useTranslation();

  const missions = dailyMissions && dailyMissions.length > 0 ? dailyMissions : defaultMissions;
  const completedCount = missions.filter((m) => m.completed).length;
  const allCompleted = completedCount === missions.length;

  return (
    <div className="bg-white rounded-3xl border border-slate-200/90 p-5 sm:p-6 shadow-sm space-y-5">
      {/* Header */}
      <div className="flex flex-col sm:flex-row items-start sm:items-center justify-between gap-3">
        <div>
          <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-emerald-50 border border-emerald-200 text-emerald-800 text-xs font-bold mb-1.5">
            <Zap className="w-3.5 h-3.5 text-amber-500 fill-amber-500" />
            <span>{t('badges.dailyMissionsTitle', { defaultValue: 'Daily Eco Missions' })}</span>
          </div>
          <h3 className="text-xl font-bold text-slate-900 tracking-tight">
            {t('badges.dailyChallenges', { defaultValue: "Today's Sustainability Challenges" })}
          </h3>
          <p className="text-xs text-slate-500">
            {t('badges.dailyMissionsSubtitle', { defaultValue: 'Complete real verified actions today to earn extra XP and accelerate your Eco Rank' })}
          </p>
        </div>

        {/* Counter Badge */}
        <div className="flex items-center gap-2 bg-slate-50 px-3.5 py-1.5 rounded-2xl border border-slate-200 self-end sm:self-center">
          <span className="text-xs font-semibold text-slate-600">
            {t('badges.completed', { defaultValue: 'Completed' })}:
          </span>
          <span className={`text-xs font-black px-2 py-0.5 rounded-full ${
            allCompleted ? 'bg-emerald-600 text-white' : 'bg-emerald-100 text-emerald-800'
          }`}>
            {completedCount} / {missions.length}
          </span>
        </div>
      </div>

      {/* Missions Grid */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-3.5">
        {missions.map((mission) => {
          const Icon = missionIconMap[mission.id] || Sparkles;
          const isDone = mission.completed;
          const localized = translateMission(mission);
          const missionTitle = localized.title || mission.title;
          const missionDesc = localized.description || mission.description;

          return (
            <div
              key={mission.id}
              className={`p-4 rounded-2xl border transition-all duration-200 flex flex-col justify-between gap-3 ${
                isDone
                  ? 'bg-emerald-50/50 border-emerald-300/80 shadow-xs'
                  : 'bg-white border-slate-200/80 hover:border-slate-300 hover:shadow-xs'
              }`}
            >
              <div className="flex items-start gap-3.5">
                <div
                  className={`w-11 h-11 rounded-xl flex items-center justify-center flex-shrink-0 shadow-xs ${
                    isDone
                      ? 'bg-emerald-600 text-white shadow-emerald-200 ring-2 ring-emerald-300'
                      : 'bg-slate-100 text-slate-600'
                  }`}
                >
                  <Icon className="w-5 h-5" />
                </div>

                <div className="space-y-0.5 flex-1 min-w-0">
                  <div className="flex items-center justify-between gap-2">
                    <h4 className="font-bold text-slate-900 text-sm truncate">
                      {missionTitle}
                    </h4>
                    <span className="text-[11px] font-black text-amber-900 bg-amber-100 px-2 py-0.5 rounded-full whitespace-nowrap">
                      +{mission.xpReward} XP
                    </span>
                  </div>
                  <p className="text-xs text-slate-600 leading-relaxed">
                    {missionDesc}
                  </p>
                </div>
              </div>

              {/* Status and Progress Bar */}
              <div className="pt-2 border-t border-slate-100/80 space-y-1.5">
                <div className="flex items-center justify-between text-[11px]">
                  <span className="text-slate-500 font-medium">
                    {isDone ? (
                      <span className="text-emerald-700 font-bold inline-flex items-center gap-1">
                        <CheckCircle2 className="w-3.5 h-3.5" />
                        {t('badges.missionCompleted', { defaultValue: 'Completed Today' })}
                      </span>
                    ) : (
                      <span className="text-slate-500 inline-flex items-center gap-1">
                        <Clock className="w-3.5 h-3.5 text-slate-400" />
                        {t('badges.inProgress', { defaultValue: 'In Progress' })}
                      </span>
                    )}
                  </span>
                  <span className="font-bold text-slate-700">
                    {mission.currentProgress} / {mission.targetProgress}
                  </span>
                </div>

                <div className="w-full bg-slate-100 rounded-full h-1.5 overflow-hidden">
                  <div
                    className={`h-full rounded-full transition-all duration-500 ${
                      isDone
                        ? 'bg-gradient-to-r from-emerald-500 to-teal-500'
                        : 'bg-slate-300'
                    }`}
                    style={{ width: `${isDone ? 100 : (mission.currentProgress / mission.targetProgress) * 100}%` }}
                  />
                </div>
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
};

export default DailyMissions;
