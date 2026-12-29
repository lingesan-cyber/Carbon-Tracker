package com.carbon.carbondet.repository;

import com.carbon.carbondet.entity.OrganizationDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OrganizationDocumentRepository extends JpaRepository<OrganizationDocument, Long> {

    List<OrganizationDocument> findAllByOrganizationIdOrderByUploadedAtAscIdAsc(Long organizationId);

    Optional<OrganizationDocument> findByIdAndOrganizationId(Long id, Long organizationId);

    @Query("""
            SELECT d.organization.id, COUNT(d)
            FROM OrganizationDocument d
            GROUP BY d.organization.id
            """)
    List<Object[]> countDocumentsGroupedByOrganization();

    long countByOrganizationId(Long organizationId);

    @Query("SELECT d FROM OrganizationDocument d WHERE d.organization.id IN :orgIds ORDER BY d.uploadedAt ASC, d.id ASC")
    List<OrganizationDocument> findAllByOrganizationIdIn(@Param("orgIds") List<Long> orgIds);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM OrganizationDocument d WHERE d.organization.id = :orgId")
    void deleteAllByOrganizationId(@Param("orgId") Long orgId);
}
