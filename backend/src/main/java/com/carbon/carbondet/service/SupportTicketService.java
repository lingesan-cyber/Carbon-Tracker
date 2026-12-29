package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.GoalNotification;
import com.carbon.carbondet.entity.SupportTicket;
import com.carbon.carbondet.entity.SupportTicketHistory;
import com.carbon.carbondet.entity.SupportTicketReply;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.enums.TicketCategory;
import com.carbon.carbondet.enums.TicketPriority;
import com.carbon.carbondet.enums.TicketStatus;
import com.carbon.carbondet.event.AdminEmailNotificationEvent;
import com.carbon.carbondet.event.SupportTicketAdminReplyEvent;
import com.carbon.carbondet.event.SupportTicketInProgressEvent;
import com.carbon.carbondet.event.SupportTicketSubmittedEvent;
import com.carbon.carbondet.repository.GoalNotificationRepository;
import com.carbon.carbondet.repository.SupportTicketHistoryRepository;
import com.carbon.carbondet.repository.SupportTicketReplyRepository;
import com.carbon.carbondet.repository.SupportTicketRepository;
import com.carbon.carbondet.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.time.Year;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class SupportTicketService {

    private static final Logger log = LoggerFactory.getLogger(SupportTicketService.class);
    private static final long MAX_ATTACHMENT_SIZE = 5L * 1024 * 1024; // 5 MB
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/png",
            "image/jpeg",
            "image/jpg",
            "image/webp",
            "image/gif",
            "application/pdf",
            "text/plain"
    );
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String TICKET_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final SupportTicketRepository ticketRepository;
    private final SupportTicketReplyRepository replyRepository;
    private final SupportTicketHistoryRepository historyRepository;
    private final UserRepository userRepository;
    private final GoalNotificationRepository notificationRepository;
    private final EmailService emailService;
    private final ApplicationEventPublisher eventPublisher;

    public SupportTicketService(
            SupportTicketRepository ticketRepository,
            SupportTicketReplyRepository replyRepository,
            SupportTicketHistoryRepository historyRepository,
            UserRepository userRepository,
            GoalNotificationRepository notificationRepository,
            EmailService emailService
    ) {
        this(ticketRepository, replyRepository, historyRepository, userRepository, notificationRepository, emailService, null);
    }

    @Autowired
    public SupportTicketService(
            SupportTicketRepository ticketRepository,
            SupportTicketReplyRepository replyRepository,
            SupportTicketHistoryRepository historyRepository,
            UserRepository userRepository,
            GoalNotificationRepository notificationRepository,
            @Autowired(required = false) EmailService emailService,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher
    ) {
        this.ticketRepository = ticketRepository;
        this.replyRepository = replyRepository;
        this.historyRepository = historyRepository;
        this.userRepository = userRepository;
        this.notificationRepository = notificationRepository;
        this.emailService = emailService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public SupportTicketDetailResponse createTicket(
            String userEmail,
            String subject,
            TicketCategory category,
            TicketPriority priority,
            String description,
            MultipartFile attachment
    ) {
        User user = getAuthenticatedUser(userEmail);

        String trimmedSubject = validateRequiredText(subject, "Subject", 200);
        String trimmedDescription = validateRequiredText(description, "Description", 5000);
        if (category == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Category is required");
        }
        TicketPriority resolvedPriority = priority != null ? priority : TicketPriority.MEDIUM;

        SupportTicket ticket = new SupportTicket();
        ticket.setTicketNumber(generateUniqueTicketNumber());
        ticket.setUser(user);
        ticket.setSubject(trimmedSubject);
        ticket.setCategory(category);
        ticket.setPriority(resolvedPriority);
        ticket.setDescription(trimmedDescription);
        ticket.setStatus(TicketStatus.OPEN);

        if (attachment != null && !attachment.isEmpty()) {
            applyAttachment(ticket, attachment);
        }

        SupportTicket saved = ticketRepository.save(ticket);

        SupportTicketHistory history = new SupportTicketHistory();
        history.setTicket(saved);
        history.setChangedBy(user);
        history.setOldStatus(null);
        history.setNewStatus(TicketStatus.OPEN);
        history.setNote("Support ticket submitted by user.");
        historyRepository.save(history);

        notifyAdminsOfNewTicket(saved, user);
        publishTicketSubmittedEvent(saved, user);
        publishAdminTicketCreatedEmail(saved, user);
        createUserSupportNotification(
                user,
                saved,
                "SUPPORT_TICKET_SUBMITTED",
                "Ticket Submitted: " + saved.getTicketNumber(),
                "Your support ticket \"" + saved.getSubject() + "\" has been submitted.",
                "/support?ticket=" + saved.getTicketNumber() + "&mode=individual",
                "support_submitted_" + saved.getId()
        );

        return mapDetail(saved, List.of(), List.of(history));
    }

    @Transactional(readOnly = true)
    public List<SupportTicketResponse> getUserTickets(String userEmail, TicketStatus status, String search) {
        User user = getAuthenticatedUser(userEmail);
        String normalizedSearch = search == null ? "" : search.trim();
        return ticketRepository.findUserTickets(user.getId(), status, normalizedSearch)
                .stream()
                .map(this::mapSummary)
                .toList();
    }

    @Transactional(readOnly = true)
    public SupportTicketDetailResponse getUserTicketDetail(String userEmail, Long ticketId) {
        User user = getAuthenticatedUser(userEmail);
        SupportTicket ticket = getTicketOrThrow(ticketId);
        enforceOwnership(ticket, user);

        List<SupportTicketReply> replies = replyRepository.findByTicketIdWithSenderOrderByCreatedAtAsc(ticket.getId());
        List<SupportTicketHistory> history = historyRepository.findByTicketIdWithUserOrderByCreatedAtAsc(ticket.getId());
        return mapDetail(ticket, replies, history);
    }

    @Transactional(readOnly = true)
    public SupportTicket getUserTicketAttachment(String userEmail, Long ticketId) {
        User user = getAuthenticatedUser(userEmail);
        SupportTicket ticket = getTicketOrThrow(ticketId);
        enforceOwnership(ticket, user);
        if (ticket.getAttachmentData() == null || ticket.getAttachmentData().length == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Attachment not found for this ticket");
        }
        return ticket;
    }

    @Transactional
    public SupportTicketDetailResponse addUserReply(String userEmail, Long ticketId, SupportTicketReplyRequest request) {
        User user = getAuthenticatedUser(userEmail);
        SupportTicket ticket = getTicketOrThrow(ticketId);
        enforceOwnership(ticket, user);

        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Closed tickets cannot receive new replies");
        }

        String trimmedMessage = validateRequiredText(request.message(), "Reply message", 4000);

        SupportTicketReply reply = new SupportTicketReply();
        reply.setTicket(ticket);
        reply.setSender(user);
        reply.setSenderRole(Role.USER);
        reply.setMessage(trimmedMessage);
        replyRepository.save(reply);

        ticket.setUpdatedAt(OffsetDateTime.now());
        ticketRepository.save(ticket);

        notifyAdminsOfUserReply(ticket, user);
        publishAdminUserReplyEmail(ticket, user, reply);

        List<SupportTicketReply> replies = replyRepository.findByTicketIdWithSenderOrderByCreatedAtAsc(ticket.getId());
        List<SupportTicketHistory> history = historyRepository.findByTicketIdWithUserOrderByCreatedAtAsc(ticket.getId());
        return mapDetail(ticket, replies, history);
    }

    // =========================================================================
    // ADMIN OPERATIONS
    // =========================================================================

    @Transactional(readOnly = true)
    public SupportStatisticsResponse getAdminStatistics() {
        long total = ticketRepository.count();
        long open = ticketRepository.countByStatus(TicketStatus.OPEN);
        long inProgress = ticketRepository.countByStatus(TicketStatus.IN_PROGRESS);
        long resolved = ticketRepository.countByStatus(TicketStatus.RESOLVED);
        long closed = ticketRepository.countByStatus(TicketStatus.CLOSED);
        long highPriority = ticketRepository.countByPriority(TicketPriority.HIGH);
        return new SupportStatisticsResponse(total, open, inProgress, resolved, closed, highPriority);
    }

    @Transactional(readOnly = true)
    public Page<SupportTicketResponse> getAdminTickets(
            TicketStatus status,
            TicketPriority priority,
            String search,
            Pageable pageable
    ) {
        String normalizedSearch = search == null ? "" : search.trim();
        return ticketRepository.searchAdminTickets(status, priority, normalizedSearch, pageable)
                .map(this::mapSummary);
    }

    @Transactional(readOnly = true)
    public SupportTicketDetailResponse getAdminTicketDetail(Long ticketId) {
        SupportTicket ticket = getTicketOrThrow(ticketId);
        List<SupportTicketReply> replies = replyRepository.findByTicketIdWithSenderOrderByCreatedAtAsc(ticket.getId());
        List<SupportTicketHistory> history = historyRepository.findByTicketIdWithUserOrderByCreatedAtAsc(ticket.getId());
        return mapDetail(ticket, replies, history);
    }

    @Transactional(readOnly = true)
    public SupportTicket getAdminTicketAttachment(Long ticketId) {
        SupportTicket ticket = getTicketOrThrow(ticketId);
        if (ticket.getAttachmentData() == null || ticket.getAttachmentData().length == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Attachment not found for this ticket");
        }
        return ticket;
    }

    @Transactional
    public SupportTicketDetailResponse addAdminReply(String adminEmail, Long ticketId, SupportTicketReplyRequest request) {
        User admin = getAuthenticatedAdmin(adminEmail);
        SupportTicket ticket = getTicketOrThrow(ticketId);

        String trimmedMessage = validateRequiredText(request.message(), "Reply message", 4000);

        SupportTicketReply reply = new SupportTicketReply();
        reply.setTicket(ticket);
        reply.setSender(admin);
        reply.setSenderRole(Role.ADMIN);
        reply.setMessage(trimmedMessage);
        replyRepository.save(reply);

        ticket.setAdminResponse(trimmedMessage);

        boolean transitionedToInProgress = false;
        if (Boolean.TRUE.equals(request.markInProgress()) && ticket.getStatus() == TicketStatus.OPEN) {
            TicketStatus oldStatus = ticket.getStatus();
            ticket.setStatus(TicketStatus.IN_PROGRESS);
            recordHistory(ticket, admin, oldStatus, TicketStatus.IN_PROGRESS, "Moved to In Progress with admin reply.");
            transitionedToInProgress = true;
        }

        ticket.setUpdatedAt(OffsetDateTime.now());
        SupportTicket saved = ticketRepository.save(ticket);

        createUserSupportNotification(
                saved.getUser(),
                saved,
                "SUPPORT_TICKET_REPLY",
                "Support Reply: " + saved.getTicketNumber(),
                "Admin replied to your support ticket " + saved.getTicketNumber() + ": \"" + saved.getSubject() + "\".",
                "/support?ticket=" + saved.getTicketNumber() + "&mode=individual",
                "support_reply_" + saved.getId() + "_" + reply.getId()
        );

        publishAdminReplyEvent(saved, reply);
        if (transitionedToInProgress) {
            publishTicketInProgressEvent(saved);
        }

        List<SupportTicketReply> replies = replyRepository.findByTicketIdWithSenderOrderByCreatedAtAsc(saved.getId());
        List<SupportTicketHistory> history = historyRepository.findByTicketIdWithUserOrderByCreatedAtAsc(saved.getId());
        return mapDetail(saved, replies, history);
    }

    @Transactional
    public SupportTicketDetailResponse updateTicketStatus(
            String adminEmail,
            Long ticketId,
            SupportTicketStatusUpdateRequest request
    ) {
        User admin = getAuthenticatedAdmin(adminEmail);
        SupportTicket ticket = getTicketOrThrow(ticketId);

        TicketStatus newStatus = request.status();
        if (newStatus == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Target status is required");
        }

        TicketStatus oldStatus = ticket.getStatus();
        String trimmedResolution = request.resolutionMessage() != null ? request.resolutionMessage().trim() : null;
        String trimmedNote = request.note() != null ? request.note().trim() : null;

        if (newStatus == TicketStatus.RESOLVED) {
            if (trimmedResolution != null && !trimmedResolution.isEmpty()) {
                ticket.setResolutionMessage(trimmedResolution);
                ticket.setAdminResponse(trimmedResolution);

                SupportTicketReply resolutionReply = new SupportTicketReply();
                resolutionReply.setTicket(ticket);
                resolutionReply.setSender(admin);
                resolutionReply.setSenderRole(Role.ADMIN);
                resolutionReply.setMessage(trimmedResolution);
                replyRepository.save(resolutionReply);
            }
            ticket.setResolvedBy(admin);
            ticket.setResolvedAt(OffsetDateTime.now());
        } else if (trimmedResolution != null && !trimmedResolution.isEmpty()) {
            ticket.setAdminResponse(trimmedResolution);
        }

        ticket.setStatus(newStatus);
        ticket.setUpdatedAt(OffsetDateTime.now());
        SupportTicket saved = ticketRepository.save(ticket);

        String historyNote = trimmedNote != null && !trimmedNote.isEmpty()
                ? trimmedNote
                : (newStatus == TicketStatus.RESOLVED && trimmedResolution != null && !trimmedResolution.isEmpty()
                    ? "Resolved: " + trimmedResolution
                    : "Status changed from " + oldStatus + " to " + newStatus + ".");
        recordHistory(saved, admin, oldStatus, newStatus, historyNote);

        if (newStatus == TicketStatus.RESOLVED) {
            String message = "Your support ticket " + saved.getTicketNumber() + " (" + saved.getSubject() + ") has been resolved.";
            if (saved.getResolutionMessage() != null && !saved.getResolutionMessage().isBlank()) {
                message += " Resolution: " + saved.getResolutionMessage();
            }
            createUserSupportNotification(
                    saved.getUser(),
                    saved,
                    "SUPPORT_TICKET_RESOLVED",
                    "Ticket Resolved: " + saved.getTicketNumber(),
                    message,
                    "/support?ticket=" + saved.getTicketNumber() + "&mode=individual",
                    "support_resolved_" + saved.getId() + "_" + UUID.randomUUID().toString().substring(0, 8)
            );
            if (emailService != null && saved.getUser().getEmail() != null) {
                emailService.sendSupportTicketResolvedEmail(
                        saved.getUser().getEmail(),
                        saved.getUser().getName(),
                        saved.getTicketNumber(),
                        saved.getSubject(),
                        saved.getResolutionMessage()
                );
            }
        } else if (oldStatus != newStatus) {
            createUserSupportNotification(
                    saved.getUser(),
                    saved,
                    "SUPPORT_TICKET_STATUS",
                    "Ticket Status Updated: " + saved.getTicketNumber(),
                    "Support ticket " + saved.getTicketNumber() + " status updated to " + newStatus.name().replace('_', ' ') + ".",
                    "/support?ticket=" + saved.getTicketNumber() + "&mode=individual",
                    "support_status_" + saved.getId() + "_" + newStatus + "_" + UUID.randomUUID().toString().substring(0, 8)
            );
            if (newStatus == TicketStatus.IN_PROGRESS) {
                publishTicketInProgressEvent(saved);
            }
        }
        if (oldStatus != newStatus) {
            publishAdminTicketStatusChangedEmail(saved, admin, oldStatus, newStatus);
        }

        List<SupportTicketReply> replies = replyRepository.findByTicketIdWithSenderOrderByCreatedAtAsc(saved.getId());
        List<SupportTicketHistory> history = historyRepository.findByTicketIdWithUserOrderByCreatedAtAsc(saved.getId());
        return mapDetail(saved, replies, history);
    }

    // =========================================================================
    // HELPERS
    // =========================================================================

    private User getAuthenticatedUser(String email) {
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
    }

    private User getAuthenticatedAdmin(String email) {
        User user = getAuthenticatedUser(email);
        if (user.getRole() != Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin privileges required");
        }
        return user;
    }

    private SupportTicket getTicketOrThrow(Long ticketId) {
        return ticketRepository.findByIdWithUsers(ticketId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Support ticket not found"));
    }

    private void enforceOwnership(SupportTicket ticket, User user) {
        if (!ticket.getUser().getId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have permission to access this ticket");
        }
    }

    private String validateRequiredText(String value, String fieldName, int maxLength) {
        if (value == null || value.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, fieldName + " is required");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    fieldName + " cannot exceed " + maxLength + " characters");
        }
        return trimmed;
    }

    private void applyAttachment(SupportTicket ticket, MultipartFile attachment) {
        if (attachment.getSize() > MAX_ATTACHMENT_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Attachment must not exceed 5 MB");
        }
        String contentType = attachment.getContentType() != null
                ? attachment.getContentType().toLowerCase()
                : "";
        if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Unsupported file type. Allowed formats: PNG, JPG, WEBP, GIF, PDF, TXT");
        }
        try {
            String originalFilename = attachment.getOriginalFilename();
            String safeName = (originalFilename == null || originalFilename.isBlank())
                    ? "attachment"
                    : originalFilename.replaceAll("[^a-zA-Z0-9._-]", "_");
            if (safeName.length() > 200) {
                safeName = safeName.substring(safeName.length() - 200);
            }
            ticket.setAttachmentName(safeName);
            ticket.setAttachmentContentType(contentType);
            ticket.setAttachmentSize(attachment.getSize());
            ticket.setAttachmentData(attachment.getBytes());
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unable to read uploaded attachment");
        }
    }

    private String generateUniqueTicketNumber() {
        String year = String.valueOf(Year.now().getValue());
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder suffix = new StringBuilder(6);
            for (int i = 0; i < 6; i++) {
                suffix.append(TICKET_CHARS.charAt(RANDOM.nextInt(TICKET_CHARS.length())));
            }
            String candidate = "CT-" + year + "-" + suffix;
            if (!ticketRepository.existsByTicketNumber(candidate)) {
                return candidate;
            }
        }
        return "CT-" + year + "-" + System.currentTimeMillis();
    }

    private void recordHistory(
            SupportTicket ticket,
            User actor,
            TicketStatus oldStatus,
            TicketStatus newStatus,
            String note
    ) {
        SupportTicketHistory entry = new SupportTicketHistory();
        entry.setTicket(ticket);
        entry.setChangedBy(actor);
        entry.setOldStatus(oldStatus);
        entry.setNewStatus(newStatus);
        entry.setNote(note);
        historyRepository.save(entry);
    }

    private void notifyAdminsOfNewTicket(SupportTicket ticket, User submitter) {
        try {
            List<User> admins = userRepository.findByRoleAndActiveTrue(Role.ADMIN);
            for (User admin : admins) {
                if (admin.getId().equals(submitter.getId())) continue;
                createUserSupportNotification(
                        admin,
                        ticket,
                        "SUPPORT_TICKET_CREATED",
                        ticket.getPriority() == TicketPriority.HIGH
                                ? "High-Priority Ticket: " + ticket.getTicketNumber()
                                : "New Support Ticket: " + ticket.getTicketNumber(),
                        "New ticket " + ticket.getTicketNumber() + " from " + submitter.getName() + ": " + ticket.getSubject(),
                        "/admin/support",
                        "support_created_" + ticket.getId() + "_admin_" + admin.getId()
                );
            }
        } catch (Exception ex) {
            log.warn("Unable to create admin notification for ticket {}: {}", ticket.getTicketNumber(), ex.getMessage());
        }
    }

    private void notifyAdminsOfUserReply(SupportTicket ticket, User submitter) {
        try {
            List<User> admins = userRepository.findByRoleAndActiveTrue(Role.ADMIN);
            for (User admin : admins) {
                if (admin.getId().equals(submitter.getId())) continue;
                createUserSupportNotification(
                        admin,
                        ticket,
                        "SUPPORT_USER_REPLY",
                        "User Reply on " + ticket.getTicketNumber(),
                        submitter.getName() + " replied on ticket " + ticket.getTicketNumber() + ".",
                        "/admin/support",
                        "support_user_reply_" + ticket.getId() + "_admin_" + admin.getId() + "_" + UUID.randomUUID().toString().substring(0, 8)
                );
            }
        } catch (Exception ex) {
            log.warn("Unable to notify admins of reply on ticket {}: {}", ticket.getTicketNumber(), ex.getMessage());
        }
    }

    private void createUserSupportNotification(User recipient, SupportTicket ticket, String type, String title, String message, String actionUrl, String eventKey) {
        if (recipient == null) return;
        if (eventKey != null && notificationRepository.existsByUserIdAndEventKey(recipient.getId(), eventKey)) {
            return;
        }
        GoalNotification notif = new GoalNotification();
        notif.setUser(recipient);
        notif.setGoal(null);
        notif.setRecipientRole(recipient.getRole() == Role.ADMIN ? "ADMIN" : "USER");
        notif.setCategory("SUPPORT");
        notif.setTitle(title);
        notif.setNotificationType(type);
        notif.setMessage(message);
        notif.setReferenceType("SUPPORT_TICKET");
        notif.setReferenceId(ticket != null ? ticket.getId() : null);
        notif.setActionUrl(actionUrl);
        notif.setEventKey(eventKey);
        notif.setRead(false);
        notificationRepository.save(notif);
    }

    private void publishTicketSubmittedEvent(SupportTicket ticket, User owner) {
        if (eventPublisher == null || owner == null || owner.getEmail() == null || owner.getEmail().isBlank()) {
            return;
        }
        eventPublisher.publishEvent(new SupportTicketSubmittedEvent(
                new EmailService.SupportTicketSubmittedEmailData(
                        owner.getEmail(),
                        owner.getName(),
                        ticket.getTicketNumber(),
                        ticket.getSubject(),
                        ticket.getCategory() != null ? ticket.getCategory().getDisplayName() : null,
                        ticket.getCreatedAt(),
                        owner.getPreferredLanguage()
                )
        ));
    }

    private void publishTicketInProgressEvent(SupportTicket ticket) {
        if (eventPublisher == null || ticket.getUser() == null
                || ticket.getUser().getEmail() == null || ticket.getUser().getEmail().isBlank()) {
            return;
        }
        User owner = ticket.getUser();
        eventPublisher.publishEvent(new SupportTicketInProgressEvent(
                new EmailService.SupportTicketInProgressEmailData(
                        owner.getEmail(),
                        owner.getName(),
                        ticket.getTicketNumber(),
                        ticket.getSubject(),
                        ticket.getUpdatedAt(),
                        owner.getPreferredLanguage()
                )
        ));
    }

    private void publishAdminReplyEvent(SupportTicket ticket, SupportTicketReply reply) {
        if (eventPublisher == null || ticket.getUser() == null
                || ticket.getUser().getEmail() == null || ticket.getUser().getEmail().isBlank()) {
            return;
        }
        User owner = ticket.getUser();
        eventPublisher.publishEvent(new SupportTicketAdminReplyEvent(
                new EmailService.SupportTicketAdminReplyEmailData(
                        owner.getEmail(),
                        owner.getName(),
                        ticket.getTicketNumber(),
                        ticket.getSubject(),
                        reply.getMessage(),
                        reply.getCreatedAt(),
                        owner.getPreferredLanguage()
                )
        ));
    }

    private void publishAdminTicketCreatedEmail(SupportTicket ticket, User submitter) {
        if (eventPublisher == null || ticket == null || submitter == null) {
            return;
        }
        boolean isHighPriority = ticket.getPriority() == TicketPriority.HIGH;
        java.util.Map<String, String> details = new java.util.LinkedHashMap<>();
        details.put("Ticket ID", ticket.getTicketNumber());
        details.put("Subject", ticket.getSubject());
        details.put("Priority", ticket.getPriority() != null ? ticket.getPriority().name() : "MEDIUM");
        details.put("Category", ticket.getCategory() != null ? ticket.getCategory().getDisplayName() : "General");
        details.put("Sender Name", submitter.getName());
        details.put("Sender Email", submitter.getEmail());
        details.put("Status", ticket.getStatus() != null ? ticket.getStatus().name() : "OPEN");

        eventPublisher.publishEvent(new AdminEmailNotificationEvent(
                isHighPriority ? "ADMIN_SUPPORT_TICKET_HIGH_PRIORITY" : "ADMIN_SUPPORT_TICKET_CREATED",
                "SUPPORT",
                isHighPriority ? AdminEmailNotificationEvent.Severity.CRITICAL : AdminEmailNotificationEvent.Severity.INFO,
                "admin_email_support_created_" + ticket.getId(),
                (isHighPriority ? "[HIGH PRIORITY] " : "") + "New Support Ticket [" + ticket.getTicketNumber() + "]",
                isHighPriority ? "High-Priority Support Ticket Raised" : "New Support Ticket Raised",
                submitter.getName() + " submitted a new support ticket: \"" + ticket.getSubject() + "\".",
                details,
                "Open Admin Support Center",
                "/admin/support",
                isHighPriority
                        ? "This ticket is marked HIGH priority and requires prompt administrator attention."
                        : "Sign in to the Admin Support Center to review and respond.",
                ticket.getCreatedAt() != null ? ticket.getCreatedAt() : OffsetDateTime.now()
        ));
    }

    private void publishAdminUserReplyEmail(SupportTicket ticket, User submitter, SupportTicketReply reply) {
        if (eventPublisher == null || ticket == null || submitter == null || reply == null) {
            return;
        }
        String preview = reply.getMessage() != null && reply.getMessage().length() > 300
                ? reply.getMessage().substring(0, 297) + "..."
                : (reply.getMessage() != null ? reply.getMessage() : "");
        java.util.Map<String, String> details = new java.util.LinkedHashMap<>();
        details.put("Ticket ID", ticket.getTicketNumber());
        details.put("Subject", ticket.getSubject());
        details.put("Priority", ticket.getPriority() != null ? ticket.getPriority().name() : "MEDIUM");
        details.put("Sender Name", submitter.getName());
        details.put("Sender Email", submitter.getEmail());
        details.put("Reply Preview", preview);

        eventPublisher.publishEvent(new AdminEmailNotificationEvent(
                "ADMIN_SUPPORT_USER_REPLY",
                "SUPPORT",
                AdminEmailNotificationEvent.Severity.WARNING,
                "admin_email_support_reply_" + ticket.getId() + "_" + reply.getId(),
                "New User Reply on Ticket [" + ticket.getTicketNumber() + "]",
                "New Reply Received from User",
                submitter.getName() + " posted a new reply on support ticket " + ticket.getTicketNumber() + ".",
                details,
                "Respond in Support Center",
                "/admin/support",
                "Please review the user's message and reply via the Admin Support Center.",
                reply.getCreatedAt() != null ? reply.getCreatedAt() : OffsetDateTime.now()
        ));
    }

    private void publishAdminTicketStatusChangedEmail(
            SupportTicket ticket, User actor, TicketStatus oldStatus, TicketStatus newStatus) {
        if (eventPublisher == null || ticket == null || oldStatus == newStatus) {
            return;
        }
        java.util.Map<String, String> details = new java.util.LinkedHashMap<>();
        details.put("Ticket ID", ticket.getTicketNumber());
        details.put("Subject", ticket.getSubject());
        details.put("Priority", ticket.getPriority() != null ? ticket.getPriority().name() : "MEDIUM");
        details.put("Previous Status", oldStatus != null ? oldStatus.name() : "-");
        details.put("New Status", newStatus != null ? newStatus.name() : "-");
        details.put("Updated By", actor != null ? actor.getEmail() : "System");

        boolean needsAttention = newStatus == TicketStatus.OPEN || newStatus == TicketStatus.IN_PROGRESS;
        eventPublisher.publishEvent(new AdminEmailNotificationEvent(
                "ADMIN_SUPPORT_STATUS_CHANGED",
                "SUPPORT",
                needsAttention ? AdminEmailNotificationEvent.Severity.WARNING : AdminEmailNotificationEvent.Severity.INFO,
                "admin_email_support_status_" + ticket.getId() + "_" + oldStatus + "_" + newStatus,
                "Support Ticket Status Changed [" + ticket.getTicketNumber() + "]",
                "Support Ticket Status Updated",
                "Ticket " + ticket.getTicketNumber() + " moved from " + oldStatus + " to " + newStatus + ".",
                details,
                "View Ticket in Support Center",
                "/admin/support",
                null,
                OffsetDateTime.now()
        ));
    }

    private SupportTicketResponse mapSummary(SupportTicket t) {
        String desc = t.getDescription() != null ? t.getDescription() : "";
        String preview = desc.length() > 160 ? desc.substring(0, 157) + "..." : desc;

        return new SupportTicketResponse(
                t.getId(),
                t.getTicketNumber(),
                t.getUser().getId(),
                t.getUser().getName(),
                t.getUser().getEmail(),
                t.getSubject(),
                t.getCategory(),
                t.getCategory().getDisplayName(),
                t.getPriority(),
                preview,
                t.getStatus(),
                t.getAttachmentName() != null && !t.getAttachmentName().isBlank(),
                t.getAttachmentName(),
                t.getAdminResponse(),
                t.getResolutionMessage(),
                t.getResolvedBy() != null ? t.getResolvedBy().getName() : null,
                t.getCreatedAt(),
                t.getUpdatedAt(),
                t.getResolvedAt()
        );
    }

    private SupportTicketDetailResponse mapDetail(
            SupportTicket t,
            List<SupportTicketReply> replies,
            List<SupportTicketHistory> history
    ) {
        List<SupportTicketReplyResponse> replyDTOs = replies.stream()
                .map(r -> new SupportTicketReplyResponse(
                        r.getId(),
                        r.getSender().getId(),
                        r.getSender().getName(),
                        r.getSender().getEmail(),
                        r.getSenderRole().name(),
                        r.getMessage(),
                        r.getCreatedAt()
                ))
                .toList();

        List<SupportTicketHistoryResponse> historyDTOs = history.stream()
                .map(h -> new SupportTicketHistoryResponse(
                        h.getId(),
                        h.getOldStatus() != null ? h.getOldStatus().name() : null,
                        h.getNewStatus().name(),
                        h.getChangedBy() != null ? h.getChangedBy().getName() : "System",
                        h.getChangedBy() != null ? h.getChangedBy().getRole().name() : "SYSTEM",
                        h.getNote(),
                        h.getCreatedAt()
                ))
                .toList();

        return new SupportTicketDetailResponse(
                t.getId(),
                t.getTicketNumber(),
                t.getUser().getId(),
                t.getUser().getName(),
                t.getUser().getEmail(),
                t.getSubject(),
                t.getCategory(),
                t.getCategory().getDisplayName(),
                t.getPriority(),
                t.getDescription(),
                t.getStatus(),
                t.getAttachmentName() != null && !t.getAttachmentName().isBlank(),
                t.getAttachmentName(),
                t.getAttachmentContentType(),
                t.getAttachmentSize(),
                t.getAdminResponse(),
                t.getResolutionMessage(),
                t.getResolvedBy() != null ? t.getResolvedBy().getId() : null,
                t.getResolvedBy() != null ? t.getResolvedBy().getName() : null,
                t.getCreatedAt(),
                t.getUpdatedAt(),
                t.getResolvedAt(),
                replyDTOs,
                historyDTOs
        );
    }
}
