package com.carbon.carbondet.dto;

import com.carbon.carbondet.entity.User;
import java.math.BigDecimal;

public record UserResponse(
        Long id,
        String name,
        String email,
        String role,
        boolean active,
        String city,
        String country,
        String preferredTransportationMode,
        String preferredDietType,
        Integer householdSize,
        String sustainabilityGoal,
        BigDecimal targetCarbonReductionPercentage,
        Long organizationId,
        String organizationName,
        boolean mustChangePassword,
        String preferredLanguage,
        boolean emailGoalNotifications) {

    public UserResponse(
            Long id,
            String name,
            String email,
            String role,
            boolean active,
            String city,
            String country,
            String preferredTransportationMode,
            String preferredDietType,
            Integer householdSize,
            String sustainabilityGoal,
            BigDecimal targetCarbonReductionPercentage) {
        this(id, name, email, role, active, city, country,
                preferredTransportationMode, preferredDietType,
                householdSize, sustainabilityGoal, targetCarbonReductionPercentage,
                null, null, false, "en", true);
    }

    public UserResponse(
            Long id,
            String name,
            String email,
            String role,
            boolean active,
            String city,
            String country,
            String preferredTransportationMode,
            String preferredDietType,
            Integer householdSize,
            String sustainabilityGoal,
            BigDecimal targetCarbonReductionPercentage,
            Long organizationId,
            String organizationName) {
        this(id, name, email, role, active, city, country,
                preferredTransportationMode, preferredDietType,
                householdSize, sustainabilityGoal, targetCarbonReductionPercentage,
                organizationId, organizationName, false, "en", true);
    }

    public static UserResponse from(User user) {
        return from(user, null, null);
    }

    public static UserResponse from(User user, Long organizationId, String organizationName) {
        String lang = (user.getPreferredLanguage() != null && !user.getPreferredLanguage().isBlank())
                ? user.getPreferredLanguage()
                : "en";
        return new UserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole().name(),
                user.isActive(),
                user.getCity(),
                user.getCountry(),
                user.getPreferredTransportationMode(),
                user.getPreferredDietType(),
                user.getHouseholdSize(),
                user.getSustainabilityGoal(),
                user.getTargetCarbonReductionPercentage(),
                organizationId,
                organizationName,
                user.isMustChangePassword(),
                lang,
                user.isEmailGoalNotifications());
    }
}
