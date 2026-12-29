package com.carbon.carbondet.dto;

import com.carbon.carbondet.entity.User;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record AdminUserResponse(
        Long id,
        String name,
        String email,
        String role,
        OffsetDateTime registeredAt,
        boolean active,
        long totalActivities,
        BigDecimal totalEmissions,
        String accountType,
        Long organizationId,
        String organizationName) {

    public static AdminUserResponse from(User user, long totalActivities, BigDecimal totalEmissions) {
        return from(user, totalActivities, totalEmissions, "INDIVIDUAL", null, null);
    }

    public static AdminUserResponse from(
            User user,
            long totalActivities,
            BigDecimal totalEmissions,
            String accountType,
            Long organizationId,
            String organizationName) {
        return new AdminUserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole().name(),
                user.getCreatedAt(),
                user.isActive(),
                totalActivities,
                totalEmissions,
                accountType != null ? accountType : "INDIVIDUAL",
                organizationId,
                organizationName
        );
    }
}
