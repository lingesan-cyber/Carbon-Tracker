package com.carbon.carbondet.dto;

public record AdminOrganizationDeleteResponse(
        Long deletedOrganizationId,
        String organizationName,
        String email,
        int deletedEmployeeCount,
        String message
) {
}
