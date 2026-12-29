package com.carbon.carbondet.repository;

import com.carbon.carbondet.entity.OrganizationPasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OrganizationPasswordResetTokenRepository extends JpaRepository<OrganizationPasswordResetToken, Long> {

    @Query("""
            SELECT t FROM OrganizationPasswordResetToken t
            WHERE t.organization.id = :orgId AND t.used = false
            ORDER BY t.createdAt DESC
            """)
    List<OrganizationPasswordResetToken> findActiveTokensByOrganizationId(@Param("orgId") Long orgId);

    @Query("""
            SELECT t FROM OrganizationPasswordResetToken t
            JOIN FETCH t.organization o
            WHERE LOWER(o.email) = LOWER(:email) AND t.used = false
            ORDER BY t.createdAt DESC
            """)
    List<OrganizationPasswordResetToken> findActiveTokensByEmail(@Param("email") String email);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM OrganizationPasswordResetToken t WHERE t.organization.id = :orgId")
    void deleteAllByOrganizationId(@Param("orgId") Long orgId);
}
