package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.CategoryEmissionResponse;
import com.carbon.carbondet.dto.OrganizationActionCenterResponse;
import com.carbon.carbondet.dto.OrganizationActionCenterResponse.ActionAlert;
import com.carbon.carbondet.dto.OrganizationActionCenterResponse.CategoryHighlight;
import com.carbon.carbondet.dto.OrganizationActionCenterResponse.ParticipationSummary;
import com.carbon.carbondet.dto.OrganizationActionCenterResponse.PeriodComparison;
import com.carbon.carbondet.dto.OrganizationActionCenterResponse.RecommendedAction;
import com.carbon.carbondet.dto.OrganizationActionCenterResponse.TargetTracker;
import com.carbon.carbondet.dto.OrganizationAnalyticsResponse;
import com.carbon.carbondet.dto.OrganizationEmployeeEmissionRow;
import com.carbon.carbondet.dto.OrganizationTargetUpdateRequest;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.enums.OrganizationAuditAction;
import com.carbon.carbondet.enums.OrganizationStatus;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.OrganizationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class OrganizationActionCenterService {

    private static final BigDecimal MIN_BASELINE_FOR_TREND_ALERT_KG = BigDecimal.TEN;
    private static final double SPIKE_WARNING_PERCENT = 20.0;
    private static final double SPIKE_CRITICAL_PERCENT = 50.0;
    private static final double REDUCTION_POSITIVE_PERCENT = -10.0;
    private static final double HIGH_EMITTER_MULTIPLIER = 2.0;
    private static final BigDecimal HIGH_EMITTER_MIN_KG = BigDecimal.TEN;
    private static final double TARGET_AT_RISK_THRESHOLD = 80.0;
    private static final double LOW_PARTICIPATION_THRESHOLD = 50.0;
    private static final double ACTION_PARTICIPATION_THRESHOLD = 70.0;
    private static final int MAX_RECOMMENDED_ACTIONS = 3;

    private final OrganizationAuthService organizationAuthService;
    private final OrganizationAnalyticsService analyticsService;
    private final OrganizationRepository organizationRepository;
    private final ActivityLogRepository activityRepository;
    private OrganizationAuditService auditService;

    @Autowired(required = false)
    public void setAuditService(OrganizationAuditService auditService) {
        this.auditService = auditService;
    }

    public OrganizationActionCenterService(
            OrganizationAuthService organizationAuthService,
            OrganizationAnalyticsService analyticsService,
            OrganizationRepository organizationRepository,
            ActivityLogRepository activityRepository) {
        this.organizationAuthService = organizationAuthService;
        this.analyticsService = analyticsService;
        this.organizationRepository = organizationRepository;
        this.activityRepository = activityRepository;
    }

    @Transactional(readOnly = true)
    public OrganizationActionCenterResponse getActionCenter(
            String orgEmail,
            String period,
            LocalDate requestedFrom,
            LocalDate requestedTo) {
        Organization org = organizationAuthService.getCurrentOrganization(orgEmail);
        return buildActionCenter(org, period, requestedFrom, requestedTo);
    }

    @Transactional
    public OrganizationActionCenterResponse updateMonthlyTarget(
            String orgEmail,
            OrganizationTargetUpdateRequest request) {
        Organization org = organizationAuthService.getCurrentOrganization(orgEmail);
        if (org.getStatus() != OrganizationStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This organization account is inactive");
        }

        BigDecimal nextTarget = request.monthlyEmissionTargetKg() != null
                ? request.monthlyEmissionTargetKg().setScale(2, RoundingMode.HALF_UP)
                : null;

        org.setMonthlyEmissionTargetKg(nextTarget);
        Organization saved = organizationRepository.saveAndFlush(org);

        if (auditService != null) {
            String details = nextTarget != null
                    ? "Monthly emission target set to " + nextTarget.toPlainString() + " kg CO2e"
                    : "Monthly emission target cleared";
            auditService.recordSystemAction(
                    saved,
                    OrganizationAuditAction.PROFILE_UPDATED,
                    orgEmail,
                    details
            );
        }

        return buildActionCenter(saved, "MONTHLY", null, null);
    }

    private OrganizationActionCenterResponse buildActionCenter(
            Organization org,
            String period,
            LocalDate requestedFrom,
            LocalDate requestedTo) {

        OrganizationAnalyticsResponse analytics = analyticsService.getAnalyticsForOrganization(
                org, period, requestedFrom, requestedTo, null);

        LocalDate from = analytics.from();
        LocalDate to = analytics.to();
        long windowDays = ChronoUnit.DAYS.between(from, to) + 1;
        LocalDate prevTo = from.minusDays(1);
        LocalDate prevFrom = prevTo.minusDays(windowDays - 1);

        // 1. Employee Participation Overview
        long totalEmployees = analytics.totalEmployees();
        long activeEmployees = analytics.activeEmployees();
        long loggedCount = totalEmployees > 0
                ? Math.min(totalEmployees, activityRepository.countDistinctEmployeesWithActivitiesBetween(org.getId(), from, to))
                : 0L;
        long notLoggedCount = Math.max(0L, totalEmployees - loggedCount);
        double participationPercent = totalEmployees > 0
                ? round1((loggedCount * 100.0) / totalEmployees)
                : 0.0;

        ParticipationSummary participation = new ParticipationSummary(
                totalEmployees,
                activeEmployees,
                loggedCount,
                notLoggedCount,
                participationPercent
        );

        // 2. Sustainability Target Tracker
        BigDecimal currentEmissions = scale2(analytics.totalEmissionsKg());
        BigDecimal targetKg = org.getMonthlyEmissionTargetKg() != null
                && org.getMonthlyEmissionTargetKg().compareTo(BigDecimal.ZERO) > 0
                ? scale2(org.getMonthlyEmissionTargetKg())
                : null;

        TargetTracker targetTracker = buildTargetTracker(targetKg, currentEmissions);

        // 3. Period Comparison (previous equal-length window)
        BigDecimal prevRaw = activityRepository.sumTotalCo2eByOrganizationAndLogDateBetween(
                org.getId(), prevFrom, prevTo);
        BigDecimal previousEmissions = scale2(prevRaw);
        boolean hasPreviousData = previousEmissions.compareTo(BigDecimal.ZERO) > 0;
        double changePercent = hasPreviousData
                ? currentEmissions.subtract(previousEmissions)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(previousEmissions, 1, RoundingMode.HALF_UP)
                        .doubleValue()
                : 0.0;

        PeriodComparison comparison = new PeriodComparison(
                currentEmissions,
                previousEmissions,
                changePercent,
                hasPreviousData
        );

        // 4. Top Emission Category
        CategoryHighlight topCategory = analytics.categoryBreakdown().stream()
                .filter(c -> c.totalCo2Kg() != null && c.totalCo2Kg().compareTo(BigDecimal.ZERO) > 0)
                .max(Comparator.comparing(CategoryEmissionResponse::totalCo2Kg))
                .map(c -> {
                    BigDecimal catKg = scale2(c.totalCo2Kg());
                    double share = currentEmissions.compareTo(BigDecimal.ZERO) > 0
                            ? catKg.multiply(BigDecimal.valueOf(100))
                                    .divide(currentEmissions, 1, RoundingMode.HALF_UP)
                                    .doubleValue()
                            : 0.0;
                    return new CategoryHighlight(c.category(), catKg, share);
                })
                .orElse(null);

        // 5. Environmental Alerts (strictly derived from real data)
        List<ActionAlert> alerts = buildAlerts(
                analytics, participation, targetTracker, comparison);

        // 6. Recommended Actions (max 3 practical data-driven recommendations)
        List<RecommendedAction> actions = buildRecommendedActions(
                participation, targetTracker, topCategory, comparison);

        return new OrganizationActionCenterResponse(
                org.getId(),
                org.getOrganizationName(),
                analytics.period(),
                from,
                to,
                participation,
                targetTracker,
                comparison,
                topCategory,
                alerts,
                actions
        );
    }

    private TargetTracker buildTargetTracker(BigDecimal targetKg, BigDecimal currentEmissions) {
        if (targetKg == null) {
            return new TargetTracker(
                    false,
                    null,
                    currentEmissions,
                    null,
                    null,
                    0.0,
                    0.0,
                    "NOT_CONFIGURED"
            );
        }

        BigDecimal diff = targetKg.subtract(currentEmissions);
        BigDecimal remainingBudget = diff.compareTo(BigDecimal.ZERO) > 0 ? scale2(diff) : scale2(BigDecimal.ZERO);
        BigDecimal exceededBy = diff.compareTo(BigDecimal.ZERO) < 0 ? scale2(diff.abs()) : scale2(BigDecimal.ZERO);

        double usedPercent = currentEmissions.multiply(BigDecimal.valueOf(100))
                .divide(targetKg, 1, RoundingMode.HALF_UP)
                .doubleValue();

        // Achievement score: 100% while within budget; declines proportionally when exceeded (clamped 0-100)
        double achievementPercent = currentEmissions.compareTo(targetKg) <= 0
                ? 100.0
                : Math.max(0.0, round1(100.0 - (exceededBy.doubleValue() * 100.0 / targetKg.doubleValue())));

        String status;
        if (currentEmissions.compareTo(targetKg) > 0) {
            status = "TARGET_EXCEEDED";
        } else if (usedPercent >= TARGET_AT_RISK_THRESHOLD) {
            status = "AT_RISK";
        } else {
            status = "ON_TRACK";
        }

        return new TargetTracker(
                true,
                targetKg,
                currentEmissions,
                remainingBudget,
                exceededBy,
                usedPercent,
                achievementPercent,
                status
        );
    }

    private List<ActionAlert> buildAlerts(
            OrganizationAnalyticsResponse analytics,
            ParticipationSummary participation,
            TargetTracker target,
            PeriodComparison comparison) {
        List<ActionAlert> alerts = new ArrayList<>();

        // Target exceeded (CRITICAL)
        if (target.configured() && "TARGET_EXCEEDED".equals(target.status())) {
            alerts.add(new ActionAlert(
                    "TARGET_EXCEEDED",
                    "CRITICAL",
                    Map.of(
                            "exceededKg", target.exceededByKg().doubleValue(),
                            "usedPercent", target.usedPercent()
                    ),
                    "/org/analytics"
            ));
        } else if (target.configured() && "AT_RISK".equals(target.status())) {
            // Target at risk (WARNING)
            alerts.add(new ActionAlert(
                    "TARGET_AT_RISK",
                    "WARNING",
                    Map.of(
                            "usedPercent", target.usedPercent(),
                            "remainingKg", target.remainingBudgetKg().doubleValue()
                    ),
                    "/org/analytics"
            ));
        }

        // Sudden emission increase (WARNING / CRITICAL)
        if (comparison.hasPreviousData()
                && comparison.previousEmissionsKg().compareTo(MIN_BASELINE_FOR_TREND_ALERT_KG) >= 0
                && comparison.changePercent() >= SPIKE_WARNING_PERCENT) {
            String severity = comparison.changePercent() >= SPIKE_CRITICAL_PERCENT ? "CRITICAL" : "WARNING";
            alerts.add(new ActionAlert(
                    "EMISSION_SPIKE",
                    severity,
                    Map.of(
                            "changePercent", comparison.changePercent(),
                            "previousKg", comparison.previousEmissionsKg().doubleValue(),
                            "currentKg", comparison.currentEmissionsKg().doubleValue()
                    ),
                    "/org/analytics"
            ));
        }

        // High-emitting employee alert (WARNING)
        BigDecimal avgPerEmployee = scale2(analytics.averageEmissionsPerEmployeeKg());
        if (analytics.totalEmployees() >= 2
                && avgPerEmployee.compareTo(BigDecimal.ZERO) > 0
                && !analytics.employeeEmissions().isEmpty()) {
            OrganizationEmployeeEmissionRow top = analytics.employeeEmissions().get(0);
            BigDecimal threshold = avgPerEmployee.multiply(BigDecimal.valueOf(HIGH_EMITTER_MULTIPLIER));
            if (top.totalEmissionsKg().compareTo(HIGH_EMITTER_MIN_KG) >= 0
                    && top.totalEmissionsKg().compareTo(threshold) >= 0) {
                double ratio = top.totalEmissionsKg()
                        .divide(avgPerEmployee, 1, RoundingMode.HALF_UP)
                        .doubleValue();
                Map<String, Object> params = new LinkedHashMap<>();
                params.put("name", top.name());
                params.put("emissionsKg", scale2(top.totalEmissionsKg()).doubleValue());
                params.put("ratio", ratio);
                alerts.add(new ActionAlert(
                        "HIGH_EMITTER_EMPLOYEE",
                        "WARNING",
                        params,
                        "/org/analytics"
                ));
            }
        }

        // Participation alerts
        if (participation.totalEmployees() > 0 && participation.loggedCount() == 0) {
            alerts.add(new ActionAlert(
                    "NO_PARTICIPATION",
                    "WARNING",
                    Map.of("totalEmployees", participation.totalEmployees()),
                    "/org/employees"
            ));
        } else if (participation.totalEmployees() > 0 && participation.participationPercent() < LOW_PARTICIPATION_THRESHOLD) {
            alerts.add(new ActionAlert(
                    "LOW_PARTICIPATION",
                    "WARNING",
                    Map.of(
                            "participationPercent", participation.participationPercent(),
                            "notLoggedCount", participation.notLoggedCount()
                    ),
                    "/org/employees"
            ));
        }

        // Significant emission reduction (POSITIVE)
        if (comparison.hasPreviousData()
                && comparison.previousEmissionsKg().compareTo(MIN_BASELINE_FOR_TREND_ALERT_KG) >= 0
                && comparison.changePercent() <= REDUCTION_POSITIVE_PERCENT) {
            alerts.add(new ActionAlert(
                    "EMISSION_REDUCTION",
                    "POSITIVE",
                    Map.of("reductionPercent", Math.abs(comparison.changePercent())),
                    "/org/analytics"
            ));
        }

        // Target on track (POSITIVE)
        if (target.configured()
                && "ON_TRACK".equals(target.status())
                && target.currentEmissionsKg().compareTo(BigDecimal.ZERO) > 0) {
            alerts.add(new ActionAlert(
                    "TARGET_ON_TRACK",
                    "POSITIVE",
                    Map.of(
                            "remainingKg", target.remainingBudgetKg().doubleValue(),
                            "usedPercent", target.usedPercent()
                    ),
                    "/org/analytics"
            ));
        }

        Map<String, Integer> severityRank = Map.of(
                "CRITICAL", 0,
                "WARNING", 1,
                "INFO", 2,
                "POSITIVE", 3
        );
        alerts.sort(Comparator.comparingInt(a -> severityRank.getOrDefault(a.severity(), 9)));
        return alerts;
    }

    private List<RecommendedAction> buildRecommendedActions(
            ParticipationSummary participation,
            TargetTracker target,
            CategoryHighlight topCategory,
            PeriodComparison comparison) {
        List<RecommendedAction> actions = new ArrayList<>();

        // Newly registered org with no employees
        if (participation.totalEmployees() == 0) {
            actions.add(new RecommendedAction(
                    "ADD_EMPLOYEES",
                    "PARTICIPATION",
                    "HIGH",
                    Map.of(),
                    "/org/employees"
            ));
            if (!target.configured()) {
                actions.add(new RecommendedAction(
                        "SET_MONTHLY_TARGET",
                        "TARGET",
                        "MEDIUM",
                        Map.of(),
                        null
                ));
            }
            return actions;
        }

        // Target exceeded / at risk gets highest focus
        if (target.configured() && ("TARGET_EXCEEDED".equals(target.status()) || "AT_RISK".equals(target.status()))) {
            Map<String, Object> params = new LinkedHashMap<>();
            params.put("usedPercent", target.usedPercent());
            if (topCategory != null) {
                params.put("category", topCategory.category());
            }
            actions.add(new RecommendedAction(
                    "AUDIT_TARGET_HOTSPOTS",
                    topCategory != null ? topCategory.category() : "TARGET",
                    "HIGH",
                    params,
                    "/org/analytics"
            ));
        }

        // Category-specific action based on actual highest emission category
        if (topCategory != null) {
            String code = switch (topCategory.category().toUpperCase()) {
                case "TRANSPORTATION" -> "REDUCE_TRANSPORT";
                case "ENERGY" -> "REDUCE_ENERGY";
                case "FOOD" -> "REDUCE_FOOD";
                case "SHOPPING" -> "REDUCE_SHOPPING";
                case "WASTE" -> "REDUCE_WASTE";
                default -> "REDUCE_TOP_CATEGORY";
            };
            actions.add(new RecommendedAction(
                    code,
                    topCategory.category(),
                    "HIGH",
                    Map.of(
                            "category", topCategory.category(),
                            "sharePercent", topCategory.sharePercent(),
                            "emissionsKg", topCategory.emissionsKg().doubleValue()
                    ),
                    "/org/analytics"
            ));
        }

        // Improve participation if under 70%
        if (participation.participationPercent() < ACTION_PARTICIPATION_THRESHOLD && participation.notLoggedCount() > 0) {
            actions.add(new RecommendedAction(
                    "IMPROVE_PARTICIPATION",
                    "PARTICIPATION",
                    participation.participationPercent() < LOW_PARTICIPATION_THRESHOLD ? "HIGH" : "MEDIUM",
                    Map.of(
                            "notLoggedCount", participation.notLoggedCount(),
                            "participationPercent", participation.participationPercent()
                    ),
                    "/org/employees"
            ));
        }

        // Prompt setting a monthly target if missing
        if (!target.configured()) {
            actions.add(new RecommendedAction(
                    "SET_MONTHLY_TARGET",
                    "TARGET",
                    "MEDIUM",
                    Map.of(),
                    null
            ));
        }

        // Encourage sustaining progress when emissions dropped & no other pressing actions
        if (actions.size() < MAX_RECOMMENDED_ACTIONS
                && comparison.hasPreviousData()
                && comparison.changePercent() <= REDUCTION_POSITIVE_PERCENT) {
            actions.add(new RecommendedAction(
                    "SUSTAIN_MOMENTUM",
                    "MOMENTUM",
                    "LOW",
                    Map.of("reductionPercent", Math.abs(comparison.changePercent())),
                    "/org/analytics"
            ));
        }

        // Review analytics if very little activity yet and under 2 recommendations
        if (actions.size() < 2 && topCategory == null && participation.loggedCount() == 0) {
            actions.add(new RecommendedAction(
                    "EXPLORE_ANALYTICS",
                    "ANALYTICS",
                    "LOW",
                    Map.of(),
                    "/org/analytics"
            ));
        }

        return actions.size() > MAX_RECOMMENDED_ACTIONS
                ? actions.subList(0, MAX_RECOMMENDED_ACTIONS)
                : actions;
    }

    private BigDecimal scale2(BigDecimal value) {
        return (value != null ? value : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }

    private double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
