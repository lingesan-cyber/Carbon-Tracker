package com.carbon.carbondet.repository;

import com.carbon.carbondet.entity.OrganizationEmployee;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OrganizationEmployeeRepository extends JpaRepository<OrganizationEmployee, Long> {

    @Query("""
            SELECT oe FROM OrganizationEmployee oe
            JOIN FETCH oe.organization o
            JOIN FETCH oe.user u
            WHERE u.id = :userId
            """)
    Optional<OrganizationEmployee> findByUserIdWithOrganization(@Param("userId") Long userId);

    @Query("""
            SELECT oe FROM OrganizationEmployee oe
            JOIN FETCH oe.organization o
            JOIN FETCH oe.user u
            WHERE u.id IN :userIds
            """)
    List<OrganizationEmployee> findAllByUserIdInWithOrganization(@Param("userIds") List<Long> userIds);

    @Query("""
            SELECT oe FROM OrganizationEmployee oe
            JOIN FETCH oe.user u
            JOIN FETCH oe.organization o
            WHERE o.id = :orgId
              AND (:search = '' OR LOWER(u.name) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(u.email) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(COALESCE(oe.department, '')) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(COALESCE(oe.employeeCode, '')) LIKE LOWER(CONCAT('%', :search, '%')))
              AND (:active IS NULL OR u.active = :active)
            ORDER BY oe.createdAt DESC
            """)
    List<OrganizationEmployee> findByOrganizationIdWithFilters(
            @Param("orgId") Long orgId,
            @Param("search") String search,
            @Param("active") Boolean active);

    @Query("""
            SELECT oe FROM OrganizationEmployee oe
            JOIN FETCH oe.user u
            JOIN FETCH oe.organization o
            WHERE o.id = :orgId
            ORDER BY u.name ASC
            """)
    List<OrganizationEmployee> findAllByOrganizationId(@Param("orgId") Long orgId);

    @Query("""
            SELECT oe FROM OrganizationEmployee oe
            JOIN FETCH oe.user u
            JOIN FETCH oe.organization o
            WHERE oe.id = :employeeRecordId AND o.id = :orgId
            """)
    Optional<OrganizationEmployee> findByIdAndOrganizationId(
            @Param("employeeRecordId") Long employeeRecordId,
            @Param("orgId") Long orgId);

    @Query("""
            SELECT oe FROM OrganizationEmployee oe
            JOIN FETCH oe.user u
            JOIN FETCH oe.organization o
            WHERE u.id = :userId AND o.id = :orgId
            """)
    Optional<OrganizationEmployee> findByUserIdAndOrganizationId(
            @Param("userId") Long userId,
            @Param("orgId") Long orgId);

    long countByOrganizationId(Long orgId);

    long countByOrganizationIdAndUserActiveTrue(Long orgId);

    @Query("""
            SELECT COUNT(oe) > 0 FROM OrganizationEmployee oe
            WHERE oe.user.id = :userId
              AND (oe.organization.status <> com.carbon.carbondet.enums.OrganizationStatus.ACTIVE
                   OR oe.organization.verificationStatus <> com.carbon.carbondet.enums.OrganizationVerificationStatus.APPROVED)
            """)
    boolean hasInactiveOrganizationForUser(@Param("userId") Long userId);

    @Query("""
            SELECT oe.organization.id, COUNT(oe),
                   SUM(CASE WHEN oe.user.active = true THEN 1 ELSE 0 END)
            FROM OrganizationEmployee oe
            GROUP BY oe.organization.id
            """)
    List<Object[]> countEmployeesGroupedByOrganization();

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM OrganizationEmployee oe WHERE oe.organization.id = :orgId")
    void deleteAllByOrganizationId(@Param("orgId") Long orgId);
}
