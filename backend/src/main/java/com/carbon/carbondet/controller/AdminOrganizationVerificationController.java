package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.service.AdminOrganizationVerificationService;
import com.carbon.carbondet.service.OrganizationDocumentStorageService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/admin/organization-verifications")
@PreAuthorize("hasRole('ADMIN')")
public class AdminOrganizationVerificationController {

    private final AdminOrganizationVerificationService verificationService;

    public AdminOrganizationVerificationController(AdminOrganizationVerificationService verificationService) {
        this.verificationService = verificationService;
    }

    @GetMapping("/summary")
    public AdminOrganizationVerificationSummaryResponse summary() {
        return verificationService.getSummary();
    }

    @GetMapping
    public Page<AdminOrganizationVerificationListItemResponse> list(
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false, defaultValue = "ALL") String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return verificationService.listApplications(search, status, page, size);
    }

    @GetMapping("/{organizationId}")
    public AdminOrganizationVerificationDetailResponse details(@PathVariable Long organizationId) {
        return verificationService.getApplicationDetails(organizationId);
    }

    @GetMapping("/{organizationId}/documents/{documentId}/preview")
    public ResponseEntity<byte[]> previewDocument(
            @PathVariable Long organizationId,
            @PathVariable Long documentId) {
        OrganizationDocumentStorageService.DocumentContent content =
                verificationService.getDocumentContent(organizationId, documentId);

        ContentDisposition disposition = ContentDisposition.inline()
                .filename(content.originalFileName(), StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(content.mediaType())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore())
                .body(content.data());
    }

    @GetMapping("/{organizationId}/documents/{documentId}/download")
    public ResponseEntity<byte[]> downloadDocument(
            @PathVariable Long organizationId,
            @PathVariable Long documentId) {
        OrganizationDocumentStorageService.DocumentContent content =
                verificationService.getDocumentContent(organizationId, documentId);

        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(content.originalFileName(), StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(content.mediaType())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore())
                .body(content.data());
    }

    @PostMapping("/{organizationId}/approve")
    public AdminOrganizationVerificationDetailResponse approve(
            @PathVariable Long organizationId,
            Authentication authentication) {
        return verificationService.approveApplication(organizationId, authentication.getName());
    }

    @PostMapping("/{organizationId}/reject")
    public AdminOrganizationVerificationDetailResponse reject(
            @PathVariable Long organizationId,
            @Valid @RequestBody OrganizationRejectionRequest request,
            Authentication authentication) {
        return verificationService.rejectApplication(organizationId, request.reason(), authentication.getName());
    }
}
