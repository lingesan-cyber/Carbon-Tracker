package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.SupportTicket;
import com.carbon.carbondet.enums.TicketPriority;
import com.carbon.carbondet.enums.TicketStatus;
import com.carbon.carbondet.service.SupportTicketService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/support/tickets")
@PreAuthorize("hasRole('ADMIN')")
public class AdminSupportController {

    private final SupportTicketService supportService;

    public AdminSupportController(SupportTicketService supportService) {
        this.supportService = supportService;
    }

    @GetMapping("/statistics")
    public SupportStatisticsResponse getStatistics() {
        return supportService.getAdminStatistics();
    }

    @GetMapping
    public Page<SupportTicketResponse> getAllTickets(
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(required = false) TicketPriority priority,
            @RequestParam(required = false, defaultValue = "") String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size
    ) {
        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "updatedAt").and(Sort.by(Sort.Direction.DESC, "createdAt"))
        );
        return supportService.getAdminTickets(status, priority, search, pageable);
    }

    @GetMapping("/{id}")
    public SupportTicketDetailResponse getTicketDetail(@PathVariable Long id) {
        return supportService.getAdminTicketDetail(id);
    }

    @GetMapping("/{id}/attachment")
    public ResponseEntity<byte[]> downloadAttachment(@PathVariable Long id) {
        SupportTicket ticket = supportService.getAdminTicketAttachment(id);
        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
        try {
            if (ticket.getAttachmentContentType() != null) {
                mediaType = MediaType.parseMediaType(ticket.getAttachmentContentType());
            }
        } catch (Exception ignored) {
        }
        String filename = ticket.getAttachmentName() != null ? ticket.getAttachmentName() : "attachment";
        ContentDisposition disposition = ContentDisposition.inline().filename(filename).build();
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(ticket.getAttachmentData());
    }

    @PatchMapping("/{id}/status")
    public SupportTicketDetailResponse updateStatus(
            Authentication auth,
            @PathVariable Long id,
            @Valid @RequestBody SupportTicketStatusUpdateRequest request
    ) {
        return supportService.updateTicketStatus(auth.getName(), id, request);
    }

    @PostMapping("/{id}/reply")
    @ResponseStatus(HttpStatus.CREATED)
    public SupportTicketDetailResponse addAdminReply(
            Authentication auth,
            @PathVariable Long id,
            @Valid @RequestBody SupportTicketReplyRequest request
    ) {
        return supportService.addAdminReply(auth.getName(), id, request);
    }
}
