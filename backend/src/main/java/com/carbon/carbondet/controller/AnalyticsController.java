package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.AnalyticsResponse;
import com.carbon.carbondet.dto.EmissionReportData.ExportFile;
import com.carbon.carbondet.service.AnalyticsService;
import com.carbon.carbondet.service.EmissionReportExportService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {
    private final AnalyticsService service;
    private EmissionReportExportService exportService;

    public AnalyticsController(AnalyticsService service) {
        this.service = service;
    }

    @Autowired(required = false)
    public void setExportService(EmissionReportExportService exportService) {
        this.exportService = exportService;
    }

    @GetMapping
    public AnalyticsResponse analytics(
            Authentication auth,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.get(auth.getName(), from, to);
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportPersonalReport(
            Authentication auth,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String category) {
        if (exportService == null) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Export service unavailable");
        }
        ExportFile file = exportService.exportPersonalReport(auth.getName(), from, to, category);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(EmissionReportExportService.XLSX_MEDIA_TYPE))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.filename()).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore().mustRevalidate())
                .body(file.bytes());
    }
}
