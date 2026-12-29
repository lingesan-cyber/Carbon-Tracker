package com.carbon.carbondet.repository;

import com.carbon.carbondet.entity.Organization;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Optional;

public interface OrganizationRepository extends JpaRepository<Organization, Long> {

    Optional<Organization> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    @Query("""
            SELECT o FROM Organization o
            WHERE LOWER(o.email) IN :emails
            """)
    java.util.List<Organization> findAllByEmailInIgnoreCase(@Param("emails") java.util.List<String> emails);

    @Modifying
    @Query("""
            UPDATE Organization o
               SET o.welcomeEmailStatus = 'PENDING',
                   o.welcomeEmailEligible = false
             WHERE o.id = :orgId
               AND o.welcomeEmailEligible = true
               AND o.welcomeEmailStatus = 'NONE'
            """)
    int claimWelcomeEmailSend(@Param("orgId") Long orgId);

    @Modifying
    @Query("""
            UPDATE Organization o
               SET o.welcomeEmailStatus = :status,
                   o.welcomeEmailSentAt = :sentAt
             WHERE o.id = :orgId
            """)
    void updateWelcomeEmailResult(
            @Param("orgId") Long orgId,
            @Param("status") String status,
            @Param("sentAt") OffsetDateTime sentAt);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM Organization o WHERE o.id = :orgId")
    int deleteByIdDirect(@Param("orgId") Long orgId);
}
