package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.OrganizationAuditLogResponse;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.OrganizationAuditLog;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.OrganizationAuditAction;
import com.carbon.carbondet.repository.OrganizationAuditLogRepository;
import com.carbon.carbondet.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class OrganizationAuditService {

    private final OrganizationAuditLogRepository auditLogRepository;
    private final UserRepository userRepository;

    public OrganizationAuditService(
            OrganizationAuditLogRepository auditLogRepository,
            UserRepository userRepository) {
        this.auditLogRepository = auditLogRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public void recordSystemAction(
            Organization organization,
            OrganizationAuditAction actionType,
            String actorEmail,
            String summary) {
        OrganizationAuditLog entry = new OrganizationAuditLog();
        entry.setOrganization(organization);
        entry.setActorEmail(actorEmail);
        entry.setActionType(actionType);
        entry.setSummary(summary);
        auditLogRepository.save(entry);
    }

    @Transactional
    public void recordAdminAction(
            Organization organization,
            String adminEmail,
            OrganizationAuditAction actionType,
            String summary) {
        User admin = (adminEmail == null || adminEmail.isBlank())
                ? null
                : userRepository.findByEmail(adminEmail.trim()).orElse(null);

        OrganizationAuditLog entry = new OrganizationAuditLog();
        entry.setOrganization(organization);
        entry.setActorAdmin(admin);
        entry.setActorEmail(admin != null ? admin.getEmail() : adminEmail);
        entry.setActionType(actionType);
        entry.setSummary(summary);
        auditLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public List<OrganizationAuditLogResponse> getOrganizationAuditLogs(Long organizationId) {
        return auditLogRepository.findAllByOrganizationIdOrderByCreatedAtDescIdDesc(organizationId)
                .stream()
                .map(entry -> new OrganizationAuditLogResponse(
                        entry.getId(),
                        organizationId,
                        entry.getActorAdmin() != null ? entry.getActorAdmin().getId() : null,
                        entry.getActorEmail(),
                        entry.getActionType().name(),
                        entry.getSummary(),
                        entry.getCreatedAt()
                ))
                .toList();
    }
}
