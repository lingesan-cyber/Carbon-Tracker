package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.entity.UserBadge;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.UserBadgeRepository;
import com.carbon.carbondet.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class LeaderboardService {

    private static final Logger log = LoggerFactory.getLogger(LeaderboardService.class);

    private static final List<String> CATEGORIES = List.of(
            "TRANSPORTATION", "ENERGY", "FOOD", "SHOPPING", "WASTE"
    );

    private static final Map<String, String> CATEGORY_DISPLAY_NAMES = Map.of(
            "TRANSPORTATION", "Transportation",
            "ENERGY", "Home Energy",
            "FOOD", "Food & Diet",
            "SHOPPING", "Shopping & Goods",
            "WASTE", "Waste & Recycling"
    );

    private final ActivityLogRepository activityLogRepository;
    private final UserRepository userRepository;
    private final UserBadgeRepository userBadgeRepository;
    private final BadgeService badgeService;

    @Value("${carbon.leaderboard.min-cohort-size:5}")
    private int minCohortThreshold = 5;

    public LeaderboardService(
            ActivityLogRepository activityLogRepository,
            UserRepository userRepository,
            UserBadgeRepository userBadgeRepository,
            BadgeService badgeService) {
        this.activityLogRepository = activityLogRepository;
        this.userRepository = userRepository;
        this.userBadgeRepository = userBadgeRepository;
        this.badgeService = badgeService;
    }

    public void setMinCohortThreshold(int minCohortThreshold) {
        this.minCohortThreshold = minCohortThreshold;
    }

    public int getMinCohortThreshold() {
        return minCohortThreshold;
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "leaderboard", key = "'v2:' + #periodStr + ':' + #currentUser.id")
    public LeaderboardOverviewResponse getLeaderboardOverview(String periodStr, User currentUser) {
        LeaderboardPeriod period = LeaderboardPeriod.fromString(periodStr);
        LocalDate today = LocalDate.now();
        LocalDate startDate = period.getStartDate(today);
        LocalDate endDate = period.getEndDate(today);

        // 1. Seed all eligible individual USER accounts (active = true, role = USER) so users with zero
        // activity logs in the selected period remain part of the community peer pool with 0.00 kg emissions.
        BigDecimal zeroScaled = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        List<User> eligibleUsers = userRepository.findByRoleAndActiveTrue(Role.USER);
        Map<Long, BigDecimal> userEmissionsMap = new HashMap<>();
        Map<Long, User> eligibleUserMap = new HashMap<>();
        for (User u : eligibleUsers) {
            if (u != null && u.getId() != null) {
                userEmissionsMap.put(u.getId(), zeroScaled);
                eligibleUserMap.put(u.getId(), u);
            }
        }

        // Overlay aggregate emissions for eligible USER accounts with activity logs in this period
        List<Object[]> userTotalsRaw = (period == LeaderboardPeriod.ALL_TIME)
                ? activityLogRepository.sumCo2eGroupedByUserId()
                : activityLogRepository.sumCo2eGroupedByUserIdBetween(startDate, endDate);

        for (Object[] row : userTotalsRaw) {
            if (row[0] != null && row[1] != null) {
                Long uid = ((Number) row[0]).longValue();
                BigDecimal sum = (BigDecimal) row[1];
                userEmissionsMap.put(uid, sum.setScale(2, RoundingMode.HALF_UP));
            }
        }

        // Ensure an active USER caller is included in their peer distribution
        if (currentUser != null && currentUser.getId() != null
                && currentUser.getRole() == Role.USER && currentUser.isActive()) {
            userEmissionsMap.putIfAbsent(currentUser.getId(), zeroScaled);
            eligibleUserMap.putIfAbsent(currentUser.getId(), currentUser);
        }

        int totalEligibleUsers = userEmissionsMap.size();
        boolean cohortThresholdMet = totalEligibleUsers >= minCohortThreshold;

        // 2. Build sorted competition rankings: LOWER EMISSION = HIGHER RANK (Rank 1 = lowest emissions)
        List<UserEmissionEntry> sortedEntries = userEmissionsMap.entrySet().stream()
                .map(e -> new UserEmissionEntry(e.getKey(), e.getValue()))
                .sorted(Comparator.comparing(UserEmissionEntry::footprint).thenComparing(UserEmissionEntry::userId))
                .collect(Collectors.toList());

        int currentRank = 1;
        for (int i = 0; i < sortedEntries.size(); i++) {
            if (i > 0 && sortedEntries.get(i).footprint.compareTo(sortedEntries.get(i - 1).footprint) > 0) {
                currentRank = i + 1;
            }
            sortedEntries.get(i).rank = currentRank;
        }

        // 3. Current user performance
        UserEmissionEntry myEntry = sortedEntries.stream()
                .filter(e -> e.userId.equals(currentUser.getId()))
                .findFirst()
                .orElse(new UserEmissionEntry(currentUser.getId(), BigDecimal.ZERO));

        int myRank = myEntry.rank;
        BigDecimal myFootprint = myEntry.footprint;

        // Percentile: (Number of users with higher emissions than current user / Total eligible users) * 100
        long countHigher = sortedEntries.stream()
                .filter(e -> e.footprint.compareTo(myFootprint) > 0)
                .count();
        double myPercentile = totalEligibleUsers > 0
                ? Math.round((countHigher * 1000.0) / totalEligibleUsers) / 10.0
                : 0.0;

        // Community average
        BigDecimal totalFootprintSum = sortedEntries.stream()
                .map(UserEmissionEntry::footprint)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal communityAverage = totalEligibleUsers > 0
                ? totalFootprintSum.divide(BigDecimal.valueOf(totalEligibleUsers), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        // Top 10% benchmark average (lowest 10% emissions)
        int top10Count = Math.max(1, (int) Math.ceil(totalEligibleUsers * 0.10));
        BigDecimal top10Sum = sortedEntries.subList(0, top10Count).stream()
                .map(UserEmissionEntry::footprint)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal top10Average = top10Sum.divide(BigDecimal.valueOf(top10Count), 2, RoundingMode.HALF_UP);

        // Benchmark comparison percent
        double percentDiffFromCommunity = 0.0;
        if (communityAverage.compareTo(BigDecimal.ZERO) > 0) {
            percentDiffFromCommunity = Math.round(
                    ((myFootprint.doubleValue() - communityAverage.doubleValue()) / communityAverage.doubleValue()) * 1000.0
            ) / 10.0;
        }

        String insightMessage = buildInsightMessage(myFootprint, communityAverage, percentDiffFromCommunity, myPercentile);

        LeaderboardBenchmarkResponse benchmarkResponse = new LeaderboardBenchmarkResponse(
                myFootprint,
                communityAverage,
                top10Average,
                null,
                false,
                percentDiffFromCommunity,
                myPercentile,
                myPercentile,
                insightMessage
        );

        // 4. Category-wise Peer Benchmarks
        List<Object[]> categoryTotalsRaw = (period == LeaderboardPeriod.ALL_TIME)
                ? activityLogRepository.sumCategoryCo2eGroupedByUserId()
                : activityLogRepository.sumCategoryCo2eGroupedByUserIdBetween(startDate, endDate);

        Map<String, BigDecimal> userCategoryMap = new HashMap<>();
        for (Object[] row : categoryTotalsRaw) {
            if (row[0] != null && row[1] != null && row[2] != null) {
                Long uid = ((Number) row[0]).longValue();
                String cat = row[1].toString().toUpperCase();
                BigDecimal catSum = (BigDecimal) row[2];
                userCategoryMap.put(uid + ":" + cat, catSum.setScale(2, RoundingMode.HALF_UP));
            }
        }

        List<CategoryBenchmarkResponse> categoryBenchmarks = new ArrayList<>();
        for (String category : CATEGORIES) {
            String categoryDisplayName = CATEGORY_DISPLAY_NAMES.getOrDefault(category, category);
            BigDecimal myCatEmission = userCategoryMap.getOrDefault(currentUser.getId() + ":" + category, BigDecimal.ZERO);

            // Collect every eligible user's emission in this category
            List<BigDecimal> allCatEmissions = new ArrayList<>(totalEligibleUsers);
            for (Long uid : userEmissionsMap.keySet()) {
                allCatEmissions.add(userCategoryMap.getOrDefault(uid + ":" + category, BigDecimal.ZERO));
            }
            allCatEmissions.sort(BigDecimal::compareTo);

            BigDecimal catSum = allCatEmissions.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal catCommunityAvg = totalEligibleUsers > 0
                    ? catSum.divide(BigDecimal.valueOf(totalEligibleUsers), 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            BigDecimal catTop10Sum = allCatEmissions.subList(0, top10Count).stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal catTop10Avg = catTop10Sum.divide(BigDecimal.valueOf(top10Count), 2, RoundingMode.HALF_UP);

            long catHigherCount = allCatEmissions.stream().filter(e -> e.compareTo(myCatEmission) > 0).count();
            double catPercentile = totalEligibleUsers > 0
                    ? Math.round((catHigherCount * 1000.0) / totalEligibleUsers) / 10.0
                    : 0.0;

            BigDecimal diff = myCatEmission.subtract(catCommunityAvg).setScale(2, RoundingMode.HALF_UP);
            double pctDiff = 0.0;
            if (catCommunityAvg.compareTo(BigDecimal.ZERO) > 0) {
                pctDiff = Math.round(
                        ((myCatEmission.doubleValue() - catCommunityAvg.doubleValue()) / catCommunityAvg.doubleValue()) * 1000.0
                ) / 10.0;
            }

            String status;
            if (diff.compareTo(BigDecimal.ZERO) <= 0 && catPercentile >= 70.0) {
                status = "EXCELLENT";
            } else if (diff.compareTo(BigDecimal.ZERO) <= 0 || catPercentile >= 40.0) {
                status = "GOOD";
            } else {
                status = "NEEDS_IMPROVEMENT";
            }

            String suggestion = getCategorySuggestion(category, status);

            categoryBenchmarks.add(new CategoryBenchmarkResponse(
                    category,
                    categoryDisplayName,
                    myCatEmission,
                    catCommunityAvg,
                    catTop10Avg,
                    catPercentile,
                    diff,
                    pctDiff,
                    status,
                    suggestion
            ));
        }

        // 5. Top 10 Leaders
        List<UserEmissionEntry> top10Entries = sortedEntries.stream().limit(10).toList();
        Set<Long> topUserIds = top10Entries.stream().map(e -> e.userId).collect(Collectors.toSet());
        if (currentUser != null && currentUser.getId() != null) {
            topUserIds.add(currentUser.getId());
        }

        Map<Long, User> userEntityMap = new HashMap<>(eligibleUserMap);
        Set<Long> missingUserIds = topUserIds.stream()
                .filter(id -> !userEntityMap.containsKey(id))
                .collect(Collectors.toSet());
        if (!missingUserIds.isEmpty()) {
            userRepository.findAllById(missingUserIds)
                    .forEach(u -> userEntityMap.put(u.getId(), u));
        }

        List<LeaderboardUserRankResponse> topLeaders = new ArrayList<>();
        for (UserEmissionEntry entry : top10Entries) {
            User u = userEntityMap.get(entry.userId);
            if (u == null || u.getId() == null || !u.isActive() || u.getRole() != Role.USER
                    || u.getName() == null || u.getName().isBlank()) {
                continue;
            }
            boolean isCurrent = currentUser != null && u.getId().equals(currentUser.getId());

            // Supplementary gamification metrics for leaderboard row
            LeaderboardGamificationSnippet snippet = fetchUserGamificationSnippet(u.getId());

            topLeaders.add(new LeaderboardUserRankResponse(
                    u.getId(),
                    entry.rank,
                    u.getName(),
                    isCurrent,
                    entry.footprint,
                    snippet.ecoScore(),
                    snippet.badgeName(),
                    snippet.badgeIcon(),
                    snippet.streak()
            ));
        }

        // 6. User Achievements & Gamification Overview
        GamificationOverviewResponse gamificationOverview = badgeService.getGamificationOverview(currentUser, null, null);

        int myEcoScore = gamificationOverview.stats().totalXp();
        int myStreak = gamificationOverview.stats().currentStreak();
        int myBadgesCount = gamificationOverview.stats().unlockedBadgesCount();
        String currentBadgeName = gamificationOverview.ecoLevel().levelName();
        String currentBadgeIcon = "award";

        // Previous period trend calculation
        String trend = calculateTrend(currentUser.getId(), period, myFootprint);

        LeaderboardMyPerformanceResponse myPerformance = new LeaderboardMyPerformanceResponse(
                myRank,
                totalEligibleUsers,
                myEcoScore,
                myFootprint,
                myPercentile,
                myStreak,
                myBadgesCount,
                currentBadgeName,
                currentBadgeIcon,
                trend
        );

        return new LeaderboardOverviewResponse(
                period.name(),
                period.getLabel(),
                startDate,
                endDate,
                totalEligibleUsers,
                cohortThresholdMet,
                minCohortThreshold,
                OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                myPerformance,
                benchmarkResponse,
                topLeaders,
                categoryBenchmarks,
                gamificationOverview
        );
    }

    @Transactional(readOnly = true)
    public List<LeaderboardUserRankResponse> getRankings(String periodStr, User currentUser, int page, int size) {
        LeaderboardOverviewResponse overview = getLeaderboardOverview(periodStr, currentUser);
        return overview.topLeaders();
    }

    @Transactional(readOnly = true)
    public LeaderboardBenchmarkResponse getBenchmarks(String periodStr, User currentUser) {
        LeaderboardOverviewResponse overview = getLeaderboardOverview(periodStr, currentUser);
        return overview.benchmark();
    }

    @Transactional(readOnly = true)
    public List<CategoryBenchmarkResponse> getCategoryBenchmarks(String periodStr, User currentUser) {
        LeaderboardOverviewResponse overview = getLeaderboardOverview(periodStr, currentUser);
        return overview.categoryBenchmarks();
    }

    @Transactional(readOnly = true)
    public LeaderboardMyPerformanceResponse getMyPerformance(String periodStr, User currentUser) {
        LeaderboardOverviewResponse overview = getLeaderboardOverview(periodStr, currentUser);
        return overview.myPerformance();
    }

    private LeaderboardGamificationSnippet fetchUserGamificationSnippet(Long userId) {
        List<ActivityLog> logs = activityLogRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(userId);
        List<UserBadge> earnedBadges = userBadgeRepository.findAllByUserIdOrderByEarnedAtDesc(userId);

        int streak = calculateCurrentStreak(logs);
        int badgesXp = earnedBadges.stream()
                .mapToInt(ub -> ub.getBadge().getXpReward() != null ? ub.getBadge().getXpReward() : 50)
                .sum();
        int activityXp = logs.size() * 10;
        int streakBonusXp = streak * 15;
        int totalXp = badgesXp + activityXp + streakBonusXp;

        String badgeName = !earnedBadges.isEmpty() ? earnedBadges.get(0).getBadge().getName() : "Eco Tracker";
        String badgeIcon = !earnedBadges.isEmpty() && earnedBadges.get(0).getBadge().getIcon() != null
                ? earnedBadges.get(0).getBadge().getIcon()
                : "award";

        return new LeaderboardGamificationSnippet(totalXp, badgeName, badgeIcon, streak);
    }

    private int calculateCurrentStreak(List<ActivityLog> logs) {
        if (logs == null || logs.isEmpty()) return 0;
        Set<LocalDate> dates = logs.stream()
                .map(ActivityLog::getLogDate)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        LocalDate cursor = LocalDate.now();
        if (!dates.contains(cursor)) {
            cursor = cursor.minusDays(1);
            if (!dates.contains(cursor)) return 0;
        }

        int streak = 0;
        while (dates.contains(cursor)) {
            streak++;
            cursor = cursor.minusDays(1);
        }
        return streak;
    }

    private String calculateTrend(Long userId, LeaderboardPeriod period, BigDecimal currentFootprint) {
        LocalDate today = LocalDate.now();
        LocalDate prevFrom;
        LocalDate prevTo;

        if (period == LeaderboardPeriod.THIS_MONTH) {
            prevFrom = today.minusMonths(1).withDayOfMonth(1);
            prevTo = prevFrom.plusMonths(1).minusDays(1);
        } else if (period == LeaderboardPeriod.LAST_MONTH) {
            prevFrom = today.minusMonths(2).withDayOfMonth(1);
            prevTo = prevFrom.plusMonths(1).minusDays(1);
        } else {
            return "STABLE";
        }

        BigDecimal prevFootprint = activityLogRepository.sumCo2eByUserIdAndLogDateBetween(userId, prevFrom, prevTo);
        if (prevFootprint == null || prevFootprint.compareTo(BigDecimal.ZERO) == 0) {
            return "NEW";
        }
        if (currentFootprint.compareTo(prevFootprint) < 0) {
            return "IMPROVED";
        } else if (currentFootprint.compareTo(prevFootprint) > 0) {
            return "INCREASED";
        }
        return "STABLE";
    }

    private String buildInsightMessage(BigDecimal myFootprint, BigDecimal communityAverage, double percentDiff, double percentile) {
        if (communityAverage.compareTo(BigDecimal.ZERO) == 0) {
            return "You are among the first participants establishing our community baseline. Keep tracking your daily activities!";
        }
        if (percentDiff < 0) {
            double lowerPct = Math.abs(percentDiff);
            return String.format(
                    "Your footprint is %.1f%% lower than the community average. Great progress! You are performing better than %d%% of participating users.",
                    lowerPct, Math.round(percentile)
            );
        } else if (percentDiff == 0) {
            return String.format(
                    "Your carbon footprint matches the community average at %.1f kg CO₂e. You are in the %dth percentile.",
                    myFootprint.doubleValue(), Math.round(percentile)
            );
        } else {
            return String.format(
                    "Your footprint is %.1f%% higher than the community average. Explore category insights below for targeted eco opportunities.",
                    percentDiff
            );
        }
    }

    private String getCategorySuggestion(String category, String status) {
        return switch (category) {
            case "TRANSPORTATION" -> switch (status) {
                case "EXCELLENT" -> "Outstanding transit efficiency! Walking, cycling, and train usage keep transit impact minimal.";
                case "GOOD" -> "Solid mobility footprint. Carpooling or taking public transit for 1 extra trip per week will boost your rank.";
                default -> "Transportation is your highest emission driver. Shifting 1-2 car trips a week to public transit can save over 15 kg CO₂e.";
            };
            case "ENERGY" -> switch (status) {
                case "EXCELLENT" -> "Exemplary household energy conservation! Energy-smart habits keep fuel and electricity impact very low.";
                case "GOOD" -> "Moderate energy footprint. Unplugging vampire electronics and adjusting HVAC thermostats saves up to 10% monthly.";
                default -> "Home energy emissions are above peer average. Switching to LED bulbs and optimizing thermostat schedules can yield quick cuts.";
            };
            case "FOOD" -> switch (status) {
                case "EXCELLENT" -> "Remarkable diet footprint! Your plant-forward meal choices substantially cut carbon output.";
                case "GOOD" -> "Balanced nutrition footprint. Adding 1-2 plant-based meals per week can lower your impact further.";
                default -> "Dietary emissions are higher than peer average. Replacing one red meat dish a week with plant protein saves ~5 kg CO₂e.";
            };
            case "SHOPPING" -> switch (status) {
                case "EXCELLENT" -> "Minimal consumer footprint! Mindful purchases and reuse habits set a stellar community example.";
                case "GOOD" -> "Conscious shopping habits. Prioritizing durable essentials and avoiding expedited air freight helps stay green.";
                default -> "Purchases footprint is higher than benchmark. Consider bundling online orders and selecting durable secondhand options.";
            };
            case "WASTE" -> switch (status) {
                case "EXCELLENT" -> "Exemplary waste management! Rigorous recycling and composting keep landfill emissions near zero.";
                case "GOOD" -> "Good waste reduction practices. Eliminating single-use plastics and composting food scraps can propel you into top 10%.";
                default -> "Waste emissions can be reduced by sorting recyclables and composting organic scraps instead of sending them to landfill.";
            };
            default -> "Keep tracking daily activities to benchmark your carbon footprint against the community.";
        };
    }

    private static class UserEmissionEntry {
        final Long userId;
        final BigDecimal footprint;
        int rank;

        UserEmissionEntry(Long userId, BigDecimal footprint) {
            this.userId = userId;
            this.footprint = footprint != null ? footprint : BigDecimal.ZERO;
            this.rank = 1;
        }

        BigDecimal footprint() {
            return footprint;
        }

        Long userId() {
            return userId;
        }
    }

    private record LeaderboardGamificationSnippet(int ecoScore, String badgeName, String badgeIcon, int streak) {}
}
