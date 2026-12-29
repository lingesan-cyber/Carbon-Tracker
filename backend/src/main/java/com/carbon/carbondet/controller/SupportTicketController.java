package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.SupportTicketCreateRequest;
import com.carbon.carbondet.dto.SupportTicketDetailResponse;
import com.carbon.carbondet.dto.SupportTicketReplyRequest;
import com.carbon.carbondet.dto.SupportTicketResponse;
import com.carbon.carbondet.entity.SupportTicket;
import com.carbon.carbondet.enums.TicketCategory;
import com.carbon.carbondet.enums.TicketPriority;
import com.carbon.carbondet.enums.TicketStatus;
import com.carbon.carbondet.service.SupportTicketService;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/support/tickets")
public class SupportTicketController {

    private final SupportTicketService supportService;

    public SupportTicketController(SupportTicketService supportService) {
        this.supportService = supportService;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public SupportTicketDetailResponse createTicketJson(
            Authentication auth,
            @Valid @RequestBody SupportTicketCreateRequest request
    ) {
        return supportService.createTicket(
                auth.getName(),
                request.subject(),
                request.category(),
                request.priority(),
                request.description(),
                null
        );
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public SupportTicketDetailResponse createTicketMultipart(
            Authentication auth,
            @RequestParam("subject") String subject,
            @RequestParam("category") TicketCategory category,
            @RequestParam(value = "priority", defaultValue = "MEDIUM") TicketPriority priority,
            @RequestParam("description") String description,
            @RequestParam(value = "attachment", required = false) MultipartFile attachment
    ) {
        return supportService.createTicket(
                auth.getName(),
                subject,
                category,
                priority,
                description,
                attachment
        );
    }

    @GetMapping("/my")
    public List<SupportTicketResponse> getMyTickets(
            Authentication auth,
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(required = false, defaultValue = "") String search
    ) {
        return supportService.getUserTickets(auth.getName(), status, search);
    }

    @GetMapping("/{id}")
    public SupportTicketDetailResponse getMyTicketDetail(
            Authentication auth,
            @PathVariable Long id
    ) {
        return supportService.getUserTicketDetail(auth.getName(), id);
    }

    @GetMapping("/{id}/attachment")
    public ResponseEntity<byte[]> downloadMyAttachment(
            Authentication auth,
            @PathVariable Long id
    ) {
        SupportTicket ticket = supportService.getUserTicketAttachment(auth.getName(), id);
        return buildAttachmentResponse(ticket);
    }

    @PostMapping("/{id}/replies")
    @ResponseStatus(HttpStatus.CREATED)
    public SupportTicketDetailResponse addReply(
            Authentication auth,
            @PathVariable Long id,
            @Valid @RequestBody SupportTicketReplyRequest request
    ) {
        return supportService.addUserReply(auth.getName(), id, request);
    }

    private ResponseEntity<byte[]> buildAttachmentResponse(SupportTicket ticket) {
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
}
