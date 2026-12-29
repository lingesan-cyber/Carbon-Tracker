package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.AdminOrganizationDeleteResponse;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.OrganizationDocument;
import com.carbon.carbondet.entity.OrganizationEmployee;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.event.AdminEmailNotificationEvent;
import com.carbon.carbondet.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Objects;

/**
 * Coordinates transactional permanent deletion of an organization and all
 * organization-owned and employee-owned dependent records in strict FK order.
 */
@Service
public class OrganizationDeletionService {

    private static final Logger log = LoggerFactory.getLogger(OrganizationDeletionService.class);

    private final OrganizationRepository organizationRepository;
    private final OrganizationEmployeeRepository employeeRepository;
    private final OrganizationAuditLogRepository auditLogRepository;
    private final OrganizationDocumentRepository documentRepository;
    private final OrganizationVerificationHistoryRepository verificationHistoryRepository;
    private final OrganizationPasswordResetTokenRepository orgPasswordResetTokenRepository;
    private final GoalNotificationRepository goalNotificationRepository;
    private final WeeklyGoalProgressRepository weeklyGoalProgressRepository;
    private final GoalRepository goalRepository;
    private final ActivityLogRepository activityLogRepository;
    private final UserBadgeRepository userBadgeRepository;
    private final RecommendationHistoryRepository recommendationHistoryRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final SupportTicketHistoryRepository supportTicketHistoryRepository;
    private final SupportTicketReplyRepository supportTicketReplyRepository;
    private final SupportTicketRepository supportTicketRepository;
    private final UserRepository userRepository;
    private final OrganizationDocumentStorageService documentStorageService;
    private final OrganizationProfileService organizationProfileService;
    private final CacheInvalidationService cacheInvalidationService;
    private org.springframework.context.ApplicationEventPublisher eventPublisher;

    @Autowired(required = false)
    public void setEventPublisher(org.springframework.context.ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    @Autowired
    public OrganizationDeletionService(
            OrganizationRepository organizationRepository,
            OrganizationEmployeeRepository employeeRepository,
            OrganizationAuditLogRepository auditLogRepository,
            OrganizationDocumentRepository documentRepository,
            OrganizationVerificationHistoryRepository verificationHistoryRepository,
            OrganizationPasswordResetTokenRepository orgPasswordResetTokenRepository,
            GoalNotificationRepository goalNotificationRepository,
            WeeklyGoalProgressRepository weeklyGoalProgressRepository,
            GoalRepository goalRepository,
            ActivityLogRepository activityLogRepository,
            UserBadgeRepository userBadgeRepository,
            RecommendationHistoryRepository recommendationHistoryRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            SupportTicketHistoryRepository supportTicketHistoryRepository,
            SupportTicketReplyRepository supportTicketReplyRepository,
            SupportTicketRepository supportTicketRepository,
            UserRepository userRepository,
            @Autowired(required = false) OrganizationDocumentStorageService documentStorageService,
            @Autowired(required = false) OrganizationProfileService organizationProfileService,
            @Autowired(required = false) CacheInvalidationService cacheInvalidationService) {
        this.organizationRepository = organizationRepository;
        this.employeeRepository = employeeRepository;
        this.auditLogRepository = auditLogRepository;
        this.documentRepository = documentRepository;
        this.verificationHistoryRepository = verificationHistoryRepository;
        this.orgPasswordResetTokenRepository = orgPasswordResetTokenRepository;
        this.goalNotificationRepository = goalNotificationRepository;
        this.weeklyGoalProgressRepository = weeklyGoalProgressRepository;
        this.goalRepository = goalRepository;
        this.activityLogRepository = activityLogRepository;
        this.userBadgeRepository = userBadgeRepository;
        this.recommendationHistoryRepository = recommendationHistoryRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.supportTicketHistoryRepository = supportTicketHistoryRepository;
        this.supportTicketReplyRepository = supportTicketReplyRepository;
        this.supportTicketRepository = supportTicketRepository;
        this.userRepository = userRepository;
        this.documentStorageService = documentStorageService;
        this.organizationProfileService = organizationProfileService;
        this.cacheInvalidationService = cacheInvalidationService;
    }

    @Transactional
    public AdminOrganizationDeleteResponse permanentlyDeleteOrganization(Long organizationId, String adminEmail) {
        Organization org = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found"));

        String orgName = org.getOrganizationName();
        String orgEmail = org.getEmail();
        String logoFileName = org.getLogoFileName();

        List<String> documentStorageKeys = documentRepository
                .findAllByOrganizationIdOrderByUploadedAtAscIdAsc(organizationId)
                .stream()
                .map(OrganizationDocument::getStorageKey)
                .filter(Objects::nonNull)
                .toList();

        List<OrganizationEmployee> employees = employeeRepository.findAllByOrganizationId(organizationId);
        for (OrganizationEmployee employee : employees) {
            User linkedUser = employee.getUser();
            if (linkedUser != null && linkedUser.getRole() == Role.ADMIN) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Cannot delete an organization linked to an administrator account");
            }
        }

        List<Long> employeeUserIds = employees.stream()
                .map(OrganizationEmployee::getUser)
                .filter(Objects::nonNull)
                .map(User::getId)
                .distinct()
                .toList();

        List<String> employeeEmails = employees.stream()
                .map(OrganizationEmployee::getUser)
                .filter(Objects::nonNull)
                .map(User::getEmail)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        // 1. Delete employee-owned dependent records before removing memberships and user accounts.
        if (!employeeUserIds.isEmpty()) {
            goalNotificationRepository.deleteAllByGoalUserIdIn(employeeUserIds);
            goalNotificationRepository.deleteAllByUserIdIn(employeeUserIds);
            weeklyGoalProgressRepository.deleteAllByGoalUserIdIn(employeeUserIds);
            goalRepository.deleteAllByUserIdIn(employeeUserIds);
            activityLogRepository.deleteAllByUserIdIn(employeeUserIds);
            userBadgeRepository.deleteAllByUserIdIn(employeeUserIds);
            recommendationHistoryRepository.deleteAllByUserIdIn(employeeUserIds);
            passwordResetTokenRepository.deleteAllByUserIdIn(employeeUserIds);

            supportTicketHistoryRepository.deleteAllByTicketUserIdIn(employeeUserIds);
            supportTicketHistoryRepository.clearChangedByForUserIds(employeeUserIds);
            supportTicketReplyRepository.deleteAllByTicketUserIdOrSenderIdIn(employeeUserIds);
            supportTicketRepository.clearResolvedByForUserIds(employeeUserIds);
            supportTicketRepository.deleteAllByUserIdIn(employeeUserIds);
        }

        // 2. Delete organization-employee memberships, then the linked employee user accounts.
        employeeRepository.deleteAllByOrganizationId(organizationId);
        if (!employeeUserIds.isEmpty()) {
            userRepository.deleteAllByIdIn(employeeUserIds);
        }

        // 3. Delete organization-owned dependent records (including RESTRICT audit logs).
        goalNotificationRepository.deleteAllByOrganizationId(organizationId);
        documentRepository.deleteAllByOrganizationId(organizationId);
        verificationHistoryRepository.deleteAllByOrganizationId(organizationId);
        orgPasswordResetTokenRepository.deleteAllByOrganizationId(organizationId);
        auditLogRepository.deleteAllByOrganizationId(organizationId);

        // 4. Delete the organization row itself.
        int deletedOrgs = organizationRepository.deleteByIdDirect(organizationId);
        if (deletedOrgs == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found");
        }

        log.info("Admin {} permanently deleted organization id={} ({}), removing {} linked employee account(s)",
                adminEmail, organizationId, orgEmail, employeeUserIds.size());

        if (eventPublisher != null) {
            eventPublisher.publishEvent(new AdminEmailNotificationEvent(
                    "ADMIN_ORG_DELETED",
                    "SECURITY",
                    AdminEmailNotificationEvent.Severity.CRITICAL,
                    "admin_email_org_deleted_" + organizationId,
                    "Organization Permanently Deleted — " + orgName,
                    "Organization Permanently Deleted",
                    "Administrator " + adminEmail + " permanently deleted " + orgName + " and " + employeeUserIds.size() + " linked employee account(s).",
                    java.util.Map.of(
                            "Organization Name", orgName != null ? orgName : "-",
                            "Organization Email", orgEmail != null ? orgEmail : "-",
                            "Organization ID", String.valueOf(organizationId),
                            "Deleted Employees", String.valueOf(employeeUserIds.size()),
                            "Deleted By", adminEmail != null ? adminEmail : "-"
                    ),
                    "Open Organization Management",
                    "/admin/organizations",
                    "This permanent deletion cannot be undone. Review this alert if unauthorized.",
                    java.time.OffsetDateTime.now()
            ));
        }

        // 5. Perform filesystem and Redis cache cleanup only after transaction commits.
        runAfterCommit(() -> {
            if (documentStorageService != null && !documentStorageKeys.isEmpty()) {
                documentStorageService.deleteStoredDocumentsQuietly(documentStorageKeys);
            }
            if (organizationProfileService != null && logoFileName != null && !logoFileName.isBlank()) {
                organizationProfileService.deleteStoredLogoFileQuietly(logoFileName);
            }
            if (cacheInvalidationService != null) {
                for (String empEmail : employeeEmails) {
                    cacheInvalidationService.evictEmailMapping(empEmail);
                }
                for (Long empUserId : employeeUserIds) {
                    cacheInvalidationService.performEviction(empUserId);
                }
                if (employeeUserIds.isEmpty()) {
                    cacheInvalidationService.evictLeaderboardCache();
                }
            }
        });

        return new AdminOrganizationDeleteResponse(
                organizationId,
                orgName,
                orgEmail,
                employeeUserIds.size(),
                String.format("Organization '%s' and %d associated employee account(s) were permanently deleted.",
                        orgName, employeeUserIds.size())
        );
    }

    private void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
