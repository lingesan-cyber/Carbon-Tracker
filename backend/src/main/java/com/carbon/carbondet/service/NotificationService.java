package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.NotificationPageResponse;
import com.carbon.carbondet.dto.NotificationResponse;
import com.carbon.carbondet.entity.Goal;
import com.carbon.carbondet.entity.GoalNotification;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.GoalNotificationRepository;
import com.carbon.carbondet.repository.OrganizationRepository;
import com.carbon.carbondet.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final GoalNotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate requiresNewTemplate;
    private final AtomicBoolean cleanupRunning = new AtomicBoolean(false);

    @Value("${carbon.notifications.retention-days:7}")
    private int retentionDays = 7;

    @PersistenceContext
    private EntityManager entityManager;

    @Autowired
    public NotificationService(
            GoalNotificationRepository notificationRepository,
            UserRepository userRepository,
            OrganizationRepository organizationRepository,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.objectMapper = objectMapper;
        this.requiresNewTemplate = new TransactionTemplate(transactionManager);
        this.requiresNewTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // =========================================================================
    // ROLE-SCOPED READ & MARK-READ APIs
    // =========================================================================

    @Transactional(readOnly = true)
    public NotificationPageResponse getUserNotifications(String email, boolean unreadOnly, int page, int size) {
        User user = requireUserWithRole(email, Role.USER);
        PageRequest pageable = PageRequest.of(Math.max(0, page), clampSize(size));
        Page<GoalNotification> result = notificationRepository.findPageByUserIdAndRecipientRole(
                user.getId(), "USER", unreadOnly, pageable);
        long unreadCount = notificationRepository.countByUserIdAndRecipientRoleAndIsReadFalse(user.getId(), "USER");
        return toPageResponse(result, unreadCount);
    }

    @Transactional(readOnly = true)
    public long getUserUnreadCount(String email) {
        User user = requireUserWithRole(email, Role.USER);
        return notificationRepository.countByUserIdAndRecipientRoleAndIsReadFalse(user.getId(), "USER");
    }

    @Transactional
    public NotificationResponse markUserNotificationRead(String email, Long notificationId) {
        User user = requireUserWithRole(email, Role.USER);
        GoalNotification notif = requireOwnedUserNotification(notificationId, user.getId(), "USER");
        if (!notif.isRead()) {
            OffsetDateTime now = OffsetDateTime.now();
            notificationRepository.markAsReadForUserAndRole(notificationId, user.getId(), "USER", now);
            notif.setRead(true);
            notif.setReadAt(now);
        }
        return toResponse(notif);
    }

    @Transactional
    public void markAllUserNotificationsRead(String email) {
        User user = requireUserWithRole(email, Role.USER);
        notificationRepository.markAllAsReadForUserAndRole(user.getId(), "USER", OffsetDateTime.now());
    }

    @Transactional(readOnly = true)
    public NotificationPageResponse getAdminNotifications(String email, boolean unreadOnly, int page, int size) {
        User admin = requireUserWithRole(email, Role.ADMIN);
        PageRequest pageable = PageRequest.of(Math.max(0, page), clampSize(size));
        Page<GoalNotification> result = notificationRepository.findPageByUserIdAndRecipientRole(
                admin.getId(), "ADMIN", unreadOnly, pageable);
        long unreadCount = notificationRepository.countByUserIdAndRecipientRoleAndIsReadFalse(admin.getId(), "ADMIN");
        return toPageResponse(result, unreadCount);
    }

    @Transactional(readOnly = true)
    public long getAdminUnreadCount(String email) {
        User admin = requireUserWithRole(email, Role.ADMIN);
        return notificationRepository.countByUserIdAndRecipientRoleAndIsReadFalse(admin.getId(), "ADMIN");
    }

    @Transactional
    public NotificationResponse markAdminNotificationRead(String email, Long notificationId) {
        User admin = requireUserWithRole(email, Role.ADMIN);
        GoalNotification notif = requireOwnedUserNotification(notificationId, admin.getId(), "ADMIN");
        if (!notif.isRead()) {
            OffsetDateTime now = OffsetDateTime.now();
            notificationRepository.markAsReadForUserAndRole(notificationId, admin.getId(), "ADMIN", now);
            notif.setRead(true);
            notif.setReadAt(now);
        }
        return toResponse(notif);
    }

    @Transactional
    public void markAllAdminNotificationsRead(String email) {
        User admin = requireUserWithRole(email, Role.ADMIN);
        notificationRepository.markAllAsReadForUserAndRole(admin.getId(), "ADMIN", OffsetDateTime.now());
    }

    @Transactional(readOnly = true)
    public NotificationPageResponse getOrganizationNotifications(String orgEmail, boolean unreadOnly, int page, int size) {
        Organization org = requireOrganization(orgEmail);
        PageRequest pageable = PageRequest.of(Math.max(0, page), clampSize(size));
        Page<GoalNotification> result = notificationRepository.findPageByOrganizationId(org.getId(), unreadOnly, pageable);
        long unreadCount = notificationRepository.countByOrganizationIdAndRecipientRoleAndIsReadFalse(org.getId(), "ORGANIZATION");
        return toPageResponse(result, unreadCount);
    }

    @Transactional(readOnly = true)
    public long getOrganizationUnreadCount(String orgEmail) {
        Organization org = requireOrganization(orgEmail);
        return notificationRepository.countByOrganizationIdAndRecipientRoleAndIsReadFalse(org.getId(), "ORGANIZATION");
    }

    @Transactional
    public NotificationResponse markOrganizationNotificationRead(String orgEmail, Long notificationId) {
        Organization org = requireOrganization(orgEmail);
        GoalNotification notif = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found"));
        if (notif.getOrganization() == null
                || !notif.getOrganization().getId().equals(org.getId())
                || !"ORGANIZATION".equals(notif.getRecipientRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have permission to access this notification");
        }
        if (!notif.isRead()) {
            OffsetDateTime now = OffsetDateTime.now();
            notificationRepository.markAsReadForOrganization(notificationId, org.getId(), now);
            notif.setRead(true);
            notif.setReadAt(now);
        }
        return toResponse(notif);
    }

    @Transactional
    public void markAllOrganizationNotificationsRead(String orgEmail) {
        Organization org = requireOrganization(orgEmail);
        notificationRepository.markAllAsReadForOrganization(org.getId(), OffsetDateTime.now());
    }

    // =========================================================================
    // DEDUPLICATED CREATION HELPERS (AFTER-COMMIT + SAFE REQUIRES_NEW)
    // =========================================================================

    public void notifyUser(
            User user,
            Goal goal,
            String category,
            String notificationType,
            String title,
            String message,
            String translationKey,
            Map<String, Object> translationParams,
            String referenceType,
            Long referenceId,
            String actionUrl,
            String eventKey
    ) {
        if (user == null || user.getId() == null) {
            return;
        }
        final Long userId = user.getId();
        final Long goalId = goal != null ? goal.getId() : null;
        final String recipientRole = user.getRole() == Role.ADMIN ? "ADMIN" : "USER";
        final String resolvedCategory = category != null ? category : "GENERAL";
        final String paramsJson = serializeParams(translationParams);

        dispatchAfterCommitOrNow(() -> requiresNewTemplate.executeWithoutResult(status -> {
            if (eventKey != null && notificationRepository.existsByUserIdAndEventKey(userId, eventKey)) {
                return;
            }
            try {
                GoalNotification notif = new GoalNotification();
                notif.setUser(entityManager.getReference(User.class, userId));
                if (goalId != null) {
                    notif.setGoal(entityManager.getReference(Goal.class, goalId));
                }
                notif.setRecipientRole(recipientRole);
                notif.setCategory(resolvedCategory);
                notif.setNotificationType(notificationType);
                notif.setTitle(title);
                notif.setMessage(message);
                notif.setTranslationKey(translationKey);
                notif.setTranslationParams(paramsJson);
                notif.setReferenceType(referenceType);
                notif.setReferenceId(referenceId);
                notif.setActionUrl(actionUrl);
                notif.setEventKey(eventKey);
                notif.setRead(false);
                notificationRepository.saveAndFlush(notif);
            } catch (DataIntegrityViolationException ex) {
                log.debug("Skipped duplicate user notification for user {} and eventKey {}", userId, eventKey);
            } catch (Exception ex) {
                log.warn("Unable to save notification for user {} (key={}): {}", userId, eventKey, ex.getMessage());
            }
        }));
    }

    public void notifyAdmins(
            String category,
            String notificationType,
            String title,
            String message,
            String translationKey,
            Map<String, Object> translationParams,
            String referenceType,
            Long referenceId,
            String actionUrl,
            String eventKeyPrefix
    ) {
        final String resolvedCategory = category != null ? category : "SYSTEM";
        final String paramsJson = serializeParams(translationParams);

        dispatchAfterCommitOrNow(() -> requiresNewTemplate.executeWithoutResult(status -> {
            List<User> admins = userRepository.findByRoleAndActiveTrue(Role.ADMIN);
            for (User admin : admins) {
                if (!shouldDeliverAdminInAppNotification(admin, resolvedCategory, notificationType)) {
                    continue;
                }
                String key = eventKeyPrefix != null ? eventKeyPrefix + "_admin_" + admin.getId() : null;
                if (key != null && notificationRepository.existsByUserIdAndEventKey(admin.getId(), key)) {
                    continue;
                }
                try {
                    GoalNotification notif = new GoalNotification();
                    notif.setUser(entityManager.getReference(User.class, admin.getId()));
                    notif.setRecipientRole("ADMIN");
                    notif.setCategory(resolvedCategory);
                    notif.setNotificationType(notificationType);
                    notif.setTitle(title);
                    notif.setMessage(message);
                    notif.setTranslationKey(translationKey);
                    notif.setTranslationParams(paramsJson);
                    notif.setReferenceType(referenceType);
                    notif.setReferenceId(referenceId);
                    notif.setActionUrl(actionUrl);
                    notif.setEventKey(key);
                    notif.setRead(false);
                    notificationRepository.saveAndFlush(notif);
                } catch (DataIntegrityViolationException ex) {
                    log.debug("Skipped duplicate admin notification for admin {} and eventKey {}", admin.getId(), key);
                } catch (Exception ex) {
                    log.warn("Unable to save admin notification for admin {}: {}", admin.getId(), ex.getMessage());
                }
            }
        }));
    }

    public void notifyOrganization(
            Organization org,
            String category,
            String notificationType,
            String title,
            String message,
            String translationKey,
            Map<String, Object> translationParams,
            String referenceType,
            Long referenceId,
            String actionUrl,
            String eventKey
    ) {
        if (org == null || org.getId() == null) {
            return;
        }
        final Long orgId = org.getId();
        final String resolvedCategory = category != null ? category : "ORGANIZATION";
        final String paramsJson = serializeParams(translationParams);

        dispatchAfterCommitOrNow(() -> requiresNewTemplate.executeWithoutResult(status -> {
            if (eventKey != null && notificationRepository.existsByOrganizationIdAndEventKey(orgId, eventKey)) {
                return;
            }
            try {
                GoalNotification notif = new GoalNotification();
                notif.setOrganization(entityManager.getReference(Organization.class, orgId));
                notif.setRecipientRole("ORGANIZATION");
                notif.setCategory(resolvedCategory);
                notif.setNotificationType(notificationType);
                notif.setTitle(title);
                notif.setMessage(message);
                notif.setTranslationKey(translationKey);
                notif.setTranslationParams(paramsJson);
                notif.setReferenceType(referenceType);
                notif.setReferenceId(referenceId);
                notif.setActionUrl(actionUrl);
                notif.setEventKey(eventKey);
                notif.setRead(false);
                notificationRepository.saveAndFlush(notif);
            } catch (DataIntegrityViolationException ex) {
                log.debug("Skipped duplicate organization notification for org {} and eventKey {}", orgId, eventKey);
            } catch (Exception ex) {
                log.warn("Unable to save organization notification for org {} (key={}): {}", orgId, eventKey, ex.getMessage());
            }
        }));
    }

    private void dispatchAfterCommitOrNow(Runnable task) {
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    task.run();
                }
            });
        } else {
            task.run();
        }
    }

    // =========================================================================
    // HELPERS
    // =========================================================================

    private User requireUserWithRole(String email, Role expectedRole) {
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        User user = userRepository.findByEmail(email.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
        if (user.getRole() != expectedRole) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied for this account role");
        }
        return user;
    }

    private Organization requireOrganization(String orgEmail) {
        if (orgEmail == null || orgEmail.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return organizationRepository.findByEmailIgnoreCase(orgEmail.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated organization not found"));
    }

    private GoalNotification requireOwnedUserNotification(Long notificationId, Long userId, String recipientRole) {
        GoalNotification notif = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found"));
        if (notif.getUser() == null
                || !notif.getUser().getId().equals(userId)
                || !recipientRole.equals(notif.getRecipientRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have permission to access this notification");
        }
        return notif;
    }

    private NotificationPageResponse toPageResponse(Page<GoalNotification> page, long unreadCount) {
        List<NotificationResponse> items = page.getContent().stream().map(this::toResponse).toList();
        return new NotificationPageResponse(
                items,
                unreadCount,
                page.getTotalElements(),
                page.getTotalPages(),
                page.getNumber(),
                page.getSize()
        );
    }

    private NotificationResponse toResponse(GoalNotification n) {
        Long goalId = n.getGoal() != null ? n.getGoal().getId() : null;
        String goalTitle = n.getGoal() != null ? n.getGoal().getTitle() : null;
        String title = n.getTitle();
        if (title == null || title.isBlank()) {
            title = n.getNotificationType() != null && n.getNotificationType().startsWith("SUPPORT_")
                    ? "Customer Support"
                    : (goalTitle != null ? goalTitle : "Carbon Tracker");
        }
        return new NotificationResponse(
                n.getId(),
                title,
                n.getMessage(),
                n.getCategory(),
                n.getNotificationType(),
                n.getRecipientRole(),
                n.getReferenceType(),
                n.getReferenceId(),
                n.getActionUrl(),
                n.getTranslationKey(),
                deserializeParams(n.getTranslationParams()),
                goalId,
                goalTitle,
                n.isRead(),
                n.getCreatedAt(),
                n.getReadAt()
        );
    }

    private String serializeParams(Map<String, Object> params) {
        if (params == null || params.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(params);
        } catch (Exception ex) {
            return null;
        }
    }

    private Map<String, Object> deserializeParams(String raw) {
        if (raw == null || raw.isBlank()) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(raw, MAP_TYPE);
        } catch (Exception ex) {
            return Collections.emptyMap();
        }
    }

    private boolean shouldDeliverAdminInAppNotification(User admin, String category, String notificationType) {
        if ("SECURITY".equalsIgnoreCase(category) || "ACCOUNT_SECURITY".equalsIgnoreCase(notificationType)) {
            return true;
        }
        if (!admin.isAdminInAppNotifications()) {
            return false;
        }
        if ("SUPPORT".equalsIgnoreCase(category)) {
            return admin.isAdminSupportTicketNotifications();
        }
        if ("ORGANIZATION_VERIFICATION".equalsIgnoreCase(category)
                || "ORGANIZATIONS".equalsIgnoreCase(category)
                || (notificationType != null && notificationType.toUpperCase().startsWith("ADMIN_ORG_"))) {
            return admin.isAdminOrgVerificationNotifications();
        }
        return true;
    }

    private int clampSize(int size) {
        if (size <= 0) return 20;
        return Math.min(size, 100);
    }

    // =========================================================================
    // SCHEDULED 7-DAY RETENTION CLEANUP (ALL ROLES & NOTIFICATION TYPES)
    // =========================================================================

    /**
     * Automatically deletes in-app notifications strictly older than the configured retention period
     * (default: 7 days) once daily at 02:30 AM UTC across USER, ADMIN, and ORGANIZATION accounts.
     * Notifications within the 7-day window and all non-notification records remain untouched.
     */
    @Scheduled(
            cron = "${carbon.notifications.retention-cron:0 30 2 * * ?}",
            zone = "${carbon.notifications.retention-zone:UTC}"
    )
    public int cleanupExpiredNotifications() {
        return cleanupExpiredNotifications(OffsetDateTime.now(ZoneOffset.UTC));
    }

    int cleanupExpiredNotifications(OffsetDateTime referenceUtcNow) {
        if (!cleanupRunning.compareAndSet(false, true)) {
            log.warn("Skipped overlapping notification retention cleanup execution because a previous run is still active.");
            return 0;
        }

        try {
            int effectiveRetentionDays = Math.max(1, retentionDays);
            OffsetDateTime cutoff = referenceUtcNow.withOffsetSameInstant(ZoneOffset.UTC).minusDays(effectiveRetentionDays);

            Integer deletedCount = requiresNewTemplate.execute(
                    status -> notificationRepository.deleteByCreatedAtBefore(cutoff)
            );
            int deleted = deletedCount != null ? deletedCount : 0;

            if (deleted > 0) {
                log.info("Notification retention cleanup completed: deleted {} expired notification(s) older than {} days (cutoff={} UTC).",
                        deleted, effectiveRetentionDays, cutoff);
            } else {
                log.debug("Notification retention cleanup completed: 0 expired notifications older than {} days (cutoff={} UTC).",
                        effectiveRetentionDays, cutoff);
            }
            return deleted;
        } catch (Exception ex) {
            log.error("Notification retention cleanup failed: {}", ex.getMessage(), ex);
            return 0;
        } finally {
            cleanupRunning.set(false);
        }
    }
}
