package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.dto.EmissionReportData.ExportFile;
import com.carbon.carbondet.service.AdminOrganizationService;
import com.carbon.carbondet.service.EmissionReportExportService;
import com.carbon.carbondet.service.OrganizationProfileService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/organizations")
@PreAuthorize("hasRole('ADMIN')")
public class AdminOrganizationController {

    private final AdminOrganizationService adminOrganizationService;
    private EmissionReportExportService exportService;

    public AdminOrganizationController(AdminOrganizationService adminOrganizationService) {
        this.adminOrganizationService = adminOrganizationService;
    }

    @Autowired(required = false)
    public void setExportService(EmissionReportExportService exportService) {
        this.exportService = exportService;
    }

    @GetMapping("/summary")
    public AdminOrganizationSummaryResponse summary() {
        return adminOrganizationService.getSummary();
    }

    @GetMapping
    public Page<AdminOrganizationListItemResponse> listOrganizations(
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String industry,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return adminOrganizationService.listOrganizations(search, status, industry, sortBy, sortDir, page, size);
    }

    @GetMapping("/{organizationId}")
    public AdminOrganizationDetailsResponse getDetails(
            @PathVariable Long organizationId,
            @RequestParam(required = false, defaultValue = "MONTHLY") String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long employeeUserId) {
        return adminOrganizationService.getOrganizationDetails(organizationId, period, from, to, employeeUserId);
    }

    @GetMapping("/{organizationId}/employees")
    public List<OrganizationEmployeeResponse> listEmployees(
            @PathVariable Long organizationId,
            @RequestParam(required = false, defaultValue = "") String search,
            @RequestParam(required = false) Boolean active) {
        return adminOrganizationService.listOrganizationEmployees(organizationId, search, active);
    }

    @GetMapping("/{organizationId}/employees/{userId}")
    public Map<String, Object> getEmployeeDetails(
            @PathVariable Long organizationId,
            @PathVariable Long userId) {
        return adminOrganizationService.getOrganizationEmployeeDetails(organizationId, userId);
    }

    @GetMapping("/{organizationId}/analytics")
    public OrganizationAnalyticsResponse getAnalytics(
            @PathVariable Long organizationId,
            @RequestParam(required = false, defaultValue = "MONTHLY") String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long employeeUserId) {
        return adminOrganizationService.getOrganizationAnalytics(organizationId, period, from, to, employeeUserId);
    }

    @GetMapping("/{organizationId}/analytics/export")
    public ResponseEntity<byte[]> exportOrganizationReport(
            @PathVariable Long organizationId,
            @RequestParam(required = false, defaultValue = "MONTHLY") String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long employeeUserId) {
        if (exportService == null) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Export service unavailable");
        }
        ExportFile file = exportService.exportAdminOrganizationReport(organizationId, period, from, to, employeeUserId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(EmissionReportExportService.XLSX_MEDIA_TYPE))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.filename()).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore().mustRevalidate())
                .body(file.bytes());
    }

    @PutMapping("/{organizationId}")
    public OrganizationResponse updateProfile(
            @PathVariable Long organizationId,
            @Valid @RequestBody OrganizationProfileUpdateRequest request,
            Authentication authentication) {
        return adminOrganizationService.updateOrganizationProfile(organizationId, request, authentication.getName());
    }

    @GetMapping("/{organizationId}/logo")
    public ResponseEntity<byte[]> getLogo(@PathVariable Long organizationId) {
        OrganizationProfileService.LogoContent content = adminOrganizationService.getOrganizationLogo(organizationId);
        return ResponseEntity.ok()
                .contentType(content.mediaType())
                .cacheControl(CacheControl.noStore())
                .body(content.data());
    }

    @PostMapping(value = "/{organizationId}/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public OrganizationResponse uploadLogo(
            @PathVariable Long organizationId,
            @RequestParam("file") MultipartFile file,
            Authentication authentication) {
        return adminOrganizationService.uploadOrganizationLogo(organizationId, file, authentication.getName());
    }

    @PutMapping("/{organizationId}/activate")
    public OrganizationResponse activate(
            @PathVariable Long organizationId,
            Authentication authentication) {
        return adminOrganizationService.activateOrganization(organizationId, authentication.getName());
    }

    @PutMapping("/{organizationId}/deactivate")
    public OrganizationResponse deactivate(
            @PathVariable Long organizationId,
            Authentication authentication) {
        return adminOrganizationService.deactivateOrganization(organizationId, authentication.getName());
    }

    @DeleteMapping("/{organizationId}")
    public ResponseEntity<AdminOrganizationDeleteResponse> deleteOrganization(
            @PathVariable Long organizationId,
            Authentication authentication) {
        return ResponseEntity.ok(
                adminOrganizationService.permanentlyDeleteOrganization(organizationId, authentication.getName()));
    }

    @GetMapping("/{organizationId}/audit-logs")
    public List<OrganizationAuditLogResponse> auditLogs(@PathVariable Long organizationId) {
        return adminOrganizationService.getAuditLogs(organizationId);
    }
}
