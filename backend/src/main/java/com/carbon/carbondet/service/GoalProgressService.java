package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.Goal;
import com.carbon.carbondet.entity.GoalNotification;
import com.carbon.carbondet.entity.WeeklyGoalProgress;
import com.carbon.carbondet.enums.GoalStatus;
import com.carbon.carbondet.event.CarbonReductionMilestoneReachedEvent;
import com.carbon.carbondet.event.GoalAchievedEvent;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.GoalNotificationRepository;
import com.carbon.carbondet.repository.GoalRepository;
import com.carbon.carbondet.repository.OrganizationEmployeeRepository;
import com.carbon.carbondet.repository.WeeklyGoalProgressRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Service
public class GoalProgressService {

    private static final Logger log = LoggerFactory.getLogger(GoalProgressService.class);

    private final GoalRepository goalRepository;
    private final ActivityLogRepository activityRepository;
    private final WeeklyGoalProgressRepository weeklyProgressRepository;
    private final GoalNotificationRepository notificationRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final BadgeService badgeService;
    private NotificationService notificationService;
    private OrganizationEmployeeRepository organizationEmployeeRepository;

    @Autowired(required = false)
    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Autowired(required = false)
    public void setOrganizationEmployeeRepository(OrganizationEmployeeRepository organizationEmployeeRepository) {
        this.organizationEmployeeRepository = organizationEmployeeRepository;
    }

    public GoalProgressService(
            GoalRepository goalRepository,
            ActivityLogRepository activityRepository,
            WeeklyGoalProgressRepository weeklyProgressRepository,
            GoalNotificationRepository notificationRepository) {
        this(goalRepository, activityRepository, weeklyProgressRepository, notificationRepository, null, null);
    }

    @Autowired
    public GoalProgressService(
            GoalRepository goalRepository,
            ActivityLogRepository activityRepository,
            WeeklyGoalProgressRepository weeklyProgressRepository,
            GoalNotificationRepository notificationRepository,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher,
            @Autowired(required = false) BadgeService badgeService) {
        this.goalRepository = goalRepository;
        this.activityRepository = activityRepository;
        this.weeklyProgressRepository = weeklyProgressRepository;
        this.notificationRepository = notificationRepository;
        this.eventPublisher = eventPublisher;
        this.badgeService = badgeService;
    }

    public GoalBaselineResponse calculateBaseline(Long userId, LocalDate startDate) {
        return calculateBaseline(userId, startDate, null);
    }

    public GoalBaselineResponse calculateBaseline(Long userId, LocalDate startDate, String category) {
        if (startDate == null) {
            startDate = LocalDate.now();
        }

        LocalDate baselineStart = startDate.minusDays(30);
        LocalDate baselineEnd = startDate.minusDays(1);
        boolean hasCategory = category != null && !category.isBlank() && !"ALL".equalsIgnoreCase(category);

        List<ActivityLog> logs = hasCategory
                ? activityRepository.findAllByUserIdAndCategoryIgnoreCaseAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(userId, category, baselineStart, baselineEnd)
                : activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(userId, baselineStart, baselineEnd);

        if (logs.isEmpty()) {
            // Fallback: check last 30 days from today
            baselineStart = LocalDate.now().minusDays(30);
            baselineEnd = LocalDate.now();
            logs = hasCategory
                    ? activityRepository.findAllByUserIdAndCategoryIgnoreCaseAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(userId, category, baselineStart, baselineEnd)
                    : activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(userId, baselineStart, baselineEnd);
        }

        BigDecimal total = logs.stream()
                .map(l -> l.getCo2eKg() != null ? l.getCo2eKg() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        long count = logs.size();
        BigDecimal dailyAvg = total.divide(BigDecimal.valueOf(30), 2, RoundingMode.HALF_UP);

        if (total.compareTo(BigDecimal.ZERO) == 0) {
            total = BigDecimal.valueOf(100.00).setScale(2, RoundingMode.HALF_UP);
            dailyAvg = BigDecimal.valueOf(3.33).setScale(2, RoundingMode.HALF_UP);
        }

        return new GoalBaselineResponse(baselineStart, baselineEnd, total, count, dailyAvg);
    }

    @Transactional
    public void recalculateGoalProgress(Goal goal) {
        if (goal == null || goal.getUser() == null
                || goal.getStatus() == GoalStatus.CANCELLED
                || goal.getStatus() == GoalStatus.COMPLETED
                || goal.getStatus() == GoalStatus.FAILED) {
            return;
        }

        Long userId = goal.getUser().getId();
        LocalDate startDate = goal.getStartDate() != null ? goal.getStartDate() : LocalDate.now();
        LocalDate endDate = goal.getEndDate() != null ? goal.getEndDate() : startDate.plusDays(30);
        LocalDate now = LocalDate.now();
        OffsetDateTime goalStartTimestamp = resolveGoalStartTimestamp(goal);

        int durationDays = goal.getDurationDays() != null && goal.getDurationDays() > 0
                ? goal.getDurationDays()
                : (int) Math.max(1, ChronoUnit.DAYS.between(startDate, endDate) + 1);

        BigDecimal baselineTotal = goal.getBaselineEmissions() != null && goal.getBaselineEmissions().compareTo(BigDecimal.ZERO) > 0
                ? goal.getBaselineEmissions()
                : (goal.getTargetValue() != null ? goal.getTargetValue().multiply(BigDecimal.valueOf(1.25)) : BigDecimal.valueOf(100));

        BigDecimal targetReductionPct = goal.getTargetReductionPercentage() != null
                ? goal.getTargetReductionPercentage()
                : BigDecimal.valueOf(20.0);

        // Target footprint formula: Baseline * (1 - Target Reduction / 100)
        BigDecimal targetEmissions = baselineTotal.multiply(
                BigDecimal.ONE.subtract(targetReductionPct.divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP))
        ).setScale(2, RoundingMode.HALF_UP);
        goal.setTargetEmissions(targetEmissions);
        goal.setTargetValue(targetEmissions);

        BigDecimal dailyBaseline;
        BigDecimal dailyTarget;
        if (durationDays <= 1) {
            dailyBaseline = baselineTotal;
            dailyTarget = targetEmissions;
        } else {
            dailyBaseline = baselineTotal.divide(BigDecimal.valueOf(30), 4, RoundingMode.HALF_UP);
            dailyTarget = targetEmissions.divide(BigDecimal.valueOf(30), 4, RoundingMode.HALF_UP);
        }

        String category = goal.getCategory();
        boolean hasCategory = category != null && !category.isBlank() && !"ALL".equalsIgnoreCase(category);

        int totalWeeks = (int) Math.ceil((double) durationDays / 7.0);
        List<WeeklyGoalProgress> progressList = new ArrayList<>();
        BigDecimal runningCumulative = BigDecimal.ZERO;
        BigDecimal priorWeekActual = null;

        for (int w = 1; w <= totalWeeks; w++) {
            LocalDate weekStart = startDate.plusDays((long) (w - 1) * 7);
            if (weekStart.isAfter(endDate)) {
                break;
            }
            LocalDate weekEnd = weekStart.plusDays(6);
            if (weekEnd.isAfter(endDate)) {
                weekEnd = endDate;
            }

            int daysInWeek = (int) ChronoUnit.DAYS.between(weekStart, weekEnd) + 1;
            BigDecimal expectedWeek = (durationDays <= 1)
                    ? targetEmissions
                    : dailyTarget.multiply(BigDecimal.valueOf(daysInWeek)).setScale(2, RoundingMode.HALF_UP);
            BigDecimal baselineWeek = (durationDays <= 1)
                    ? baselineTotal
                    : dailyBaseline.multiply(BigDecimal.valueOf(daysInWeek)).setScale(2, RoundingMode.HALF_UP);

            // Interpolated target trajectory line
            double progressFraction = (double) w / totalWeeks;
            BigDecimal targetTrendWeek = baselineWeek.subtract(
                    baselineWeek.subtract(expectedWeek).multiply(BigDecimal.valueOf(progressFraction))
            ).setScale(2, RoundingMode.HALF_UP);

            BigDecimal actualWeek = BigDecimal.ZERO;
            String weekStatus = "UPCOMING";
            BigDecimal reductionPct = BigDecimal.ZERO;
            BigDecimal dailyAvgWeek = BigDecimal.ZERO;

            if (!weekStart.isAfter(now)) {
                LocalDate searchEnd = weekEnd.isAfter(now) ? now : weekEnd;
                int elapsedDaysInWeek = (int) ChronoUnit.DAYS.between(weekStart, searchEnd) + 1;

                List<ActivityLog> rawWeekLogs = hasCategory
                        ? activityRepository.findAllByUserIdAndCategoryIgnoreCaseAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(userId, category, weekStart, searchEnd)
                        : activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(userId, weekStart, searchEnd);
                List<ActivityLog> weekLogs = filterPostStartLogs(rawWeekLogs, goalStartTimestamp);

                if (weekLogs.isEmpty()) {
                    actualWeek = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                    dailyAvgWeek = BigDecimal.ZERO;
                    reductionPct = BigDecimal.ZERO;
                    weekStatus = "INSUFFICIENT_DATA";
                    runningCumulative = runningCumulative.add(actualWeek);
                } else {
                    actualWeek = weekLogs.stream()
                            .map(l -> l.getCo2eKg() != null ? l.getCo2eKg() : BigDecimal.ZERO)
                            .reduce(BigDecimal.ZERO, BigDecimal::add)
                            .setScale(2, RoundingMode.HALF_UP);

                    dailyAvgWeek = elapsedDaysInWeek > 0
                            ? actualWeek.divide(BigDecimal.valueOf(elapsedDaysInWeek), 2, RoundingMode.HALF_UP)
                            : BigDecimal.ZERO;

                    runningCumulative = runningCumulative.add(actualWeek);

                    BigDecimal baselineSoFar = dailyBaseline.multiply(BigDecimal.valueOf(elapsedDaysInWeek));
                    if (baselineSoFar.compareTo(BigDecimal.ZERO) > 0) {
                        reductionPct = baselineSoFar.subtract(actualWeek)
                                .multiply(BigDecimal.valueOf(100))
                                .divide(baselineSoFar, 1, RoundingMode.HALF_UP);
                    }

                    if (reductionPct.compareTo(targetReductionPct) >= 0) {
                        weekStatus = "ON_TRACK";
                    } else if (reductionPct.compareTo(targetReductionPct.multiply(BigDecimal.valueOf(0.5))) >= 0) {
                        weekStatus = "NEEDS_IMPROVEMENT";
                    } else if (actualWeek.compareTo(baselineSoFar) > 0) {
                        weekStatus = "OFF_TRACK";
                    } else {
                        weekStatus = "AT_RISK";
                    }

                    // If week has concluded, check notification triggers
                    if (now.isAfter(weekEnd)) {
                        if (reductionPct.compareTo(targetReductionPct) >= 0) {
                            createNotificationIfNotExists(
                                    goal.getUser(),
                                    goal,
                                    "ENCOURAGEMENT",
                                    "Great work! You reduced emissions by " + reductionPct + "% in Week " + w + ", meeting your target for " + goal.getTitle() + "!",
                                    "goal_" + goal.getId() + "_week_" + w + "_achieved"
                            );
                        } else if (priorWeekActual != null && actualWeek.compareTo(priorWeekActual) < 0) {
                            createNotificationIfNotExists(
                                    goal.getUser(),
                                    goal,
                                    "ENCOURAGEMENT",
                                    "Progress Alert: Your Week " + w + " emissions dropped compared to the previous week for " + goal.getTitle() + ". Keep it up!",
                                    "goal_" + goal.getId() + "_week_" + w + "_wow_decrease"
                            );
                        } else if (actualWeek.compareTo(baselineWeek) > 0) {
                            createNotificationIfNotExists(
                                    goal.getUser(),
                                    goal,
                                    "CORRECTIVE",
                                    "Week " + w + " Notice: Emissions rose above baseline for " + goal.getTitle() + " (" + actualWeek + " kg). Trimming high-impact activities this week can help you get back on track.",
                                    "goal_" + goal.getId() + "_week_" + w + "_above_baseline"
                            );
                        }
                    }
                    priorWeekActual = actualWeek;
                }
            }

            WeeklyGoalProgress record = weeklyProgressRepository
                    .findByGoalIdAndWeekNumber(goal.getId(), w)
                    .orElseGet(WeeklyGoalProgress::new);

            record.setGoal(goal);
            record.setWeekNumber(w);
            record.setWeekStartDate(weekStart);
            record.setWeekEndDate(weekEnd);
            record.setActualEmission(actualWeek);
            record.setExpectedEmission(expectedWeek);
            record.setReductionPercentage(reductionPct);
            record.setProgressStatus(weekStatus);
            record.setPreviousWeekEmission(priorWeekActual);
            record.setCumulativeEmission(runningCumulative);
            record.setDailyAverageEmission(dailyAvgWeek);
            record.setTargetTrendEmission(targetTrendWeek);
            progressList.add(record);
        }

        weeklyProgressRepository.saveAll(progressList);

        LocalDate trackingStartDate = startDate;
        if (goalStartTimestamp != null && goalStartTimestamp.toLocalDate().isAfter(trackingStartDate)) {
            trackingStartDate = goalStartTimestamp.toLocalDate();
        }

        // Overall goal metrics calculation across elapsed days in active tracking window
        int elapsedDays;
        if (now.isBefore(trackingStartDate)) {
            elapsedDays = 1;
        } else if (now.isAfter(endDate)) {
            elapsedDays = (int) Math.max(1, ChronoUnit.DAYS.between(trackingStartDate, endDate) + 1);
            elapsedDays = Math.min(durationDays, elapsedDays);
        } else {
            elapsedDays = (int) ChronoUnit.DAYS.between(trackingStartDate, now) + 1;
        }
        elapsedDays = Math.max(1, Math.min(durationDays, elapsedDays));

        // Query activities logged within the goal's date range and exclude pre-goal historical records
        List<ActivityLog> rawTotalLogs = hasCategory
                ? activityRepository.findAllByUserIdAndCategoryIgnoreCaseAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(userId, category.trim(), startDate, endDate)
                : activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(userId, startDate, endDate);
        List<ActivityLog> totalLogs = filterPostStartLogs(rawTotalLogs, goalStartTimestamp);

        long totalActivityCount = totalLogs.size();
        BigDecimal totalActualSoFar = totalLogs.stream()
                .map(l -> l.getCo2eKg() != null ? l.getCo2eKg() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        boolean hasActivityData = totalActivityCount > 0;
        goal.setHasActivityData(hasActivityData);

        BigDecimal scaledCurrentEmissions;
        BigDecimal currentReductionPct = BigDecimal.ZERO;

        if (!hasActivityData) {
            scaledCurrentEmissions = BigDecimal.ZERO;
            currentReductionPct = BigDecimal.ZERO;
        } else if (durationDays <= 1) {
            // Single-day / AI-recommended goals: emissions are measured on an exact period basis (not multiplied by 30)
            scaledCurrentEmissions = totalActualSoFar.setScale(2, RoundingMode.HALF_UP);
            if (baselineTotal.compareTo(BigDecimal.ZERO) > 0) {
                currentReductionPct = baselineTotal.subtract(totalActualSoFar)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(baselineTotal, 1, RoundingMode.HALF_UP);
            }
        } else {
            // Multi-day goals: normalize daily pacing against 30-day baseline
            BigDecimal dailyActual = elapsedDays > 0
                    ? totalActualSoFar.divide(BigDecimal.valueOf(elapsedDays), 4, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            scaledCurrentEmissions = dailyActual.multiply(BigDecimal.valueOf(30)).setScale(2, RoundingMode.HALF_UP);
            if (dailyBaseline.compareTo(BigDecimal.ZERO) > 0 && elapsedDays > 0) {
                currentReductionPct = dailyBaseline.subtract(dailyActual)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(dailyBaseline, 1, RoundingMode.HALF_UP);
            }
        }

        goal.setCurrentEmissions(scaledCurrentEmissions);
        goal.setCurrentValue(scaledCurrentEmissions);
        goal.setCurrentReductionPercentage(currentReductionPct);

        // Smart Prediction Status & Lifecycle Engine
        String predStatus = "ON_TRACK";
        boolean deadlineReached = !now.isBefore(endDate);
        boolean cumulativeTargetExceeded = hasActivityData && totalActualSoFar.compareTo(targetEmissions) > 0;
        boolean targetMet = hasActivityData
                && !cumulativeTargetExceeded
                && (durationDays <= 1 || currentReductionPct.compareTo(targetReductionPct) >= 0);

        if (goal.getStatus() == GoalStatus.PAUSED) {
            predStatus = "PAUSED";
        } else if (deadlineReached) {
            // At or after goal deadline: finalize as COMPLETED or FAILED
            if (targetMet) {
                predStatus = "ACHIEVED";
                finalizeCompletedGoal(goal, currentReductionPct);
            } else {
                predStatus = "FAILED";
                finalizeFailedGoal(
                        goal,
                        "Goal Deadline Missed: \"" + goal.getTitle() + "\" ended without reaching its target reduction."
                );
            }
        } else if (cumulativeTargetExceeded) {
            // Before deadline: cumulative emissions exceeded allowed target -> FAILED
            predStatus = "FAILED";
            String unitLabel = goal.getUnit() != null ? goal.getUnit() : "kg CO2e";
            finalizeFailedGoal(
                    goal,
                    "Goal Target Exceeded: \"" + goal.getTitle() + "\" exceeded its target of " + targetEmissions + " " + unitLabel + "."
            );
        } else if (!hasActivityData) {
            // No activity records logged in measurement period yet
            predStatus = "INSUFFICIENT_DATA";
            goal.setStatus(GoalStatus.ACTIVE);
        } else {
            // Before deadline and within cumulative target: keep ACTIVE even if target is met early
            goal.setStatus(GoalStatus.ACTIVE);
            // For multi-day goals (duration > 1), wait for at least 3 records and 3 elapsed days to project trajectory
            if (durationDays > 1 && (totalActivityCount < 3 || elapsedDays < 3)) {
                predStatus = "INSUFFICIENT_DATA";
            } else {
                BigDecimal paceRatio = targetReductionPct.compareTo(BigDecimal.ZERO) > 0
                        ? currentReductionPct.divide(targetReductionPct, 4, RoundingMode.HALF_UP)
                        : BigDecimal.ZERO;

                if (paceRatio.compareTo(BigDecimal.valueOf(0.85)) >= 0) {
                    predStatus = "ON_TRACK";
                } else if (paceRatio.compareTo(BigDecimal.valueOf(0.35)) >= 0) {
                    predStatus = "AT_RISK";
                    createNotificationIfNotExists(
                            goal.getUser(),
                            goal,
                            "CORRECTIVE",
                            "Goal Alert: " + goal.getTitle() + " is currently At Risk. Reducing high-impact activities this week will help you get back on track.",
                            "goal_" + goal.getId() + "_at_risk"
                    );
                } else {
                    predStatus = "OFF_TRACK";
                    createNotificationIfNotExists(
                            goal.getUser(),
                            goal,
                            "CORRECTIVE",
                            "Goal Alert: " + goal.getTitle() + " is currently Off Track. Your emissions exceed the target pace. Review your daily habits to reverse the trend.",
                            "goal_" + goal.getId() + "_off_track"
                    );
                }
            }
        }
        goal.setPredictionStatus(predStatus);

        // Approaching deadline alert (<= 3 days remaining)
        long daysRemaining = ChronoUnit.DAYS.between(now, endDate);
        if (daysRemaining <= 3 && daysRemaining > 0 && goal.getStatus() == GoalStatus.ACTIVE) {
            createNotificationIfNotExists(
                    goal.getUser(),
                    goal,
                    "INFO",
                    "Goal Deadline Approaching: " + goal.getTitle() + " ends in " + daysRemaining + " days. Check your progress and finish strong!",
                    "goal_" + goal.getId() + "_approaching_deadline"
            );
        }

        // Check and publish cumulative verified carbon reduction milestone event independently of goal completion
        if (eventPublisher != null && badgeService != null && goal.getUser() != null) {
            BigDecimal cumulative = badgeService.calculateVerifiedReductionKg(goal.getUser().getId());
            if (cumulative != null && cumulative.compareTo(BigDecimal.valueOf(10)) >= 0) {
                eventPublisher.publishEvent(new CarbonReductionMilestoneReachedEvent(goal.getUser().getId(), cumulative));
            }
        }

        goalRepository.save(goal);
    }

    @Transactional
    public void recalculateAllForUser(Long userId) {
        List<Goal> userGoals = goalRepository.findAllByUserIdOrderByStartDateDesc(userId);
        for (Goal g : userGoals) {
            if (g.getStatus() == GoalStatus.ACTIVE || g.getStatus() == GoalStatus.PAUSED) {
                recalculateGoalProgress(g);
            }
        }
    }

    @Scheduled(cron = "0 0 2 * * ?") // 2:00 AM daily
    @Transactional
    public void recalculateAllActiveGoals() {
        log.info("Starting automated scheduled recalculation for active goals...");
        List<Goal> activeGoals = goalRepository.findAllByStatus(GoalStatus.ACTIVE);
        for (Goal goal : activeGoals) {
            try {
                recalculateGoalProgress(goal);
            } catch (Exception e) {
                log.error("Failed to recalculate progress for goal {}: {}", goal.getId(), e.getMessage());
            }
        }
        log.info("Finished automated recalculation for {} active goals.", activeGoals.size());
    }

    public List<WeeklyGoalProgressResponse> getWeeklyProgress(Long goalId) {
        LocalDate now = LocalDate.now();
        List<WeeklyGoalProgress> records = weeklyProgressRepository.findAllByGoalIdOrderByWeekNumberAsc(goalId);
        return records.stream().map(r -> {
            boolean isCompleted = now.isAfter(r.getWeekEndDate());
            boolean isCurrent = !now.isBefore(r.getWeekStartDate()) && !now.isAfter(r.getWeekEndDate());

            BigDecimal prevEmission = r.getPreviousWeekEmission();
            BigDecimal wowChangeKg = BigDecimal.ZERO;
            BigDecimal wowChangePct = BigDecimal.ZERO;
            if (prevEmission != null) {
                wowChangeKg = r.getActualEmission().subtract(prevEmission);
                if (prevEmission.compareTo(BigDecimal.ZERO) > 0) {
                    wowChangePct = wowChangeKg.multiply(BigDecimal.valueOf(100))
                            .divide(prevEmission, 1, RoundingMode.HALF_UP);
                }
            }

            return new WeeklyGoalProgressResponse(
                    r.getId(),
                    r.getGoal().getId(),
                    r.getWeekNumber(),
                    r.getWeekStartDate(),
                    r.getWeekEndDate(),
                    r.getActualEmission(),
                    r.getExpectedEmission(),
                    r.getTargetTrendEmission(),
                    r.getReductionPercentage(),
                    r.getProgressStatus(),
                    prevEmission,
                    wowChangeKg,
                    wowChangePct,
                    r.getCumulativeEmission(),
                    r.getDailyAverageEmission(),
                    r.getExpectedEmission(), // baseline/expected benchmark
                    r.getTargetTrendEmission(),
                    isCurrent,
                    isCompleted
            );
        }).toList();
    }

    public GoalSummaryStatsResponse getSummaryStats(Long userId) {
        List<Goal> goals = goalRepository.findAllByUserIdOrderByStartDateDesc(userId);
        long active = goals.stream().filter(g -> g.getStatus() == GoalStatus.ACTIVE).count();
        long completed = goals.stream().filter(g -> g.getStatus() == GoalStatus.COMPLETED).count();
        long atRisk = goals.stream().filter(g -> g.getStatus() == GoalStatus.ACTIVE &&
                ("AT_RISK".equalsIgnoreCase(g.getPredictionStatus()) || "OFF_TRACK".equalsIgnoreCase(g.getPredictionStatus()))).count();

        List<Goal> activeGoals = goals.stream().filter(g -> g.getStatus() == GoalStatus.ACTIVE).toList();

        BigDecimal totalTargetReductionKg = activeGoals.stream()
                .map(g -> {
                    BigDecimal bl = g.getBaselineEmissions() != null ? g.getBaselineEmissions() : BigDecimal.ZERO;
                    BigDecimal tg = g.getTargetEmissions() != null ? g.getTargetEmissions() : bl;
                    return bl.subtract(tg).max(BigDecimal.ZERO);
                })
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(1, RoundingMode.HALF_UP);

        BigDecimal totalAchievedReductionKg = activeGoals.stream()
                .filter(g -> Boolean.TRUE.equals(g.getHasActivityData()))
                .map(g -> {
                    BigDecimal bl = g.getBaselineEmissions() != null ? g.getBaselineEmissions() : BigDecimal.ZERO;
                    BigDecimal cur = g.getCurrentEmissions() != null ? g.getCurrentEmissions() : bl;
                    return bl.subtract(cur).max(BigDecimal.ZERO);
                })
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(1, RoundingMode.HALF_UP);

        List<BigDecimal> reductions = activeGoals.stream()
                .filter(g -> g.getCurrentReductionPercentage() != null)
                .map(Goal::getCurrentReductionPercentage)
                .toList();

        BigDecimal avgReduction = BigDecimal.ZERO;
        if (!reductions.isEmpty()) {
            BigDecimal sum = reductions.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            avgReduction = sum.divide(BigDecimal.valueOf(reductions.size()), 1, RoundingMode.HALF_UP);
        }

        boolean isNetReduction = avgReduction.compareTo(BigDecimal.ZERO) >= 0;

        return new GoalSummaryStatsResponse(
                active,
                completed,
                avgReduction,
                atRisk,
                totalTargetReductionKg,
                totalAchievedReductionKg,
                isNetReduction
        );
    }

    @Transactional(readOnly = true)
    public List<GoalNotificationResponse> getNotifications(Long userId) {
        return notificationRepository.findNotificationResponsesByUserId(userId);
    }

    @Transactional
    public void markNotificationRead(Long userId, Long notificationId) {
        notificationRepository.markAsReadByIdAndUserId(userId, notificationId);
    }

    @Transactional
    public void markAllNotificationsRead(Long userId) {
        notificationRepository.markAllAsReadByUserId(userId);
    }

    @Transactional
    public void createNotificationIfNotExists(com.carbon.carbondet.entity.User user, Goal goal, String type, String message, String eventKey) {
        if (eventKey != null && notificationRepository.existsByUserIdAndEventKey(user.getId(), eventKey)) {
            return;
        }

        GoalNotification notif = new GoalNotification();
        notif.setUser(user);
        notif.setGoal(goal);
        notif.setRecipientRole("USER");
        notif.setCategory("GOALS");
        notif.setTitle(goal != null && goal.getTitle() != null ? goal.getTitle() : "Carbon Goal");
        notif.setNotificationType(type);
        notif.setMessage(message);
        notif.setReferenceType(goal != null ? "GOAL" : null);
        notif.setReferenceId(goal != null ? goal.getId() : null);
        notif.setActionUrl("/goals");
        notif.setEventKey(eventKey);
        notif.setRead(false);
        notificationRepository.save(notif);
        log.debug("Created goal notification for user {}: {}", user.getId(), message);
    }

    private void finalizeCompletedGoal(Goal goal, BigDecimal currentReductionPct) {
        boolean wasNotCompleted = goal.getStatus() != GoalStatus.COMPLETED;
        goal.setStatus(GoalStatus.COMPLETED);
        if (!wasNotCompleted) {
            return;
        }
        if (goal.getCompletedAt() == null) {
            goal.setCompletedAt(OffsetDateTime.now());
        }
        createNotificationIfNotExists(
                goal.getUser(),
                goal,
                "ENCOURAGEMENT",
                "Congratulations! You completed your goal: " + goal.getTitle() + " with a " + currentReductionPct + "% carbon reduction!",
                "goal_" + goal.getId() + "_completed"
        );
        if (eventPublisher != null && goal.getUser() != null) {
            BigDecimal savedReduction = goal.getBaselineEmissions().subtract(goal.getCurrentEmissions()).max(BigDecimal.ZERO);
            eventPublisher.publishEvent(new GoalAchievedEvent(goal.getUser().getId(), goal.getId(), savedReduction));
        }
        notifyOrganizationGoalCompletion(goal);
    }

    private void finalizeFailedGoal(Goal goal, String notificationMessage) {
        boolean wasNotFailed = goal.getStatus() != GoalStatus.FAILED;
        goal.setStatus(GoalStatus.FAILED);
        if (wasNotFailed) {
            createNotificationIfNotExists(
                    goal.getUser(),
                    goal,
                    "CORRECTIVE",
                    notificationMessage,
                    "goal_" + goal.getId() + "_failed"
            );
        }
    }

    private void notifyOrganizationGoalCompletion(Goal goal) {
        if (notificationService == null || organizationEmployeeRepository == null || goal == null || goal.getUser() == null) {
            return;
        }
        organizationEmployeeRepository.findByUserIdWithOrganization(goal.getUser().getId()).ifPresent(assoc -> {
            if (assoc.getOrganization().isNotifyEmployeeActivity()) {
                notificationService.notifyOrganization(
                        assoc.getOrganization(),
                        "EMPLOYEE_PERFORMANCE",
                        "ORG_EMPLOYEE_GOAL_COMPLETED",
                        "Employee Goal Completed",
                        goal.getUser().getName() + " completed the sustainability goal \"" + goal.getTitle() + "\".",
                        "notificationsModule.events.orgEmployeeGoalCompleted",
                        java.util.Map.of("employeeName", goal.getUser().getName(), "goalTitle", goal.getTitle()),
                        "GOAL",
                        goal.getId(),
                        "/org/analytics",
                        "org_emp_goal_" + assoc.getId() + "_" + goal.getId()
                );
            }
        });
    }

    private OffsetDateTime resolveGoalStartTimestamp(Goal goal) {
        if (goal.getStartedAt() != null) {
            return goal.getStartedAt().truncatedTo(ChronoUnit.MICROS);
        }
        if (goal.getCreatedAt() != null
                && (goal.getStartDate() == null || !goal.getStartDate().isBefore(goal.getCreatedAt().toLocalDate()))) {
            return goal.getCreatedAt().truncatedTo(ChronoUnit.MICROS);
        }
        return null;
    }

    private List<ActivityLog> filterPostStartLogs(List<ActivityLog> logs, OffsetDateTime goalStartTimestamp) {
        if (logs == null || logs.isEmpty() || goalStartTimestamp == null) {
            return logs == null ? List.of() : logs;
        }
        return logs.stream()
                .filter(entry -> {
                    OffsetDateTime entryCreatedAt = entry.getCreatedAt();
                    if (entryCreatedAt != null) {
                        return entryCreatedAt.truncatedTo(ChronoUnit.MICROS).isAfter(goalStartTimestamp);
                    }
                    LocalDate entryLogDate = entry.getLogDate();
                    return entryLogDate == null || entryLogDate.isAfter(goalStartTimestamp.toLocalDate());
                })
                .toList();
    }
}
