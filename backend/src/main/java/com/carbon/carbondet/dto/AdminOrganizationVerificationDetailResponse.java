package com.carbon.carbondet.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public record AdminOrganizationVerificationDetailResponse(
        Long id,
        String organizationName,
        String legalOrganizationName,
        String organizationType,
        String industry,
        String registrationNumber,
        String taxId,
        String website,
        String organizationSize,
        String contactPersonName,
        String contactPersonDesignation,
        String email,
        String contactEmail,
        String contactPhone,
        String alternateContactPhone,
        String country,
        String stateProvince,
        String city,
        String postalCode,
        String address,
        boolean consentAccepted,
        OffsetDateTime consentAcceptedAt,
        String preferredLanguage,
        String verificationStatus,
        String accountStatus,
        OffsetDateTime submittedAt,
        OffsetDateTime reviewedAt,
        Long reviewedByAdminId,
        String reviewedByAdminName,
        String reviewedByAdminEmail,
        String rejectionReason,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        Map<String, Boolean> requiredDocumentsStatus,
        List<OrganizationDocumentResponse> documents,
        List<OrganizationVerificationHistoryResponse> verificationHistory
) {}
