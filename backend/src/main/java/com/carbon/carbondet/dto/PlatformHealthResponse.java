package com.carbon.carbondet.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public record PlatformHealthResponse(
        String overallStatus, // HEALTHY | WARNING | CRITICAL
        OffsetDateTime checkedAt,
        List<HealthCheckItem> checks,
        List<PriorityAlert> priorityAlerts,
        List<ServiceStatus> services
) {
    public record HealthCheckItem(
            String key,
            String title,
            String status, // HEALTHY | WARNING | CRITICAL
            long affectedCount,
            String summary,
            String actionLabel,
            String actionUrl,
            Map<String, Object> metrics
    ) {}

    public record PriorityAlert(
            String id,
            String severity, // CRITICAL | WARNING | INFO
            String title,
            String description,
            long affectedCount,
            String actionLabel,
            String actionUrl
    ) {}

    public record ServiceStatus(
            String key,
            String name,
            String status, // UP | DOWN | CONFIGURED | NOT_CONFIGURED
            Long latencyMs,
            String detail
    ) {}
}
