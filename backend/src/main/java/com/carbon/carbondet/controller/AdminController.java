package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.AdminRoleRequest;
import com.carbon.carbondet.dto.AdminStatusRequest;
import com.carbon.carbondet.dto.AdminUserResponse;
import com.carbon.carbondet.dto.AdminUserUpdateRequest;
import com.carbon.carbondet.dto.AdminActivityResponse;
import com.carbon.carbondet.dto.EmissionFactorRequest;
import com.carbon.carbondet.dto.EmissionFactorResponse;
import com.carbon.carbondet.dto.EmissionReportData.ExportFile;
import com.carbon.carbondet.dto.PlatformHealthResponse;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.service.AdminPlatformHealthService;
import com.carbon.carbondet.service.AdminService;
import com.carbon.carbondet.service.EmissionFactorService;
import com.carbon.carbondet.service.EmissionReportExportService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {
    private final AdminService adminService;
    private final EmissionFactorService emissionFactorService;
    private EmissionReportExportService exportService;
    private AdminPlatformHealthService platformHealthService;

    @Autowired(required = false)
    public void setExportService(EmissionReportExportService exportService) {
        this.exportService = exportService;
    }

    @Autowired(required = false)
    public void setPlatformHealthService(AdminPlatformHealthService platformHealthService) {
        this.platformHealthService = platformHealthService;
    }

    public AdminController(AdminService adminService) {
        this(adminService, null);
    }

    @Autowired
    public AdminController(AdminService adminService, @Autowired(required = false) EmissionFactorService emissionFactorService) {
        this.adminService = adminService;
        this.emissionFactorService = emissionFactorService;
    }

    @GetMapping("/overview")
    public Map<String, Object> overview(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return adminService.overview(from, to);
    }

    @GetMapping("/platform-health")
    public PlatformHealthResponse platformHealth() {
        if (platformHealthService == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Platform health service unavailable");
        }
        return platformHealthService.getPlatformHealth();
    }

    @GetMapping("/analytics")
    public Map<String, Object> analytics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return adminService.analytics(from, to);
    }

    @GetMapping("/analytics/export/user/{userId}")
    public ResponseEntity<byte[]> exportUserReport(
            @PathVariable Long userId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String category) {
        if (exportService == null) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Export service unavailable");
        }
        ExportFile file = exportService.exportAdminUserReport(userId, from, to, category);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(EmissionReportExportService.XLSX_MEDIA_TYPE))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.filename()).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore().mustRevalidate())
                .body(file.bytes());
    }

    @GetMapping("/users")
    public Page<AdminUserResponse> users(
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return adminService.users(search, role, active, pageable);
    }

    @GetMapping("/users/{id}")
    public Map<String, Object> userDetails(@PathVariable Long id) {
        return adminService.userDetails(id);
    }

    @PutMapping("/users/{id}")
    public AdminUserResponse updateUser(@PathVariable Long id, @Valid @RequestBody AdminUserUpdateRequest request) {
        return adminService.updateUser(id, request);
    }

    @PatchMapping("/users/{id}/status")
    public AdminUserResponse setStatus(@PathVariable Long id, @Valid @RequestBody AdminStatusRequest request) {
        return adminService.setStatus(id, request.active());
    }

    @PatchMapping("/users/{id}/role")
    public AdminUserResponse setRole(@PathVariable Long id, @Valid @RequestBody AdminRoleRequest request) {
        return adminService.setRole(id, request.role());
    }

    @DeleteMapping("/users/{id}")
    public void delete(@PathVariable Long id) {
        adminService.delete(id);
    }

    @GetMapping("/activities")
    public Page<AdminActivityResponse> activities(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return adminService.activities(PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "logDate")));
    }

    @GetMapping("/emission-factors")
    public List<EmissionFactorResponse> emissionFactors(@RequestParam(required = false, defaultValue = "true") boolean includeInactive) {
        return emissionFactorService != null ? emissionFactorService.all(includeInactive) : List.of();
    }

    @PostMapping("/emission-factors")
    public EmissionFactorResponse createEmissionFactor(@Valid @RequestBody EmissionFactorRequest request) {
        if (emissionFactorService == null) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Emission factor service unavailable");
        }
        return emissionFactorService.create(request);
    }

    @PutMapping("/emission-factors/{id}")
    public EmissionFactorResponse updateEmissionFactor(@PathVariable Long id, @Valid @RequestBody EmissionFactorRequest request) {
        if (emissionFactorService == null) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Emission factor service unavailable");
        }
        return emissionFactorService.update(id, request);
    }

    @DeleteMapping("/emission-factors/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteEmissionFactor(@PathVariable Long id) {
        if (emissionFactorService != null) {
            emissionFactorService.delete(id);
        }
    }
}
