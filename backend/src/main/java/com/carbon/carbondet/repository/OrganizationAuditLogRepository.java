package com.carbon.carbondet.repository;

import com.carbon.carbondet.entity.OrganizationAuditLog;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OrganizationAuditLogRepository extends JpaRepository<OrganizationAuditLog, Long> {

    List<OrganizationAuditLog> findAllByOrganizationIdOrderByCreatedAtDescIdDesc(Long organizationId);

    @Query("""
            SELECT l FROM OrganizationAuditLog l
            JOIN FETCH l.organization
            WHERE l.actorAdmin.id = :adminId
            ORDER BY l.createdAt DESC, l.id DESC
            """)
    List<OrganizationAuditLog> findRecentByActorAdminId(@Param("adminId") Long adminId, Pageable pageable);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM OrganizationAuditLog l WHERE l.organization.id = :orgId")
    void deleteAllByOrganizationId(@Param("orgId") Long orgId);
}
