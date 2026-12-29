package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.dto.EmissionReportData.ExportFile;
import com.carbon.carbondet.service.EmissionReportExportService;
import com.carbon.carbondet.service.OrganizationActionCenterService;
import com.carbon.carbondet.service.OrganizationAnalyticsService;
import com.carbon.carbondet.service.OrganizationAuthService;
import com.carbon.carbondet.service.OrganizationEmployeeService;
import com.carbon.carbondet.service.OrganizationProfileService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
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

@RestController
@RequestMapping("/api/org")
@PreAuthorize("hasRole('ORGANIZATION')")
public class OrganizationController {

    private final OrganizationAuthService organizationAuthService;
    private final OrganizationEmployeeService employeeService;
    private final OrganizationAnalyticsService analyticsService;
    private final OrganizationProfileService profileService;
    private EmissionReportExportService exportService;
    private OrganizationActionCenterService actionCenterService;

    @Autowired(required = false)
    public void setExportService(EmissionReportExportService exportService) {
        this.exportService = exportService;
    }

    @Autowired(required = false)
    public void setActionCenterService(OrganizationActionCenterService actionCenterService) {
        this.actionCenterService = actionCenterService;
    }

    public OrganizationController(
            OrganizationAuthService organizationAuthService,
            OrganizationEmployeeService employeeService,
            OrganizationAnalyticsService analyticsService,
            OrganizationProfileService profileService) {
        this.organizationAuthService = organizationAuthService;
        this.employeeService = employeeService;
        this.analyticsService = analyticsService;
        this.profileService = profileService;
    }

    @GetMapping("/profile")
    public OrganizationResponse profile(Authentication auth) {
        return organizationAuthService.getCurrentOrganizationResponse(auth.getName());
    }

    @PutMapping("/profile")
    public OrganizationResponse updateProfile(
            Authentication auth,
            @Valid @RequestBody OrganizationProfileUpdateRequest request) {
        return profileService.updateProfile(auth.getName(), request);
    }

    @PostMapping(value = "/profile/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public OrganizationResponse uploadLogo(
            Authentication auth,
            @RequestParam("file") MultipartFile file) {
        return profileService.uploadLogo(auth.getName(), file);
    }

    @GetMapping("/profile/logo")
    public ResponseEntity<byte[]> getLogo(Authentication auth) {
        OrganizationProfileService.LogoContent content = profileService.getLogoContent(auth.getName());
        return ResponseEntity.ok()
                .contentType(content.mediaType())
                .cacheControl(CacheControl.noStore())
                .body(content.data());
    }

    @DeleteMapping("/profile/logo")
    public OrganizationResponse deleteLogo(Authentication auth) {
        return profileService.deleteLogo(auth.getName());
    }

    @PutMapping("/settings/notifications")
    public OrganizationResponse updateNotificationPreferences(
            Authentication auth,
            @Valid @RequestBody OrganizationNotificationPreferencesRequest request) {
        return profileService.updateNotificationPreferences(auth.getName(), request);
    }

    @PutMapping("/settings/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(
            Authentication auth,
            @Valid @RequestBody PasswordChangeRequest request) {
        profileService.changePassword(auth.getName(), request);
    }

    @PostMapping("/settings/deactivate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivateOrganization(
            Authentication auth,
            @Valid @RequestBody OrganizationDeactivateRequest request) {
        profileService.deactivateOrganization(auth.getName(), request);
    }

    @GetMapping("/employees")
    public List<OrganizationEmployeeResponse> listEmployees(
            Authentication auth,
            @RequestParam(required = false, defaultValue = "") String search,
            @RequestParam(required = false) Boolean active) {
        return employeeService.listEmployees(auth.getName(), search, active);
    }

    @GetMapping("/employees/{id}")
    public OrganizationEmployeeResponse getEmployee(Authentication auth, @PathVariable Long id) {
        return employeeService.getEmployee(auth.getName(), id);
    }

    @PostMapping("/employees")
    @ResponseStatus(HttpStatus.CREATED)
    public OrganizationEmployeeResponse createEmployee(
            Authentication auth,
            @Valid @RequestBody OrganizationEmployeeCreateRequest request) {
        return employeeService.createEmployee(auth.getName(), request);
    }

    @PutMapping("/employees/{id}")
    public OrganizationEmployeeResponse updateEmployee(
            Authentication auth,
            @PathVariable Long id,
            @Valid @RequestBody OrganizationEmployeeUpdateRequest request) {
        return employeeService.updateEmployee(auth.getName(), id, request);
    }

    @PatchMapping("/employees/{id}/status")
    public OrganizationEmployeeResponse setEmployeeStatus(
            Authentication auth,
            @PathVariable Long id,
            @Valid @RequestBody AdminStatusRequest request) {
        return employeeService.setEmployeeStatus(auth.getName(), id, request.active());
    }

    @DeleteMapping("/employees/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeEmployee(Authentication auth, @PathVariable Long id) {
        employeeService.removeEmployeeFromOrganization(auth.getName(), id);
    }

    @PostMapping("/employees/{id}/resend-credentials")
    public java.util.Map<String, Object> resendEmployeeCredentials(Authentication auth, @PathVariable Long id) {
        return employeeService.resendEmployeeCredentials(auth.getName(), id);
    }

    @GetMapping("/analytics")
    public OrganizationAnalyticsResponse getAnalytics(
            Authentication auth,
            @RequestParam(required = false, defaultValue = "MONTHLY") String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long employeeUserId) {
        return analyticsService.getAnalytics(auth.getName(), period, from, to, employeeUserId);
    }

    @GetMapping("/action-center")
    public OrganizationActionCenterResponse getActionCenter(
            Authentication auth,
            @RequestParam(required = false, defaultValue = "MONTHLY") String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        if (actionCenterService == null) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Action center service unavailable");
        }
        return actionCenterService.getActionCenter(auth.getName(), period, from, to);
    }

    @PutMapping("/settings/emission-target")
    public OrganizationActionCenterResponse updateMonthlyEmissionTarget(
            Authentication auth,
            @Valid @RequestBody OrganizationTargetUpdateRequest request) {
        if (actionCenterService == null) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Action center service unavailable");
        }
        return actionCenterService.updateMonthlyTarget(auth.getName(), request);
    }

    @GetMapping("/analytics/export")
    public ResponseEntity<byte[]> exportAllEmployeesReport(
            Authentication auth,
            @RequestParam(required = false, defaultValue = "MONTHLY") String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        if (exportService == null) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Export service unavailable");
        }
        ExportFile file = exportService.exportOrganizationAllEmployeesReport(auth.getName(), period, from, to);
        return buildExcelResponse(file);
    }

    @GetMapping("/analytics/export/employee/{employeeUserId}")
    public ResponseEntity<byte[]> exportEmployeeReport(
            Authentication auth,
            @PathVariable Long employeeUserId,
            @RequestParam(required = false, defaultValue = "MONTHLY") String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        if (exportService == null) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Export service unavailable");
        }
        ExportFile file = exportService.exportOrganizationEmployeeReport(
                auth.getName(), employeeUserId, period, from, to);
        return buildExcelResponse(file);
    }

    private ResponseEntity<byte[]> buildExcelResponse(ExportFile file) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(EmissionReportExportService.XLSX_MEDIA_TYPE))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.filename()).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore().mustRevalidate())
                .body(file.bytes());
    }
}
