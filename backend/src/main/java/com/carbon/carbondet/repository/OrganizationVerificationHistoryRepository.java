package com.carbon.carbondet.repository;

import com.carbon.carbondet.entity.OrganizationVerificationHistory;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OrganizationVerificationHistoryRepository extends JpaRepository<OrganizationVerificationHistory, Long> {

    List<OrganizationVerificationHistory> findAllByOrganizationIdOrderByCreatedAtDescIdDesc(Long organizationId);

    @Query("""
            SELECT h FROM OrganizationVerificationHistory h
            JOIN FETCH h.organization
            WHERE h.actorAdmin.id = :adminId
            ORDER BY h.createdAt DESC, h.id DESC
            """)
    List<OrganizationVerificationHistory> findRecentByActorAdminId(@Param("adminId") Long adminId, Pageable pageable);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM OrganizationVerificationHistory h WHERE h.organization.id = :orgId")
    void deleteAllByOrganizationId(@Param("orgId") Long orgId);
}
