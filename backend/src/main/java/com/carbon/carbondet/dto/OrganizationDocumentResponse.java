package com.carbon.carbondet.dto;

import java.time.OffsetDateTime;

public record OrganizationDocumentResponse(
        Long id,
        String documentType,
        String originalFileName,
        String contentType,
        long fileSize,
        OffsetDateTime uploadedAt
) {}
