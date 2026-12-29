package com.carbon.carbondet.event;

public record OrganizationVerificationRejectedEvent(Long organizationId, String rejectionReason) {}
