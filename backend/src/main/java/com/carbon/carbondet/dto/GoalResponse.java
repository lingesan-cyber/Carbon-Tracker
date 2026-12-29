package com.carbon.carbondet.dto;

import com.carbon.carbondet.entity.Goal;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

public record GoalResponse(
        Long id,
        String title,
        String description,
        BigDecimal targetValue,
        BigDecimal currentValue,
        BigDecimal progressPercent,
        String unit,
        LocalDate startDate,
        LocalDate endDate,
        String status,
        BigDecimal targetReductionPercentage,
        BigDecimal baselineEmissions,
        BigDecimal targetEmissions,
        BigDecimal currentEmissions,
        BigDecimal currentReductionPercentage,
        Integer durationDays,
        Integer daysRemaining,
        String predictionStatus,
        String predictionExplanation,
        BigDecimal expectedProgressPercent,
        BigDecimal requiredWeeklyReductionRate,
        String category,
        String categoryLabel,
        boolean isEmissionIncrease,
        BigDecimal emissionDifferenceKg,
        BigDecimal totalExpectedReductionKg,
        BigDecimal completionPercentage,
        Boolean hasActivityData,
        Boolean celebrationShown
) {
    public GoalResponse(
            Long id,
            String title,
            String description,
            BigDecimal targetValue,
            BigDecimal currentValue,
            BigDecimal progressPercent,
            String unit,
            LocalDate startDate,
            LocalDate endDate,
            String status,
            BigDecimal targetReductionPercentage,
            BigDecimal baselineEmissions,
            BigDecimal targetEmissions,
            BigDecimal currentEmissions,
            BigDecimal currentReductionPercentage,
            Integer durationDays,
            Integer daysRemaining,
            String predictionStatus,
            String predictionExplanation,
            BigDecimal expectedProgressPercent,
            BigDecimal requiredWeeklyReductionRate) {
        this(
                id, title, description, targetValue, currentValue, progressPercent, unit,
                startDate, endDate, status, targetReductionPercentage, baselineEmissions,
                targetEmissions, currentEmissions, currentReductionPercentage, durationDays,
                daysRemaining, predictionStatus, predictionExplanation, expectedProgressPercent,
                requiredWeeklyReductionRate, null, "All Categories",
                currentEmissions != null && baselineEmissions != null && currentEmissions.compareTo(baselineEmissions) > 0,
                baselineEmissions != null && currentEmissions != null ? baselineEmissions.subtract(currentEmissions) : BigDecimal.ZERO,
                baselineEmissions != null && targetEmissions != null ? baselineEmissions.subtract(targetEmissions).max(BigDecimal.ZERO) : BigDecimal.ZERO,
                progressPercent != null ? progressPercent : BigDecimal.ZERO,
                currentEmissions != null && currentEmissions.compareTo(BigDecimal.ZERO) > 0,
                false
        );
    }

    public static GoalResponse from(Goal goal) {
        LocalDate now = LocalDate.now();
        int daysRemaining = 0;
        if (goal.getEndDate() != null) {
            long diff = ChronoUnit.DAYS.between(now, goal.getEndDate());
            daysRemaining = (int) Math.max(0, diff);
        }

        int duration = goal.getDurationDays() != null && goal.getDurationDays() > 0
                ? goal.getDurationDays()
                : (goal.getStartDate() != null && goal.getEndDate() != null
                    ? (int) Math.max(1, ChronoUnit.DAYS.between(goal.getStartDate(), goal.getEndDate()) + 1)
                    : 30);

        int elapsed = 0;
        if (goal.getStartDate() != null) {
            long el = ChronoUnit.DAYS.between(goal.getStartDate(), now);
            elapsed = (int) Math.min(duration, Math.max(0, el));
        }

        BigDecimal expectedProgress = duration > 0
                ? BigDecimal.valueOf(((double) elapsed / duration) * 100.0).setScale(1, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        BigDecimal baseline = goal.getBaselineEmissions() != null && goal.getBaselineEmissions().compareTo(BigDecimal.ZERO) > 0
                ? goal.getBaselineEmissions()
                : (goal.getTargetValue() != null ? goal.getTargetValue().multiply(BigDecimal.valueOf(1.25)) : BigDecimal.valueOf(100));

        BigDecimal targetReduction = goal.getTargetReductionPercentage() != null
                ? goal.getTargetReductionPercentage()
                : BigDecimal.valueOf(20.0);

        // Target footprint formula: Baseline * (1 - Target Reduction / 100)
        BigDecimal targetEmissions = goal.getTargetEmissions() != null
                ? goal.getTargetEmissions()
                : baseline.multiply(BigDecimal.ONE.subtract(targetReduction.divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP)))
                          .setScale(2, RoundingMode.HALF_UP);

        boolean hasData = goal.getHasActivityData() != null && goal.getHasActivityData();

        BigDecimal currentEmissions = hasData && goal.getCurrentEmissions() != null
                ? goal.getCurrentEmissions()
                : null;

        BigDecimal currentReduction = hasData && goal.getCurrentReductionPercentage() != null
                ? goal.getCurrentReductionPercentage()
                : BigDecimal.ZERO;

        BigDecimal totalExpectedReduction = baseline.subtract(targetEmissions).max(BigDecimal.ZERO);
        BigDecimal emissionDifference = currentEmissions != null ? baseline.subtract(currentEmissions) : BigDecimal.ZERO;
        boolean isEmissionIncrease = hasData && currentEmissions != null && (currentEmissions.compareTo(baseline) > 0 || currentReduction.compareTo(BigDecimal.ZERO) < 0);

        // Completion percentage towards target reduction: (Baseline - Current) / (Baseline - Target) * 100
        BigDecimal completionPct = BigDecimal.ZERO;
        if (goal.getStatus() == com.carbon.carbondet.enums.GoalStatus.COMPLETED) {
            completionPct = BigDecimal.valueOf(100.0);
        } else if (!hasData || currentEmissions == null) {
            completionPct = BigDecimal.ZERO;
        } else if (totalExpectedReduction.compareTo(BigDecimal.ZERO) > 0) {
            completionPct = emissionDifference.multiply(BigDecimal.valueOf(100))
                    .divide(totalExpectedReduction, 1, RoundingMode.HALF_UP);
            completionPct = completionPct.max(BigDecimal.ZERO).min(BigDecimal.valueOf(100.0));
        }

        BigDecimal remainingReductionNeeded = hasData
                ? targetReduction.subtract(currentReduction).max(BigDecimal.ZERO)
                : targetReduction;
        int remainingWeeks = Math.max(1, (int) Math.ceil((double) daysRemaining / 7.0));
        BigDecimal requiredWeeklyRate = remainingReductionNeeded.divide(BigDecimal.valueOf(remainingWeeks), 1, RoundingMode.HALF_UP);

        String predStatus = goal.getPredictionStatus() != null ? goal.getPredictionStatus() : "ON_TRACK";
        if (goal.getStatus() == com.carbon.carbondet.enums.GoalStatus.COMPLETED) {
            predStatus = "ACHIEVED";
        } else if (goal.getStatus() == com.carbon.carbondet.enums.GoalStatus.FAILED) {
            predStatus = "FAILED";
        } else if (goal.getStatus() == com.carbon.carbondet.enums.GoalStatus.PAUSED) {
            predStatus = "PAUSED";
        } else if (now.isAfter(goal.getEndDate())) {
            if (hasData && currentReduction.compareTo(targetReduction) >= 0) {
                predStatus = "ACHIEVED";
            } else {
                predStatus = "FAILED";
            }
        }

        String explanation;
        switch (predStatus) {
            case "ACHIEVED":
                explanation = "Great progress! Your goal has been successfully achieved.";
                break;
            case "ON_TRACK":
                explanation = "Great progress! Your emissions are decreasing consistently in line with your target.";
                break;
            case "AT_RISK":
                explanation = "Your current emission rate is slightly above the required target. Reducing high-impact activities this week will help you get back on track.";
                break;
            case "OFF_TRACK":
                explanation = "Your current trend suggests that you may miss your target deadline. Corrective emission reductions are recommended.";
                break;
            case "FAILED":
            case "EXPIRED":
                explanation = "Goal deadline has passed without reaching the target reduction.";
                break;
            case "INSUFFICIENT_DATA":
                explanation = hasData
                        ? "Awaiting more activity logs over time to establish a trend."
                        : "Awaiting activity data for this goal period. Log activities to start tracking.";
                break;
            case "PAUSED":
                explanation = "Goal is currently paused. Resume anytime to continue tracking.";
                break;
            default:
                explanation = "Keep logging daily activities to refine your goal achievement trajectory.";
        }

        String category = goal.getCategory();
        String categoryLabel = resolveCategoryLabel(category);
        boolean celebrationShown = goal.getCelebrationShown() != null && goal.getCelebrationShown();

        return new GoalResponse(
                goal.getId(),
                goal.getTitle(),
                goal.getDescription(),
                targetEmissions,
                currentEmissions != null ? currentEmissions : BigDecimal.ZERO,
                completionPct,
                goal.getUnit() != null ? goal.getUnit() : "kg CO2e",
                goal.getStartDate(),
                goal.getEndDate(),
                goal.getStatus() != null ? goal.getStatus().name() : "ACTIVE",
                targetReduction,
                baseline.setScale(2, RoundingMode.HALF_UP),
                targetEmissions.setScale(2, RoundingMode.HALF_UP),
                currentEmissions != null ? currentEmissions.setScale(2, RoundingMode.HALF_UP) : null,
                currentReduction.setScale(1, RoundingMode.HALF_UP),
                duration,
                daysRemaining,
                predStatus,
                explanation,
                expectedProgress,
                requiredWeeklyRate,
                category,
                categoryLabel,
                isEmissionIncrease,
                emissionDifference.setScale(2, RoundingMode.HALF_UP),
                totalExpectedReduction.setScale(2, RoundingMode.HALF_UP),
                completionPct,
                hasData,
                celebrationShown
        );
    }

    private static String resolveCategoryLabel(String category) {
        if (category == null || category.isBlank() || "ALL".equalsIgnoreCase(category)) {
            return "All Categories";
        }
        return switch (category.toUpperCase()) {
            case "TRANSPORTATION" -> "Transportation";
            case "ENERGY" -> "Home Energy";
            case "FOOD" -> "Food & Diet";
            case "WASTE" -> "Waste & Recycling";
            case "SHOPPING" -> "Goods & Services";
            default -> category;
        };
    }
}
