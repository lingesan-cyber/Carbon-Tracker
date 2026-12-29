package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.PlatformHealthResponse;
import com.carbon.carbondet.dto.PlatformHealthResponse.HealthCheckItem;
import com.carbon.carbondet.dto.PlatformHealthResponse.PriorityAlert;
import com.carbon.carbondet.dto.PlatformHealthResponse.ServiceStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class AdminPlatformHealthService {

    private static final Logger log = LoggerFactory.getLogger(AdminPlatformHealthService.class);

    private static final String STATUS_HEALTHY = "HEALTHY";
    private static final String STATUS_WARNING = "WARNING";
    private static final String STATUS_CRITICAL = "CRITICAL";

    private static final BigDecimal ANOMALY_WARN_MULTIPLIER = new BigDecimal("2.5");
    private static final BigDecimal ANOMALY_CRITICAL_MULTIPLIER = new BigDecimal("4.0");
    private static final BigDecimal ANOMALY_MIN_FLOOR_KG = new BigDecimal("50");

    private final JdbcTemplate jdbcTemplate;
    private final RedisConnectionFactory redisConnectionFactory;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${spring.mail.password:}")
    private String mailPassword;

    @Value("${gemini.api.key:}")
    private String geminiApiKey;

    @Autowired
    public AdminPlatformHealthService(
            JdbcTemplate jdbcTemplate,
            @Autowired(required = false) RedisConnectionFactory redisConnectionFactory) {
        this.jdbcTemplate = jdbcTemplate;
        this.redisConnectionFactory = redisConnectionFactory;
    }

    @Transactional(readOnly = true)
    public PlatformHealthResponse getPlatformHealth() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        LocalDate today = LocalDate.now();

        List<HealthCheckItem> checks = new ArrayList<>();
        List<PriorityAlert> alerts = new ArrayList<>();

        // 1. Emission Factor Coverage
        HealthCheckItem factorCoverage = evaluateEmissionFactorCoverage(alerts);
        checks.add(factorCoverage);

        // 2. Data Integrity (invalid values + duplicate activity records)
        HealthCheckItem dataIntegrity = evaluateDataIntegrity(alerts);
        checks.add(dataIntegrity);

        // 3. Emission Anomalies (recent 7 days vs prior 30-day daily average)
        HealthCheckItem anomalies = evaluateEmissionAnomalies(today, alerts);
        checks.add(anomalies);

        // 4. Notification & Delivery Health (verified FAILED columns only)
        HealthCheckItem notificationHealth = evaluateNotificationHealth(today, alerts);
        checks.add(notificationHealth);

        // 5. Support & Organization Verification Queues (real operational queues)
        HealthCheckItem operations = evaluateOperationalQueues(alerts);
        checks.add(operations);

        // 6. Live System Services
        List<ServiceStatus> services = checkServices(alerts);
        HealthCheckItem systemHealth = summarizeServices(services);
        checks.add(systemHealth);

        // Sort priority alerts by severity: CRITICAL -> WARNING -> INFO, then affected count desc
        alerts.sort(Comparator.comparingInt((PriorityAlert a) -> severityOrder(a.severity()))
                .thenComparing(Comparator.comparingLong(PriorityAlert::affectedCount).reversed()));

        String overallStatus = computeOverallStatus(checks, services);
        return new PlatformHealthResponse(overallStatus, now, checks, alerts, services);
    }

    private HealthCheckItem evaluateEmissionFactorCoverage(List<PriorityAlert> alerts) {
        long missingFactorCount = queryLong("""
            SELECT COUNT(*) FROM activity_logs a
            LEFT JOIN emission_factors ef ON ef.id = a.emission_factor_id
            WHERE a.emission_factor_id IS NULL OR ef.id IS NULL
        """);
        long inactiveFactorActivities = queryLong("""
            SELECT COUNT(*) FROM activity_logs a
            JOIN emission_factors ef ON ef.id = a.emission_factor_id
            WHERE ef.is_active = FALSE
        """);
        long activeFactors = queryLong("SELECT COUNT(*) FROM emission_factors WHERE is_active = TRUE");
        long inactiveFactors = queryLong("SELECT COUNT(*) FROM emission_factors WHERE is_active = FALSE");

        long affected = missingFactorCount + inactiveFactorActivities;
        String status;
        String summary;

        if (missingFactorCount > 0) {
            status = STATUS_CRITICAL;
            summary = missingFactorCount + " activity record(s) have a missing emission factor"
                    + (inactiveFactorActivities > 0 ? " and " + inactiveFactorActivities + " reference inactive factors." : ".");
            alerts.add(new PriorityAlert(
                    "missing-emission-factors",
                    STATUS_CRITICAL,
                    "Missing Emission Factors Detected",
                    missingFactorCount + " recorded activities lack a linked emission factor. Review factor definitions immediately.",
                    missingFactorCount,
                    "Manage Factors",
                    "/admin/emission-factors"
            ));
        } else if (inactiveFactorActivities > 0) {
            status = STATUS_WARNING;
            summary = inactiveFactorActivities + " activity record(s) reference deactivated emission factors. All records remain linked.";
            alerts.add(new PriorityAlert(
                    "inactive-emission-factors",
                    STATUS_WARNING,
                    "Inactive Emission Factors Referenced",
                    inactiveFactorActivities + " historical activity records point to currently inactive emission factors.",
                    inactiveFactorActivities,
                    "Review Factors",
                    "/admin/emission-factors"
            ));
        } else {
            status = STATUS_HEALTHY;
            summary = activeFactors + " active emission factor(s) configured; all activity logs are properly linked.";
        }

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("activeFactors", activeFactors);
        metrics.put("inactiveFactors", inactiveFactors);
        metrics.put("missingFactorActivities", missingFactorCount);
        metrics.put("inactiveFactorActivities", inactiveFactorActivities);

        return new HealthCheckItem(
                "emission-factor-coverage",
                "Emission Factor Coverage",
                status,
                affected,
                summary,
                "Manage Factors",
                "/admin/emission-factors",
                metrics
        );
    }

    private HealthCheckItem evaluateDataIntegrity(List<PriorityAlert> alerts) {
        long invalidRecords = queryLong("""
            SELECT COUNT(*) FROM activity_logs
            WHERE quantity IS NULL
               OR quantity <= 0
               OR co2e_kg IS NULL
               OR co2e_kg < 0
               OR log_date IS NULL
        """);

        long duplicateGroups = queryLong("""
            SELECT COUNT(*) FROM (
                SELECT 1
                FROM activity_logs
                GROUP BY user_id, UPPER(COALESCE(category, '')), UPPER(COALESCE(activity_type, '')),
                         quantity, UPPER(COALESCE(unit, '')), log_date
                HAVING COUNT(*) > 1
            ) dup
        """);

        long affected = invalidRecords + duplicateGroups;
        String status;
        String summary;

        if (invalidRecords > 0) {
            status = STATUS_CRITICAL;
            summary = invalidRecords + " invalid activity record(s) found (missing date or non-positive quantity/CO₂e)"
                    + (duplicateGroups > 0 ? " and " + duplicateGroups + " duplicate group(s)." : ".");
            alerts.add(new PriorityAlert(
                    "invalid-activity-data",
                    STATUS_CRITICAL,
                    "Invalid Activity Records Found",
                    invalidRecords + " activity records have invalid quantity, CO₂e, or date values.",
                    invalidRecords,
                    "Inspect Activities",
                    "/admin/activities"
            ));
        } else if (duplicateGroups > 0) {
            status = STATUS_WARNING;
            summary = duplicateGroups + " potential duplicate activity group(s) share identical user, type, quantity, and date.";
            alerts.add(new PriorityAlert(
                    "duplicate-activity-groups",
                    STATUS_WARNING,
                    "Potential Duplicate Activities",
                    duplicateGroups + " activity groups contain identical repeated entries on the same day.",
                    duplicateGroups,
                    "Review Activities",
                    "/admin/activities"
            ));
        } else {
            status = STATUS_HEALTHY;
            summary = "No invalid values or duplicate activity groups detected across activity logs.";
        }

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("invalidRecords", invalidRecords);
        metrics.put("duplicateGroups", duplicateGroups);

        return new HealthCheckItem(
                "data-integrity",
                "Data Integrity",
                status,
                affected,
                summary,
                "Review Activities",
                "/admin/activities",
                metrics
        );
    }

    private HealthCheckItem evaluateEmissionAnomalies(LocalDate today, List<PriorityAlert> alerts) {
        LocalDate baselineStart = today.minusDays(37);
        LocalDate baselineEnd = today.minusDays(8);
        LocalDate recentStart = today.minusDays(6);

        BigDecimal baselineAvg = BigDecimal.ZERO;
        long baselineDays = 0;
        try {
            Map<String, Object> baselineRow = jdbcTemplate.queryForMap("""
                SELECT COALESCE(AVG(daily_total), 0) AS avg_daily, COUNT(*) AS day_count
                FROM (
                    SELECT log_date, SUM(co2e_kg) AS daily_total
                    FROM activity_logs
                    WHERE log_date BETWEEN ? AND ? AND co2e_kg IS NOT NULL
                    GROUP BY log_date
                ) d
            """, baselineStart, baselineEnd);
            baselineAvg = toBigDecimal(baselineRow.get("avg_daily")).setScale(2, RoundingMode.HALF_UP);
            baselineDays = toLong(baselineRow.get("day_count"));
        } catch (Exception ex) {
            log.warn("Unable to compute emission baseline: {}", ex.getMessage());
        }

        long anomalyDays = 0;
        BigDecimal peakDaily = BigDecimal.ZERO;
        String peakDate = null;
        boolean hasCriticalSpike = false;

        if (baselineDays >= 3 && baselineAvg.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal warnThreshold = baselineAvg.multiply(ANOMALY_WARN_MULTIPLIER).max(ANOMALY_MIN_FLOOR_KG);
            BigDecimal criticalThreshold = baselineAvg.multiply(ANOMALY_CRITICAL_MULTIPLIER).max(ANOMALY_MIN_FLOOR_KG);

            List<Map<String, Object>> recentDays = jdbcTemplate.queryForList("""
                SELECT log_date, SUM(co2e_kg) AS daily_total
                FROM activity_logs
                WHERE log_date BETWEEN ? AND ? AND co2e_kg IS NOT NULL
                GROUP BY log_date
                ORDER BY log_date DESC
            """, recentStart, today);

            for (Map<String, Object> row : recentDays) {
                BigDecimal total = toBigDecimal(row.get("daily_total"));
                if (total.compareTo(peakDaily) > 0) {
                    peakDaily = total.setScale(2, RoundingMode.HALF_UP);
                    peakDate = String.valueOf(row.get("log_date"));
                }
                if (total.compareTo(warnThreshold) >= 0) {
                    anomalyDays++;
                    if (total.compareTo(criticalThreshold) >= 0) {
                        hasCriticalSpike = true;
                    }
                }
            }
        }

        String status;
        String summary;
        if (baselineDays < 3 || baselineAvg.compareTo(BigDecimal.ZERO) <= 0) {
            status = STATUS_HEALTHY;
            summary = "Insufficient historical baseline (" + baselineDays + " day(s) in prior 30-day window) to flag spikes.";
        } else if (anomalyDays > 0) {
            status = hasCriticalSpike ? STATUS_CRITICAL : STATUS_WARNING;
            summary = anomalyDays + " recent day(s) exceeded 2.5× the historical daily average (" + baselineAvg + " kg CO₂e). Peak: " + peakDaily + " kg CO₂e"
                    + (peakDate != null ? " on " + peakDate : "") + ".";
            alerts.add(new PriorityAlert(
                    "emission-spike-anomaly",
                    status,
                    "Unusual Emission Spike Detected",
                    summary,
                    anomalyDays,
                    "Inspect Activity",
                    "/admin/activities"
            ));
        } else {
            status = STATUS_HEALTHY;
            summary = "Recent 7-day emissions align with the prior 30-day daily average (" + baselineAvg + " kg CO₂e/day).";
        }

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("baselineDailyAvgKg", baselineAvg);
        metrics.put("baselineDays", baselineDays);
        metrics.put("anomalyDays", anomalyDays);
        metrics.put("peakDailyKg", peakDaily);
        metrics.put("peakDate", peakDate);

        return new HealthCheckItem(
                "emission-anomalies",
                "Emission Anomalies",
                status,
                anomalyDays,
                summary,
                "View Activities",
                "/admin/activities",
                metrics
        );
    }

    private HealthCheckItem evaluateNotificationHealth(LocalDate today, List<PriorityAlert> alerts) {
        long failedGoalEmails = queryLong(
                "SELECT COUNT(*) FROM goals WHERE completion_email_status = 'FAILED'"
        );
        long failedOrgEmails = queryLong(
                "SELECT COUNT(*) FROM organizations WHERE welcome_email_status = 'FAILED'"
        );
        long failedRoutineLogs = tableExists("daily_routine_executions")
                ? queryLong(
                    "SELECT COUNT(*) FROM daily_routine_executions WHERE status = 'FAILED' AND scheduled_date >= ?",
                    today.minusDays(7))
                : 0L;

        long totalFailures = failedGoalEmails + failedOrgEmails + failedRoutineLogs;
        String status;
        String summary;

        if (totalFailures >= 5) {
            status = STATUS_CRITICAL;
            summary = totalFailures + " failed delivery/automation event(s) detected ("
                    + failedGoalEmails + " goal email, " + failedOrgEmails + " org email, " + failedRoutineLogs + " routine).";
            alerts.add(new PriorityAlert(
                    "delivery-failures",
                    STATUS_CRITICAL,
                    "Multiple Delivery Failures",
                    summary,
                    totalFailures,
                    "View Notifications",
                    "/admin/notifications"
            ));
        } else if (totalFailures > 0) {
            status = STATUS_WARNING;
            summary = totalFailures + " failed delivery/automation event(s) need attention ("
                    + failedGoalEmails + " goal email, " + failedOrgEmails + " org email, " + failedRoutineLogs + " routine).";
            alerts.add(new PriorityAlert(
                    "delivery-failures",
                    STATUS_WARNING,
                    "Delivery / Routine Failure Detected",
                    summary,
                    totalFailures,
                    "Check Alerts",
                    "/admin/notifications"
            ));
        } else {
            status = STATUS_HEALTHY;
            summary = "No failed goal emails, organization welcome emails, or recent routine runs.";
        }

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("failedGoalEmails", failedGoalEmails);
        metrics.put("failedOrgWelcomeEmails", failedOrgEmails);
        metrics.put("failedRoutineRuns7d", failedRoutineLogs);

        return new HealthCheckItem(
                "notification-health",
                "Notification & Delivery Health",
                status,
                totalFailures,
                summary,
                "Open Notifications",
                "/admin/notifications",
                metrics
        );
    }

    private HealthCheckItem evaluateOperationalQueues(List<PriorityAlert> alerts) {
        long pendingOrgs = queryLong("SELECT COUNT(*) FROM organizations WHERE verification_status = 'PENDING'");
        long openTickets = queryLong("SELECT COUNT(*) FROM support_tickets WHERE status = 'OPEN'");
        long highPriorityOpenTickets = queryLong(
                "SELECT COUNT(*) FROM support_tickets WHERE status = 'OPEN' AND priority = 'HIGH'"
        );

        long totalPending = pendingOrgs + openTickets;
        String status;
        String summary;

        if (highPriorityOpenTickets > 0) {
            status = STATUS_WARNING;
            summary = highPriorityOpenTickets + " high-priority open ticket(s), " + openTickets
                    + " total open ticket(s), and " + pendingOrgs + " pending organization verification(s).";
            alerts.add(new PriorityAlert(
                    "high-priority-tickets",
                    STATUS_CRITICAL,
                    "High-Priority Support Tickets Open",
                    highPriorityOpenTickets + " high-priority support ticket(s) are waiting for administrator response.",
                    highPriorityOpenTickets,
                    "Open Support Center",
                    "/admin/support"
            ));
        } else if (pendingOrgs > 0 || openTickets > 0) {
            status = STATUS_WARNING;
            summary = pendingOrgs + " pending organization verification(s) and " + openTickets + " open support ticket(s).";
        } else {
            status = STATUS_HEALTHY;
            summary = "No pending organization verifications or open support tickets.";
        }

        if (pendingOrgs > 0) {
            alerts.add(new PriorityAlert(
                    "pending-org-verifications",
                    "INFO",
                    "Pending Organization Verifications",
                    pendingOrgs + " organization verification request(s) awaiting admin review.",
                    pendingOrgs,
                    "Review Requests",
                    "/admin/organization-verification"
            ));
        }

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("pendingOrgVerifications", pendingOrgs);
        metrics.put("openTickets", openTickets);
        metrics.put("highPriorityOpenTickets", highPriorityOpenTickets);

        return new HealthCheckItem(
                "operational-queues",
                "Pending Admin Queues",
                status,
                totalPending,
                summary,
                highPriorityOpenTickets > 0 ? "Support Center" : (pendingOrgs > 0 ? "Verify Orgs" : "Support Center"),
                highPriorityOpenTickets > 0 ? "/admin/support" : (pendingOrgs > 0 ? "/admin/organization-verification" : "/admin/support"),
                metrics
        );
    }

    private List<ServiceStatus> checkServices(List<PriorityAlert> alerts) {
        List<ServiceStatus> services = new ArrayList<>();

        // 1. PostgreSQL Database
        long dbStart = System.currentTimeMillis();
        try {
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            long latency = System.currentTimeMillis() - dbStart;
            services.add(new ServiceStatus("database", "PostgreSQL Database", "UP", latency, "Connected (" + latency + " ms)"));
        } catch (Exception ex) {
            services.add(new ServiceStatus("database", "PostgreSQL Database", "DOWN", null, "Database check failed"));
            alerts.add(new PriorityAlert(
                    "db-down",
                    STATUS_CRITICAL,
                    "Database Connectivity Issue",
                    "PostgreSQL health probe failed. Check database service immediately.",
                    1,
                    "Refresh",
                    "/admin/dashboard"
            ));
        }

        // 2. Redis Cache
        if (redisConnectionFactory != null) {
            long redisStart = System.currentTimeMillis();
            try (RedisConnection connection = redisConnectionFactory.getConnection()) {
                String pong = connection.ping();
                long latency = System.currentTimeMillis() - redisStart;
                boolean up = pong != null && pong.equalsIgnoreCase("PONG");
                services.add(new ServiceStatus(
                        "redis",
                        "Redis Cache",
                        up ? "UP" : "DOWN",
                        latency,
                        up ? "Connected (" + latency + " ms)" : "Unexpected ping response"
                ));
            } catch (Exception ex) {
                services.add(new ServiceStatus("redis", "Redis Cache", "DOWN", null, "Unavailable"));
                alerts.add(new PriorityAlert(
                        "redis-down",
                        STATUS_WARNING,
                        "Redis Cache Unavailable",
                        "Redis ping failed; caching performance may be degraded.",
                        1,
                        "Refresh",
                        "/admin/dashboard"
                ));
            }
        }

        // 3. SMTP Email Configuration (config presence check, no external SMTP ping)
        boolean smtpConfigured = mailUsername != null && !mailUsername.isBlank()
                && mailPassword != null && !mailPassword.isBlank();
        services.add(new ServiceStatus(
                "smtp",
                "Email (SMTP)",
                smtpConfigured ? "CONFIGURED" : "NOT_CONFIGURED",
                null,
                smtpConfigured ? "Credentials configured" : "SMTP credentials missing"
        ));

        // 4. Gemini AI Configuration (config presence check, no external API call)
        boolean geminiConfigured = geminiApiKey != null && !geminiApiKey.isBlank();
        services.add(new ServiceStatus(
                "gemini",
                "Gemini AI Service",
                geminiConfigured ? "CONFIGURED" : "NOT_CONFIGURED",
                null,
                geminiConfigured ? "API key configured" : "API key not configured"
        ));

        return services;
    }

    private HealthCheckItem summarizeServices(List<ServiceStatus> services) {
        long downCount = services.stream()
                .filter(s -> "DOWN".equals(s.status()) || "NOT_CONFIGURED".equals(s.status()))
                .count();
        boolean dbDown = services.stream()
                .anyMatch(s -> "database".equals(s.key()) && "DOWN".equals(s.status()));
        boolean anyDown = services.stream().anyMatch(s -> "DOWN".equals(s.status()));

        String status = dbDown ? STATUS_CRITICAL : (anyDown || downCount > 0 ? STATUS_WARNING : STATUS_HEALTHY);
        long healthyCount = services.size() - downCount;
        String summary = healthyCount + " of " + services.size() + " core platform services healthy/configured.";

        return new HealthCheckItem(
                "system-health",
                "System Health",
                status,
                downCount,
                summary,
                "Refresh Status",
                "/admin/dashboard",
                Map.of("totalServices", services.size(), "healthyServices", healthyCount, "issues", downCount)
        );
    }

    private String computeOverallStatus(List<HealthCheckItem> checks, List<ServiceStatus> services) {
        boolean anyCritical = checks.stream().anyMatch(c -> STATUS_CRITICAL.equals(c.status()))
                || services.stream().anyMatch(s -> "database".equals(s.key()) && "DOWN".equals(s.status()));
        if (anyCritical) return STATUS_CRITICAL;
        boolean anyWarning = checks.stream().anyMatch(c -> STATUS_WARNING.equals(c.status()))
                || services.stream().anyMatch(s -> "DOWN".equals(s.status()));
        if (anyWarning) return STATUS_WARNING;
        return STATUS_HEALTHY;
    }

    private int severityOrder(String severity) {
        return switch (severity) {
            case STATUS_CRITICAL -> 0;
            case STATUS_WARNING -> 1;
            default -> 2;
        };
    }

    private long queryLong(String sql, Object... args) {
        try {
            Long value = jdbcTemplate.queryForObject(sql, Long.class, args);
            return value != null ? value : 0L;
        } catch (Exception ex) {
            log.warn("Health check query failed ({}): {}", sql, ex.getMessage());
            return 0L;
        }
    }

    private boolean tableExists(String tableName) {
        try {
            Boolean exists = jdbcTemplate.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = ?)",
                    Boolean.class,
                    tableName
            );
            return Boolean.TRUE.equals(exists);
        } catch (Exception ex) {
            return false;
        }
    }

    private BigDecimal toBigDecimal(Object raw) {
        if (raw == null) return BigDecimal.ZERO;
        if (raw instanceof BigDecimal bd) return bd;
        return new BigDecimal(raw.toString());
    }

    private long toLong(Object raw) {
        if (raw == null) return 0L;
        if (raw instanceof Number n) return n.longValue();
        return Long.parseLong(raw.toString());
    }
}
