package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.Badge;
import com.carbon.carbondet.entity.Goal;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.entity.UserBadge;
import com.carbon.carbondet.enums.GoalStatus;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.BadgeRepository;
import com.carbon.carbondet.repository.GoalRepository;
import com.carbon.carbondet.repository.OrganizationEmployeeRepository;
import com.carbon.carbondet.repository.UserBadgeRepository;
import com.carbon.carbondet.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class BadgeService {

    private final BadgeRepository badgeRepository;
    private final UserBadgeRepository userBadgeRepository;
    private final ActivityLogRepository activityRepository;
    private final UserRepository userRepository;
    private final GoalRepository goalRepository;
    private final CacheInvalidationService cacheInvalidationService;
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

    private static final Set<String> LOW_EMISSION_TRANSIT_TYPES = Set.of(
            "bus_ride", "train_ride", "subway", "bicycle", "electric_car"
    );

    private static final Set<String> SUSTAINABLE_FOOD_TYPES = Set.of(
            "vegetarian_meal", "vegan_meal"
    );

    private static final Set<String> WASTE_REDUCTION_TYPES = Set.of(
            "recycled_plastic", "food_compost"
    );

    public BadgeService(
            BadgeRepository badgeRepository,
            UserBadgeRepository userBadgeRepository,
            ActivityLogRepository activityRepository,
            UserRepository userRepository,
            GoalRepository goalRepository
    ) {
        this(badgeRepository, userBadgeRepository, activityRepository, userRepository, goalRepository, null);
    }

    @Autowired
    public BadgeService(
            BadgeRepository badgeRepository,
            UserBadgeRepository userBadgeRepository,
            ActivityLogRepository activityRepository,
            UserRepository userRepository,
            GoalRepository goalRepository,
            @Autowired(required = false) CacheInvalidationService cacheInvalidationService
    ) {
        this.badgeRepository = badgeRepository;
        this.userBadgeRepository = userBadgeRepository;
        this.activityRepository = activityRepository;
        this.userRepository = userRepository;
        this.goalRepository = goalRepository;
        this.cacheInvalidationService = cacheInvalidationService;
    }

    public User user(String email) {
        return userRepository.findByEmail(email).orElseThrow(() ->
                new org.springframework.web.server.ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
    }

    public User user(Authentication authentication) {
        Object details = authentication.getDetails();
        if (details instanceof Long userId) {
            return userRepository.findById(userId).orElseThrow(() ->
                    new org.springframework.web.server.ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
        }
        return user(authentication.getName());
    }

    public List<BadgeResponse> available() {
        return badgeRepository.findAllByIsActiveTrueOrderByCriteriaValueAsc().stream()
                .map(BadgeResponse::available)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BadgeResponse> earned(User user) {
        return userBadgeRepository.findAllByUserIdOrderByEarnedAtDesc(user.getId()).stream()
                .map(BadgeResponse::earned)
                .toList();
    }

    @Transactional
    public void awardEligibleBadges(User user) {
        List<ActivityLog> activities = activityRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(user.getId());
        List<Goal> goals = goalRepository.findAllByUserIdOrderByStartDateDesc(user.getId());
        int streak = calculateCurrentStreak(activities);
        int longestStreak = calculateLongestStreak(activities);

        UserMetrics metrics = calculateUserMetrics(activities, goals, streak, longestStreak);

        List<Badge> allBadges = badgeRepository.findAllByIsActiveTrueOrderByCriteriaValueAsc();
        List<UserBadge> existingUserBadges = userBadgeRepository.findAllByUserIdOrderByEarnedAtDesc(user.getId());
        Set<Long> earnedBadgeIds = existingUserBadges.stream()
                .map(ub -> ub.getBadge().getId())
                .collect(Collectors.toSet());

        for (Badge badge : allBadges) {
            if (earnedBadgeIds.contains(badge.getId())) {
                continue;
            }

            BigDecimal achieved = getAchievedValueForCriteria(badge.getCriteriaType(), metrics);
            boolean qualifies;

            if ("LOW_EMISSIONS".equalsIgnoreCase(badge.getCriteriaType())) {
                qualifies = metrics.totalActivities() > 0 && achieved.compareTo(badge.getCriteriaValue()) <= 0;
            } else {
                qualifies = achieved.compareTo(badge.getCriteriaValue()) >= 0;
            }

            if (qualifies) {
                UserBadge userBadge = new UserBadge();
                userBadge.setUser(user);
                userBadge.setBadge(badge);
                userBadgeRepository.save(userBadge);
                earnedBadgeIds.add(badge.getId());
                notifyBadgeUnlocked(user, badge);
            }
        }
    }

    @Transactional
    public GamificationOverviewResponse getGamificationOverview(User user, Integer yearParam, Integer monthParam) {
        // Automatically check and award any eligible badges first
        awardEligibleBadges(user);

        List<ActivityLog> activities = activityRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(user.getId());
        List<Goal> goals = goalRepository.findAllByUserIdOrderByStartDateDesc(user.getId());
        List<UserBadge> earnedBadges = userBadgeRepository.findAllByUserIdOrderByEarnedAtDesc(user.getId());
        List<Badge> allBadges = badgeRepository.findAllByIsActiveTrueOrderByCriteriaValueAsc();

        int currentStreak = calculateCurrentStreak(activities);
        int longestStreak = calculateLongestStreak(activities);

        UserMetrics metrics = calculateUserMetrics(activities, goals, currentStreak, longestStreak);

        // Daily Missions evaluation for today
        LocalDate today = LocalDate.now();
        List<DailyMissionResponse> dailyMissions = evaluateDailyMissions(activities, today);
        int todayMissionsXp = dailyMissions.stream()
                .filter(DailyMissionResponse::completed)
                .mapToInt(DailyMissionResponse::xpReward)
                .sum();

        // Total XP = Badges XP + Activity Logs XP + Today's Missions XP + Streak Bonus
        int badgesXp = earnedBadges.stream()
                .mapToInt(ub -> ub.getBadge().getXpReward() != null ? ub.getBadge().getXpReward() : 50)
                .sum();
        int activityXp = activities.size() * 10;
        int streakBonusXp = currentStreak * 15;
        int totalXp = badgesXp + activityXp + todayMissionsXp + streakBonusXp;

        // Eco Level calculation
        EcoLevelInfo ecoLevel = calculateEcoLevel(totalXp);

        // Map all badges with accurate progress for this user
        Map<Long, UserBadge> earnedMap = earnedBadges.stream()
                .collect(Collectors.toMap(ub -> ub.getBadge().getId(), ub -> ub, (a, b) -> a));

        List<BadgeResponse> badgesWithProgress = new ArrayList<>();
        BadgeResponse nextChallengeBadge = null;
        double highestLockedProgress = -1.0;
        BigDecimal nextChallengeRemaining = BigDecimal.ZERO;
        BigDecimal nextChallengeCurrent = BigDecimal.ZERO;
        BigDecimal nextChallengeRequired = BigDecimal.ZERO;
        String nextChallengeUnit = "activities";

        for (Badge badge : allBadges) {
            UserBadge ub = earnedMap.get(badge.getId());
            boolean isUnlocked = ub != null;

            BigDecimal criteriaVal = badge.getCriteriaValue() != null ? badge.getCriteriaValue() : BigDecimal.ONE;
            BigDecimal currentVal = isUnlocked ? criteriaVal : getAchievedValueForCriteria(badge.getCriteriaType(), metrics);

            double percentage;
            BigDecimal remaining;

            if (isUnlocked) {
                percentage = 100.0;
                remaining = BigDecimal.ZERO;
            } else if ("LOW_EMISSIONS".equalsIgnoreCase(badge.getCriteriaType())) {
                percentage = metrics.totalActivities() > 0 && currentVal.compareTo(criteriaVal) <= 0 ? 100.0 : 0.0;
                remaining = BigDecimal.ZERO;
            } else {
                if (criteriaVal.compareTo(BigDecimal.ZERO) > 0) {
                    double ratio = currentVal.doubleValue() / criteriaVal.doubleValue();
                    percentage = Math.min(99.0, Math.max(0.0, Math.round(ratio * 1000.0) / 10.0));
                } else {
                    percentage = 0.0;
                }
                remaining = criteriaVal.subtract(currentVal).max(BigDecimal.ZERO);
            }

            BadgeResponse response = BadgeResponse.withProgress(
                    badge,
                    ub != null ? ub.getEarnedAt() : null,
                    isUnlocked,
                    currentVal.setScale(1, RoundingMode.HALF_UP),
                    criteriaVal.setScale(1, RoundingMode.HALF_UP),
                    percentage,
                    remaining.setScale(1, RoundingMode.HALF_UP)
            );
            badgesWithProgress.add(response);

            // Candidate for Next Achievement Challenge
            if (!isUnlocked && percentage > highestLockedProgress) {
                highestLockedProgress = percentage;
                nextChallengeBadge = response;
                nextChallengeRemaining = remaining;
                nextChallengeCurrent = currentVal;
                nextChallengeRequired = criteriaVal;
                nextChallengeUnit = getCriteriaUnitLabel(badge.getCriteriaType());
            }
        }

        // Build Next Challenge response
        NextChallengeResponse nextChallenge = null;
        if (nextChallengeBadge != null) {
            String motivational = buildMotivationalMessage(nextChallengeBadge, nextChallengeRemaining, nextChallengeUnit);
            nextChallenge = new NextChallengeResponse(
                    nextChallengeBadge,
                    nextChallengeCurrent.setScale(1, RoundingMode.HALF_UP),
                    nextChallengeRequired.setScale(1, RoundingMode.HALF_UP),
                    nextChallengeRemaining.setScale(1, RoundingMode.HALF_UP),
                    highestLockedProgress,
                    nextChallengeUnit,
                    motivational
            );
        }

        // Streak Calendar for requested month or current month
        int year = (yearParam != null && yearParam >= 2020 && yearParam <= 2040) ? yearParam : today.getYear();
        int month = (monthParam != null && monthParam >= 1 && monthParam <= 12) ? monthParam : today.getMonthValue();
        StreakCalendarResponse streakCalendar = buildStreakCalendar(activities, year, month, currentStreak, longestStreak);

        // Environmental Impact Summary
        BigDecimal verifiedReductionKg = calculateVerifiedReductionKg(goals);
        List<MilestoneItem> milestones = buildMilestones(activities, earnedBadges, longestStreak, totalXp, goals);

        ImpactSummaryResponse stats = new ImpactSummaryResponse(
                activities.size(),
                verifiedReductionKg,
                earnedBadges.size(),
                allBadges.size(),
                currentStreak,
                longestStreak,
                totalXp,
                milestones
        );

        return new GamificationOverviewResponse(
                ecoLevel,
                stats,
                nextChallenge,
                streakCalendar,
                dailyMissions,
                badgesWithProgress
        );
    }

    private UserMetrics calculateUserMetrics(
            List<ActivityLog> activities,
            List<Goal> goals,
            int currentStreak,
            int longestStreak
    ) {
        BigDecimal totalEmissions = activities.stream()
                .map(ActivityLog::getCo2eKg)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long transitCount = activities.stream()
                .filter(a -> "TRANSPORTATION".equalsIgnoreCase(a.getCategory()) &&
                        a.getActivityType() != null &&
                        LOW_EMISSION_TRANSIT_TYPES.contains(a.getActivityType().toLowerCase()))
                .count();

        long energyCount = activities.stream()
                .filter(a -> "ENERGY".equalsIgnoreCase(a.getCategory()))
                .count();

        long foodCount = activities.stream()
                .filter(a -> "FOOD".equalsIgnoreCase(a.getCategory()) &&
                        a.getActivityType() != null &&
                        SUSTAINABLE_FOOD_TYPES.contains(a.getActivityType().toLowerCase()))
                .count();

        long wasteCount = activities.stream()
                .filter(a -> "WASTE".equalsIgnoreCase(a.getCategory()) &&
                        a.getActivityType() != null &&
                        WASTE_REDUCTION_TYPES.contains(a.getActivityType().toLowerCase()))
                .count();

        long completedGoals = goals.stream()
                .filter(g -> g.getStatus() == GoalStatus.COMPLETED)
                .count();

        BigDecimal verifiedReductionKg = calculateVerifiedReductionKg(goals);

        return new UserMetrics(
                activities.size(),
                totalEmissions,
                transitCount,
                energyCount,
                foodCount,
                wasteCount,
                Math.max(currentStreak, longestStreak),
                completedGoals,
                verifiedReductionKg
        );
    }

    private BigDecimal getAchievedValueForCriteria(String criteriaType, UserMetrics metrics) {
        if (criteriaType == null) return BigDecimal.ZERO;
        return switch (criteriaType.toUpperCase()) {
            case "TOTAL_ACTIVITIES" -> BigDecimal.valueOf(metrics.totalActivities());
            case "TOTAL_EMISSIONS", "LOW_EMISSIONS" -> metrics.totalEmissions();
            case "TRANSPORTATION_ACTIVITIES" -> BigDecimal.valueOf(metrics.transitActivities());
            case "ENERGY_ACTIVITIES" -> BigDecimal.valueOf(metrics.energyActivities());
            case "FOOD_ACTIVITIES" -> BigDecimal.valueOf(metrics.foodActivities());
            case "WASTE_ACTIVITIES" -> BigDecimal.valueOf(metrics.wasteActivities());
            case "STREAK_DAYS" -> BigDecimal.valueOf(metrics.streakDays());
            case "GOAL_COMPLETED" -> BigDecimal.valueOf(metrics.completedGoals());
            case "CARBON_REDUCTION", "REDUCTION_KG" -> metrics.verifiedReductionKg();
            default -> BigDecimal.ZERO;
        };
    }

    private String getCriteriaUnitLabel(String criteriaType) {
        if (criteriaType == null) return "activities";
        return switch (criteriaType.toUpperCase()) {
            case "TOTAL_ACTIVITIES" -> "activities";
            case "TOTAL_EMISSIONS", "LOW_EMISSIONS" -> "kg CO2e";
            case "TRANSPORTATION_ACTIVITIES" -> "transit commutes";
            case "ENERGY_ACTIVITIES" -> "energy records";
            case "FOOD_ACTIVITIES" -> "plant-based meals";
            case "WASTE_ACTIVITIES" -> "waste reduction logs";
            case "STREAK_DAYS" -> "consecutive days";
            case "GOAL_COMPLETED" -> "completed goals";
            case "CARBON_REDUCTION", "REDUCTION_KG" -> "kg CO2e";
            default -> "steps";
        };
    }

    private String buildMotivationalMessage(BadgeResponse badge, BigDecimal remaining, String unit) {
        String name = badge.name();
        int xp = badge.xpReward() != null ? badge.xpReward() : 50;

        if (remaining.compareTo(BigDecimal.ONE) <= 0) {
            return String.format("You're only 1 %s away from unlocking %s! Log it today to claim +%d XP.", unit, name, xp);
        } else if ("consecutive days".equals(unit)) {
            return String.format("Keep your daily rhythm going! Just %s more %s to achieve %s.", remaining.stripTrailingZeros().toPlainString(), unit, name);
        } else {
            return String.format("Great momentum! Complete %s more %s to earn %s and boost your Eco Rank.", remaining.stripTrailingZeros().toPlainString(), unit, name);
        }
    }

    private EcoLevelInfo calculateEcoLevel(int totalXp) {
        // Configurable levels:
        // Level 1: Eco Beginner (0-299)
        // Level 2: Eco Explorer (300-749)
        // Level 3: Eco Champion (750-1499)
        // Level 4: Eco Legend (1500-2999)
        // Level 5: Planet Guardian (3000+)

        int levelNumber;
        String levelName;
        int prevLevelXp;
        int nextLevelXp;
        String nextLevelName;
        boolean isMax = false;

        if (totalXp < 300) {
            levelNumber = 1;
            levelName = "Eco Beginner";
            prevLevelXp = 0;
            nextLevelXp = 300;
            nextLevelName = "Eco Explorer";
        } else if (totalXp < 750) {
            levelNumber = 2;
            levelName = "Eco Explorer";
            prevLevelXp = 300;
            nextLevelXp = 750;
            nextLevelName = "Eco Champion";
        } else if (totalXp < 1500) {
            levelNumber = 3;
            levelName = "Eco Champion";
            prevLevelXp = 750;
            nextLevelXp = 1500;
            nextLevelName = "Eco Legend";
        } else if (totalXp < 3000) {
            levelNumber = 4;
            levelName = "Eco Legend";
            prevLevelXp = 1500;
            nextLevelXp = 3000;
            nextLevelName = "Planet Guardian";
        } else {
            levelNumber = 5;
            levelName = "Planet Guardian";
            prevLevelXp = 3000;
            nextLevelXp = 3000;
            nextLevelName = "Max Level";
            isMax = true;
        }

        double progressPct;
        int xpToNext;

        if (isMax) {
            progressPct = 100.0;
            xpToNext = 0;
        } else {
            int range = nextLevelXp - prevLevelXp;
            int earnedInRange = totalXp - prevLevelXp;
            progressPct = Math.min(100.0, Math.max(0.0, Math.round(((double) earnedInRange / range) * 1000.0) / 10.0));
            xpToNext = Math.max(0, nextLevelXp - totalXp);
        }

        return new EcoLevelInfo(
                levelNumber,
                levelName,
                totalXp,
                nextLevelXp,
                prevLevelXp,
                progressPct,
                nextLevelName,
                xpToNext,
                isMax
        );
    }

    private List<DailyMissionResponse> evaluateDailyMissions(List<ActivityLog> activities, LocalDate today) {
        List<ActivityLog> todayActivities = activities.stream()
                .filter(a -> today.equals(a.getLogDate()))
                .toList();

        boolean hasTransit = todayActivities.stream()
                .anyMatch(a -> "TRANSPORTATION".equalsIgnoreCase(a.getCategory()) &&
                        a.getActivityType() != null &&
                        LOW_EMISSION_TRANSIT_TYPES.contains(a.getActivityType().toLowerCase()));

        boolean hasEnergy = todayActivities.stream()
                .anyMatch(a -> "ENERGY".equalsIgnoreCase(a.getCategory()));

        boolean hasSustainableFoodOrWaste = todayActivities.stream()
                .anyMatch(a -> ("FOOD".equalsIgnoreCase(a.getCategory()) &&
                        a.getActivityType() != null &&
                        SUSTAINABLE_FOOD_TYPES.contains(a.getActivityType().toLowerCase())) ||
                        ("WASTE".equalsIgnoreCase(a.getCategory()) &&
                                a.getActivityType() != null &&
                                WASTE_REDUCTION_TYPES.contains(a.getActivityType().toLowerCase())));

        boolean hasAnyActivity = !todayActivities.isEmpty();

        return List.of(
                new DailyMissionResponse(
                        "mission_transit",
                        "Clean Commuter",
                        "Log a public transit, cycling or walking commute today",
                        "TRANSPORTATION",
                        hasTransit ? 1 : 0,
                        1,
                        hasTransit,
                        25
                ),
                new DailyMissionResponse(
                        "mission_energy",
                        "Energy Mindfulness",
                        "Record your household electricity or natural gas usage today",
                        "ENERGY",
                        hasEnergy ? 1 : 0,
                        1,
                        hasEnergy,
                        20
                ),
                new DailyMissionResponse(
                        "mission_food_waste",
                        "Sustainable Choices",
                        "Log a plant-based meal, compost, or recycling activity today",
                        "FOOD",
                        hasSustainableFoodOrWaste ? 1 : 0,
                        1,
                        hasSustainableFoodOrWaste,
                        25
                ),
                new DailyMissionResponse(
                        "mission_streak",
                        "Daily Habit Keeper",
                        "Record at least one carbon activity today to sustain your streak",
                        "STREAK",
                        hasAnyActivity ? 1 : 0,
                        1,
                        hasAnyActivity,
                        15
                )
        );
    }

    private StreakCalendarResponse buildStreakCalendar(
            List<ActivityLog> activities,
            int year,
            int month,
            int currentStreak,
            int longestStreak
    ) {
        YearMonth ym = YearMonth.of(year, month);
        LocalDate startOfMonth = ym.atDay(1);
        LocalDate endOfMonth = ym.atEndOfMonth();

        Map<LocalDate, List<ActivityLog>> byDate = activities.stream()
                .filter(a -> a.getLogDate() != null && !a.getLogDate().isBefore(startOfMonth) && !a.getLogDate().isAfter(endOfMonth))
                .collect(Collectors.groupingBy(ActivityLog::getLogDate));

        Map<String, DateActivitySummary> summaries = new HashMap<>();
        List<LocalDate> activeDates = byDate.keySet().stream().sorted().toList();

        for (Map.Entry<LocalDate, List<ActivityLog>> entry : byDate.entrySet()) {
            LocalDate date = entry.getKey();
            List<ActivityLog> list = entry.getValue();

            BigDecimal totalCo2 = list.stream()
                    .map(ActivityLog::getCo2eKg)
                    .filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);

            List<String> categories = list.stream()
                    .map(ActivityLog::getCategory)
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();

            summaries.put(date.toString(), new DateActivitySummary(date, list.size(), totalCo2, categories));
        }

        int activeDays = activeDates.size();
        int daysInMonth = ym.lengthOfMonth();
        double consistencyPct = Math.min(100.0, Math.round(((double) activeDays / daysInMonth) * 1000.0) / 10.0);

        return new StreakCalendarResponse(
                year,
                month,
                currentStreak,
                longestStreak,
                activeDays,
                daysInMonth,
                consistencyPct,
                activeDates,
                summaries
        );
    }

    private int calculateCurrentStreak(List<ActivityLog> activities) {
        if (activities.isEmpty()) return 0;

        Set<LocalDate> distinctDates = activities.stream()
                .map(ActivityLog::getLogDate)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        LocalDate today = LocalDate.now();
        LocalDate yesterday = today.minusDays(1);

        LocalDate checkDate = null;
        if (distinctDates.contains(today)) {
            checkDate = today;
        } else if (distinctDates.contains(yesterday)) {
            checkDate = yesterday;
        }

        if (checkDate == null) {
            return 0;
        }

        int streak = 0;
        while (distinctDates.contains(checkDate)) {
            streak++;
            checkDate = checkDate.minusDays(1);
        }
        return streak;
    }

    private int calculateLongestStreak(List<ActivityLog> activities) {
        if (activities.isEmpty()) return 0;

        List<LocalDate> sortedDates = activities.stream()
                .map(ActivityLog::getLogDate)
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();

        int longest = 0;
        int currentRun = 0;
        LocalDate prev = null;

        for (LocalDate date : sortedDates) {
            if (prev == null) {
                currentRun = 1;
            } else if (date.equals(prev.plusDays(1))) {
                currentRun++;
            } else if (!date.equals(prev)) {
                currentRun = 1;
            }
            prev = date;
            if (currentRun > longest) {
                longest = currentRun;
            }
        }
        return longest;
    }

    public BigDecimal calculateVerifiedReductionKg(List<Goal> goals) {
        BigDecimal totalReduction = BigDecimal.ZERO;
        for (Goal goal : goals) {
            if (goal.getBaselineEmissions() != null && goal.getCurrentEmissions() != null) {
                BigDecimal saved = goal.getBaselineEmissions().subtract(goal.getCurrentEmissions());
                if (saved.compareTo(BigDecimal.ZERO) > 0) {
                    totalReduction = totalReduction.add(saved);
                }
            }
        }
        return totalReduction.setScale(2, RoundingMode.HALF_UP);
    }

    @Transactional(readOnly = true)
    public BigDecimal calculateVerifiedReductionKg(Long userId) {
        List<Goal> goals = goalRepository.findAllByUserIdOrderByStartDateDesc(userId);
        return calculateVerifiedReductionKg(goals);
    }

    @Transactional(readOnly = true)
    public int calculateUserCurrentStreak(Long userId) {
        List<ActivityLog> activities = activityRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(userId);
        return calculateCurrentStreak(activities);
    }

    @Transactional(readOnly = true)
    public boolean hasUserEarnedBadge(Long userId, String badgeName) {
        return userBadgeRepository.existsByUserIdAndBadgeName(userId, badgeName);
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public boolean awardBadgeSafely(Long userId, String badgeName) {
        if (userId == null || badgeName == null) {
            return false;
        }
        if (userBadgeRepository.existsByUserIdAndBadgeName(userId, badgeName)) {
            return false;
        }
        Optional<Badge> badgeOpt = badgeRepository.findByName(badgeName);
        if (badgeOpt.isEmpty()) {
            return false;
        }
        Badge badge = badgeOpt.get();
        Optional<User> userOpt = userRepository.findById(userId);
        if (userOpt.isEmpty()) {
            return false;
        }

        try {
            UserBadge userBadge = new UserBadge();
            userBadge.setUser(userOpt.get());
            userBadge.setBadge(badge);
            userBadgeRepository.saveAndFlush(userBadge);

            if (cacheInvalidationService != null) {
                cacheInvalidationService.evictUserCaches(userId);
            }
            notifyBadgeUnlocked(userOpt.get(), badge);
            return true;
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            // Already earned concurrently - idempotent safe handling
            return false;
        }
    }

    private void notifyBadgeUnlocked(User user, Badge badge) {
        if (notificationService == null || user == null || badge == null) {
            return;
        }
        String badgeName = badge.getName();
        notificationService.notifyUser(
                user,
                null,
                "ACHIEVEMENTS",
                "BADGE_UNLOCKED",
                "Badge Unlocked: " + badgeName,
                "Congratulations! You unlocked the \"" + badgeName + "\" achievement badge.",
                "notificationsModule.events.badgeUnlocked",
                Map.of("badgeName", badgeName),
                "BADGE",
                badge.getId(),
                "/badges",
                "badge_unlocked_" + user.getId() + "_" + badge.getId()
        );
        if (organizationEmployeeRepository != null) {
            organizationEmployeeRepository.findByUserIdWithOrganization(user.getId()).ifPresent(assoc -> {
                if (assoc.getOrganization().isNotifyEmployeeActivity()) {
                    notificationService.notifyOrganization(
                            assoc.getOrganization(),
                            "EMPLOYEE_PERFORMANCE",
                            "ORG_EMPLOYEE_BADGE",
                            "Employee Achievement: " + badgeName,
                            user.getName() + " unlocked the \"" + badgeName + "\" sustainability badge.",
                            "notificationsModule.events.orgEmployeeBadge",
                            Map.of("employeeName", user.getName(), "badgeName", badgeName),
                            "EMPLOYEE",
                            assoc.getId(),
                            "/org/analytics",
                            "org_emp_badge_" + assoc.getId() + "_" + badge.getId()
                    );
                }
            });
        }
    }

    public void checkAndAwardStreakMilestone(Long userId, int streakDays) {
        if (streakDays >= 7) {
            awardBadgeSafely(userId, "Consistency Pro");
        }
    }

    public void checkAndAwardGoalMilestone(Long userId) {
        awardBadgeSafely(userId, "Target Achieved");
    }

    public void checkAndAwardCarbonReductionMilestones(Long userId, BigDecimal cumulativeReductionKg) {
        if (cumulativeReductionKg == null) {
            return;
        }
        if (cumulativeReductionKg.compareTo(BigDecimal.valueOf(10)) >= 0) {
            awardBadgeSafely(userId, "Carbon Saver");
        }
        if (cumulativeReductionKg.compareTo(BigDecimal.valueOf(25)) >= 0) {
            awardBadgeSafely(userId, "Climate Defender");
        }
        if (cumulativeReductionKg.compareTo(BigDecimal.valueOf(50)) >= 0) {
            awardBadgeSafely(userId, "Planet Protector");
        }
    }

    private List<MilestoneItem> buildMilestones(
            List<ActivityLog> activities,
            List<UserBadge> earnedBadges,
            int longestStreak,
            int totalXp,
            List<Goal> goals
    ) {
        List<MilestoneItem> milestones = new ArrayList<>();

        // Milestone 1: First activity
        boolean hasFirstActivity = !activities.isEmpty();
        LocalDate firstDate = hasFirstActivity ? activities.get(activities.size() - 1).getLogDate() : null;
        milestones.add(new MilestoneItem(
                "First Activity Logged",
                "Took the first step on the personal carbon reduction journey",
                hasFirstActivity,
                firstDate,
                "Footprints"
        ));

        // Milestone 2: 3-Day streak
        boolean has3DayStreak = longestStreak >= 3;
        milestones.add(new MilestoneItem(
                "3-Day Logging Rhythm",
                "Maintained 3 consecutive days of mindful environmental tracking",
                has3DayStreak,
                null,
                "Flame"
        ));

        // Milestone 3: 5 Badges unlocked
        boolean has5Badges = earnedBadges.size() >= 5;
        milestones.add(new MilestoneItem(
                "Badge Collector (5+ Badges)",
                "Earned 5 or more verified sustainability badges",
                has5Badges,
                null,
                "Award"
        ));

        // Milestone 4: Eco Explorer (300 XP)
        boolean hasExplorer = totalXp >= 300;
        milestones.add(new MilestoneItem(
                "Level 2: Eco Explorer",
                "Accumulated 300+ XP through consistent sustainability actions",
                hasExplorer,
                null,
                "Sparkles"
        ));

        // Milestone 5: Goal Completed
        boolean hasCompletedGoal = goals.stream().anyMatch(g -> g.getStatus() == GoalStatus.COMPLETED);
        milestones.add(new MilestoneItem(
                "Target Achieved",
                "Successfully fulfilled a 30-day carbon reduction target",
                hasCompletedGoal,
                null,
                "CheckCircle2"
        ));

        return milestones;
    }

    private record UserMetrics(
            long totalActivities,
            BigDecimal totalEmissions,
            long transitActivities,
            long energyActivities,
            long foodActivities,
            long wasteActivities,
            int streakDays,
            long completedGoals,
            BigDecimal verifiedReductionKg
    ) {}
}
