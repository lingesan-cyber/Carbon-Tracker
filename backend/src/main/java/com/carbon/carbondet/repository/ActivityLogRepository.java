package com.carbon.carbondet.repository;

import com.carbon.carbondet.entity.ActivityLog;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.time.LocalDate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.carbon.carbondet.dto.CategoryEmissionResponse;
import com.carbon.carbondet.dto.DailyEmissionResponse;

public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long> {
    List<ActivityLog> findAllByUserIdOrderByLogDateDescCreatedAtDesc(
            Long userId);
    List<ActivityLog> findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
            Long userId, LocalDate from, LocalDate to);
    List<ActivityLog> findAllByUserIdAndCategoryIgnoreCaseOrderByLogDateDescCreatedAtDesc(
            Long userId, String category);
    List<ActivityLog> findAllByUserIdAndCategoryIgnoreCaseAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
            Long userId, String category, LocalDate from, LocalDate to);
    Optional<ActivityLog> findByIdAndUserId(Long id, Long userId);

    List<ActivityLog> findTop5ByUserIdOrderByLogDateDescCreatedAtDesc(Long userId);

    Page<ActivityLog> findAllByOrderByLogDateDescCreatedAtDesc(Pageable pageable);

    long countByLogDate(LocalDate date);

    long countByUserId(Long userId);

    @Query("""
            select new com.carbon.carbondet.dto.DailyEmissionResponse(a.logDate, sum(a.co2eKg))
            from ActivityLog a
            where a.user.id = :userId and a.logDate between :from and :to
            group by a.logDate
            order by a.logDate
            """)
    List<DailyEmissionResponse> aggregateDailyByUserIdAndLogDateBetween(
            @Param("userId") Long userId, @Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("""
            select new com.carbon.carbondet.dto.CategoryEmissionResponse(a.category, sum(a.co2eKg))
            from ActivityLog a
            where a.user.id = :userId
            group by a.category
            order by a.category
            """)
    List<CategoryEmissionResponse> aggregateCategoriesByUserId(@Param("userId") Long userId);

    @Query("""
            select new com.carbon.carbondet.dto.CategoryEmissionResponse(a.category, sum(a.co2eKg))
            from ActivityLog a
            where a.user.id = :userId and a.logDate between :from and :to
            group by a.category
            order by a.category
            """)
    List<CategoryEmissionResponse> aggregateCategoriesByUserIdAndLogDateBetween(
            @Param("userId") Long userId, @Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("select coalesce(sum(a.co2eKg), 0) from ActivityLog a where a.user.id = :userId")
    java.math.BigDecimal sumCo2eByUserId(@Param("userId") Long userId);

    @Query("""
            select coalesce(sum(a.co2eKg), 0) from ActivityLog a
            where a.user.id = :userId and a.logDate between :from and :to
            """)
    java.math.BigDecimal sumCo2eByUserIdAndLogDateBetween(
            @Param("userId") Long userId, @Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("select coalesce(avg(a.co2eKg), 0) from ActivityLog a where a.user.id = :userId")
    java.math.BigDecimal averageCo2eByUserId(@Param("userId") Long userId);

    @Query("""
            select a.user.id, sum(a.co2eKg)
            from ActivityLog a
            where a.user.active = true and a.user.role = com.carbon.carbondet.enums.Role.USER and a.logDate between :from and :to
            group by a.user.id
            """)
    List<Object[]> sumCo2eGroupedByUserIdBetween(
            @Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("""
            select a.user.id, sum(a.co2eKg)
            from ActivityLog a
            where a.user.active = true and a.user.role = com.carbon.carbondet.enums.Role.USER
            group by a.user.id
            """)
    List<Object[]> sumCo2eGroupedByUserId();

    @Query("""
            select a.user.id, upper(a.category), sum(a.co2eKg)
            from ActivityLog a
            where a.user.active = true and a.user.role = com.carbon.carbondet.enums.Role.USER and a.logDate between :from and :to
            group by a.user.id, upper(a.category)
            """)
    List<Object[]> sumCategoryCo2eGroupedByUserIdBetween(
            @Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("""
            select a.user.id, upper(a.category), sum(a.co2eKg)
            from ActivityLog a
            where a.user.active = true and a.user.role = com.carbon.carbondet.enums.Role.USER
            group by a.user.id, upper(a.category)
            """)
    List<Object[]> sumCategoryCo2eGroupedByUserId();

    @Query("""
            select a.user.id, upper(a.category), sum(a.co2eKg)
            from ActivityLog a
            join com.carbon.carbondet.entity.OrganizationEmployee oe on oe.user.id = a.user.id
            where oe.organization.id = :orgId
              and a.logDate between :from and :to
              and (:employeeUserId is null or a.user.id = :employeeUserId)
            group by a.user.id, upper(a.category)
            """)
    List<Object[]> sumOrganizationEmployeeCategoryCo2eBetween(
            @Param("orgId") Long orgId,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to,
            @Param("employeeUserId") Long employeeUserId);

    @Query("""
            select new com.carbon.carbondet.dto.DailyEmissionResponse(a.logDate, sum(a.co2eKg))
            from ActivityLog a
            join com.carbon.carbondet.entity.OrganizationEmployee oe on oe.user.id = a.user.id
            where oe.organization.id = :orgId
              and a.logDate between :from and :to
              and (:employeeUserId is null or a.user.id = :employeeUserId)
            group by a.logDate
            order by a.logDate
            """)
    List<DailyEmissionResponse> aggregateDailyByOrganizationAndLogDateBetween(
            @Param("orgId") Long orgId,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to,
            @Param("employeeUserId") Long employeeUserId);

    @Query("""
            select oe.organization.id, coalesce(sum(a.co2eKg), 0)
            from ActivityLog a
            join com.carbon.carbondet.entity.OrganizationEmployee oe on oe.user.id = a.user.id
            group by oe.organization.id
            """)
    List<Object[]> sumTotalCo2eGroupedByOrganization();

    @Query("select coalesce(sum(a.co2eKg), 0) from ActivityLog a")
    java.math.BigDecimal sumCo2eAll();

    @Query("""
            select coalesce(sum(a.co2eKg), 0)
            from ActivityLog a
            where a.logDate between :from and :to
            """)
    java.math.BigDecimal sumCo2eAllBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("""
            select new com.carbon.carbondet.dto.CategoryEmissionResponse(a.category, sum(a.co2eKg))
            from ActivityLog a
            group by a.category
            order by sum(a.co2eKg) desc, a.category asc
            """)
    List<CategoryEmissionResponse> aggregateCategoriesAll();

    @Query("""
            select new com.carbon.carbondet.dto.CategoryEmissionResponse(a.category, sum(a.co2eKg))
            from ActivityLog a
            where a.logDate between :from and :to
            group by a.category
            order by sum(a.co2eKg) desc, a.category asc
            """)
    List<CategoryEmissionResponse> aggregateCategoriesAllBetween(
            @Param("from") LocalDate from,
            @Param("to") LocalDate to);

    @Query("""
            select count(distinct a.user.id)
            from ActivityLog a
            join com.carbon.carbondet.entity.OrganizationEmployee oe on oe.user.id = a.user.id
            where oe.organization.id = :orgId
            """)
    long countDistinctUsersWithActivitiesByOrganizationId(@Param("orgId") Long orgId);

    @Query("""
            select count(distinct a.user.id)
            from ActivityLog a
            join com.carbon.carbondet.entity.OrganizationEmployee oe on oe.user.id = a.user.id
            where oe.organization.id = :orgId
              and a.logDate between :from and :to
            """)
    long countDistinctEmployeesWithActivitiesBetween(
            @Param("orgId") Long orgId,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to);

    @Query("""
            select coalesce(sum(a.co2eKg), 0)
            from ActivityLog a
            join com.carbon.carbondet.entity.OrganizationEmployee oe on oe.user.id = a.user.id
            where oe.organization.id = :orgId
              and a.logDate between :from and :to
            """)
    java.math.BigDecimal sumTotalCo2eByOrganizationAndLogDateBetween(
            @Param("orgId") Long orgId,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to);

    @Query("""
            select count(a)
            from ActivityLog a
            join com.carbon.carbondet.entity.OrganizationEmployee oe on oe.user.id = a.user.id
            where oe.organization.id = :orgId
              and a.logDate between :from and :to
            """)
    long countByOrganizationIdAndLogDateBetween(
            @Param("orgId") Long orgId,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to);

    @Query("""
            select a
            from ActivityLog a
            join fetch a.user
            join com.carbon.carbondet.entity.OrganizationEmployee oe on oe.user.id = a.user.id
            where oe.organization.id = :orgId
              and a.logDate between :from and :to
            order by a.logDate desc, a.createdAt desc
            """)
    List<ActivityLog> findTopActivitiesByOrganizationIdAndLogDateBetween(
            @Param("orgId") Long orgId,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to,
            Pageable pageable);

    @Query("""
            select a
            from ActivityLog a
            join fetch a.user
            join com.carbon.carbondet.entity.OrganizationEmployee oe on oe.user.id = a.user.id
            where oe.organization.id = :orgId
              and a.logDate between :from and :to
            order by a.logDate desc, a.createdAt desc
            """)
    List<ActivityLog> findAllByOrganizationIdAndLogDateBetween(
            @Param("orgId") Long orgId,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM ActivityLog a WHERE a.user.id IN :userIds")
    void deleteAllByUserIdIn(@Param("userIds") List<Long> userIds);
}